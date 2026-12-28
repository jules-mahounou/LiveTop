package com.livetop.app

/** [changement] : instant où tout le monde change (0 = tout de suite) ; [battement] : durée d'un temps en ms. */
data class Signal(val texte: String, val changement: Long = 0, val battement: Long = 0)

const val NUANCE = "Nuance"
const val PLUS_FORT = "Plus fort"
const val PLUS_DOUX = "Plus doux"
const val BLOQUEZ = "Bloquez"
const val RELANCE = "On relance"

val LIGNES_NOTES = listOf(listOf("Do", "Ré", "Mi", "Fa"), listOf("Sol", "La", "Si"))

private val ALTEREES = mapOf(
    "Do" to "Do dièse", "Ré" to "Ré dièse", "Mi" to "Mi bémol", "Fa" to "Fa dièse",
    "Sol" to "Sol dièse", "La" to "La bémol", "Si" to "Si bémol"
)

fun alteree(note: String) = ALTEREES.getValue(note)

fun gamme(note: String) = "Gamme $note"

/** Signaux où tout le monde doit changer au même moment. */
fun seCompte(texte: String) = texte == RELANCE || texte.startsWith("Gamme ")

val TOUS_LES_MOTS = LIGNES_NOTES.flatten().flatMap { listOf(it, alteree(it)) }
    .let { notes -> listOf(NUANCE, PLUS_FORT, PLUS_DOUX, BLOQUEZ, RELANCE) + notes + notes.map(::gamme) }

/** Le signal est envoyé tel qu'il est prononcé ; à l'écran on utilise les symboles. */
fun afficher(signal: String) = signal.replace(" dièse", "♯").replace(" bémol", "♭")

enum class Famille { REPOS, NOTE, GAMME, NUANCE, BLOCAGE, RELANCE }

fun famille(signal: String) = when {
    signal.isEmpty() -> Famille.REPOS
    signal == NUANCE || signal == PLUS_FORT || signal == PLUS_DOUX -> Famille.NUANCE
    signal == BLOQUEZ -> Famille.BLOCAGE
    signal == RELANCE -> Famille.RELANCE
    signal.startsWith("Gamme ") -> Famille.GAMME
    else -> Famille.NOTE
}
