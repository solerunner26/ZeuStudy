package org.zeustudy.app.domain

import org.zeustudy.app.data.Profile
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure helpers for the read-only profile card and the cached profile photo. */
object ProfileInfo {

    /** Up to two letters for the avatar circle: first + last initial, else the first two words of the name. */
    fun initials(p: Profile): String {
        val words = listOf(p.firstName, p.lastName).filter { it.isNotBlank() }.ifEmpty { p.name.split(' ').filter { it.isNotBlank() } }
        return words.take(2).mapNotNull { w -> w.firstOrNull { it.isLetterOrDigit() }?.uppercase() }.joinToString("").ifBlank { "?" }
    }

    /** "2004-03-05" -> "5 March 2004" (Hindi month names in Hindi). A value that is not a date is shown as it is; "" gives null. */
    fun formatDob(dob: String, hindi: Boolean): String? {
        val raw = dob.trim()
        if (raw.isEmpty()) return null
        val date = runCatching { LocalDate.parse(raw) }.getOrNull() ?: return raw
        val locale = if (hindi) Locale.forLanguageTag("hi-IN") else Locale.ENGLISH
        return date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))
    }

    /** Rows of the profile card in order, label key to value, skipping empty ones. Keys: phone, email, city, dob, batch. */
    fun rows(p: Profile, hindi: Boolean): List<Pair<String, String>> = listOfNotNull(
        p.phone.takeIf { it.isNotBlank() }?.let { "phone" to it },
        p.email.takeIf { it.isNotBlank() }?.let { "email" to it },
        p.city.takeIf { it.isNotBlank() }?.let { "city" to it },
        formatDob(p.dob, hindi)?.let { "dob" to it },
        p.batch.takeIf { it.isNotBlank() }?.let { "batch" to it },
    )

    enum class PhotoAction { KEEP, FETCH, DELETE }

    /** What to do with the cached photo given the version this phone holds and the version the server reports. */
    fun photoAction(cached: String?, server: String?, fileExists: Boolean): PhotoAction = when {
        server.isNullOrBlank() -> if (cached != null || fileExists) PhotoAction.DELETE else PhotoAction.KEEP
        cached == server && fileExists -> PhotoAction.KEEP
        else -> PhotoAction.FETCH
    }

    /** A safe file name for a photo version (the version comes from the server). */
    fun photoFileName(version: String): String =
        "profile-photo-" + version.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64) + ".jpg"
}
