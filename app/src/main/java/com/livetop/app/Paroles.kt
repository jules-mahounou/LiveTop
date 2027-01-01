package com.livetop.app

/** Bout de mot sous un accord. [serre] : l'accord suivant est si proche qu'il faut écarter le texte. */
data class Syllabe(val accord: String, val texte: String, val serre: Boolean = false)

/** Une ligne de paroles ; chaque accord est placé au-dessus d'un caractère. [partie] n'est remplie que pour un titre. */
data class LigneTexte(
    val texte: String, val accords: List<Pair<Int, String>> = emptyList(),
    val titre: Boolean = false, val partie: String? = null
) {
    /** Découpe en mots, chaque mot en morceaux commençant par leur accord, pour pouvoir aller à la ligne proprement. */
    fun mots(): List<List<Syllabe>> {
        val fin = accords.maxOfOrNull { it.first + 1 } ?: 0
        val plein = texte.padEnd(maxOf(fin, texte.length))
        return Regex("\\S+\\s*|\\s+").findAll(plein).map { mot ->
            val debut = mot.range.first
            val dedans = accords.filter { it.first in mot.range }
            val coupes = (listOf(debut) + dedans.map { it.first }).distinct() + (mot.range.last + 1)
            coupes.zipWithNext { a, b ->
                val accord = dedans.filter { it.first == a }.joinToString(" ") { it.second }
                val suivant = accords.map { it.first }.filter { it > a }.minOrNull()
                // Une espace prend environ moitié moins de place qu'une lettre.
                val place = suivant?.let { n -> plein.substring(a, n).sumOf { if (it == ' ') 0.5 else 1.0 } }
                Syllabe(accord, plein.substring(a, b), accord.isNotEmpty() && place != null && place < accord.length + 3)
            }
        }.toList()
    }
}

