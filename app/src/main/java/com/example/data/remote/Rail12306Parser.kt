package com.example.data.remote

import com.example.data.model.Passenger
import com.example.data.model.PendingOrder
import com.example.data.model.SeatAvailability
import com.example.data.model.SeatType
import com.example.data.model.Station
import com.example.data.model.TrainInfo
import com.example.data.model.TrainStop
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

data class InitDcTokens(
    val repeatSubmitToken: String,
    val keyCheckIsChange: String,
    val leftTicketStr: String,
    val trainLocation: String,
    val purposeCodes: String,
    val trainNo: String,
    val stationTrainCode: String,
    val fromStationTelecode: String,
    val toStationTelecode: String,
)

object Rail12306Parser {

    /**
     * Parses https://kyfw.12306.cn/otn/resources/js/framework/station_name.js
     * Entry format: @bjb|北京北|VAP|beijingbei|bjb|0|0357|北京|||
     */
    fun parseStationNameJs(rawJs: String, saleTimeMap: Map<String, String> = emptyMap()): List<Station> {
        val cleaned = rawJs.removePrefix("\uFEFF")
        val singleStart = cleaned.indexOf('\'')
        val singleEnd = cleaned.lastIndexOf('\'')
        val doubleStart = cleaned.indexOf('"')
        val doubleEnd = cleaned.lastIndexOf('"')
        val body = when {
            singleStart in 0 until singleEnd && cleaned.indexOf('@', singleStart) in singleStart until singleEnd ->
                cleaned.substring(singleStart + 1, singleEnd)
            doubleStart in 0 until doubleEnd && cleaned.indexOf('@', doubleStart) in doubleStart until doubleEnd ->
                cleaned.substring(doubleStart + 1, doubleEnd)
            else -> cleaned
        }
        val hotSet = setOf("BJP", "VNP", "BXP", "SHH", "AOH", "GZQ", "IZQ", "SZQ", "IOQ", "HGH", "CDW", "ICW", "CQW", "WHN", "XAY", "NJH", "TJP", "CSQ", "ZZF")

        return body.split("@").mapNotNull { entry ->
            if (entry.isBlank()) return@mapNotNull null
            val parts = entry.split("|")
            if (parts.size < 5) return@mapNotNull null
            val name = parts[1].trim()
            val code = parts[2].trim().uppercase()
            val pinyin = parts[3].trim()
            val initials = parts[4].trim()
            val city = parts.getOrNull(7)?.trim().takeUnless { it.isNullOrBlank() } ?: name
            if (name.isEmpty() || code.isEmpty()) return@mapNotNull null
            Station(
                name = name,
                telecode = code,
                pinyin = pinyin,
                initials = initials,
                city = city,
                saleOpenTime = saleTimeMap[code] ?: saleTimeMap[name] ?: "08:00",
                isHot = code in hotSet,
            )
        }
    }

    /**
     * Parses pipe-delimited `data.result` array from `/otn/leftTicket/query*`
     */
    fun parseLeftTicketJson(jsonText: String, trainDate: String): List<TrainInfo> {
        val root = JSONObject(jsonText)
        val data = root.optJSONObject("data") ?: return emptyList()
        val mapObj = data.optJSONObject("map") ?: JSONObject()
        val resultArray = data.optJSONArray("result") ?: JSONArray()

        val trains = mutableListOf<TrainInfo>()
        for (i in 0 until resultArray.length()) {
            val row = resultArray.optString(i)
            val fields = row.split("|")
            if (fields.size < 36) continue

            val rawSecret = fields[0]
            val decodedSecret = try {
                URLDecoder.decode(rawSecret, "UTF-8")
            } catch (_: Exception) {
                rawSecret
            }
            val buttonText = fields[1].ifBlank { "预订" }
            val trainNo = fields[2]
            val trainCode = fields[3]
            val startCode = fields[4]
            val endCode = fields[5]
            val fromCode = fields[6]
            val toCode = fields[7]
            val startTime = fields[8]
            val arriveTime = fields[9]
            val duration = fields[10]
            val canBuyRaw = fields[11]
            val fromNo = fields.getOrNull(16).orEmpty()
            val toNo = fields.getOrNull(17).orEmpty()
            val isSupportCard = fields.getOrNull(18) == "1"
            val seatTypesRaw = fields.getOrNull(35).orEmpty()

            val fromName = mapObj.optString(fromCode, fromCode)
            val toName = mapObj.optString(toCode, toCode)

            val seats = listOfNotNull(
                seatItem(SeatType.BUSINESS, fields.getOrNull(32)),
                seatItem(SeatType.FIRST, fields.getOrNull(31)),
                seatItem(SeatType.SECOND, fields.getOrNull(30)),
                seatItem(SeatType.HIGH_SOFT_SLEEPER, fields.getOrNull(21)),
                seatItem(SeatType.SOFT_SLEEPER, fields.getOrNull(23)),
                seatItem(SeatType.BULLET_SLEEPER, fields.getOrNull(33)),
                seatItem(SeatType.HARD_SLEEPER, fields.getOrNull(28)),
                seatItem(SeatType.HARD_SEAT, fields.getOrNull(29)),
                seatItem(SeatType.NO_SEAT, fields.getOrNull(26)),
            )

            trains.add(
                TrainInfo(
                    secretStr = decodedSecret,
                    trainNo = trainNo,
                    trainCode = trainCode,
                    startStationCode = startCode,
                    endStationCode = endCode,
                    fromStationCode = fromCode,
                    fromStationName = fromName,
                    toStationCode = toCode,
                    toStationName = toName,
                    fromStationNo = fromNo,
                    toStationNo = toNo,
                    startTime = startTime,
                    arriveTime = arriveTime,
                    duration = duration,
                    trainDate = trainDate,
                    buttonText = buttonText,
                    canWebBuy = canBuyRaw == "Y",
                    isNotYetOnSale = canBuyRaw == "IS_TIME_NOT_BUY" || buttonText.contains("点起售"),
                    seatTypesRaw = seatTypesRaw,
                    seats = seats,
                    supportsCard = isSupportCard,
                )
            )
        }
        return trains
    }

