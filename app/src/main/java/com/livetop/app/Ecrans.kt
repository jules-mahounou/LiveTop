package com.livetop.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
            Sphere(f, 0, temps, Modifier.size(300.dp))
            Canvas(Modifier.size(300.dp)) {
                val r = size.minDimension * 0.47f
                val coin = Offset(center.x - r, center.y - r)
                val trait = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                drawArc(Color.White.copy(alpha = 0.10f), 0f, 360f, false, coin, Size(2 * r, 2 * r), style = trait)
                drawArc(vive, -90f, 360f * avance, false, coin, Size(2 * r, 2 * r), style = trait)
            }
            Text("${(avance * 100).toInt()} %", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Medium)
        }
        Text("Préparation des voix", color = Color.White, fontSize = 17.sp)
        Spacer(Modifier.height(12.dp))
        Lien("Passer", action = passer)
    }
    }
}

@Composable
fun Accueil(avis: String, creer: () -> Unit, rejoindre: () -> Unit, preparer: () -> Unit) {
    val temps = horloge()
    Box(Modifier.fillMaxSize()) {
        FondAnime(Famille.REPOS, temps, 1f)
        Column(
            Modifier.fillMaxSize().cadre().padding(32.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            Sphere(Famille.REPOS, 0, temps, Modifier.size(270.dp), creuse = false)
            Text("LiveTop", fontSize = 32.sp, fontWeight = FontWeight.Medium, color = Color.White)
            Spacer(Modifier.weight(1f))
            if (avis.isNotEmpty()) Text(avis, color = teintes(Famille.NUANCE).vive, fontSize = 14.sp, textAlign = TextAlign.Center)
            BoutonVerre("Créer la scène", 17.sp, Modifier.fillMaxWidth().height(52.dp), Bleu, 0.60f, action = creer)
            BoutonVerre("Rejoindre", 17.sp, Modifier.fillMaxWidth().height(52.dp), action = rejoindre)
            Lien("Préparer le concert", action = preparer)
        }
    }
}

@Composable
fun ChoixRole(dernier: String?, choisir: (String) -> Unit, retour: () -> Unit) = Panneau("Ton rôle", retour) {
    Liste { items(ROLES) { role ->
        Row(
            Modifier.fillMaxWidth().height(54.dp).clickable { choisir(role) }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(role, Modifier.weight(1f), color = Color.White, fontSize = 17.sp)
            if (role == dernier) Text("✓", color = Bleu, fontSize = 18.sp)
        }
        Trait()
    } }
}

@Composable
fun Trait() = HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = Color.White.copy(alpha = 0.07f))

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
    val etat: EtatScene = EtatScene(),
    val attente: Boolean = false,
    val vue: ReglageVue = ReglageVue(),
    val pisteEnLecture: Boolean = false,
    val wifi: Wifi? = null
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
    fun basculerPiste() {}
    fun changerVue(vue: ReglageVue) {}
    fun garderWifi(wifi: Wifi) {}
    fun quitter() {}
}

