package com.masar

import com.masar.data.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {

    private val release = """
        {"body":"Version **0.1.130-abcdef1234** (les 7 premiers caractères…).",
         "assets":[
           {"name":"Masar-ancien-telephone-armv7.apk","browser_download_url":"https://x/armv7.apk","size":12},
           {"name":"Masar-emulateur-x86_64.apk","browser_download_url":"https://x/x86.apk","size":16},
           {"name":"Masar-telephone-arm64.apk","browser_download_url":"https://x/arm64.apk","size":15}]}
    """.trimIndent()

    @Test
    fun `newer build is offered with the apk for this processor`() {
        val update = UpdateChecker.parse(release, currentBuild = 127, abis = listOf("arm64-v8a", "armeabi-v7a"))!!
        assertEquals(130, update.build)
        assertEquals("0.1.130", update.label)
        assertEquals("https://x/arm64.apk", update.apkUrl)
        assertEquals(
            "https://x/armv7.apk",
            UpdateChecker.parse(release, 127, listOf("armeabi-v7a"))?.apkUrl,
        )
    }

    @Test
    fun `same or older build is not offered`() {
        assertNull(UpdateChecker.parse(release, currentBuild = 130, abis = listOf("arm64-v8a")))
        assertNull(UpdateChecker.parse(release, currentBuild = 131, abis = listOf("arm64-v8a")))
    }

    @Test
    fun `unknown processor or malformed body gives nothing`() {
        assertNull(UpdateChecker.parse(release, 1, listOf("mips")))
        assertNull(UpdateChecker.parse("""{"body":"pas de version","assets":[]}""", 1, listOf("arm64-v8a")))
    }
}
