package com.masar.ui.app

import com.masar.data.notes.RoadNoteType
import com.masar.data.places.PoiCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandParserTest {

    private fun parse(text: String) = VoiceCommandParser.parse(text)

    @Test
    fun `places and cheapest`() {
        assertEquals(VoiceCommand.Places(PoiCategory.FUEL, cheapest = true), parse("Masar, station la moins chère"))
        assertEquals(VoiceCommand.Places(PoiCategory.FUEL), parse("une station essence"))
        assertEquals(VoiceCommand.Places(PoiCategory.PARKING, cheapest = true), parse("parking pas cher"))
        assertEquals(VoiceCommand.Places(PoiCategory.MOSQUE), parse("mosquée la plus proche"))
        assertEquals(VoiceCommand.Places(PoiCategory.FUEL, cheapest = true), parse("cheapest fuel"))
        assertEquals(VoiceCommand.Places(PoiCategory.MOSQUE), parse("أقرب مسجد"))
    }

    @Test
    fun `reports and guidance actions`() {
        assertEquals(VoiceCommand.Report(RoadNoteType.ACCIDENT), parse("signale un accident"))
        assertEquals(VoiceCommand.Report(RoadNoteType.TRAFFIC_JAM), parse("il y a un bouchon"))
        assertEquals(VoiceCommand.Report(RoadNoteType.POLICE), parse("contrôle de police"))
        assertEquals(VoiceCommand.GoHome, parse("rentre à la maison"))
        assertEquals(VoiceCommand.GoWork, parse("au travail"))
        assertEquals(VoiceCommand.Stop, parse("arrête le guidage"))
        assertEquals(VoiceCommand.OtherRoutes, parse("un autre itinéraire"))
        assertEquals(VoiceCommand.Mute, parse("silence"))
        assertEquals(VoiceCommand.Unmute, parse("remets le son"))
    }

    @Test
    fun `anything else is a destination search`() {
        assertEquals(VoiceCommand.Search("Tour Eiffel"), parse("Masar, Tour Eiffel"))
        assertNull(parse("   "))
    }
}
