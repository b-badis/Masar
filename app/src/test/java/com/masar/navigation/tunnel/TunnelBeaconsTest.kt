package com.masar.navigation.tunnel

import kotlin.math.abs
import kotlin.math.exp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeaconParserTest {

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun `waze eddystone uid frame`() {
        // Trame 0x00, puissance -20 dBm, espace de noms Waze, instance 0102030405AB.
        val key = BeaconParser.eddystoneUid(hex("00EC" + "EDE5A7B1986E2BE4CA5A" + "0102030405AB" + "0000"))
        assertEquals("eddystone:ede5a7b1986e2be4ca5a:0102030405ab", key)
        assertTrue(BeaconParser.isWaze(key!!))
    }

    @Test
    fun `ibeacon frame`() {
        val key = BeaconParser.iBeacon(hex("0215" + "E2C56DB5DFFB48D2B060D0F5A71096E0" + "0001" + "00FF" + "C5"))
        assertEquals("ibeacon:e2c56db5dffb48d2b060d0f5a71096e0:1:255", key)
        assertFalse(BeaconParser.isWaze(key!!))
    }

    @Test
    fun `other frames are ignored`() {
        assertNull(BeaconParser.eddystoneUid(hex("10EC0068747470")))
        assertNull(BeaconParser.eddystoneUid(null))
        assertNull(BeaconParser.iBeacon(hex("0105AABB")))
    }
}

class BeaconLearningTest {

    private val tunnel = "t1"

    /** Passage simulé devant une balise à l'abscisse [beaconS], à vitesse constante. */
    private fun passBy(beaconS: Double, speed: Double = 20.0, key: String = "b"): List<Observation> = (0..60).map { i ->
        val t = i * 200L
        val s = speed * t / 1000.0
        val rssi = (-60 - 25 * (1 - exp(-abs(s - beaconS) / 30))).toInt()
        Observation(key, rssi, t, s)
    }

    @Test
    fun `beacon is placed at the RSSI peak`() {
        assertEquals(120.0, BeaconLearning.place(passBy(120.0))!!, 8.0)
    }

    @Test
    fun `exit calibration stretches the estimate`() {
        val obs = listOf(Observation("b", -60, 0, 100.0))
        val calibrated = BeaconLearning.calibrate(obs, estimatedExitS = 900.0, trueExitS = 1000.0)
        assertEquals(111.1, calibrated.single().estimatedS, 0.1)
    }

    @Test
    fun `beacon is confirmed after three agreeing passes`() {
        var record = BeaconLearning.consolidate(null, tunnel, "b", 200.0, 0)
        assertEquals(BeaconStatus.CANDIDATE, record!!.status)
        record = BeaconLearning.consolidate(record, tunnel, "b", 205.0, 1)
        assertEquals(BeaconStatus.CANDIDATE, record!!.status)
        record = BeaconLearning.consolidate(record, tunnel, "b", 198.0, 2)
        assertEquals(BeaconStatus.CONFIRMED, record!!.status)
        assertEquals(201.0, record.s, 3.0)
        assertTrue(record.sigma < BeaconLearning.MEASURE_SIGMA_M)
    }

    @Test
    fun `outlier measurement is rejected`() {
        var record = BeaconLearning.consolidate(null, tunnel, "b", 200.0, 0)
        record = BeaconLearning.consolidate(record, tunnel, "b", 202.0, 1)
        assertNull(BeaconLearning.consolidate(record, tunnel, "b", 400.0, 2))
    }

    @Test
    fun `beacon missing three times is marked gone, and a new one restarts as candidate`() {
        var known = listOf(
            BeaconRecord(tunnel, "old", 100.0, 5.0, 3, 3, BeaconStatus.CONFIRMED, 0),
            BeaconRecord(tunnel, "other", 300.0, 5.0, 3, 3, BeaconStatus.CONFIRMED, 0),
        )
        repeat(3) { known = BeaconLearning.markMissed(known, setOf("other")) }
        assertEquals(BeaconStatus.GONE, known.first { it.key == "old" }.status)
        assertEquals(BeaconStatus.CONFIRMED, known.first { it.key == "other" }.status)
        val revived = BeaconLearning.consolidate(known.first { it.key == "old" }, tunnel, "old", 150.0, 9)
        assertEquals(BeaconStatus.CANDIDATE, revived!!.status)
    }

    @Test
    fun `nothing is marked missed when no beacon at all was seen (bluetooth off)`() {
        val known = listOf(BeaconRecord(tunnel, "b", 100.0, 5.0, 3, 3, BeaconStatus.CONFIRMED, 0))
        assertEquals(known, BeaconLearning.markMissed(known, emptySet()))
    }
}

class TunnelSessionTest {

    @Test
    fun `a confirmed beacon corrects a drifting estimate`() {
        val beacon = BeaconRecord("t", "b", 500.0, 3.0, 3, 3, BeaconStatus.CONFIRMED, 0)
        val session =
            TunnelSession(
                "t",
                entryAlongMeters = 1000.0,
                lengthMeters = 2000.0,
                known = listOf(beacon),
                startTimeMs = 0,
            )
        // La vitesse réelle est 20 m/s mais on croit rouler à 16 m/s : l'estimation prend du retard.
        var t = 0L
        var estimate = 0.0
        while (t <= 30_000) {
            estimate = session.predict(t, speedMps = 16.0)
            val trueS = 20.0 * t / 1000.0
            val rssi = (-55 - abs(trueS - 500.0) / 4).toInt()
            if (abs(trueS - 500.0) < 120) session.onSighting(BeaconSighting("b", rssi, t), speedMps = 16.0)
            t += 250
        }
        assertTrue(session.beaconAssisted)
        val trueEnd = 20.0 * 30
        // Sans balise on serait à 480 m (16 m/s) ; recalé, on se rapproche nettement des 600 m réels.
        assertTrue("estimate=$estimate", abs(estimate - trueEnd) < abs(480.0 - trueEnd) / 2)
    }

    @Test
    fun `finishing a pass learns a new beacon`() {
        val session = TunnelSession("t", 0.0, 1000.0, known = emptyList(), startTimeMs = 0)
        var t = 0L
        while (t <= 40_000) {
            session.predict(t, 25.0)
            val s = 25.0 * t / 1000.0
            if (abs(s - 300.0) <
                100
            ) {
                session.onSighting(BeaconSighting("new", (-55 - abs(s - 300.0) / 4).toInt(), t), 25.0)
            }
            t += 250
        }
        val learned = session.finish(trueExitS = 1000.0, nowMs = 1)
        val beacon = learned.single()
        assertNotNull(beacon)
        assertEquals(BeaconStatus.CANDIDATE, beacon.status)
        assertEquals(300.0, beacon.s, 20.0)
    }
}
