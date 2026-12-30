package com.livetop.app

/** [changement] : instant où tout le monde change (0 = tout de suite) ; [battement] : durée d'un temps en ms. */
data class Signal(val texte: String, val changement: Long = 0, val battement: Long = 0, val mesure: Int = 4)

const val NUANCE = "Nuance"
const val PLUS_FORT = "Plus fort"
const val PLUS_DOUX = "Plus doux"
const val BLOQUEZ = "Bloquez"
const val RELANCE = "On relance"
const val SOLO = "Solo"

const val REP_OK = "OK"
const val REP_ENTENDS_PAS = "N'entend pas"
const val REP_PROBLEME = "Problème"

val ROLES = listOf("Chant", "Chœur", "Guitare", "Basse", "Batterie", "Percussions", "Clavier", "Cuivres")
val STRUCTURE = listOf("Intro", "Couplet", "Refrain", "Pont", SOLO, "Fin")
val LIGNES_NOTES = listOf(listOf("Do", "Ré", "Mi", "Fa"), listOf("Sol", "La", "Si"))

private val ALTEREES = mapOf(
    "Do" to "Do dièse", "Ré" to "Ré dièse", "Mi" to "Mi bémol", "Fa" to "Fa dièse",
    "Sol" to "Sol dièse", "La" to "La bémol", "Si" to "Si bémol"
)

fun alteree(note: String) = ALTEREES.getValue(note)

val TOUTES_LES_NOTES = LIGNES_NOTES.flatten().flatMap { listOf(it, alteree(it)) }

fun gamme(note: String) = "Gamme $note"
fun soloDe(role: String) = "$SOLO ${role.lowercase()}"

private val SOLOS = ROLES.map(::soloDe)

fun estStructure(texte: String) = texte in STRUCTURE || texte in SOLOS

/** Signaux où tout le monde doit changer au même moment. */
fun seCompte(texte: String) = texte == RELANCE || texte.startsWith("Gamme ") || estStructure(texte)

/** Signaux qui n'ont de sens que pour tout le groupe, même si un rôle est visé. */
fun pourTous(texte: String) = texte == BLOQUEZ || seCompte(texte)

val MOTS_DE_BASE = listOf(NUANCE, PLUS_FORT, PLUS_DOUX, BLOQUEZ, RELANCE) + STRUCTURE + SOLOS +
    TOUTES_LES_NOTES + TOUTES_LES_NOTES.map(::gamme) + listOf("2", "3", "4")

/** Le signal est envoyé tel qu'il est prononcé ; à l'écran on utilise les symboles. */
fun afficher(signal: String) = signal.replace(" dièse", "♯").replace(" bémol", "♭")

enum class Famille { REPOS, NOTE, GAMME, NUANCE, BLOCAGE, RELANCE, STRUCTURE, MOT }

fun famille(signal: String) = when {
    signal.isEmpty() -> Famille.REPOS
    signal == NUANCE || signal == PLUS_FORT || signal == PLUS_DOUX -> Famille.NUANCE
    signal == BLOQUEZ -> Famille.BLOCAGE
    signal == RELANCE -> Famille.RELANCE
    signal.startsWith("Gamme ") -> Famille.GAMME
    estStructure(signal) -> Famille.STRUCTURE
    signal in TOUTES_LES_NOTES -> Famille.NOTE
    else -> Famille.MOT
}
