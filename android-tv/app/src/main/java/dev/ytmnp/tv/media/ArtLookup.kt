package dev.ytmnp.tv.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Full, square album art for a track.
 *
 * On Google TV, YouTube (which plays YouTube Music) only shares a 16:9 thumbnail in its
 * media session: the square cover scaled to full width with the top and bottom cut off.
 * So the art is looked up on the iTunes Search API (no account or key) by artist and
 * album (or title), and a candidate is accepted only if its middle band matches the
 * YouTube image pixel for pixel at thumbnail size. That rules out a different edition
 * or a same-named album. No confident match → null, and the caller keeps YouTube's image.
 *
 * Privacy: each new track's artist and album/title are sent to Apple's search API.
 * Results (including "no match") are cached in memory and on disk, so a track is
 * looked up once. The matched album's Apple ID is kept with the cover (for [SongLink]).
 */
object ArtLookup {
    private const val TAG = "YTMNP"
    private val memory = LruCache<String, Result>(64)
    private class Result(val bitmap: Bitmap?)

    /** Mean per-channel difference (0..1) at or below which a candidate is the same image. */
    private const val SAME = 0.11f
    /**
     * A different scan or edition of the same cover can differ more (a Sinatra remaster
     * scored 0.149 against 0.26+ for the artist's other albums). Accept up to [CLOSE] when
     * the album name matches too and the candidate is clearly ahead of the runner-up.
     */
    private const val CLOSE = 0.2f
    private const val LEAD = 0.07f

    private fun key(artist: String, album: String, title: String) = "${norm(artist)}|${norm(album).ifEmpty { norm(title) }}"
    private fun file(ctx: Context, key: String): File {
        // v3 keeps the album's Apple ID next to each cover; drop the old cache once.
        if (!cleaned) { cleaned = true; File(ctx.cacheDir, "art-v2").deleteRecursively() }
        return File(File(ctx.cacheDir, "art-v3").apply { mkdirs() }, key.hashCode().toUInt().toString(16) + ".jpg")
    }
    @Volatile private var cleaned = false
    /** One lookup at a time, so the cover and the share code asking for the same album search once. */
    private val lock = Mutex()

    /** Apple's ID for the album whose cover was accepted for this track (null: no confident match). */
    suspend fun collectionId(ctx: Context, artist: String, album: String, title: String, shared: Bitmap?): Long? {
        find(ctx, artist, album, title, shared) ?: return null
        return withContext(Dispatchers.IO) {
            File(file(ctx, key(artist, album, title)).path + ".id").takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull()
        }
    }

    /** The full cover if it's already cached (memory or disk), without touching the network. */
    suspend fun peek(ctx: Context, artist: String, album: String, title: String): Bitmap? = withContext(Dispatchers.IO) {
        val key = key(artist, album, title)
        memory.get(key)?.let { return@withContext it.bitmap }
        val file = file(ctx, key)
        if (!file.exists()) return@withContext null
        BitmapFactory.decodeFile(file.path)?.also { memory.put(key, Result(it)) }
    }

