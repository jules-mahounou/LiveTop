package com.livetop.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Première ouverture : la sphère prend la couleur de chaque mot préparé pendant que l'anneau se remplit. */
@Composable
fun Chargement(progres: Float, mot: String, passer: () -> Unit) {
    val temps = horloge()
    val f = famille(mot)
    val avance by animateFloatAsState(progres, tween(400), label = "progres")
    val vive by animateColorAsState(teintes(f).vive, tween(400), label = "anneau")
    Box(Modifier.fillMaxSize()) {
        FondAnime(f, temps, 1f)
        Column(
            Modifier.fillMaxSize().cadre().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Sphere(f, 0, temps, Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension * 0.46f
                    val coin = Offset(center.x - r, center.y - r)
                    val trait = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, coin, Size(2 * r, 2 * r), style = trait)
                    drawArc(vive, -90f, 360f * avance, false, coin, Size(2 * r, 2 * r), style = trait)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(avance * 100).toInt()} %", color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Bold)
                    Text(afficher(mot), color = Color.White.copy(alpha = 0.85f), fontSize = 18.sp)
                }
            }
            Text(
                if (progres >= 1f) "En scène !" else "LiveTop accorde ses voix…",
                color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
            Text(
                "Une seule fois, à la première ouverture.",
                Modifier.padding(top = 8.dp, bottom = 20.dp),
                color = Color.White.copy(alpha = 0.80f), fontSize = 16.sp, textAlign = TextAlign.Center
            )
            BoutonVerre("Passer", 17.sp, Modifier.width(140.dp).height(52.dp), action = passer)
        }
    }
}

