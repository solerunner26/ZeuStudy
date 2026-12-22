package org.zeustudy.app.data

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import org.zeustudy.app.BuildConfig
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/**
 * Content packs: the APK carries a verified starter set (works offline from the first launch);
 * newer packs arrive as a signed manifest plus one file per subject. A pack is installed only after the
 * manifest signature and the file hash both check out; a failure leaves the current content untouched.
 */
class ContentRepo(private val context: Context, private val store: Store) {

    /** First launch, or a new APK with a newer bundled set: install bundled packs that are newer than installed ones. */
    fun installBundled() {
        val manifest = JSONObject(asset("content/manifest.json"))
        val installed = store.packVersions()
        val cat = manifest.getJSONObject("catalog")
        if ((installed["catalog"]?.first ?: 0) < cat.getInt("version")) {
            val bytes = assetBytes("content/catalog.json")
            require(sha256(bytes) == cat.getString("sha256")) { "bundled catalog hash" }
            installCatalog(bytes, cat.getInt("version"), cat.getString("sha256"))
        }
        for (s in manifest.getJSONArray("series").objects()) {
            val id = s.getString("id")
            if ((installed[id]?.first ?: 0) >= s.getInt("version")) continue
            val bytes = assetBytes("content/$id.json")
            require(sha256(bytes) == s.getString("sha256")) { "bundled $id hash" }
            installSeries(id, bytes, s.getInt("version"), s.getString("sha256"))
        }
    }

    private fun asset(path: String) = String(assetBytes(path), Charsets.UTF_8)
    private fun assetBytes(path: String) = context.assets.open(path).use { input ->
        ByteArrayOutputStream().also { input.copyTo(it) }.toByteArray()
    }