@Composable
fun EcranChef(v: VueChef, a: ActionsChef, pageInitiale: Int = 0) {
    val temps = horloge()
    val f = famille(v.signal)
    val alerte = v.roles.firstOrNull { it.reponse == REP_PROBLEME } ?: v.roles.firstOrNull { it.reponse == REP_ENTENDS_PAS }
    val presents = v.roles.sumOf { it.nombre }
    var qr by remember { mutableStateOf(false) }
    if (qr) DialogueQr(v.wifi, a::garderWifi) { qr = false }
    Box(Modifier.fillMaxSize()) {
        FondAnime(f, temps, 0.95f)
        Pulsation(v.etat, temps)
        Column(
            Modifier.fillMaxSize().cadre().padding(16.dp, 4.dp, 16.dp, 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Barre(
                when {
                    alerte != null -> "${alerte.role} : ${alerte.reponse?.lowercase()}"
                    presents == 0 -> "En attente…"
                    else -> "$presents musicien${if (presents > 1) "s" else ""}"
                },
                point = when {
                    alerte != null -> teintes(Famille.BLOCAGE).vive
                    presents == 0 -> Gris
                    else -> teintes(Famille.RELANCE).vive
                }
            ) { MenuChef(v, a) { qr = true } }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClick = a::ouvrirMorceaux).padding(6.dp, 4.dp)) {
                    Text(
                        v.morceau?.titre ?: "Choisir un morceau", color = if (v.morceau == null) Gris else Color.White,
                        fontSize = 16.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    val gamme = v.morceau?.gamme ?: ""
                    if (gamme.isNotEmpty()) Text(afficher(gamme), color = Gris, fontSize = 14.sp)
                }
                if (v.morceau != null && v.morceau.piste.isNotEmpty())
                    Icone(if (v.pisteEnLecture) "❚❚" else "▶", 17.sp, teintes(Famille.RELANCE).vive, a::basculerPiste)
                BoutonTempo(v.tempo, Modifier.width(92.dp).height(40.dp), a::taperTempo, a::effacerTempo)
                if (v.suivant != null) Icone("›", 30.sp, action = a::morceauSuivant)
            }
            val texte = v.vue.affichage != Affichage.SIGNAUX && !v.morceau?.paroles.isNullOrBlank()
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Sphere(f, v.numero, temps, Modifier.fillMaxSize().alpha(if (texte) 0.25f else 1f), creuse = texte || v.signal.isNotEmpty())
                if (texte && v.morceau != null) {
                    // Le chef lit ses accords en jouant : le signal reste petit, en bas.
                    TexteMorceau(v.morceau, v.vue, v.signal, v.numero, v.attente, Modifier.fillMaxSize())
                    if (signalVisible(v.signal, v.numero, v.attente)) Box(
                        Modifier.align(Alignment.BottomCenter).aplat(14.dp, Nuit, 0.85f).padding(16.dp, 6.dp)
                    ) { MotAnime(v.decompte.ifEmpty { afficher(v.signal) }, v.numero, 24.sp) }
                } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (v.decompte.isNotEmpty()) MotAnime(v.decompte, v.numero, 84.sp)
                    else if (v.signal.isNotEmpty()) MotAnime(afficher(v.signal), v.numero, 36.sp)
                    if (v.destinataire != null) Text(v.destinataire, color = Color.White, fontSize = 15.sp)
                }
                if (v.roles.isEmpty()) Box(Modifier.align(Alignment.BottomCenter)) {
                    Lien("QR code pour rejoindre", Color.White) { qr = true }
                }
            }
            if (v.roles.isNotEmpty()) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PuceRole("Tous", null, v.cible == null) { a.viser(null) }
                for (r in v.roles) PuceRole(r.role, r.reponse, v.cible == r.role) { a.viser(r.role) }
            }
            Pages(v, a, pageInitiale)
            Row(Modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val m = Modifier.weight(1f).fillMaxHeight()
                BoutonNuance(m, a::envoyer)
                BoutonSignal(
                    if (v.bloque) "Relancer" else "Bloquer", 17.sp, m,
                    teintes(if (v.bloque) Famille.RELANCE else Famille.BLOCAGE).seconde, 0.65f, auContact = true
                ) { a.envoyer(if (v.bloque) RELANCE else BLOQUEZ, it) }
            }
        }
    }
}