@Composable
fun Accueil(avis: String, creer: () -> Unit, rejoindre: () -> Unit, preparer: () -> Unit) {
    val temps = horloge()
    Box(Modifier.fillMaxSize()) {
        FondAnime(Famille.REPOS, temps, 1f)
        Column(
            Modifier.fillMaxSize().cadre().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Sphere(Famille.REPOS, 0, temps, Modifier.fillMaxWidth().weight(1f), creuse = false)
            Text("LiveTop", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                "Le chef partage sa connexion.\nLes musiciens rejoignent son Wi-Fi.",
                color = Color.White.copy(alpha = 0.80f), fontSize = 16.sp, textAlign = TextAlign.Center
            )
            BoutonVerre("Créer la scène", 24.sp, Modifier.fillMaxWidth().height(76.dp), teintes(Famille.REPOS).vive, 0.42f, action = creer)
            BoutonVerre("Rejoindre", 24.sp, Modifier.fillMaxWidth().height(76.dp), action = rejoindre)
            BoutonVerre("Préparer le concert", 17.sp, Modifier.fillMaxWidth().height(52.dp), action = preparer)
            if (avis.isNotEmpty()) Text(avis, color = teintes(Famille.NUANCE).vive, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun ChoixRole(dernier: String?, choisir: (String) -> Unit, retour: () -> Unit) {
    val temps = horloge()
    Box(Modifier.fillMaxSize()) {
        FondAnime(Famille.STRUCTURE, temps, 0.9f)
        Column(
            Modifier.fillMaxSize().cadre().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Barre("Ton rôle", teintes(Famille.STRUCTURE).vive, "Retour", retour)
            Text(
                "Tu joues quoi ?", Modifier.fillMaxWidth().padding(vertical = 16.dp),
                color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
            for (ligne in ROLES.chunked(2)) Row(
                Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (role in ligne) BoutonVerre(
                    role, 22.sp, Modifier.weight(1f).fillMaxHeight(),
                    if (role == dernier) teintes(Famille.STRUCTURE).seconde else Color.White,
                    if (role == dernier) 0.55f else 0.10f
                ) { choisir(role) }
            }
        }
    }
}

/** Ce que le chef sait d'un rôle présent sur scène. */
data class EtatRole(val role: String, val nombre: Int, val reponse: String?)

data class VueChef(
    val roles: List<EtatRole> = emptyList(),
    val cible: String? = null,
    val signal: String = "",
    val destinataire: String? = null,
    val numero: Int = 0,
    val decompte: String = "",
    val bloque: Boolean = false,
    val tempo: String = "",
    val mesure: Int = 4,
    val morceau: Morceau? = null,
    val suivant: Morceau? = null,
    val mots: List<String> = emptyList(),
    val etat: EtatScene = EtatScene()
)

interface ActionsChef {
    fun envoyer(texte: String, appui: Long) {}
    fun viser(role: String?) {}
    fun taperTempo(instant: Long) {}
    fun effacerTempo() {}
    fun changerMesure() {}
    fun morceauSuivant() {}
    fun ouvrirMorceaux() {}
    fun ouvrirReglages() {}
    fun ajouterMot() {}
    fun retirerMot(mot: String) {}
    fun quitter() {}
}

@Composable
fun EcranChef(v: VueChef, a: ActionsChef, pageInitiale: Int = 0) {
    val temps = horloge()
    val f = famille(v.signal)
    val alertes = v.roles.filter { it.reponse == REP_ENTENDS_PAS || it.reponse == REP_PROBLEME }
    Box(Modifier.fillMaxSize()) {
        FondAnime(f, temps, 0.9f)
        Pulsation(v.etat, temps)
        Column(
            Modifier.fillMaxSize().cadre().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Barre(
                when {
                    alertes.isNotEmpty() -> alertes.joinToString { "${it.role} : ${it.reponse?.lowercase()}" }
                    v.roles.isEmpty() -> "En attente des musiciens"
                    else -> "${v.roles.sumOf { it.nombre }} connecté(s)"
                },
                teintes(
                    when {
                        alertes.isNotEmpty() -> Famille.BLOCAGE
                        v.roles.isEmpty() -> Famille.NUANCE
                        else -> Famille.RELANCE
                    }
                ).vive,
                "Quitter", a::quitter
            )
            Row(Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BoutonTempo(v.tempo, Modifier.weight(1.5f).fillMaxHeight(), a::taperTempo, a::effacerTempo)
                val m = Modifier.fillMaxHeight()
                BoutonVerre("${v.mesure} temps", 15.sp, m.weight(1f), rayon = 18.dp, action = a::changerMesure)
                BoutonVerre("Morceaux", 15.sp, m.weight(1.25f), rayon = 18.dp, action = a::ouvrirMorceaux)
                BoutonVerre("⚙", 20.sp, m.width(46.dp), rayon = 18.dp, action = a::ouvrirReglages)
            }
            if (v.roles.isNotEmpty()) Row(
                Modifier.fillMaxWidth().height(42.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PuceRole("Tous", null, v.cible == null) { a.viser(null) }
                for (r in v.roles) PuceRole(
                    if (r.nombre > 1) "${r.role} ×${r.nombre}" else r.role, r.reponse, v.cible == r.role
                ) { a.viser(r.role) }
            }
            Box(Modifier.fillMaxWidth().height(70.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (v.destinataire != null) Text("→ ${v.destinataire}", color = Color.White, fontSize = 15.sp)
                    if (v.decompte.isNotEmpty()) MotAnime(v.decompte, v.numero, 54.sp)
                    else MotAnime(if (v.signal.isEmpty()) "Prêt" else afficher(v.signal), v.numero, 30.sp)
                }
            }
            if (v.morceau != null || v.suivant != null) Row(
                Modifier.fillMaxWidth().verre(18.dp).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                    Text(
                        v.morceau?.affichage ?: "Aucun morceau lancé", color = Color.White, fontSize = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    val structure = v.morceau?.structure ?: ""
                    if (structure.isNotEmpty()) Text(
                        structure, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (v.suivant != null) BoutonVerre(
                    "Suivant ›", 15.sp, Modifier.width(96.dp).height(40.dp), rayon = 18.dp, action = a::morceauSuivant
                )
            }
            Pages(v, a, pageInitiale, Modifier.fillMaxWidth().weight(2.1f))
            Row(Modifier.fillMaxWidth().weight(1.15f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val m = Modifier.weight(1f).fillMaxHeight()
                BoutonNuance(m, a::envoyer)
                BoutonSignal(
                    if (v.bloque) "RELANCER" else "BLOQUER", 25.sp, m,
                    teintes(if (v.bloque) Famille.RELANCE else Famille.BLOCAGE).seconde, 0.52f, auContact = true
                ) { a.envoyer(if (v.bloque) RELANCE else BLOQUEZ, it) }
            }
        }
    }
}

@Composable
private fun PuceRole(texte: String, reponse: String?, choisi: Boolean, action: () -> Unit) {
    val couleur = when (reponse) {
        REP_OK -> teintes(Famille.RELANCE).seconde
        REP_ENTENDS_PAS -> teintes(Famille.NUANCE).seconde
        REP_PROBLEME -> teintes(Famille.BLOCAGE).seconde
        else -> if (choisi) teintes(Famille.REPOS).vive else Color.White
    }
    BoutonVerre(
        (if (choisi) "● " else "") + texte + (if (reponse == REP_OK) " ✓" else if (reponse != null) " !" else ""),
        15.sp, Modifier.fillMaxHeight().widthIn(min = 72.dp), couleur,
        if (reponse != null || choisi) 0.50f else 0.10f, 18.dp, action
    )
}

/** Le mot le plus long doit tenir sur une ligne du bouton. */
private fun tailleMot(mot: String) =
    (160f / mot.split(" ").maxOf { it.length }).coerceIn(9f, 16f).sp

@Composable
private fun Pages(v: VueChef, a: ActionsChef, pageInitiale: Int, modifier: Modifier) = Column(
    modifier, verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    val page = rememberPagerState(pageInitiale) { 3 }
    val defilement = rememberCoroutineScope()
    val grille = rememberLazyGridState()
    Row(Modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Notes", "Structure", "Mots").forEachIndexed { i, nom ->
            val ici = page.currentPage == i
            BoutonVerre(
                nom, 14.sp, Modifier.weight(1f).fillMaxHeight(),
                if (ici) teintes(Famille.REPOS).vive else Color.White, if (ici) 0.40f else 0.06f, 16.dp
            ) { defilement.launch { page.animateScrollToPage(i) } }
        }
    }
    HorizontalPager(page, Modifier.fillMaxWidth().weight(1f), pageSpacing = 12.dp) { i ->
        when (i) {
            0 -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (ligne in LIGNES_NOTES) Row(
                    Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) { for (note in ligne) BoutonNote(note, Modifier.weight(1f).fillMaxHeight(), a::envoyer) }
            }
            1 -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (ligne in STRUCTURE.chunked(3)) Row(
                    Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (partie in ligne) BoutonSignal(
                        if (partie == SOLO && v.cible != null) soloDe(v.cible) else partie, 20.sp,
                        Modifier.weight(1f).fillMaxHeight(), teintes(Famille.STRUCTURE).seconde, 0.32f
                    ) { a.envoyer(partie, it) }
                }
            }
            else -> LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.fillMaxSize().fonduSousEnTete { grille.canScrollBackward }, grille,
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(v.mots) { mot ->
                    BoutonSignal(
                        mot, tailleMot(mot), Modifier.fillMaxWidth().height(64.dp), teintes(Famille.MOT).seconde, 0.30f,
                        surLong = { a.retirerMot(mot) }
                    ) { a.envoyer(mot, it) }
                }
                item {
                    BoutonVerre("+ Ajouter", 16.sp, Modifier.fillMaxWidth().height(64.dp), action = a::ajouterMot)
                }
            }
        }
    }
}

@Composable
fun EcranMusicien(
    connecte: Boolean, role: String, signal: String, numero: Int, decompte: String, etat: EtatScene,
    structure: String, maReponse: String?, repondre: (String) -> Unit, reprendre: () -> Unit, quitter: () -> Unit
) {
    val temps = horloge()
    val f = if (connecte) famille(signal) else Famille.REPOS
    val fort = f == Famille.BLOCAGE || f == Famille.RELANCE
    Box(Modifier.fillMaxSize()) {
        FondAnime(f, temps, if (fort) 1.7f else 1f)
        Sphere(f, numero, temps, Modifier.fillMaxSize())
        if (connecte) Pulsation(etat, temps)
        Column(Modifier.fillMaxSize().cadre().padding(12.dp)) {
            Barre(
                if (connecte) "$role · connecté" else "Recherche de la scène…",
                teintes(if (connecte) Famille.RELANCE else Famille.NUANCE).vive, "Quitter", quitter
            )
            if (connecte && etat.morceau.isNotEmpty()) Column(
                Modifier.fillMaxWidth().padding(top = 8.dp).verre(20.dp, Nuit, 0.28f).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    etat.morceau, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (structure.isNotEmpty()) Text(
                    structure, color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp,
                    textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    !connecte -> Column(
                        Modifier.verre(24.dp, Nuit, 0.45f).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Vérifie que tu es\nsur le Wi-Fi du chef.",
                            color = Color.White, fontSize = 22.sp, textAlign = TextAlign.Center
                        )
                        Text(
                            "Son téléphone est éteint ? Active ton partage de connexion, puis :",
                            color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, textAlign = TextAlign.Center
                        )
                        BoutonVerre(
                            "Reprendre la scène", 18.sp, Modifier.fillMaxWidth().height(56.dp),
                            teintes(Famille.NUANCE).seconde, 0.45f, action = reprendre
                        )
                    }
                    decompte.isNotEmpty() -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            afficher(signal), color = Color.White, fontSize = 36.sp,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                        )
                        MotAnime(decompte, numero, 170.sp)
                    }
                    signal.isEmpty() -> MotAnime("Prêt", numero, 64.sp)
                    else -> {
                        val texte = afficher(signal).replace(" ", "\n")
                        val long = texte.lines().maxOf { it.length }
                        MotAnime(texte, numero, if (long > 8 || texte.lines().size > 3) 48.sp else 72.sp)
                    }
                }
            }
            if (connecte) Row(Modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fun force(r: String) = if (maReponse == r) 0.80f else 0.30f
                val m = Modifier.weight(1f).fillMaxHeight()
                BoutonVerre("OK", 22.sp, m, teintes(Famille.RELANCE).seconde, force(REP_OK)) { repondre(REP_OK) }
                BoutonVerre("Je n'entends pas", 16.sp, m, teintes(Famille.NUANCE).seconde, force(REP_ENTENDS_PAS)) {
                    repondre(REP_ENTENDS_PAS)
                }
                BoutonVerre("Problème", 16.sp, m, teintes(Famille.BLOCAGE).seconde, force(REP_PROBLEME)) {
                    repondre(REP_PROBLEME)
                }
            }
        }
    }
}