    private fun seatItem(type: SeatType, value: String?): SeatAvailability? {
        val cleaned = value?.trim().orEmpty()
        if (cleaned.isEmpty() || cleaned == "--" || cleaned == "*") return null
        return SeatAvailability(seatType = type, rawText = cleaned)
    }

    fun parsePricesJson(jsonText: String): Map<SeatType, String> {
        val root = JSONObject(jsonText)
        val data = root.optJSONObject("data") ?: return emptyMap()
        val map = mutableMapOf<SeatType, String>()
        val mapping = listOf(
            "A9" to SeatType.BUSINESS,
            "P" to SeatType.BUSINESS,
            "M" to SeatType.FIRST,
            "O" to SeatType.SECOND,
            "A6" to SeatType.HIGH_SOFT_SLEEPER,
            "A4" to SeatType.SOFT_SLEEPER,
            "F" to SeatType.BULLET_SLEEPER,
            "A3" to SeatType.HARD_SLEEPER,
            "A1" to SeatType.HARD_SEAT,
            "WZ" to SeatType.NO_SEAT,
        )
        mapping.forEach { (key, seatType) ->
            val raw = data.optString(key)
            if (raw.isNotBlank() && !map.containsKey(seatType)) {
                map[seatType] = raw
            }
        }
        return map
    }