@Composable
private fun MenuChef(v: VueChef, a: ActionsChef, qr: () -> Unit) = Box {
    var ouvert by remember { mutableStateOf(false) }
    var affichage by remember { mutableStateOf(false) }
    if (affichage) DialogueAffichage(v.vue, a::changerVue) { affichage = false }
    Icone("⋮", 24.sp) { ouvert = true }
    DropdownMenu(ouvert, { ouvert = false }) {
        @Composable
        fun Choix(texte: String, action: () -> Unit) = DropdownMenuItem({ Text(texte, fontSize = 16.sp) }, {
            ouvert = false
            action()
        })
        Choix("Morceaux", a::ouvrirMorceaux)
        Choix("Affichage") { affichage = true }
        Choix("QR code", qr)
        Choix("Mesure : ${v.mesure} temps", a::changerMesure)
        Choix("Réglages", a::ouvrirReglages)
        Choix("Quitter", a::quitter)
    }
}

@Composable
private fun PuceRole(texte: String, reponse: String?, choisi: Boolean, action: () -> Unit) {
    val point = when (reponse) {
        REP_OK -> teintes(Famille.RELANCE).vive
        REP_ENTENDS_PAS -> teintes(Famille.NUANCE).vive
        REP_PROBLEME -> teintes(Famille.BLOCAGE).vive
        else -> null
    }
    Row(
        Modifier.height(38.dp).aplat(19.dp, if (choisi) Bleu else Color.White, if (choisi) 0.45f else 0f)
            .clickable(onClick = action).padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(texte, color = if (choisi) Color.White else Gris, fontSize = 15.sp)
        if (point != null) Box(Modifier.padding(start = 6.dp).size(8.dp).aplat(4.dp, point, 1f))
    }
}

/** Le mot le plus long doit tenir sur une ligne du bouton. */
private fun tailleMot(mot: String) =
    (160f / mot.split(" ").maxOf { it.length }).coerceIn(9f, 16f).sp

@Composable
private fun Pages(v: VueChef, a: ActionsChef, pageInitiale: Int) = Column(
    verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    val page = rememberPagerState(pageInitiale) { 3 }
    val defilement = rememberCoroutineScope()
    val grille = rememberLazyGridState()
    Row(Modifier.fillMaxWidth()) {
        listOf("Notes", "Structure", "Mots").forEachIndexed { i, nom ->
            val ici = page.currentPage == i
            Column(
                Modifier.weight(1f).clickable { defilement.launch { page.animateScrollToPage(i) } },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(nom, Modifier.padding(vertical = 10.dp), color = if (ici) Color.White else Gris, fontSize = 15.sp)
                Box(Modifier.fillMaxWidth().height(2.dp).background(if (ici) Bleu else Color.White.copy(alpha = 0.07f)))
            }
        }
    }
    HorizontalPager(page, Modifier.fillMaxWidth().height(124.dp), pageSpacing = 16.dp) { i ->
        when (i) {
            0 -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (ligne in LIGNES_NOTES) Row(
                    Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) { for (note in ligne) BoutonNote(note, Modifier.weight(1f).fillMaxHeight(), a::envoyer) }
            }
            1 -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (ligne in STRUCTURE.chunked(3)) Row(
                    Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (partie in ligne) BoutonSignal(
                        if (partie == SOLO && v.cible != null) soloDe(v.cible) else partie, 16.sp,
                        Modifier.weight(1f).fillMaxHeight(), Color.White, 0.10f
                    ) { a.envoyer(partie, it) }
                }
            }
            else -> LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.fillMaxSize().fonduSousEnTete { grille.canScrollBackward }, grille,
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(v.mots) { mot ->
                    BoutonSignal(
                        mot, tailleMot(mot), Modifier.fillMaxWidth().height(58.dp), Color.White, 0.10f,
                        surLong = { a.retirerMot(mot) }
                    ) { a.envoyer(mot, it) }
                }
                item {
                    BoutonVerre("+", 22.sp, Modifier.fillMaxWidth().height(58.dp), force = 0.03f, action = a::ajouterMot)
                }
            }
        }
    }
}

