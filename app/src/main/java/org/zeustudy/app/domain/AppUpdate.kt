package org.zeustudy.app.domain

import org.json.JSONObject

/** A release the server offers (from /v1/sync "app" or GET /v1/app). */
data class AppRelease(val versionCode: Int, val versionName: String, val size: Long, val sha256: String, val notes: String) {
    fun toJson(): JSONObject = JSONObject().put("versionCode", versionCode).put("versionName", versionName)
        .put("size", size).put("sha256", sha256).put("notes", notes)

    companion object {
        /** Null for JSON null, a missing object or a malformed one. */
        fun parse(o: JSONObject?): AppRelease? = runCatching {
            if (o == null) return null
            AppRelease(o.getInt("versionCode"), if (o.isNull("versionName")) "" else o.optString("versionName").trim(),
                o.getLong("size"), o.getString("sha256").trim().lowercase(),
                if (o.isNull("notes")) "" else o.optString("notes").trim())
        }.getOrNull()
    }
}

/** Pure rules for in-app updates. */
object AppUpdate {
    private val HEX64 = Regex("^[0-9a-f]{64}$")
    /** Upper bound for a download, so a broken server cannot fill the phone. */
    const val MAX_SIZE = 200L * 1024 * 1024

    /** The release to offer, or null: only a strictly newer version with a sane size and hash. Never a downgrade. */
    fun offer(release: AppRelease?, currentVersionCode: Int): AppRelease? = release?.takeIf {
        it.versionCode > currentVersionCode && it.size in 1..MAX_SIZE && HEX64.matches(it.sha256)
    }

    enum class Check { OK, SIZE, HASH }

    /** Checks a downloaded file against the release: size first, then SHA-256 (case-insensitive hex). */
    fun verify(release: AppRelease, actualSize: Long, actualSha256: String): Check = when {
        actualSize != release.size -> Check.SIZE
        !actualSha256.trim().equals(release.sha256, ignoreCase = true) -> Check.HASH
        else -> Check.OK
    }

    /** Download progress 0..1 for a progress bar. */
    fun progress(read: Long, size: Long): Float = if (size <= 0) 0f else (read.toFloat() / size).coerceIn(0f, 1f)
}
