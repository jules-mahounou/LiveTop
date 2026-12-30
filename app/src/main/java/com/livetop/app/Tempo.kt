package com.livetop.app

/** Horloge monotone en ms, même base que les événements tactiles et les Handler d'Android. */
fun maintenant(): Long = System.nanoTime() / 1_000_000

/** Tempo donné en tapant au moins [MINIMUM] fois sur le temps, en commençant sur le 1. */
class TempoTape {
    private val frappes = ArrayDeque<Long>()

    var compte = 0
        private set

    /** Durée d'un temps en ms, ou null tant qu'il manque des frappes. */
    fun taper(instant: Long): Long? {
        if (frappes.isNotEmpty() && instant - frappes.last() > PAUSE_MAX_MS) effacer()
        frappes.addLast(instant)
        compte++
        if (frappes.size > 9) frappes.removeFirst()
        if (frappes.size < MINIMUM) return null
        return ((frappes.last() - frappes.first()) / (frappes.size - 1)).coerceIn(250L, PAUSE_MAX_MS)
    }

    /** Instant du dernier « 1 », d'après la première frappe de la série. */
    fun dernierUn(battement: Long, mesure: Int): Long = frappes.last() - ((compte - 1) % mesure) * battement

    fun effacer() {
        frappes.clear()
        compte = 0
    }

    companion object {
        const val MINIMUM = 4
        private const val PAUSE_MAX_MS = 1800L
    }
}

fun bpm(battement: Long) = Math.round(60_000f / battement)

/**
 * Le chef appuie sur le 1. Le changement tombe sur le 1 suivant, précédé des deux derniers temps comptés.
 * S'il ne reste pas assez de temps pour prononcer le mot avant, on laisse passer une mesure de plus.
 */
fun instantDuChangement(appui: Long, maintenant: Long, battement: Long, texte: String, mesure: Int = 4): Long {
    val parole = 300L + 65L * texte.length
    var changement = appui + mesure * battement
    while (changement - 2 * battement - maintenant < parole) changement += mesure * battement
    return changement
}
