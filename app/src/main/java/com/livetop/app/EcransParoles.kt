package com.livetop.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

enum class Affichage(val nom: String) { SIGNAUX("Signaux seuls"), PAROLES("Paroles"), ACCORDS("Paroles et accords") }

/** Ce que chacun choisit de voir sur son propre téléphone. */
data class ReglageVue(val affichage: Affichage = Affichage.SIGNAUX, val anglais: Boolean = false, val taille: Int = 20)

/** Paroles du morceau. À l'annonce d'une partie, la page va toute seule au prochain titre correspondant. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TexteMorceau(m: Morceau, vue: ReglageVue, signal: String, numero: Int, attente: Boolean, modifier: Modifier) {
    val avecAccords = vue.affichage == Affichage.ACCORDS
    val lignes = remember(m.paroles, avecAccords) {
        lireParoles(m.paroles).filter { avecAccords || it.accords.isEmpty() || it.texte.isNotBlank() }
    }
    val liste = rememberLazyListState()
    LaunchedEffect(m.titre) { liste.scrollToItem(0) }
    LaunchedEffect(numero, attente) {
        if (attente || !estStructure(signal)) return@LaunchedEffect
        val partie = if (signal.startsWith(SOLO)) SOLO else signal
        val cibles = lignes.indices.filter { lignes[it].partie == partie }
        val cible = cibles.firstOrNull { it > liste.firstVisibleItemIndex } ?: cibles.firstOrNull() ?: return@LaunchedEffect
        liste.animateScrollToItem(cible)
    }
    LazyColumn(
        modifier.fonduSousEnTete { liste.canScrollBackward }, liste,
        contentPadding = PaddingValues(top = 4.dp, bottom = 220.dp)
    ) {
        items(lignes) { l ->
            val t = vue.taille.sp
            when {
                l.titre -> Text(
                    l.texte, Modifier.padding(top = 12.dp, bottom = 2.dp), color = teintes(Famille.STRUCTURE).vive,
                    fontSize = t * 0.8f, fontWeight = FontWeight.Medium
                )
                !avecAccords || l.accords.isEmpty() -> Text(l.texte, color = Color.White, fontSize = t, lineHeight = t * 1.35f)
                else -> FlowRow {
                    for (mot in l.mots()) Row {
                        for ((accord, texte, serre) in mot) Column {
                            // Hauteur fixe : un « ♭ » ne doit pas décaler la ligne. Sans accord proche, il déborde librement.
                            Box(
                                Modifier.height(with(LocalDensity.current) { (t * 1.1f).toDp() })
                                    .then(if (serre) Modifier.padding(end = 6.dp) else Modifier.width(0.dp).wrapContentWidth(Alignment.Start, unbounded = true)),
                                contentAlignment = Alignment.BottomStart
                            ) {
                                if (accord.isNotEmpty()) Text(
                                    accord.split(" ").joinToString(" ") { transposerAccord(it, m.decalageAccords, vue.anglais) },
                                    color = teintes(Famille.NUANCE).vive, fontSize = t * 0.85f, lineHeight = t,
                                    fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false
                                )
                            }
                            // Espaces insécables : ils gardent leur largeur en fin de morceau.
                            if (l.texte.isNotBlank()) Text(
                                texte.replace(' ', '\u00A0'), color = Color.White, fontSize = t, lineHeight = t * 1.3f, maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Vrai le temps de lire un signal posé sur les paroles ; un blocage ou un décompte reste jusqu'à la suite. */
@Composable
fun signalVisible(signal: String, numero: Int, attente: Boolean): Boolean {
    var visible by remember { mutableStateOf(numero > 0) }
    LaunchedEffect(numero, attente) {
        if (numero == 0) return@LaunchedEffect
        visible = true
        if (!attente && signal != BLOQUEZ) {
            delay(2500)
            visible = false
        }
    }
    return visible && signal.isNotEmpty()
}

@Composable
fun DialogueAffichage(vue: ReglageVue, changer: (ReglageVue) -> Unit, fermer: () -> Unit) = AlertDialog(
    onDismissRequest = fermer,
    title = { Text("Affichage") },
    text = {
        Column {
            for (a in Affichage.entries) Ligne(a.nom, action = { changer(vue.copy(affichage = a)) }) {
                if (a == vue.affichage) Text("✓", Modifier.padding(end = 12.dp), color = Bleu, fontSize = 18.sp)
            }
            Ligne("Accords", action = { changer(vue.copy(anglais = !vue.anglais)) }) {
                Valeur(if (vue.anglais) "C D E" else "Do Ré Mi")
            }
            Ligne("Taille") {
                PlusMoins(
                    "${vue.taille}", { if (vue.taille > 14) changer(vue.copy(taille = vue.taille - 2)) },
                    { if (vue.taille < 36) changer(vue.copy(taille = vue.taille + 2)) }
                )
            }
        }
    },
    confirmButton = { TextButton(fermer) { Text("Fermer") } }
)

