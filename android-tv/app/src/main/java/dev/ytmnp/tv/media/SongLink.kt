package dev.ytmnp.tv.media

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder

/**
 * A link to the playing song for the share code.
 *
 * YouTube's media session carries no video ID or URL (only title, artist, album,
 * duration and art), so the exact YouTube link isn't available. Instead:
 *  - when [ArtLookup] matched the album on iTunes, the song's own Apple track ID is
 *    looked up in that album, giving a song.link page (YouTube Music, Spotify, Apple
 *    Music and more);
 *  - otherwise a YouTube Music search for the title and artist.
 *
 * Results are cached per song in memory and on disk (a miss for a week).
 */
object SongLink {
    private const val TAG = "YTMNP"
    private val memory = LruCache<String, String>(128)

    fun search(title: String, artist: String): String =
        "https://music.youtube.com/search?q=" + URLEncoder.encode("$title $artist".trim(), "UTF-8")

    suspend fun url(ctx: Context, artist: String, album: String, title: String, shared: Bitmap?): String {
        val key = "$artist|$album|$title"
        memory.get(key)?.let { return it }
        val id = runCatching { trackId(ctx, key, artist, album, title, shared) }
            .onFailure { Log.w(TAG, "song link failed: ${it.message}") }.getOrNull()
        val url = if (id != null && id > 0) "https://song.link/i/$id" else search(title, artist)
        Log.i(TAG, "share: $url")
        memory.put(key, url)
        return url
    }

    /** The song's Apple track ID, 0 for a known miss, or null when it couldn't be checked. */
    private suspend fun trackId(ctx: Context, key: String, artist: String, album: String, title: String, shared: Bitmap?): Long? {
        val prefs = ctx.getSharedPreferences("songlink", Context.MODE_PRIVATE)
        prefs.getLong(key, -1L).let { if (it > 0 || (it == 0L && System.currentTimeMillis() - prefs.getLong("$key@", 0) < 7 * 86_400_000L)) return it }
        // No confident album match (or no network): the search link, without remembering a miss.
        val collection = ArtLookup.collectionId(ctx, artist, album, title, shared) ?: return null
        val id = withContext(Dispatchers.IO) {
            val json = JSONObject(ArtLookup.get("https://itunes.apple.com/lookup?entity=song&limit=200&id=$collection").toString(Charsets.UTF_8))
            val results = json.optJSONArray("results") ?: return@withContext 0L
            val want = ArtLookup.norm(title)
            var best = 0L
            for (i in 0 until results.length()) {
                val r = results.getJSONObject(i)
                if (r.optString("wrapperType") != "track") continue
                val name = ArtLookup.norm(r.optString("trackName"))
                if (name == want) return@withContext r.optLong("trackId")
                if (best == 0L && name.isNotEmpty() && want.isNotEmpty() && (name.contains(want) || want.contains(name))) best = r.optLong("trackId")
            }
            best
        }
        remember(prefs, key, id)
        return id
    }

    private fun remember(prefs: android.content.SharedPreferences, key: String, id: Long) {
        prefs.edit().putLong(key, id).putLong("$key@", System.currentTimeMillis()).apply()
    }
}
