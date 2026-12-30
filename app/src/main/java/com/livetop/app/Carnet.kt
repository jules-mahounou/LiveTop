package com.livetop.app

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** [gamme] vide et [bpm] à 0 quand ils ne sont pas précisés. */
data class Morceau(val titre: String, val gamme: String = "", val bpm: Int = 0, val mesure: Int = 4) {
    val resume
        get() = listOfNotNull(
            afficher(gamme).ifEmpty { null }, if (bpm > 0) "♩ $bpm" else null, if (mesure == 3) "3 temps" else null
        ).joinToString("  ·  ")

    /** Ce que tout le monde entend quand le chef choisit le morceau. */
    val annonce get() = if (gamme.isEmpty()) titre else "$titre, en $gamme"
}

/** Ce que le chef prépare avant le concert. */
data class Carnet(val mots: List<String> = emptyList(), val morceaux: List<Morceau> = emptyList()) {
    /** Mots propres au groupe, à préparer dans la voix de chaque téléphone. */
    val aPrononcer get() = mots + morceaux.map { it.annonce }

    fun enJson(): String = JSONObject()
        .put("mots", JSONArray(mots))
        .put("morceaux", JSONArray(morceaux.map {
            JSONObject().put("titre", it.titre).put("gamme", it.gamme).put("bpm", it.bpm).put("mesure", it.mesure)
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
                    Morceau(
                        x.getString("titre"), x.optString("gamme"), x.optInt("bpm"),
                        if (x.optInt("mesure") == 3) 3 else 4
                    )
                }
            )
        } catch (_: JSONException) {
            Carnet()
        }
    }
}
