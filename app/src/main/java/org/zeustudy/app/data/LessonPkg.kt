package org.zeustudy.app.data

import org.json.JSONObject

/**
 * Typed-block lesson packages (schema_version 1). Decoded into a closed set of block types; anything unknown
 * rejects the revision so the previous good copy stays in use. A package's own "exam_tags" are proposals and are
 * deliberately never read: exam views come only from the catalog.
 */
data class Loc(val en: String, val hi: String) { fun pick(hindi: Boolean) = if (hindi && hi.isNotBlank()) hi else en }

sealed class Block(open val id: String) {
    data class Text(override val id: String, val style: String, val heading: Loc?, val text: Loc) : Block(id)
    data class Steps(override val id: String, val heading: Loc?, val items: List<Loc>) : Block(id)
    data class CalcLine(val label: Loc, val expr: String, val result: Double)
    data class Calc(override val id: String, val heading: Loc?, val lines: List<CalcLine>) : Block(id)
    data class Table(override val id: String, val heading: Loc?, val columns: List<Loc>, val rows: List<List<Loc>>) : Block(id)
    data class Image(override val id: String, val assetId: String, val alt: Loc, val caption: Loc?) : Block(id)
    data class Choice(val id: String, val text: Loc)
    data class Prediction(override val id: String, val prompt: Loc, val choices: List<Choice>, val reveal: Loc) : Block(id)
    data class RecapOffer(override val id: String, val recapId: String, val text: Loc) : Block(id)
    data class DeeperOffer(override val id: String, val deeperId: String, val text: Loc) : Block(id)
    data class Interaction(override val id: String, val renderer: String, val rendererVersion: Int, val instructions: Loc,
                           val data: JSONObject, val fallbackIds: List<String>) : Block(id)
}

data class PkgSection(val id: String, val kind: String, val label: Loc, val blocks: List<Block>)
data class PkgAsset(val id: String, val path: String, val sha256: String, val width: Int, val height: Int)

data class LessonPackage(
    val id: String, val revision: Int, val subject: String, val chapter: String,
    val title: Loc, val outcome: Loc, val modelNote: Loc?, val demoLabel: Loc?, val status: String,
    val variants: List<PkgSection>, val recaps: List<PkgSection>, val deeper: List<PkgSection>, val assets: List<PkgAsset>,
) {
    fun asset(id: String) = assets.firstOrNull { it.id == id }

    companion object {
        /** Renderers this app version can draw. A block naming any other renderer shows its static fallback. */
        val RENDERERS = setOf("successive_change_explorer", "cache_path_sim")

        fun parse(o: JSONObject, subject: String, chapter: String): LessonPackage {
            require(o.getInt("schema_version") == 1) { "schema_version" }
            fun loc(x: JSONObject) = Loc(x.getString("en"), x.getString("hi")).also { require(it.en.isNotBlank() && it.hi.isNotBlank()) { "empty text" } }
            fun locOpt(x: JSONObject, k: String) = x.optJSONObject(k)?.let(::loc)
            fun block(b: JSONObject): Block {
                val id = b.getString("id")
                return when (val t = b.getString("type")) {
                    "text" -> Block.Text(id, b.optString("style", "plain"), locOpt(b, "heading"), loc(b.getJSONObject("text")))
                    "steps" -> Block.Steps(id, locOpt(b, "heading"), b.getJSONArray("items").objects().map(::loc))
                    "calc" -> Block.Calc(id, locOpt(b, "heading"), b.getJSONArray("lines").objects().map {
                        Block.CalcLine(loc(it.getJSONObject("label")), it.getString("expr"), it.getDouble("result")) })
                    "table" -> Block.Table(id, locOpt(b, "heading"), b.getJSONArray("columns").objects().map(::loc),
                        b.getJSONArray("rows").let { rows -> List(rows.length()) { i -> rows.getJSONArray(i).objects().map(::loc) } })
                    "image" -> Block.Image(id, b.getString("asset_id"), loc(b.getJSONObject("alt")), locOpt(b, "caption"))
                    "prediction" -> Block.Prediction(id, loc(b.getJSONObject("prompt")),
                        b.getJSONArray("choices").objects().map { Block.Choice(it.getString("id"), loc(it.getJSONObject("text"))) },
                        loc(b.getJSONObject("reveal")))
                    "recap_offer" -> Block.RecapOffer(id, b.getString("recap_id"), loc(b.getJSONObject("text")))
                    "deeper_offer" -> Block.DeeperOffer(id, b.getString("deeper_id"), loc(b.getJSONObject("text")))
                    "interaction" -> Block.Interaction(id, b.getString("renderer"), b.getInt("renderer_version"),
                        loc(b.getJSONObject("instructions")), b.getJSONObject("data"), b.getJSONArray("static_fallback_block_ids").strings())
                    else -> throw IllegalArgumentException("unsupported block type $t")
                }
            }
            fun section(x: JSONObject, kind: String) = PkgSection(x.getString("id"), x.optString("kind", kind),
                x.optJSONObject("label")?.let(::loc) ?: loc(x.getJSONObject("title")), x.getJSONArray("blocks").objects().map(::block))
            val pkg = LessonPackage(
                id = o.getString("concept_id"), revision = o.getInt("revision"), subject = subject, chapter = chapter,
                title = loc(o.getJSONObject("title")), outcome = loc(o.getJSONObject("outcome")),
                modelNote = locOpt(o, "model_note"), demoLabel = locOpt(o, "demo_label"), status = o.optString("status"),
                variants = o.getJSONArray("variants").objects().map { section(it, "primary") },
                recaps = o.optJSONArray("recaps").objects().map { section(it, "recap") },
                deeper = o.optJSONArray("deeper").objects().map { section(it, "deeper") },
                assets = o.optJSONArray("assets").objects().map {
                    PkgAsset(it.getString("id"), it.getString("path"), it.getString("sha256"), it.optInt("width"), it.optInt("height")) },
            )
            pkg.validate()
            return pkg
        }
    }

    /** Structural checks the renderer relies on. Throws, so a bad revision never replaces a good one. */
    fun validate() {
        require(variants.count { it.kind == "primary" } == 1) { "exactly one primary variant" }
        val all = (variants + recaps + deeper).flatMap { it.blocks }
        require(all.map { it.id }.toSet().size == all.size) { "duplicate block ids" }
        for (s in variants + recaps + deeper) for (b in s.blocks) when (b) {
            is Block.Image -> require(asset(b.assetId) != null) { "missing asset ${b.assetId}" }
            is Block.RecapOffer -> require(recaps.any { it.id == b.recapId }) { "missing recap ${b.recapId}" }
            is Block.DeeperOffer -> require(deeper.any { it.id == b.deeperId }) { "missing section ${b.deeperId}" }
            is Block.Interaction -> require(b.fallbackIds.isNotEmpty() && b.fallbackIds.all { f -> s.blocks.any { it.id == f } }) { "interaction ${b.id} needs a static fallback" }
            else -> {}
        }
    }
}
