package org.zeustudy.app.data

import android.content.Context
import android.graphics.BitmapFactory
import org.zeustudy.app.domain.ProfileInfo
import org.zeustudy.app.domain.ProfileInfo.PhotoAction
import java.io.File

/**
 * The student's photo, set by Admin. Fetched from GET /v1/photo when the profile's photo version changes,
 * kept in the app's private files dir (so it shows offline), removed when the photo goes away or on sign-out.
 */
object ProfilePhoto {
    private fun dir(context: Context) = File(context.filesDir, "profile").apply { mkdirs() }

    /** The cached photo file, or null when there is none. */
    fun file(context: Context, store: Store): File? =
        store.meta("photoVersion")?.let { File(dir(context), ProfileInfo.photoFileName(it)) }?.takeIf { it.isFile }

    /** Called during sync, off the main thread. Never throws: a failed download keeps the old photo until the next sync. */
    fun sync(context: Context, store: Store, token: String, server: String?) {
        val cached = store.meta("photoVersion")
        val exists = cached?.let { File(dir(context), ProfileInfo.photoFileName(it)).isFile } == true
        when (ProfileInfo.photoAction(cached, server, exists)) {
            PhotoAction.KEEP -> {}
            PhotoAction.DELETE -> clear(context, store)
            PhotoAction.FETCH -> try {
                val bytes = Api.raw("/v1/photo", token = token)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0) { "not an image" }
                val target = File(dir(context), ProfileInfo.photoFileName(server ?: return))
                val tmp = File(dir(context), "photo.part")
                tmp.writeBytes(bytes)
                dir(context).listFiles()?.filter { it.name != tmp.name }?.forEach { it.delete() }
                require(tmp.renameTo(target)) { "photo could not be saved" }
                store.setMeta("photoVersion", server)
            } catch (e: ApiError) {
                if (e.status == 404) clear(context, store)
            } catch (e: Exception) {
                // Offline or a bad file: keep what we have.
            }
        }
    }

    fun clear(context: Context, store: Store) {
        dir(context).listFiles()?.forEach { it.delete() }
        store.setMeta("photoVersion", null)
    }
}
