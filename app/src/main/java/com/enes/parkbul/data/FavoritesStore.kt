package com.enes.parkbul.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Favori yerleri cihazda (SharedPreferences) JSON olarak saklar. */
class FavoritesStore(context: Context) {
    private val prefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun load(): List<Place> {
        val raw = prefs.getString("items", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val tagsObj = o.optJSONObject("tags")
                val tags = buildMap { tagsObj?.keys()?.forEach { put(it, tagsObj.getString(it)) } }
                Place(
                    id = o.getString("id"),
                    category = runCatching { Category.valueOf(o.getString("category")) }.getOrDefault(Category.PARK),
                    name = o.optString("name").takeIf { it.isNotBlank() },
                    lat = o.getDouble("lat"),
                    lon = o.getDouble("lon"),
                    distanceMeters = 0.0,
                    tags = tags,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(items: List<Place>) {
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("category", p.category.name)
                put("name", p.name ?: "")
                put("lat", p.lat)
                put("lon", p.lon)
                put("tags", JSONObject(p.tags))
            })
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }
}
