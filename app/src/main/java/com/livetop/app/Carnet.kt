package com.livetop.app

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Début d'une partie dans l'audio d'origine. */
data class Repere(val nom: String, val ms: Int)

private val DEMI_TONS = listOf(
    "Do", "Do dièse", "Ré", "Mi bémol", "Mi", "Fa", "Fa dièse", "Sol", "La bémol", "La", "Si bémol", "Si"
)

/** Monte ou descend une gamme ; une gamme non précisée le reste. */
fun transposer(gamme: String, demiTons: Int): String {
    if (demiTons == 0) return gamme
    val rang = when (gamme) {
        "Ré dièse" -> 3
        "Sol dièse" -> 8
        else -> DEMI_TONS.indexOf(gamme)
    }
    return if (rang < 0) gamme else DEMI_TONS[(rang + demiTons).mod(12)]
}

/**
 * [gamme] vide et [bpm] à 0 quand ils ne sont pas précisés. [gamme] est celle du groupe : l'original
 * s'écoute décalé de [demiTons]. [audio] est le nom du fichier gardé sur ce téléphone, vide s'il n'y en a pas.
 */
data class Morceau(
    val titre: String, val gamme: String = "", val bpm: Int = 0, val mesure: Int = 4,
    val audio: String = "", val demiTons: Int = 0, val reperes: List<Repere> = emptyList()
) {
    val affichage get() = listOf(titre, resume).filter(String::isNotEmpty).joinToString("  ·  ")
    val structure get() = reperes.joinToString(" › ") { it.nom }

    val resume
        get() = listOfNotNull(
            afficher(gamme).ifEmpty { null }, if (bpm > 0) "$bpm BPM" else null, if (mesure == 3) "3 temps" else null
        ).joinToString("  ·  ")

    /** Ce que tout le monde entend quand le chef choisit le morceau. */
    val annonce get() = if (gamme.isEmpty()) titre else "$titre, en $gamme"
}

/** Ce que le chef prépare avant le concert. */
data class Carnet(val mots: List<String> = emptyList(), val morceaux: List<Morceau> = emptyList()) {
    /** Mots propres au groupe, à préparer dans la voix de chaque téléphone. */
    val aPrononcer get() = mots + morceaux.map { it.annonce }

    /** Pour les musiciens : l'audio d'origine reste sur le téléphone du chef. */
    fun sansAudio() = copy(morceaux = morceaux.map { it.copy(audio = "", demiTons = 0) })

    fun enJson(): String = JSONObject()
        .put("mots", JSONArray(mots))
        .put("morceaux", JSONArray(morceaux.map {
            JSONObject().put("titre", it.titre).put("gamme", it.gamme).put("bpm", it.bpm).put("mesure", it.mesure)
                .put("audio", it.audio).put("demiTons", it.demiTons)
                .put("reperes", JSONArray(it.reperes.map { r -> JSONObject().put("nom", r.nom).put("ms", r.ms) }))
        }))
        .toString()

    companion object {
        fun lire(json: String): Carnet = try {
            val o = JSONObject(json)
            val m = o.getJSONArray("mots")
            val s = o.getJSONArray("morceaux")
            Carnet(
                List(m.length()) { m.getString(it) },
                List(s.length()) {
                    val x = s.getJSONObject(it)
                    val r = x.optJSONArray("reperes") ?: JSONArray()
                    Morceau(
                        x.getString("titre"), x.optString("gamme"), x.optInt("bpm"),
                        if (x.optInt("mesure") == 3) 3 else 4,
                        x.optString("audio"), x.optInt("demiTons"),
                        List(r.length()) { i -> r.getJSONObject(i).run { Repere(getString("nom"), getInt("ms")) } }
                    )
                }
            )
        } catch (_: JSONException) {
            Carnet()
        }
    }
}
