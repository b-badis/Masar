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
    fun `mid trip questions`() {
        assertEquals(VoiceCommand.Remaining, parse("il reste combien ?"))
        assertEquals(VoiceCommand.Remaining, parse("Masar, on arrive quand"))
        assertEquals(VoiceCommand.Remaining, parse("how long left"))
        assertEquals(VoiceCommand.Remaining, parse("كم بقي"))
        assertEquals(VoiceCommand.MainRoute, parse("reviens sur l'itinéraire principal"))
        assertEquals(VoiceCommand.MainRoute, parse("retour au trajet principal"))
        assertEquals(VoiceCommand.MainRoute, parse("back to the main route"))
        assertEquals(VoiceCommand.OtherRoutes, parse("il y a d'autres itinéraires ?"))
        assertEquals(VoiceCommand.Places(PoiCategory.PARKING), parse("trouve un parking"))
        assertEquals(VoiceCommand.GoHome, parse("on va à la maison"))
    }

    @Test
    fun `add a place as a stop`() {
        assertEquals(VoiceCommand.Places(PoiCategory.FUEL, addStop = true), parse("ajoute une station"))
        assertEquals(VoiceCommand.Places(PoiCategory.MOSQUE, addStop = true), parse("passe par une mosquée"))
        assertEquals(VoiceCommand.Places(PoiCategory.FUEL, addStop = true), parse("add a fuel stop"))
        assertEquals(
            VoiceCommand.Places(PoiCategory.FUEL, cheapest = true, addStop = true),
            parse("ajoute la station la moins chère"),
        )
        assertEquals(VoiceCommand.Places(PoiCategory.BAKERY, addStop = true), parse("أضف مخبزة"))
        assertEquals(VoiceCommand.Stop, parse("arrête le guidage"))
    }

    @Test
    fun `anything else is a destination search`() {
        assertEquals(VoiceCommand.Search("Tour Eiffel"), parse("Masar, Tour Eiffel"))
        assertNull(parse("   "))
    }
}
