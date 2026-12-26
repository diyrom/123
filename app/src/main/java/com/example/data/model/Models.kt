package com.example.data.model

enum class SeatType(
    val code: String,
    val label: String,
    val shortLabel: String,
    val orderIndex: Int,
) {
    BUSINESS("9", "商务座", "商务", 0),
    FIRST("M", "一等座", "一等", 1),
    SECOND("O", "二等座", "二等", 2),
    HIGH_SOFT_SLEEPER("6", "高级软卧", "高软", 3),
    SOFT_SLEEPER("4", "软卧", "软卧", 4),
    BULLET_SLEEPER("F", "动卧", "动卧", 5),
    HARD_SLEEPER("3", "硬卧", "硬卧", 6),
    HARD_SEAT("1", "硬座", "硬座", 7),
    NO_SEAT("WZ", "无座", "无座", 8);

    companion object {
        fun fromCode(code: String): SeatType? = entries.firstOrNull { it.code == code }
        fun bookingCode(seatType: SeatType): String = if (seatType == NO_SEAT) "O" else seatType.code
    }
}

enum class TrainFilterType(val label: String, val prefixes: Set<String>) {
    ALL("全部", emptySet()),
    HIGH_SPEED("G/C 高铁", setOf("G", "C")),
    BULLET("D 动车", setOf("D")),
    NORMAL("Z/T/K 普速", setOf("Z", "T", "K")),
}

data class Station(
    val name: String,
    val telecode: String,
    val pinyin: String,
    val initials: String,
    val city: String,
    val saleOpenTime: String = "08:00",
    val isHot: Boolean = false,
)

data class SeatAvailability(
    val seatType: SeatType,
    val rawText: String,
    val price: String? = null,
) {
    val isAvailable: Boolean
        get() = rawText == "有" || (rawText.toIntOrNull() ?: 0) > 0

    val numericCount: Int
        get() = when {
            rawText == "有" -> 999
            else -> rawText.toIntOrNull() ?: 0
        }

    val isSoldOut: Boolean
        get() = rawText == "无" || rawText == "候补"

    val isDisplayable: Boolean
        get() = rawText.isNotBlank() && rawText != "--" && rawText != "*"
}

data class TrainInfo(
    val secretStr: String,
    val trainNo: String,
    val trainCode: String,
    val startStationCode: String,
    val endStationCode: String,
    val fromStationCode: String,
    val fromStationName: String,
    val toStationCode: String,
    val toStationName: String,
    val fromStationNo: String,
    val toStationNo: String,
    val startTime: String,
    val arriveTime: String,
    val duration: String,
    val trainDate: String,
    val buttonText: String,
    val canWebBuy: Boolean,
    val isNotYetOnSale: Boolean,
    val seatTypesRaw: String,
    val seats: List<SeatAvailability>,
    val supportsCard: Boolean = false,
) {
    val dayDiffLabel: String
        get() {
            val startMin = parseMinutes(startTime) ?: return ""
            val durParts = duration.split(":")
            val durMin = if (durParts.size == 2) {
                (durParts[0].toIntOrNull() ?: 0) * 60 + (durParts[1].toIntOrNull() ?: 0)
            } else {
                0
            }
            val days = (startMin + durMin) / (24 * 60)
            return when {
                days <= 0 -> ""
                days == 1 -> "+1"
                else -> "+$days"
            }
        }

    val hasAnyTicket: Boolean
        get() = seats.any { it.isAvailable }

    val availableSeats: List<SeatAvailability>
        get() = seats.filter { it.isDisplayable }

    val trainCategoryColorKey: String
        get() = when {
            trainCode.startsWith("G") || trainCode.startsWith("C") -> "GC"
            trainCode.startsWith("D") -> "D"
            else -> "ZTK"
        }

    private fun parseMinutes(hhmm: String): Int? {
        val parts = hhmm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }
}

data class TrainStop(
    val stationNo: String,
    val stationName: String,
    val arriveTime: String,
    val startTime: String,
    val stopoverTime: String,
    val isOriginOrDest: Boolean = false,
)

data class Passenger(
    val id: String,
    val name: String,
    val idTypeCode: String,
    val idTypeName: String,
    val idNo: String,
    val mobileNo: String,
    val passengerType: String,
    val passengerTypeName: String,
    val allEncStr: String,
    val isDefaultSelected: Boolean = false,
    val isFrom12306: Boolean = true,
) {
    val maskedIdNo: String
        get() = if (idNo.length >= 10) {
            "${idNo.take(4)}${"*".repeat(idNo.length - 8)}${idNo.takeLast(4)}"
        } else {
            idNo
        }

    val maskedMobile: String
        get() = if (mobileNo.length >= 7) {
            "${mobileNo.take(3)}****${mobileNo.takeLast(4)}"
        } else {
            mobileNo
        }
}

data class LoginSession(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val lastVerifiedAt: Long = 0L,
    val loginMethod: String = "",
    val passengerCount: Int = 0,
    val statusMessage: String = "未登录",
)

data class QrLoginState(
    val uuid: String = "",
    val imageBase64: String = "",
    val statusCode: Int = -1,
    val statusMessage: String = "点击获取二维码",
    val isLoading: Boolean = false,
    val isPolling: Boolean = false,
)

data class MonitorTask(
    val id: Long = 0,
    val fromStationName: String,
    val fromStationCode: String,
    val toStationName: String,
    val toStationCode: String,
    val trainDate: String,
    val targetTrainCodes: List<String>,
    val targetSeatTypes: List<SeatType>,
    val passengerIds: List<String>,
    val passengerNames: List<String>,
    val intervalSeconds: Int = 10,
    val autoSubmit: Boolean = false,
    val releaseTimeMillis: Long = 0L,
    val isActive: Boolean = true,
    val status: String = "等待监控",
    val attemptCount: Int = 0,
    val lastCheckTime: Long = 0L,
    val lastLatencyMs: Long = 0L,
    val lastMatchedInfo: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class MonitorLog(
    val id: Long = 0,
    val taskId: Long,
    val timestamp: Long,
    val level: String,
    val message: String,
    val latencyMs: Long = 0L,
)

data class PendingOrder(
    val sequenceNo: String,
    val trainCode: String,
    val fromStationName: String,
    val toStationName: String,
    val startDate: String,
    val startTime: String,
    val passengerNames: String,
    val seatSummary: String,
    val totalPrice: String,
    val statusText: String,
    val cancelable: Boolean,
)

data class BookingStepLog(
    val id: Long = 0,
    val trainCode: String,
    val routeSummary: String,
    val timestamp: Long,
    val stepName: String,
    val succeeded: Boolean,
    val detail: String,
)

data class BookingProgress(
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val succeeded: Boolean = false,
    val orderId: String? = null,
    val currentStep: String = "",
    val steps: List<Pair<String, String>> = emptyList(),
    val errorMessage: String? = null,
    val needsWebFallback: Boolean = false,
)

data class SearchHistoryItem(
    val fromName: String,
    val fromCode: String,
    val toName: String,
    val toCode: String,
    val timestamp: Long,
)
