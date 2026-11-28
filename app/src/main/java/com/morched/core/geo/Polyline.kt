package com.morched.core.geo

/** Décodage des tracés encodés (format Google, précision 6 pour Valhalla). */
object Polyline {

    private const val CHUNK_MASK = 0x1f
    private const val CONTINUATION_BIT = 0x20
    private const val ASCII_OFFSET = 63
    private const val CHUNK_BITS = 5
    private const val BASE = 10.0
    private const val CHARS_PER_POINT_ESTIMATE = 4

    fun decode(encoded: String, precision: Int = 6): List<GeoPoint> {
        val factor = Math.pow(BASE, precision.toDouble())
        val points = ArrayList<GeoPoint>(encoded.length / CHARS_PER_POINT_ESTIMATE)
        var index = 0
        var lat = 0L
        var lon = 0L
        while (index < encoded.length) {
            val (dLat, nextIndex) = decodeValue(encoded, index)
            val (dLon, afterLon) = decodeValue(encoded, nextIndex)
            index = afterLon
            lat += dLat
            lon += dLon
            points += GeoPoint(latitude = lat / factor, longitude = lon / factor)
        }
        return points
    }

    fun encode(points: List<GeoPoint>, precision: Int = 6): String {
        val factor = Math.pow(BASE, precision.toDouble())
        val builder = StringBuilder()
        var lastLat = 0L
        var lastLon = 0L
        for (point in points) {
            val lat = Math.round(point.latitude * factor)
            val lon = Math.round(point.longitude * factor)
            encodeValue(lat - lastLat, builder)
            encodeValue(lon - lastLon, builder)
            lastLat = lat
            lastLon = lon
        }
        return builder.toString()
    }

    private fun decodeValue(encoded: String, start: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var index = start
        var chunk: Int
        do {
            require(index < encoded.length) { "Tracé encodé tronqué" }
            chunk = encoded[index++].code - ASCII_OFFSET
            result = result or ((chunk and CHUNK_MASK).toLong() shl shift)
            shift += CHUNK_BITS
        } while (chunk >= CONTINUATION_BIT)
        val value = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        return value to index
    }

    private fun encodeValue(value: Long, builder: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= CONTINUATION_BIT) {
            builder.append(((CONTINUATION_BIT or (v and CHUNK_MASK.toLong()).toInt()) + ASCII_OFFSET).toChar())
            v = v shr CHUNK_BITS
        }
        builder.append((v + ASCII_OFFSET).toInt().toChar())
    }
}