// ---------- Saisie ----------

@Composable
fun PanneauParoles(m: Morceau, changer: (Morceau) -> Unit, retour: () -> Unit) = Panneau("Paroles et accords", retour) {
    var texte by remember { mutableStateOf(m.paroles) }
    val actuel by rememberUpdatedState(m)
    val garder by rememberUpdatedState(changer)
    fun sauver() {
        if (texte == actuel.paroles) return
        garder(actuel.copy(paroles = texte, gammeTexte = actuel.gammeTexte.ifEmpty { gammeDevinee(texte) }))
    }
    LaunchedEffect(texte) {
        delay(500)
        sauver()
    }
    DisposableEffect(Unit) { onDispose { sauver() } }
    OutlinedTextField(
        texte, { texte = it.take(20_000) }, Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp),
        placeholder = { Text("Colle ici, accords au-dessus des paroles ou entre crochets :\n\nRefrain\n[Do]Chantez en[Sol]semble", color = Gris) }
    )
    Row(Modifier.padding(start = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Accords écrits en", Modifier.weight(1f), color = Color.White, fontSize = 16.sp)
        PlusMoins(
            afficher(m.gammeTexte).ifEmpty { "—" },
            { changer(m.copy(paroles = texte, gammeTexte = gammeVoisine(m.gammeTexte, -1))) },
            { changer(m.copy(paroles = texte, gammeTexte = gammeVoisine(m.gammeTexte, 1))) }
        )
    }
}

// ---------- QR code du Wi-Fi ----------

data class Wifi(val nom: String, val motDePasse: String) {
    /** Format standard, compris par l'appareil photo d'Android et de l'iPhone. */
    val enQr: String
        get() {
            fun proteger(s: String) = s.replace(Regex("([\\\\;,:\"])")) { "\\" + it.value }
            return if (motDePasse.isEmpty()) "WIFI:T:nopass;S:${proteger(nom)};;"
            else "WIFI:T:WPA;S:${proteger(nom)};P:${proteger(motDePasse)};;"
        }
}

@Composable
fun ImageQr(texte: String, modifier: Modifier) {
    val grille = remember(texte) {
        QRCodeWriter().encode(texte, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 3))
    }
    Canvas(modifier.background(Color.White)) {
        val pas = size.minDimension / grille.width
        for (y in 0 until grille.height) for (x in 0 until grille.width) if (grille.get(x, y))
            drawRect(Color.Black, Offset(x * pas, y * pas), Size(pas + 0.5f, pas + 0.5f))
    }
}

@Composable
fun DialogueQr(wifi: Wifi?, garder: (Wifi) -> Unit, fermer: () -> Unit) {
    var saisie by remember { mutableStateOf(wifi == null) }
    var nom by remember { mutableStateOf(wifi?.nom ?: "") }
    var mdp by remember { mutableStateOf(wifi?.motDePasse ?: "") }
    val valide = nom.isNotBlank() && (mdp.isEmpty() || mdp.length in 8..63)
    AlertDialog(
        onDismissRequest = fermer,
        title = { Text(if (saisie) "Ton partage de connexion" else "Rejoindre") },
        text = {
            if (saisie || wifi == null) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(nom, { nom = it.take(32) }, label = { Text("Nom du Wi-Fi") }, singleLine = true)
                OutlinedTextField(mdp, { mdp = it.take(63) }, label = { Text("Mot de passe") }, singleLine = true)
            } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ImageQr(wifi.enQr, Modifier.size(240.dp))
                Text(
                    "Scanne avec l'appareil photo,\npuis ouvre LiveTop.", Modifier.padding(top = 12.dp),
                    color = Gris, fontSize = 15.sp, textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            if (saisie) TextButton({ garder(Wifi(nom.trim(), mdp)); saisie = false }, enabled = valide) { Text("Créer le QR code") }
            else TextButton(fermer) { Text("Fermer") }
        },
        dismissButton = {
            if (saisie) TextButton(fermer) { Text("Annuler") } else TextButton({ saisie = true }) { Text("Modifier") }
        }
    )
}
