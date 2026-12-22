package org.zeustudy.app.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import org.zeustudy.app.App
import org.zeustudy.app.BuildConfig
import org.zeustudy.app.domain.AppRelease
import org.zeustudy.app.domain.AppUpdate
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Why an update did not go ahead; the UI turns it into bilingual text. */
enum class UpdateError { NETWORK, SIGNED_OUT, SIZE, HASH, INSTALL, CANCELLED }

class UpdateFailed(val reason: UpdateError, message: String? = null) : IOException(message ?: reason.name)

/**
 * In-app updates: the server offers a newer APK (same package, same signing key), the student taps Update,
 * the APK is downloaded into the cache dir, checked (size + SHA-256) and handed to PackageInstaller.
 * Android always asks the student to confirm; nothing installs without that tap.
 */
object Updater {
    private const val ACTION = "org.zeustudy.app.UPDATE_STATUS"

    fun stored(store: Store): AppRelease? = store.meta("appRelease")?.let { runCatching { AppRelease.parse(JSONObject(it)) }.getOrNull() }
    fun save(store: Store, release: AppRelease?) = store.setMeta("appRelease", release?.toJson()?.toString())

    /** GET /v1/app: 200 with the release, 204 when there is none. Off the main thread. */
    fun check(token: String): AppRelease? {
        val bytes = Api.raw("/v1/app", token = token)
        if (bytes.isEmpty()) return null
        val o = JSONObject(String(bytes, Charsets.UTF_8))
        return AppRelease.parse(o.optJSONObject("app") ?: o)
    }

    private fun apkFile(context: Context) = File(context.cacheDir, "update.apk")

    fun clearCache(context: Context) { apkFile(context).delete() }

    /**
     * Streams GET /v1/app/apk into the cache dir while hashing it, then verifies size and SHA-256.
     * On any problem the partial file is deleted and [UpdateFailed] is thrown.
     */
    fun download(context: Context, token: String, release: AppRelease, onProgress: (Float) -> Unit): File {
        val base = BuildConfig.API_BASE.trimEnd('/')
        if (base.isBlank()) throw NotConfigured()
        val file = apkFile(context)
        file.delete()
        val digest = MessageDigest.getInstance("SHA-256")
        var read = 0L
        val c = URL("$base/v1/app/apk").openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("Authorization", "Bearer $token")
            val code = c.responseCode
            if (code == 401) throw UpdateFailed(UpdateError.SIGNED_OUT)
            if (code !in 200..299) throw UpdateFailed(UpdateError.NETWORK, "HTTP $code")
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastShown = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        read += n
                        if (read > release.size) throw UpdateFailed(UpdateError.SIZE)
                        digest.update(buf, 0, n)
                        out.write(buf, 0, n)
                        val pct = (AppUpdate.progress(read, release.size) * 100).toInt()
                        if (pct != lastShown) { lastShown = pct; onProgress(pct / 100f) }
                    }
                }
            }
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            when (AppUpdate.verify(release, read, sha)) {
                AppUpdate.Check.OK -> return file
                AppUpdate.Check.SIZE -> throw UpdateFailed(UpdateError.SIZE)
                AppUpdate.Check.HASH -> throw UpdateFailed(UpdateError.HASH)
            }
        } catch (e: UpdateFailed) {
            file.delete(); throw e
        } catch (e: Exception) {
            file.delete(); throw UpdateFailed(UpdateError.NETWORK, e.message)
        } finally {
            c.disconnect()
        }
    }

    /** Hands the verified APK to PackageInstaller. The cached copy is deleted once the session holds the bytes. */
    fun install(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("zeustudy.apk", 0, file.length()).use { out -> input.copyTo(out); session.fsync(out) }
                }
                val intent = Intent(context, UpdateReceiver::class.java).setAction(ACTION).setPackage(context.packageName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw UpdateFailed(UpdateError.INSTALL, e.message)
        } finally {
            file.delete()
        }
    }
}

/** Receives the install session's status: asks the student to confirm, or reports why it failed. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val model = (context.applicationContext as App).model
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirm == null) { model.updateFinished(UpdateError.INSTALL, null); return }
                runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { model.updateFinished(UpdateError.INSTALL, it.message) }
            }
            PackageInstaller.STATUS_SUCCESS -> model.updateFinished(null, null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> model.updateFinished(UpdateError.CANCELLED, null)
            else -> model.updateFinished(UpdateError.INSTALL,
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status")
        }
        Updater.clearCache(context)
    }
}