    suspend fun find(ctx: Context, artist: String, album: String, title: String, shared: Bitmap?): Bitmap? = lock.withLock { withContext(Dispatchers.IO) {
        val key = key(artist, album, title)
        memory.get(key)?.let { return@withContext it.bitmap }
        val file = file(ctx, key)
        val miss = File(file.path + ".none")
        if (file.exists()) BitmapFactory.decodeFile(file.path)?.let { memory.put(key, Result(it)); return@withContext it }
        if (miss.exists() && System.currentTimeMillis() - miss.lastModified() < 7 * 86_400_000L) {
            memory.put(key, Result(null)); return@withContext null
        }

        val result = runCatching { search(artist, album, title, shared) }
            .onFailure { Log.w(TAG, "art lookup failed: ${it.message}") }.getOrNull()
        val found = result?.first
        if (found != null) {
            runCatching { file.outputStream().use { found.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
            result.second.takeIf { it > 0 }?.let { id -> runCatching { File(file.path + ".id").writeText(id.toString()) } }
        } else if (shared != null) {
            // Only remember a miss when we could actually compare (a network error isn't a miss).
            runCatching { miss.writeText("") }
        }
        memory.put(key, Result(found))
        found
    } }

    /** The full cover and its album's Apple ID, or null. */
    private fun search(artist: String, album: String, title: String, shared: Bitmap?): Pair<Bitmap, Long>? {
        val candidates = LinkedHashMap<String, String>() // artwork URL (100px) → album name
        val ids = HashMap<String, Long>()                // artwork URL → collectionId
        fun query(term: String, entity: String) {
            val url = "https://itunes.apple.com/search?media=music&entity=$entity&limit=10&term=" + URLEncoder.encode(term, "UTF-8")
            val json = JSONObject(get(url).toString(Charsets.UTF_8))
            val results = json.optJSONArray("results") ?: return
            for (i in 0 until results.length()) {
                val r = results.getJSONObject(i)
                val art = r.optString("artworkUrl100").ifEmpty { continue }
                if (!sameArtist(artist, r.optString("artistName"))) continue
                candidates.putIfAbsent(art, r.optString("collectionName"))
                ids.putIfAbsent(art, r.optLong("collectionId"))
            }
        }
        if (album.isNotBlank()) query("$artist ${clean(album)}", "album")
        if (candidates.size < 3) query("$artist ${clean(title)}", "song")
        if (candidates.isEmpty()) { Log.i(TAG, "art: no iTunes candidates for $artist / $album"); return null }

        // Compare each candidate's middle band with YouTube's strip.
        val scored = ArrayList<Triple<String, String, Float>>() // url, album, diff
        for ((url, name) in candidates.entries.take(6)) {
            val small = get(url)
            val thumb = BitmapFactory.decodeByteArray(small, 0, small.size) ?: continue
            val d = if (shared == null) 0f else diff(thumb, shared)
            Log.i(TAG, "art: candidate \"$name\" diff=${"%.3f".format(d)}")
            scored += Triple(url, name, d)
        }
        scored.sortBy { it.third }
        val first = scored.firstOrNull()
        val runnerUp = scored.getOrNull(1)?.third ?: 1f
        val accepted = first != null && when {
            shared == null -> sameAlbum(album, first.second) // nothing to compare: names must agree
            first.third <= SAME -> true
            first.third <= CLOSE && runnerUp - first.third >= LEAD && sameAlbum(album, first.second) -> true
            else -> false
        }
        if (!accepted) { Log.i(TAG, "art: no match (best ${first?.third?.let { "%.3f".format(it) }})"); return null }
        val best = first!!.first
        Log.i(TAG, "art: using \"${first.second}\"")
        val big = best.replace("100x100bb", "1000x1000bb")
        val bytes = get(big)
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return bmp to (ids[best] ?: 0L)
    }

    /**
     * How different a square cover is from YouTube's 16:9 strip: the cover's full-width
     * middle band (as YouTube crops it), both scaled to 32×18, mean per-channel difference.
     */
    private fun diff(square: Bitmap, strip: Bitmap): Float {
        val w = 32; val h = 18
        val bandH = (square.width * strip.height / strip.width.toFloat()).toInt().coerceIn(1, square.height)
        val band = Bitmap.createBitmap(square, 0, (square.height - bandH) / 2, square.width, bandH)
        val a = Bitmap.createScaledBitmap(band.copy(Bitmap.Config.ARGB_8888, false), w, h, true)
        val b = Bitmap.createScaledBitmap(strip.copy(Bitmap.Config.ARGB_8888, false), w, h, true)
        var sum = 0L
        for (y in 0 until h) for (x in 0 until w) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            sum += abs((p shr 16 and 255) - (q shr 16 and 255)) + abs((p shr 8 and 255) - (q shr 8 and 255)) + abs((p and 255) - (q and 255))
        }
        return sum / (w * h * 3 * 255f)
    }

    internal fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 4000; c.readTimeout = 6000
        return try { c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
    }

    /** "Elvis' Christmas Album (Remastered)" → "elvis christmas album". */
    internal fun norm(s: String) = clean(s).lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
    private fun clean(s: String) = s.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").replace(Regex("\\s+-\\s+(Single|EP)$", RegexOption.IGNORE_CASE), "").trim()
    private fun sameAlbum(a: String, b: String): Boolean {
        val x = norm(a); val y = norm(b)
        return x.isNotEmpty() && y.isNotEmpty() && (x == y || x.contains(y) || y.contains(x))
    }

    private fun sameArtist(a: String, b: String): Boolean {
        val x = norm(a); val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || x.contains(y) || y.contains(x) || x.split(' ').first() == y.split(' ').first()
    }
}
