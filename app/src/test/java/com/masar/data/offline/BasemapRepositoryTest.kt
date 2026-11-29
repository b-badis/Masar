@file:Suppress("MaxLineLength")

package com.masar.data.offline

import androidx.test.core.app.ApplicationProvider
import com.masar.core.geo.GeoPoint
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class BasemapRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun `local style points to the phone files, only inside the region`() = runTest {
        val dir = File(context.filesDir, "basemap").apply { mkdirs() }
        File(dir, "map-ile-de-france.pmtiles").writeText("x")
        File(dir, "ile-de-france.map.json").writeText(
            """{"region":"ile-de-france","label":"Île-de-France","file":"map-ile-de-france.pmtiles","bbox":[48.1,1.4,49.26,3.6]}""",
        )
        File(dir, "assets/styles").mkdirs()
        File(dir, "assets/styles/style-dark-fr.json").writeText(
            """{"glyphs":"GLYPHS/{fontstack}/{range}.pbf","sprite":"SPRITE/dark","sources":{"protomaps":{"type":"vector","url":"PMTILES"}}}""",
        )
        val repository = BasemapRepository(context, OkHttpClient(), Dispatchers.Unconfined)
        repository.load()

        val style = repository.localStyle(GeoPoint(48.8566, 2.3522), dark = true, language = "fr")!!
        assertTrue(style, style.contains("\"pmtiles://file://${File(dir, "map-ile-de-france.pmtiles").absolutePath}\""))
        assertTrue(
            style,
            style.contains("\"file://${File(dir, "assets/fonts").absolutePath}/{fontstack}/{range}.pbf\""),
        )
        assertTrue(style, style.contains("\"file://${File(dir, "assets/sprites").absolutePath}/dark\""))
        assertNull(repository.localStyle(GeoPoint(36.8, 10.18), dark = true, language = "fr"))
    }
}