    private fun installCatalog(bytes: ByteArray, version: Int, sha: String) {
        val o = JSONObject(String(bytes, Charsets.UTF_8))
        Catalog.parse(o) // validates shape before we keep it
        store.tx {
            store.setMeta("catalog", o.toString())
            insertWithOnConflict("pack", null, android.content.ContentValues().apply {
                put("series", "catalog"); put("version", version); put("sha256", sha)
            }, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    private fun installSeries(series: String, bytes: ByteArray, version: Int, sha: String) {
        val o = JSONObject(String(bytes, Charsets.UTF_8))
        require(o.optString("series") == series) { "series name" }
        val units = o.getJSONArray("units").objects().map { LessonUnit.parse(it) to it.toString() }
        for ((u, _) in units) {
            require(u.subject == series && u.questions.isNotEmpty()) { "unit ${u.id}" }
            for (q in u.questions) require(q.answer in q.en.options.indices && q.en.options.size == q.hi.options.size) { "question ${q.id}" }
        }
        store.installSeries(series, version, sha, units)
    }

    fun catalog(): Catalog? = store.meta("catalog")?.let { runCatching { Catalog.parse(JSONObject(it)) }.getOrNull() }

    fun units(): List<LessonUnit> {
        val withdrawn = store.meta("withdrawn")?.split(',')?.toSet().orEmpty()
        return store.allUnitBodies().mapNotNull { runCatching { LessonUnit.parse(JSONObject(it)) }.getOrNull() }
            .filter { it.id !in withdrawn }
    }

    /** Downloads what changed. Returns true when any content changed. Throws on network or verification failure. */
    fun update(token: String): Boolean {
        val signed = Api.call("/v1/manifest", token = token)
        val text = signed.getString("manifest")
        require(verify(text.toByteArray(Charsets.UTF_8), Base64.decode(signed.getString("sig"), Base64.DEFAULT))) {
            "content signature did not verify"
        }
        val manifest = JSONObject(text)
        val prior = store.meta("manifestVersion")?.toIntOrNull() ?: 0
        // Anti-rollback: never accept an older manifest than the one already applied.
        if (manifest.getInt("version") < prior) return false
        val installed = store.packVersions()
        var changed = false
        manifest.optJSONObject("catalog")?.let { c ->
            if ((installed["catalog"]?.first ?: 0) < c.getInt("version")) {
                val bytes = Api.raw("/v1/packs/catalog/${c.getInt("version")}", token = token)
                require(sha256(bytes) == c.getString("sha256")) { "catalog hash" }
                installCatalog(bytes, c.getInt("version"), c.getString("sha256"))
                changed = true
            }
        }
        for (s in manifest.getJSONArray("series").objects()) {
            val id = s.getString("id")
            val version = s.getInt("version")
            if ((installed[id]?.first ?: 0) >= version) continue
            val bytes = Api.raw("/v1/packs/$id/$version", token = token)
            require(sha256(bytes) == s.getString("sha256")) { "$id hash" }
            installSeries(id, bytes, version, s.getString("sha256"))
            changed = true
        }
        val withdrawn = manifest.optJSONArray("withdrawn").strings().joinToString(",")
        if (withdrawn != (store.meta("withdrawn") ?: "")) { store.setMeta("withdrawn", withdrawn); changed = true }
        val lessons = updateLessons(manifest, token)
        if (lessons.changed) changed = true
        // A failed lesson keeps the manifest "unapplied" so the next sync retries it; the last good copy stays in use.
        if (lessons.failed.isEmpty()) store.setMeta("manifestVersion", manifest.getInt("version").toString())
        store.setMeta("lessonUpdateError", lessons.failed.joinToString("; ").ifBlank { null })
        return changed
    }

    // ---------- typed-block lesson packages ----------
    data class LessonUpdate(val changed: Boolean, val failed: List<String>)

    private fun assetDir() = java.io.File(context.filesDir, "lesson-assets").apply { mkdirs() }
    fun assetFile(sha: String) = java.io.File(assetDir(), "$sha.png")

    /** Installed packages that are not withdrawn. */
    fun lessonPackages(): List<LessonPackage> {
        val withdrawn = store.meta("withdrawn")?.split(',')?.toSet().orEmpty()
        return store.lessonPkgs().filter { it.id !in withdrawn }.mapNotNull { r ->
            runCatching { LessonPackage.parse(JSONObject(r.body), r.subject, r.chapter) }.getOrNull()
        }
    }

    /**
     * For each manifest lesson newer than the installed revision: download, check SHA-256, decode and validate,
     * fetch and check every asset into a staging file, then swap the package row in one transaction.
     * Any failure leaves the previously installed revision untouched.
     */
    private fun updateLessons(manifest: JSONObject, token: String): LessonUpdate {
        val installed = store.lessonPkgs().associateBy { it.id }
        var changed = false
        val failed = mutableListOf<String>()
        for (l in manifest.optJSONArray("lessons").objects()) {
            val id = l.getString("id")
            val revision = l.getInt("revision")
            if ((installed[id]?.revision ?: 0) >= revision) continue   // never roll back a lesson
            runCatching {
                val bytes = Api.raw("/v1/lessons/${java.net.URLEncoder.encode(id, "UTF-8")}/$revision", token = token)
                require(sha256(bytes) == l.getString("sha256")) { "lesson hash" }
                val body = String(bytes, Charsets.UTF_8)
                val pkg = LessonPackage.parse(JSONObject(body), l.getString("subject"), l.getString("chapter"))
                require(pkg.id == id && pkg.revision == revision) { "id or revision mismatch" }
                val listed = l.optJSONArray("assets").objects().associate { it.getString("path") to it.getString("sha256") }
                for (a in pkg.assets) {
                    require(listed[a.path] == a.sha256) { "asset ${a.id} not in manifest" }
                    val target = assetFile(a.sha256)
                    if (target.exists() && sha256(target.readBytes()) == a.sha256) continue
                    val data = Api.raw("/v1/assets/${a.sha256}", token = token)
                    require(sha256(data) == a.sha256) { "asset ${a.id} hash" }
                    val tmp = java.io.File(assetDir(), "${a.sha256}.part")
                    tmp.writeBytes(data)
                    require(tmp.renameTo(target)) { "asset ${a.id} could not be saved" }
                }
                store.installLessonPkg(Store.PkgRow(id, revision, l.getString("sha256"), pkg.subject, pkg.chapter, body))
                changed = true
            }.onFailure { failed += "$id r$revision: ${it.message}" }
        }
        return LessonUpdate(changed, failed)
    }

    private fun verify(data: ByteArray, raw: ByteArray): Boolean {
        val keyB64 = BuildConfig.PACK_PUBLIC_KEY
        if (keyB64.isBlank() || raw.size != 64) return false
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(keyB64, Base64.DEFAULT)))
        return Signature.getInstance("SHA256withECDSA").run { initVerify(key); update(data); verify(p1363ToDer(raw)) }
    }

    companion object {
        /** WebCrypto signs ECDSA as raw r||s; Java expects ASN.1 DER. */
        fun p1363ToDer(raw: ByteArray): ByteArray {
            fun part(b: ByteArray) = BigInteger(1, b).toByteArray()
            val r = part(raw.copyOfRange(0, 32))
            val s = part(raw.copyOfRange(32, 64))
            val seq = byteArrayOf(0x02, r.size.toByte()) + r + byteArrayOf(0x02, s.size.toByte()) + s
            return byteArrayOf(0x30, seq.size.toByte()) + seq
        }
    }
}