private const val NOTE = "Do|Ré|Re|Mi|Fa|Sol|La|Si|[A-G]"
private val ACCORD = Regex(
    "($NOTE)([#♯b♭]?)((?:maj|min|dim|aug|sus|add|alt|m|M|[0-9]|°|ø|Δ|\\+|-|\\(|\\)|[#b♯♭](?=[0-9]))*)(?:/($NOTE)([#♯b♭]?))?"
)
private val NEUTRE = Regex("\\||\\|\\||%|-|/|x[0-9]+|N\\.?C\\.?")
private val FRANCAIS = listOf("Do", "Do♯", "Ré", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si")
private val ANGLAIS = listOf("C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")
private val RANGS = mapOf(
    "Do" to 0, "Ré" to 2, "Re" to 2, "Mi" to 4, "Fa" to 5, "Sol" to 7, "La" to 9, "Si" to 11,
    "C" to 0, "D" to 2, "E" to 4, "F" to 5, "G" to 7, "A" to 9, "B" to 11
)

private fun rang(note: String, alteration: String): Int {
    val decalage = when (alteration) { "#", "♯" -> 1; "b", "♭" -> -1; else -> 0 }
    return (RANGS.getValue(note) + decalage).mod(12)
}

private fun nommer(note: String, alteration: String, demiTons: Int, anglais: Boolean): String {
    val noms = if (anglais) ANGLAIS else FRANCAIS
    // Sans transposition, on garde le dièse ou le bémol choisi par l'auteur.
    if (demiTons.mod(12) == 0) return noms[RANGS.getValue(note)] + when (alteration) { "#", "♯" -> "♯"; "b", "♭" -> "♭"; else -> "" }
    return noms[(rang(note, alteration) + demiTons).mod(12)]
}

/** Écrit un accord dans la gamme et la notation voulues ; rend le texte tel quel si ce n'en est pas un. */
fun transposerAccord(accord: String, demiTons: Int, anglais: Boolean): String {
    val (note, alt, suite, basse, altBasse) = ACCORD.matchEntire(accord)?.destructured ?: return accord
    val bas = if (basse.isEmpty()) "" else "/" + nommer(basse, altBasse, demiTons, anglais)
    return nommer(note, alt, demiTons, anglais) + suite + bas
}

private fun nomPartie(titre: String): String? {
    val t = titre.lowercase()
    return when {
        "refrain" in t || "chorus" in t -> "Refrain"
        "couplet" in t || "verse" in t -> "Couplet"
        "pont" in t || "bridge" in t -> "Pont"
        "intro" in t -> "Intro"
        "solo" in t -> SOLO
        "outro" in t || "ending" in t || Regex("\\bfin\\b").containsMatchIn(t) -> "Fin"
        else -> null
    }
}

private val TITRE_SEUL =
    Regex("(intro|couplet|refrain|pont|solo|fin|outro|verse|chorus|bridge)\\s*[0-9]*\\s*:?", RegexOption.IGNORE_CASE)
private val CROCHETS = Regex("\\[([^\\]]*)]")
private val DIRECTIVE = Regex("\\{\\s*([a-z_]+)\\s*:?\\s*([^}]*)}", RegexOption.IGNORE_CASE)

/**
 * Lit des paroles collées telles quelles : accords entre crochets « [Do]Louez » (ChordPro),
 * ou accords sur la ligne au-dessus. Accepte Do Ré Mi comme C D E.
 */
fun lireParoles(brut: String): List<LigneTexte> {
    val lignes = brut.replace("\r", "").replace("\t", "    ").lines().map { it.trimEnd() }
    val resultat = ArrayList<LigneTexte>()
    fun titre(t: String) = resultat.add(LigneTexte(t.trim().trimEnd(':').trim(), titre = true, partie = nomPartie(t)))
    var i = 0
    while (i < lignes.size) {
        val l = lignes[i++]
        val net = l.trim()
        val directive = DIRECTIVE.matchEntire(net)
        val seul = CROCHETS.matchEntire(net)?.groupValues?.get(1)
        val dessus = accordsSeuls(l)
        when {
            directive != null -> when (directive.groupValues[1].lowercase()) {
                "soc", "start_of_chorus" -> titre("Refrain")
                "sov", "start_of_verse" -> titre("Couplet")
                "sob", "start_of_bridge" -> titre("Pont")
                "c", "comment" -> titre(directive.groupValues[2])
            }
            seul != null && !ACCORD.matches(seul) && seul.isNotBlank() -> titre(seul)
            TITRE_SEUL.matches(net) -> titre(net)
            dessus != null -> {
                val suivante = lignes.getOrNull(i)
                val paroles = suivante != null && suivante.isNotBlank() && accordsSeuls(suivante) == null &&
                    !suivante.trim().startsWith("[") && !suivante.trim().startsWith("{") && !TITRE_SEUL.matches(suivante.trim())
                resultat.add(LigneTexte(if (paroles) suivante!! else "", dessus))
                if (paroles) i++
            }
            else -> {
                val accords = ArrayList<Pair<Int, String>>()
                val texte = StringBuilder()
                var fin = 0
                for (m in CROCHETS.findAll(l)) {
                    texte.append(l, fin, m.range.first)
                    if (ACCORD.matches(m.groupValues[1])) accords.add(texte.length to m.groupValues[1]) else texte.append(m.value)
                    fin = m.range.last + 1
                }
                texte.append(l.substring(fin))
                resultat.add(LigneTexte(texte.toString(), accords))
            }
        }
    }
    return resultat
}

private fun accordsSeuls(ligne: String): List<Pair<Int, String>>? {
    val mots = Regex("\\S+").findAll(ligne).toList()
    val accords = mots.filter { ACCORD.matches(it.value) }
    if (accords.isEmpty() || mots.any { !ACCORD.matches(it.value) && !NEUTRE.matches(it.value) }) return null
    return accords.map { it.range.first to it.value }
}

/** Première note écrite : souvent la gamme du texte, à corriger si besoin. */
fun gammeDevinee(brut: String): String {
    val premier = lireParoles(brut).firstNotNullOfOrNull { it.accords.firstOrNull() }?.second ?: return ""
    val (note, alt) = ACCORD.matchEntire(premier)?.destructured ?: return ""
    return transposer("Do", rang(note, alt))
}
