package com.livetop.app

const val NUANCE = "Nuance"
const val BLOQUEZ = "Bloquez"
const val RELANCE = "On relance"

val LIGNES_NOTES = listOf(listOf("Do", "Ré", "Mi", "Fa"), listOf("Sol", "La", "Si"))

private val ALTEREES = mapOf(
    "Do" to "Do dièse", "Ré" to "Ré dièse", "Mi" to "Mi bémol", "Fa" to "Fa dièse",
    "Sol" to "Sol dièse", "La" to "La bémol", "Si" to "Si bémol"
)

fun alteree(note: String) = ALTEREES.getValue(note)

fun gamme(note: String) = "Gamme $note"

/** Le signal est envoyé tel qu'il est prononcé ; à l'écran on utilise les symboles. */
fun afficher(signal: String) = signal.replace(" dièse", "♯").replace(" bémol", "♭")

enum class Famille { REPOS, NOTE, GAMME, NUANCE, BLOCAGE, RELANCE }

fun famille(signal: String) = when {
    signal.isEmpty() -> Famille.REPOS
    signal == NUANCE -> Famille.NUANCE
    signal == BLOQUEZ -> Famille.BLOCAGE
    signal == RELANCE -> Famille.RELANCE
    signal.startsWith("Gamme ") -> Famille.GAMME
    else -> Famille.NOTE
}
