package com.masar.navigation.tunnel

import kotlinx.serialization.Serializable

/** Une trame reçue d'une balise : identifiant stable, puissance reçue, instant (horloge monotone). */
data class BeaconSighting(val key: String, val rssi: Int, val timeMs: Long)

@Serializable
enum class BeaconStatus { CANDIDATE, CONFIRMED, GONE }

/**
 * Une balise apprise, repérée par son abscisse [s] (mètres depuis l'entrée du tunnel, dans un sens de
 * circulation donné : chaque tube a sa propre clé de tunnel). Stockée uniquement sur le téléphone.
 */
@Serializable
data class BeaconRecord(
    val tunnelKey: String,
    val key: String,
    val s: Double,
    val sigma: Double,
    /** Passages concordants (à moins de 15 m) : 3 pour être confirmée. */
    val agreements: Int,
    val passes: Int,
    val status: BeaconStatus,
    val lastSeenMs: Long,
    /** Passages consécutifs où la balise n'a pas été vue alors que ses voisines l'étaient. */
    val missed: Int = 0,
)

/**
 * Décodage des trames BLE (logique pure, testée unitairement).
 * - Eddystone-UID : service 0xFEAA, trame 0x00 = puissance, espace de noms (10 octets), instance (6 octets).
 * - iBeacon : données fabricant Apple (0x004C) commençant par 0x02 0x15, puis UUID, major, minor.
 */
object BeaconParser {

    /** Espace de noms Eddystone des balises Waze (lecture autorisée par Waze, positions non publiques). */
    const val WAZE_NAMESPACE = "ede5a7b1986e2be4ca5a"

    private const val EDDYSTONE_UID_FRAME = 0x00
    private const val EDDYSTONE_UID_LENGTH = 18
    private const val NAMESPACE_START = 2
    private const val NAMESPACE_END = 12
    private const val INSTANCE_END = 18
    private const val IBEACON_TYPE = 0x02
    private const val IBEACON_LENGTH_BYTE = 0x15
    private const val IBEACON_MIN_LENGTH = 22
    private const val UUID_START = 2
    private const val UUID_END = 18
    private const val BYTE_MASK = 0xFF
    private const val BITS_PER_BYTE = 8
    private const val UINT16_SIZE = 2

    fun eddystoneUid(serviceData: ByteArray?): String? {
        val data = serviceData ?: return null
        if (data.size < EDDYSTONE_UID_LENGTH || data[0].toInt() != EDDYSTONE_UID_FRAME) return null
        val namespace = data.copyOfRange(NAMESPACE_START, NAMESPACE_END).toHex()
        val instance = data.copyOfRange(NAMESPACE_END, INSTANCE_END).toHex()
        return "eddystone:$namespace:$instance"
    }

    fun iBeacon(appleManufacturerData: ByteArray?): String? {
        val data = appleManufacturerData ?: return null
        if (data.size < IBEACON_MIN_LENGTH) return null
        if (data[0].toInt() != IBEACON_TYPE || data[1].toInt() != IBEACON_LENGTH_BYTE) return null
        val uuid = data.copyOfRange(UUID_START, UUID_END).toHex()
        val major = data.uint16(UUID_END)
        val minor = data.uint16(UUID_END + UINT16_SIZE)
        return "ibeacon:$uuid:$major:$minor"
    }

    fun isWaze(key: String) = key.startsWith("eddystone:$WAZE_NAMESPACE:")

    private fun ByteArray.uint16(at: Int) =
        (this[at].toInt() and BYTE_MASK shl BITS_PER_BYTE) or (this[at + 1].toInt() and BYTE_MASK)

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it.toInt() and BYTE_MASK) }
}
