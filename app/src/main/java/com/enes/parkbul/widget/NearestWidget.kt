package com.enes.parkbul.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.enes.parkbul.MainActivity
import com.enes.parkbul.R
import com.enes.parkbul.data.Place
import com.enes.parkbul.data.formatDistance
import com.enes.parkbul.data.formatTravel

/**
 * Ana ekran widget'ı: uygulamada son aranan kategorideki en yakın yeri gösterir.
 * Widget'a dokununca uygulama, "Yol tarifi"ne dokununca Google Haritalar açılır.
 */
class NearestWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, buildViews(context)) }
    }

    companion object {
        private const val PREFS = "widget"

        /** Uygulama her yeni sonuç bulduğunda çağırır. */
        fun saveAndUpdate(context: Context, place: Place) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("name", place.displayName)
                .putString("category", place.category.label)
                .putString("distance", formatDistance(place.distanceMeters) + " · " + formatTravel(place))
                .putString("lat", place.lat.toString())
                .putString("lon", place.lon.toString())
                .putBoolean("walk", place.isWalkable)
                .apply()
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NearestWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, buildViews(context)) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val views = RemoteViews(context.packageName, R.layout.widget_nearest)
            val name = p.getString("name", null)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val openApp = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), flags,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            if (name == null) {
                views.setTextViewText(R.id.widget_label, "Nearo")
                views.setTextViewText(R.id.widget_name, "Uygulamayı aç")
                views.setTextViewText(R.id.widget_distance, "En yakın yerler burada görünecek")
                views.setOnClickPendingIntent(R.id.widget_go, openApp)
            } else {
                views.setTextViewText(R.id.widget_label, "En yakın ${p.getString("category", "")!!.lowercase()}")
                views.setTextViewText(R.id.widget_name, name)
                views.setTextViewText(R.id.widget_distance, p.getString("distance", ""))
                val mode = if (p.getBoolean("walk", true)) "walking" else "driving"
                val uri = Uri.parse(
                    "https://www.google.com/maps/dir/?api=1&destination=${p.getString("lat", "")},${p.getString("lon", "")}&travelmode=$mode"
                )
                views.setOnClickPendingIntent(
                    R.id.widget_go,
                    PendingIntent.getActivity(context, 1, Intent(Intent.ACTION_VIEW, uri), flags),
                )
            }
            return views
        }
    }
}