    fun parseStopsJson(jsonText: String, fromName: String, toName: String): List<TrainStop> {
        val root = JSONObject(jsonText)
        val arr = root.optJSONObject("data")?.optJSONArray("data") ?: return emptyList()
        val result = mutableListOf<TrainStop>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("station_name")
            result.add(
                TrainStop(
                    stationNo = obj.optString("station_no"),
                    stationName = name,
                    arriveTime = obj.optString("arrive_time"),
                    startTime = obj.optString("start_time"),
                    stopoverTime = obj.optString("stopover_time"),
                    isOriginOrDest = name == fromName || name == toName,
                )
            )
        }
        return result
    }

    fun parsePassengersJson(jsonText: String): List<Passenger> {
        val root = JSONObject(jsonText)
        val data = root.optJSONObject("data") ?: return emptyList()
        val arr = data.optJSONArray("normal_passengers") ?: return emptyList()
        val result = mutableListOf<Passenger>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("passenger_name")
            val idNo = obj.optString("passenger_id_no")
            val idTypeCode = obj.optString("passenger_id_type_code", "1")
            val idTypeName = obj.optString("passenger_id_type_name", "中国居民身份证")
            val mobile = obj.optString("mobile_no")
            val pType = obj.optString("passenger_type", "1")
            val pTypeName = obj.optString("passenger_type_name", "成人")
            val encStr = obj.optString("allEncStr")
            if (name.isBlank() || idNo.isBlank()) continue
            result.add(
                Passenger(
                    id = "${idTypeCode}_$idNo",
                    name = name,
                    idTypeCode = idTypeCode,
                    idTypeName = idTypeName,
                    idNo = idNo,
                    mobileNo = mobile,
                    passengerType = pType,
                    passengerTypeName = pTypeName,
                    allEncStr = encStr,
                    isDefaultSelected = i == 0,
                    isFrom12306 = true,
                )
            )
        }
        return result
    }

    fun parseInitDcHtml(html: String): InitDcTokens? {
        val tokenRegex = Regex("""var\s+globalRepeatSubmitToken\s*=\s*'([^']+)'""")
        val ticketInfoRegex = Regex("""var\s+ticketInfoForPassengerForm\s*=\s*(\{.*?\});""", RegexOption.DOT_MATCHES_ALL)
        val token = tokenRegex.find(html)?.groupValues?.getOrNull(1) ?: return null
        val jsonRaw = ticketInfoRegex.find(html)?.groupValues?.getOrNull(1)?.replace("'", "\"") ?: return null
        return try {
            val obj = JSONObject(jsonRaw)
            val requestDto = obj.optJSONObject("queryLeftTicketRequestDTO") ?: JSONObject()
            val orderRequestDto = obj.optJSONObject("orderRequestDTO") ?: JSONObject()
            InitDcTokens(
                repeatSubmitToken = token,
                keyCheckIsChange = obj.optString("key_check_isChange"),
                leftTicketStr = obj.optString("leftTicketStr"),
                trainLocation = obj.optString("train_location"),
                purposeCodes = obj.optString("purpose_codes", "00"),
                trainNo = orderRequestDto.optString("train_no", requestDto.optString("train_no")),
                stationTrainCode = orderRequestDto.optString("station_train_code"),
                fromStationTelecode = orderRequestDto.optString("from_station_telecode", requestDto.optString("from_station")),
                toStationTelecode = orderRequestDto.optString("to_station_telecode", requestDto.optString("to_station")),
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Exact 12306 wire format:
     * passengerTicketStr: seatType,0,passengerType,name,idTypeCode,idNo,mobile,N,allEncStr
     */
    fun buildPassengerTicketStr(passengers: List<Passenger>, seatType: SeatType): String {
        val seatCode = SeatType.bookingCode(seatType)
        return passengers.joinToString("_") { p ->
            "$seatCode,0,${p.passengerType},${p.name},${p.idTypeCode},${p.idNo},${p.mobileNo},N,${p.allEncStr}"
        }
    }

    /**
     * Exact 12306 wire format:
     * oldPassengerStr: name,idTypeCode,idNo,passengerType_
     */
    fun buildOldPassengerStr(passengers: List<Passenger>): String =
        passengers.joinToString("") { p ->
            "${p.name},${p.idTypeCode},${p.idNo},${p.passengerType}_"
        }

    fun parsePendingOrdersJson(jsonText: String): List<PendingOrder> {
        val root = JSONObject(jsonText)
        val data = root.optJSONObject("data") ?: return emptyList()
        val orderList = data.optJSONArray("orderDBList") ?: return emptyList()
        val result = mutableListOf<PendingOrder>()
        for (i in 0 until orderList.length()) {
            val order = orderList.optJSONObject(i) ?: continue
            val seq = order.optString("sequence_no")
            val tickets = order.optJSONArray("tickets") ?: JSONArray()
            val firstTicket = tickets.optJSONObject(0) ?: continue
            val stationDto = firstTicket.optJSONObject("stationTrainDTO") ?: JSONObject()
            val names = mutableListOf<String>()
            val seats = mutableListOf<String>()
            for (t in 0 until tickets.length()) {
                val tk = tickets.optJSONObject(t) ?: continue
                val pDto = tk.optJSONObject("passengerDTO")
                pDto?.optString("passenger_name")?.takeIf { it.isNotBlank() }?.let { names.add(it) }
                val seatName = tk.optString("seat_type_name")
                val coach = tk.optString("coach_name")
                val seatNo = tk.optString("seat_name")
                seats.add("$seatName ${coach}车$seatNo".trim())
            }
            result.add(
                PendingOrder(
                    sequenceNo = seq,
                    trainCode = stationDto.optString("station_train_code"),
                    fromStationName = stationDto.optString("from_station_name"),
                    toStationName = stationDto.optString("to_station_name"),
                    startDate = firstTicket.optString("start_train_date_page"),
                    startTime = stationDto.optString("start_time"),
                    passengerNames = names.joinToString("、"),
                    seatSummary = seats.joinToString(" / "),
                    totalPrice = "¥${order.optDouble("ticket_total_price", 0.0) / 100.0}",
                    statusText = firstTicket.optString("ticket_status_name", "待支付"),
                    cancelable = firstTicket.optString("cancel_flag") == "Y",
                )
            )
        }
        return result
    }
}
