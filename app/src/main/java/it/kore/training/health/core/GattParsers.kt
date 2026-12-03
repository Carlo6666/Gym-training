package it.kore.training.health.core

import java.util.UUID

/**
 * Parsers for standard, publicly documented Bluetooth SIG GATT profiles only.
 * Proprietary protocols are deliberately not supported.
 *
 *  - Heart Rate Service 0x180D, Heart Rate Measurement 0x2A37
 *  - Battery Service 0x180F, Battery Level 0x2A19
 *  - Pulse Oximeter Service 0x1822, PLX Spot-Check 0x2A5E, PLX Continuous 0x2A5F
 */
object GattParsers {

    private fun uuid16(short: Int): UUID = UUID.fromString("%08x-0000-1000-8000-00805f9b34fb".format(short))

    val HEART_RATE_SERVICE: UUID = uuid16(0x180D)
    val HEART_RATE_MEASUREMENT: UUID = uuid16(0x2A37)
    val BATTERY_SERVICE: UUID = uuid16(0x180F)
    val BATTERY_LEVEL: UUID = uuid16(0x2A19)
    val PLX_SERVICE: UUID = uuid16(0x1822)
    val PLX_SPOT_CHECK: UUID = uuid16(0x2A5E)
    val PLX_CONTINUOUS: UUID = uuid16(0x2A5F)
    val CCCD: UUID = uuid16(0x2902)

    data class HeartRateMeasurement(
        val bpm: Int,
        /** null = the strap does not report skin contact. */
        val sensorContact: Boolean?,
        val energyExpendedKj: Int?,
        /** RR intervals in milliseconds. */
        val rrIntervalsMs: List<Double>
    )

    fun parseHeartRate(data: ByteArray): HeartRateMeasurement? {
        if (data.isEmpty()) return null
        val flags = data[0].toInt() and 0xFF
        var i = 1
        val is16 = flags and 0x01 != 0
        val bpm: Int
        if (is16) {
            if (data.size < i + 2) return null
            bpm = u16(data, i); i += 2
        } else {
            if (data.size < i + 1) return null
            bpm = data[i].toInt() and 0xFF; i += 1
        }
        val contactSupported = flags and 0x04 != 0
        val contact = if (contactSupported) flags and 0x02 != 0 else null
        var energy: Int? = null
        if (flags and 0x08 != 0) {
            if (data.size < i + 2) return null
            energy = u16(data, i); i += 2
        }
        val rr = mutableListOf<Double>()
        if (flags and 0x10 != 0) {
            while (i + 1 < data.size) {
                rr += u16(data, i) * 1000.0 / 1024.0
                i += 2
            }
        }
        return HeartRateMeasurement(bpm, contact, energy, rr)
    }

    fun parseBattery(data: ByteArray): Int? =
        data.firstOrNull()?.toInt()?.and(0xFF)?.takeIf { it in 0..100 }

    data class PlxReading(val spo2: Double?, val pulseRate: Double?)

    /** PLX Continuous Measurement (0x2A5F): flags(1) SpO2PR-Normal: SpO2 SFLOAT, PR SFLOAT, ... */
    fun parsePlxContinuous(data: ByteArray): PlxReading? {
        if (data.size < 5) return null
        return PlxReading(sfloat(data, 1), sfloat(data, 3))
    }

    /** PLX Spot-Check Measurement (0x2A5E): flags(1), SpO2 SFLOAT, PR SFLOAT, ... */
    fun parsePlxSpotCheck(data: ByteArray): PlxReading? {
        if (data.size < 5) return null
        return PlxReading(sfloat(data, 1), sfloat(data, 3))
    }

    /** IEEE-11073 16-bit SFLOAT. Returns null for the reserved special values (NaN, NRes, ±INF). */
    fun sfloat(data: ByteArray, offset: Int): Double? {
        if (data.size < offset + 2) return null
        val raw = u16(data, offset)
        when (raw) {
            0x07FF, 0x0800, 0x07FE, 0x0802, 0x0801 -> return null
        }
        var mantissa = raw and 0x0FFF
        var exponent = raw shr 12
        if (mantissa >= 0x0800) mantissa -= 0x1000
        if (exponent >= 0x0008) exponent -= 0x0010
        return mantissa * Math.pow(10.0, exponent.toDouble())
    }

    private fun u16(d: ByteArray, i: Int): Int = (d[i].toInt() and 0xFF) or ((d[i + 1].toInt() and 0xFF) shl 8)
}