@Composable
fun EcranMusicien(
    connecte: Boolean, role: String, signal: String, numero: Int, decompte: String, etat: EtatScene,
    morceau: Morceau?, attente: Boolean, vue: ReglageVue, changerVue: (ReglageVue) -> Unit,
    maReponse: String?, repondre: (String) -> Unit, reprendre: () -> Unit, quitter: () -> Unit
) {
    val temps = horloge()
    val f = if (connecte) famille(signal) else Famille.REPOS
    val fort = f == Famille.BLOCAGE || f == Famille.RELANCE
    Box(Modifier.fillMaxSize()) {
        FondAnime(f, temps, if (fort) 1.6f else 1f)
        val texte = connecte && vue.affichage != Affichage.SIGNAUX && !morceau?.paroles.isNullOrBlank()
        Sphere(f, numero, temps, Modifier.fillMaxSize().alpha(if (texte) 0.25f else 1f))
        if (connecte) Pulsation(etat, temps)
        Column(
            Modifier.fillMaxSize().cadre().padding(16.dp, 4.dp, 16.dp, 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Barre(
                if (connecte) role else "Recherche…", point = if (connecte) teintes(Famille.RELANCE).vive else Gris
            ) { MenuMusicien(vue, changerVue, quitter) }
            if (connecte && etat.morceau.isNotEmpty()) {
                Text(
                    etat.morceau, color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                val structure = remember(morceau) { morceau?.structure ?: "" }
                if (structure.isNotEmpty() && vue.affichage == Affichage.SIGNAUX) Text(
                    structure, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)) {
                if (texte && morceau != null) TexteMorceau(morceau, vue, signal, numero, attente, Modifier.fillMaxSize())
                if (!texte || signalVisible(signal, numero, attente)) Column(
                    Modifier.fillMaxSize().then(if (texte) Modifier.aplat(22.dp, Nuit, 0.80f) else Modifier),
                    verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when {
                    !connecte -> {
                        Text("Connecte-toi au Wi-Fi du chef", color = Color.White, fontSize = 19.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Lien("Reprendre la scène", action = reprendre)
                    }
                    decompte.isNotEmpty() -> {
                        Text(afficher(signal), color = Color.White, fontSize = 30.sp, textAlign = TextAlign.Center)
                        MotAnime(decompte, numero, 170.sp)
                    }
                    signal.isEmpty() -> Text("Prêt", color = Gris, fontSize = 24.sp)
                    else -> {
                        val texte = afficher(signal).replace(" ", "\n")
                        val long = texte.lines().maxOf { it.length }
                        MotAnime(texte, numero, if (long > 8 || texte.lines().size > 3) 48.sp else 72.sp)
                    }
                }
            }
            }
            if (connecte) Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                @Composable
                fun Reponse(texte: String, r: String, famille: Famille, poids: Float) = BoutonVerre(
                    texte, 15.sp, Modifier.weight(poids).fillMaxHeight(),
                    if (maReponse == r) teintes(famille).seconde else Color.White, if (maReponse == r) 0.9f else 0.10f
                ) { repondre(r) }
                Reponse("OK", REP_OK, Famille.RELANCE, 0.8f)
                Reponse("J'entends pas", REP_ENTENDS_PAS, Famille.NUANCE, 1.2f)
                Reponse("Problème", REP_PROBLEME, Famille.BLOCAGE, 1f)
            }
        }
    }
}

@Composable
private fun MenuMusicien(vue: ReglageVue, changerVue: (ReglageVue) -> Unit, quitter: () -> Unit) = Box {
    var ouvert by remember { mutableStateOf(false) }
    var affichage by remember { mutableStateOf(false) }
    if (affichage) DialogueAffichage(vue, changerVue) { affichage = false }
    Icone("⋮", 24.sp) { ouvert = true }
    DropdownMenu(ouvert, { ouvert = false }) {
        DropdownMenuItem({ Text("Affichage", fontSize = 16.sp) }, { ouvert = false; affichage = true })
        DropdownMenuItem({ Text("Quitter", fontSize = 16.sp) }, { ouvert = false; quitter() })
    }
}
