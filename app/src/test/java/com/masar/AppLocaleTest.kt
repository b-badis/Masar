package com.masar

import android.content.res.Configuration
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.masar.core.locale.AppLanguage
import com.masar.core.locale.AppLocale
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
class AppLocaleTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun reset() {
        AppLocale.save(context, AppLanguage.SYSTEM)
        Locale.setDefault(Locale.FRANCE)
    }

    @Test
    fun `tags map to languages`() {
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromTag("ar"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("de"))
    }

    @Test
    fun `chosen language drives texts, direction and default locale`() {
        AppLocale.save(context, AppLanguage.ARABIC)
        val wrapped = AppLocale.wrap(context)
        assertEquals("ar", wrapped.resources.configuration.locales[0].language)
        assertEquals(View.LAYOUT_DIRECTION_RTL, wrapped.resources.configuration.layoutDirection)
        assertEquals("ar", Locale.getDefault().language)
        assertEquals("اللغة", wrapped.getString(R.string.settings_language))

        val rotated = AppLocale.localized(
            Configuration(context.resources.configuration).apply {
                setLocale(Locale.FRANCE)
            },
        )
        assertEquals("ar", rotated.locales[0].language)

        AppLocale.save(context, AppLanguage.ENGLISH)
        assertEquals("Language", AppLocale.wrap(context).getString(R.string.settings_language))
    }
}
