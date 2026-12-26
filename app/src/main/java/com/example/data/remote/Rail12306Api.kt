package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class Rail12306Exception(message: String, val needsWebFallback: Boolean = false) : IOException(message)

/**
 * Direct HTTP client for China Railway 12306 (`kyfw.12306.cn`) web APIs.
 * Uses a shared [RailCookieJar] synced with Android WebView CookieManager so
 * QR logins, official WebView logins, passenger fetches, and booking calls share cookies.
 */
class Rail12306Api(val cookieJar: RailCookieJar) {

    companion object {
        const val BASE_URL = "https://kyfw.12306.cn"
        const val OFFICIAL_LOGIN_URL = "$BASE_URL/otn/resources/login.html"
        const val OFFICIAL_TICKET_URL = "$BASE_URL/otn/leftTicket/init"
        const val OFFICIAL_ORDERS_URL = "$BASE_URL/otn/view/train_order.html"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .addInterceptor { chain ->
            val original = chain.request()
            val req = original.newBuilder()
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                .header("Origin", BASE_URL)
                .apply {
                    if (original.header("Referer") == null) {
                        header("Referer", "$BASE_URL/otn/leftTicket/init")
                    }
                    if (original.header("X-Requested-With") == null && original.url.encodedPath.contains("query")) {
                        header("X-Requested-With", "XMLHttpRequest")
                    }
                }
                .build()
            chain.proceed(req)
        }
        .build()

    @Volatile
    private var sessionWarmedUp = false

    suspend fun ensureSessionWarmup() = withContext(Dispatchers.IO) {
        if (sessionWarmedUp) return@withContext
        try {
            val req = Request.Builder()
                .url("$BASE_URL/otn/leftTicket/init")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    sessionWarmedUp = true
                }
            }
        } catch (_: Exception) {
            // Best-effort warmup; subsequent call will report real error if offline
        }
    }

    /**
     * Computes (serverTimeMillis - localTimeMillis) using the HTTP Date header from
     * kyfw.12306.cn so release-time burst tasks align accurately to Beijing time.
     */
    suspend fun fetchServerClockOffsetMs(): Long = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$BASE_URL/otn/leftTicket/init")
                .head()
                .build()
            val t0 = System.currentTimeMillis()
            httpClient.newCall(req).execute().use { resp ->
                val t1 = System.currentTimeMillis()
                val serverDate = resp.headers.getDate("Date") ?: return@withContext 0L
                val localMid = (t0 + t1) / 2L
                // HTTP Date has 1s granularity; add 500ms midpoint compensation
                (serverDate.time + 500L) - localMid
            }
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun fetchStationNameJs(): String = withContext(Dispatchers.IO) {
        val candidateUrls = mutableListOf<String>()
        // Try to discover latest station_version from official init HTML
        try {
            val initReq = Request.Builder()
                .url("$BASE_URL/otn/leftTicket/init")
                .header("Accept", "text/html,application/xhtml+xml,*/*")
                .get()
                .build()
            httpClient.newCall(initReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    sessionWarmedUp = true
                    val html = resp.body?.string().orEmpty()
                    val ver = Regex("""station_name\.js\?station_version=([0-9.]+)""")
                        .find(html)?.groupValues?.getOrNull(1)
                    if (!ver.isNullOrBlank()) {
                        candidateUrls.add("$BASE_URL/otn/resources/js/framework/station_name.js?station_version=$ver")
                    }
                }
            }
        } catch (_: Exception) {
        }
        candidateUrls.add("$BASE_URL/otn/resources/js/framework/station_name.js")
        candidateUrls.add("$BASE_URL/otn/resources/js/framework/station_name.js?station_version=1.9300")

        var lastError: Exception? = null
        for (url in candidateUrls.distinct()) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Referer", "$BASE_URL/otn/leftTicket/init")
                    .header("Accept", "*/*")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = Rail12306Exception("同步车站失败 (HTTP ${resp.code})")
                        return@use
                    }
                    val bytes = resp.body?.bytes() ?: return@use
                    val text = String(bytes, Charsets.UTF_8)
                    if (text.contains("@") && text.contains("|")) {
                        return@withContext text
                    }
                    lastError = Rail12306Exception("12306 车站字典返回格式异常")
                }
            } catch (e: IOException) {
                lastError = Rail12306Exception("无法连接 kyfw.12306.cn：${e.localizedMessage ?: "网络超时"}")
            }
        }
        throw (lastError ?: Rail12306Exception("同步车站失败，请检查网络后重试"))
    }

    suspend fun queryLeftTicketsRaw(
        trainDate: String,
        fromCode: String,
        toCode: String,
        purposeCodes: String = "ADULT",
    ): String = withContext(Dispatchers.IO) {
        ensureSessionWarmup()
        val endpoints = listOf("query", "queryG", "queryZ", "queryA", "queryO")
        var lastError: Exception? = null
        for (ep in endpoints) {
            val url = "$BASE_URL/otn/leftTicket/$ep" +
                "?leftTicketDTO.train_date=${enc(trainDate)}" +
                "&leftTicketDTO.from_station=${enc(fromCode)}" +
                "&leftTicketDTO.to_station=${enc(toCode)}" +
                "&purpose_codes=${enc(purposeCodes)}"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .header("Referer", "$BASE_URL/otn/leftTicket/init")
                .get()
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && body.trimStart().startsWith("{") && body.contains("\"result\"")) {
                        return@withContext body
                    }
                    if (resp.code in 400..499) {
                        lastError = Rail12306Exception("12306 接口限流或路径变更 (HTTP ${resp.code})", needsWebFallback = true)
                    } else if (body.contains("c_url")) {
                        lastError = Rail12306Exception("12306 提示余票查询接口已切换，正在重试备用路径")
                    } else {
                        lastError = Rail12306Exception("12306 返回异常响应 (HTTP ${resp.code})", needsWebFallback = true)
                    }
                }
            } catch (e: IOException) {
                lastError = Rail12306Exception("无法连接 kyfw.12306.cn：${e.localizedMessage ?: "网络超时"}", needsWebFallback = true)
            }
        }
        throw (lastError ?: Rail12306Exception("余票查询失败，请稍后重试", needsWebFallback = true))
    }

    suspend fun queryTicketPriceRaw(
        trainNo: String,
        fromStationNo: String,
        toStationNo: String,
        seatTypes: String,
        trainDate: String,
    ): String = withContext(Dispatchers.IO) {
        val url = "$BASE_URL/otn/leftTicket/queryTicketPrice" +
            "?train_no=${enc(trainNo)}" +
            "&from_station_no=${enc(fromStationNo)}" +
            "&to_station_no=${enc(toStationNo)}" +
            "&seat_types=${enc(seatTypes)}" +
            "&train_date=${enc(trainDate)}"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("Referer", "$BASE_URL/otn/leftTicket/init")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Rail12306Exception("票价查询失败 (HTTP ${resp.code})")
            resp.body?.string() ?: throw Rail12306Exception("票价数据为空")
        }
    }

    suspend fun queryStopsRaw(
        trainNo: String,
        fromCode: String,
        toCode: String,
        departDate: String,
    ): String = withContext(Dispatchers.IO) {
        val url = "$BASE_URL/otn/czxx/queryByTrainNo" +
            "?train_no=${enc(trainNo)}" +
            "&from_station_telecode=${enc(fromCode)}" +
            "&to_station_telecode=${enc(toCode)}" +
            "&depart_date=${enc(departDate)}"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("Referer", "$BASE_URL/otn/leftTicket/init")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Rail12306Exception("经停站查询失败 (HTTP ${resp.code})")
            resp.body?.string() ?: throw Rail12306Exception("经停站数据为空")
        }
    }

    // --- 12306 Login APIs ---

    suspend fun createQrCode(): String = withContext(Dispatchers.IO) {
        ensureSessionWarmup()
        val body = FormBody.Builder()
            .add("appid", "otn")
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/passport/web/create-qr64")
            .header("Referer", OFFICIAL_LOGIN_URL)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || !text.trimStart().startsWith("{")) {
                throw Rail12306Exception("获取登录二维码失败 (HTTP ${resp.code})，可切换「网页官方登录」", needsWebFallback = true)
            }
            text
        }
    }

    suspend fun checkQrCode(uuid: String): String = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("uuid", uuid)
            .add("appid", "otn")
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/passport/web/checkqr")
            .header("Referer", OFFICIAL_LOGIN_URL)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || !text.trimStart().startsWith("{")) {
                throw Rail12306Exception("检查扫码状态失败 (HTTP ${resp.code})")
            }
            text
        }
    }

    suspend fun requestUamtk(): String = withContext(Dispatchers.IO) {
        cookieJar.syncFromWebView()
        val body = FormBody.Builder()
            .add("appid", "otn")
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/passport/web/auth/uamtk")
            .header("Referer", OFFICIAL_LOGIN_URL)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw Rail12306Exception("uamtk 校验失败 (HTTP ${resp.code})")
            text
        }
    }

    suspend fun authClientWithToken(newAppTk: String): String = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("tk", newAppTk)
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/uamauthclient")
            .header("Referer", "$BASE_URL/otn/passport?redirect=/otn/login/userLogin")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw Rail12306Exception("uamauthclient 鉴权失败 (HTTP ${resp.code})")
            text
        }
    }

    suspend fun checkUser(): String = withContext(Dispatchers.IO) {
        cookieJar.syncFromWebView()
        val body = FormBody.Builder()
            .add("_json_att", "")
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/login/checkUser")
            .header("Referer", "$BASE_URL/otn/leftTicket/init")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Rail12306Exception("会话校验失败 (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$BASE_URL/otn/login/loginOut")
                .get()
                .build()
            httpClient.newCall(req).execute().close()
        } catch (_: Exception) {
        }
        cookieJar.clearAll()
    }

    // --- 12306 Passenger Fetch API ---

    suspend fun getPassengerDTOsRaw(): String = withContext(Dispatchers.IO) {
        cookieJar.syncFromWebView()
        val body = FormBody.Builder()
            .add("_json_att", "")
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/confirmPassenger/getPassengerDTOs")
            .header("Referer", "$BASE_URL/otn/confirmPassenger/initDc")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || !text.trimStart().startsWith("{")) {
                throw Rail12306Exception("获取乘车人失败 (HTTP ${resp.code})，请重新登录12306账号", needsWebFallback = true)
            }
            text
        }
    }

    // --- 12306 Order Submission Pipeline ---

    suspend fun submitOrderRequest(
        secretStr: String,
        trainDate: String,
        fromName: String,
        toName: String,
        purposeCodes: String = "ADULT",
    ): String = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("secretStr", secretStr)
            .add("train_date", trainDate)
            .add("back_train_date", trainDate)
            .add("tour_flag", "dc")
            .add("purpose_codes", purposeCodes)
            .add("query_from_station_name", fromName)
            .add("query_to_station_name", toName)
            .add("undefined", "")
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/leftTicket/submitOrderRequest")
            .header("Referer", "$BASE_URL/otn/leftTicket/init")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw Rail12306Exception("submitOrderRequest 失败 (HTTP ${resp.code})", needsWebFallback = true)
            text
        }
    }

    suspend fun initDcHtml(): String = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("_json_att", "")
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/confirmPassenger/initDc")
            .header("Referer", "$BASE_URL/otn/leftTicket/init")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Rail12306Exception("initDc 失败 (HTTP ${resp.code})", needsWebFallback = true)
            resp.body?.string().orEmpty()
        }
    }

    suspend fun checkOrderInfo(
        passengerTicketStr: String,
        oldPassengerStr: String,
        repeatSubmitToken: String,
    ): String = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("cancel_flag", "2")
            .add("bed_level_order_num", "000000000000000000000000000000")
            .add("passengerTicketStr", passengerTicketStr)
            .add("oldPassengerStr", oldPassengerStr)
            .add("tour_flag", "dc")
            .add("randCode", "")
            .add("whatsSelect", "1")
            .add("sessionId", "")
            .add("sig", "")
            .add("scene", "nc_login")
            .add("_json_att", "")
            .add("REPEAT_SUBMIT_TOKEN", repeatSubmitToken)
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/confirmPassenger/checkOrderInfo")
            .header("Referer", "$BASE_URL/otn/confirmPassenger/initDc")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Rail12306Exception("checkOrderInfo 失败 (HTTP ${resp.code})", needsWebFallback = true)
            resp.body?.string().orEmpty()
        }
    }

    suspend fun getQueueCount(
        trainDateJs: String,
        trainNo: String,
        stationTrainCode: String,
        seatTypeCode: String,
        fromStationCode: String,
        toStationCode: String,
        leftTicketStr: String,
        purposeCodes: String,
        trainLocation: String,
        repeatSubmitToken: String,
    ): String = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("train_date", trainDateJs)
            .add("train_no", trainNo)
            .add("stationTrainCode", stationTrainCode)
            .add("seatType", seatTypeCode)
            .add("fromStationTelecode", fromStationCode)
            .add("toStationTelecode", toStationCode)
            .add("leftTicket", leftTicketStr)
            .add("purpose_codes", purposeCodes)
            .add("train_location", trainLocation)
            .add("_json_att", "")
            .add("REPEAT_SUBMIT_TOKEN", repeatSubmitToken)
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/confirmPassenger/getQueueCount")
            .header("Referer", "$BASE_URL/otn/confirmPassenger/initDc")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Rail12306Exception("getQueueCount 失败 (HTTP ${resp.code})", needsWebFallback = true)
            resp.body?.string().orEmpty()
        }
    }

    suspend fun confirmSingleForQueue(
        passengerTicketStr: String,
        oldPassengerStr: String,
        purposeCodes: String,
        keyCheckIsChange: String,
        leftTicketStr: String,
        trainLocation: String,
        chooseSeats: String,
        repeatSubmitToken: String,
    ): String = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("passengerTicketStr", passengerTicketStr)
            .add("oldPassengerStr", oldPassengerStr)
            .add("randCode", "")
            .add("purpose_codes", purposeCodes)
            .add("key_check_isChange", keyCheckIsChange)
            .add("leftTicketStr", leftTicketStr)
            .add("train_location", trainLocation)
            .add("choose_seats", chooseSeats)
            .add("seatDetailType", "000")
            .add("whatsSelect", "1")
            .add("roomType", "00")
            .add("dwAll", "N")
            .add("_json_att", "")
            .add("REPEAT_SUBMIT_TOKEN", repeatSubmitToken)
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/confirmPassenger/confirmSingleForQueue")
            .header("Referer", "$BASE_URL/otn/confirmPassenger/initDc")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Rail12306Exception("confirmSingleForQueue 失败 (HTTP ${resp.code})", needsWebFallback = true)
            resp.body?.string().orEmpty()
        }
    }

    suspend fun queryOrderWaitTime(repeatSubmitToken: String): String = withContext(Dispatchers.IO) {
        val random = System.currentTimeMillis()
        val url = "$BASE_URL/otn/confirmPassenger/queryOrderWaitTime" +
            "?random=$random&tourFlag=dc&_json_att=&REPEAT_SUBMIT_TOKEN=${enc(repeatSubmitToken)}"
        val req = Request.Builder()
            .url(url)
            .header("Referer", "$BASE_URL/otn/confirmPassenger/initDc")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Rail12306Exception("查询出票排队状态失败 (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }
    }

    suspend fun queryMyOrderNoCompleteRaw(): String = withContext(Dispatchers.IO) {
        cookieJar.syncFromWebView()
        val body = FormBody.Builder()
            .add("_json_att", "")
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/otn/queryOrder/queryMyOrderNoComplete")
            .header("Referer", OFFICIAL_ORDERS_URL)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || !text.trimStart().startsWith("{")) {
                throw Rail12306Exception("未完成订单查询失败 (HTTP ${resp.code})")
            }
            text
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
