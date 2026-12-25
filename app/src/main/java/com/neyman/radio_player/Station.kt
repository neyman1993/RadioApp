package com.neyman.radio_player

import org.json.JSONObject

data class Station(
    val name: String,
    val url: String,
    val country: String,
    val homepage: String = "",
    val tags: String = "",
    val bitrate: Int = 0,
    val popularity: Int = 0
) {
    fun toJson() = JSONObject().apply {
        put("name", name)
        put("url", url)
        put("country", country)
        if (homepage.isNotEmpty()) put("homepage", homepage)
        if (tags.isNotEmpty()) put("tags", tags)
        if (bitrate > 0) put("bitrate", bitrate)
        if (popularity > 0) put("popularity", popularity)
    }

    companion object {
        fun fromJson(j: JSONObject): Station {
            val name = j.optString("name", "")
            // Prefer url_resolved (the actual playable URL) over url
            val urlResolved = j.optString("url_resolved", "")
            val url = if (urlResolved.isNotEmpty()) urlResolved else j.optString("url", "")
            val country = j.optString("country", "")
            val homepage = j.optString("homepage", "")
            val tags = j.optString("tags", "")
            val bitrate = j.optInt("bitrate", 0)
            val popularity = if (j.has("popularity")) {
                j.optInt("popularity", 0)
            } else {
                j.optInt("clickcount", 0) + j.optInt("votes", 0)
            }
            return Station(name, url, country, homepage, tags, bitrate, popularity)
        }
    }
}
