package com.masar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.edit
import com.masar.MainActivity
import com.masar.R

/**
 * Widget d'écran d'accueil (FEATURES L3) : « Maison · 18 min » et « Travail · 25 min ». Un toucher ouvre Masar
 * sur l'itinéraire. Les temps sont ceux calculés en dernier par l'accueil de l'appli (aucun travail en fond).
 */
class FavoritesWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        const val ACTION_GO_HOME = "com.masar.action.GO_HOME"
        const val ACTION_GO_WORK = "com.masar.action.GO_WORK"
        private const val PREFS = "widget"
        private const val KEY_HOME = "home_eta"
        private const val KEY_WORK = "work_eta"
        private const val KEY_TRIP = "trip"
        private const val TRIP_REFRESH_MS = 30_000L
        private var lastTripUpdate = 0L

        /**
         * Pendant le guidage : « Travail · arrivée 18:42 » à la place de Maison et Travail ; null à l'arrivée.
         * Rafraîchi au plus toutes les 30 s (batterie).
         */
        fun setTrip(context: Context, text: String?) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (text != null && now - lastTripUpdate < TRIP_REFRESH_MS) return
            lastTripUpdate = if (text == null) 0L else now
            val app = context.applicationContext
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_TRIP, text) }
            refresh(app)
        }

        private fun refresh(app: Context) {
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(app, FavoritesWidget::class.java))
            ids.forEach { manager.updateAppWidget(it, views(app)) }
        }

        /** Mémorise les temps de trajet affichés et rafraîchit les widgets posés. */
        fun update(context: Context, homeEta: String?, workEta: String?) {
            val app = context.applicationContext
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
                putString(KEY_HOME, homeEta)
                putString(KEY_WORK, workEta)
            }
            refresh(app)
        }

        private fun views(context: Context): RemoteViews {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            fun label(name: Int, eta: String?) = listOfNotNull(context.getString(name), eta).joinToString("\n")
            return RemoteViews(context.packageName, R.layout.widget_favorites).apply {
                setTextViewText(R.id.widget_home, label(R.string.shortcut_home, prefs.getString(KEY_HOME, null)))
                setTextViewText(R.id.widget_work, label(R.string.shortcut_work, prefs.getString(KEY_WORK, null)))
                setOnClickPendingIntent(R.id.widget_home, open(context, ACTION_GO_HOME))
                setOnClickPendingIntent(R.id.widget_work, open(context, ACTION_GO_WORK))
                val trip = prefs.getString(KEY_TRIP, null)
                val tripVisible = if (trip != null) android.view.View.VISIBLE else android.view.View.GONE
                val favoritesVisible = if (trip != null) android.view.View.GONE else android.view.View.VISIBLE
                setViewVisibility(R.id.widget_trip, tripVisible)
                setViewVisibility(R.id.widget_home, favoritesVisible)
                setViewVisibility(R.id.widget_work, favoritesVisible)
                trip?.let { setTextViewText(R.id.widget_trip, it) }
                setOnClickPendingIntent(R.id.widget_trip, open(context, Intent.ACTION_MAIN))
            }
        }

        private fun open(context: Context, action: String): PendingIntent = PendingIntent.getActivity(
            context,
            action.hashCode(),
            Intent(context, MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
