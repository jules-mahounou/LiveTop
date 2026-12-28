package com.livetop.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private const val APPUI_LONG_MS = 450L
private const val DOUBLE_APPUI_MS = 250L

private enum class Appui { COURT, LONG, ANNULE }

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
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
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
fun Accueil(avis: String, creer: () -> Unit, rejoindre: () -> Unit) {
    val temps = horloge()
    Box(Modifier.fillMaxSize()) {
        FondAnime(Famille.REPOS, temps, 1f)
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Sphere(Famille.REPOS, 0, temps, Modifier.fillMaxWidth().weight(1f), creuse = false)
            Text("LiveTop", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                "Le chef partage sa connexion.\nLes musiciens rejoignent son Wi-Fi.",
                color = Color.White.copy(alpha = 0.80f), fontSize = 16.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            BoutonVerre("Créer la scène", 24.sp, Modifier.fillMaxWidth().height(80.dp), teintes(Famille.REPOS).vive, 0.42f, creer)
            BoutonVerre("Rejoindre", 24.sp, Modifier.fillMaxWidth().height(80.dp), action = rejoindre)
            if (avis.isNotEmpty()) Text(
                avis, color = teintes(Famille.NUANCE).vive, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun EcranChef(
    nombre: Int, signal: String, numero: Int, decompte: String, bloque: Boolean,
    tempo: String, maVoix: Boolean,
    envoyer: (texte: String, appui: Long) -> Unit, taperTempo: (Long) -> Unit, effacerTempo: () -> Unit,
    basculerVoix: () -> Unit, quitter: () -> Unit
) {
    val temps = horloge()
    val f = famille(signal)
    Box(Modifier.fillMaxSize()) {
        FondAnime(f, temps, 0.9f)
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BarreHaut(if (nombre == 0) "En attente des musiciens" else "$nombre connecté(s)", nombre > 0, quitter)
            Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val m = Modifier.weight(1f).fillMaxHeight()
                BoutonTempo(tempo, m, taperTempo, effacerTempo)
                BoutonVerre(
                    if (maVoix) "Ma voix : oui" else "Ma voix : non", 17.sp, m,
                    if (maVoix) teintes(Famille.REPOS).seconde else Color.White, if (maVoix) 0.35f else 0.10f, basculerVoix
                )
            }
            Box(Modifier.fillMaxWidth().weight(1.1f), contentAlignment = Alignment.Center) {
                Sphere(f, numero, temps, Modifier.fillMaxSize())
                if (decompte.isEmpty()) MotAnime(if (signal.isEmpty()) "Prêt" else afficher(signal), numero, 36.sp)
                else MotAnime(decompte, numero, 72.sp)
            }
            for (ligne in LIGNES_NOTES) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (note in ligne) BoutonNote(note, Modifier.weight(1f).fillMaxHeight(), envoyer)
                }
            }
            Row(Modifier.fillMaxWidth().weight(1.2f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val m = Modifier.weight(1f).fillMaxHeight()
                BoutonNuance(m, envoyer)
                BoutonBlocage(bloque, m, envoyer)
            }
        }
    }
}

@Composable
fun EcranMusicien(connecte: Boolean, signal: String, numero: Int, decompte: String, quitter: () -> Unit) {
    val temps = horloge()
    val f = if (connecte) famille(signal) else Famille.REPOS
    val fort = f == Famille.BLOCAGE || f == Famille.RELANCE
    Box(Modifier.fillMaxSize()) {
        FondAnime(f, temps, if (fort) 1.7f else 1f)
        Sphere(f, numero, temps, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
            BarreHaut(if (connecte) "Connecté au chef" else "Recherche de la scène…", connecte, quitter)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    !connecte -> Text(
                        "Vérifie que tu es\nsur le Wi-Fi du chef.",
                        Modifier.verre(24.dp, Nuit, 0.45f).padding(24.dp),
                        color = Color.White, fontSize = 22.sp, textAlign = TextAlign.Center
                    )
                    decompte.isNotEmpty() -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(afficher(signal), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                        MotAnime(decompte, numero, 170.sp)
                    }
                    signal.isEmpty() -> MotAnime("Prêt", numero, 64.sp)
                    else -> MotAnime(afficher(signal).replace(" ", "\n"), numero, 76.sp)
                }
            }
        }
    }
}

@Composable
private fun BarreHaut(etat: String, actif: Boolean, quitter: () -> Unit) = Row(
    Modifier.fillMaxWidth().verre(22.dp).padding(start = 16.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Box(Modifier.size(10.dp).verre(5.dp, teintes(if (actif) Famille.RELANCE else Famille.NUANCE).vive, 1f))
    Text(etat, Modifier.weight(1f).padding(start = 10.dp), color = Color.White, fontSize = 16.sp)
    Text(
        "Quitter",
        Modifier.clickable(role = Role.Button, onClick = quitter).padding(horizontal = 18.dp, vertical = 14.dp),
        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium
    )
}

/** Le mot surgit d'un flou, même si le même signal est envoyé deux fois. */
@Composable
private fun MotAnime(mot: String, numero: Int, taille: TextUnit) = AnimatedContent(
    targetState = numero to mot,
    transitionSpec = {
        (fadeIn(tween(120)) + scaleIn(tween(200), initialScale = 0.8f)) togetherWith fadeOut(tween(80))
    },
    contentAlignment = Alignment.Center,
    label = "mot"
) { (n, texte) ->
    val flou = remember { Animatable(if (n > 0) 14f else 0f) }
    LaunchedEffect(Unit) { flou.animateTo(0f, tween(180)) }
    Text(
        texte,
        if (flou.value > 0.3f) Modifier.blur(flou.value.dp, BlurredEdgeTreatment.Unbounded) else Modifier,
        color = Color.White, fontSize = taille, lineHeight = taille * 1.15f,
        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        style = TextStyle(shadow = Shadow(Nuit.copy(alpha = 0.85f), blurRadius = 28f))
    )
}

@Composable
private fun BoutonVerre(
    texte: String, taille: TextUnit, modifier: Modifier,
    teinte: Color = Color.White, force: Float = 0.10f, action: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val appuye by source.collectIsPressedAsState()
    Box(
        modifier.enfonce(appuye)
            .verre(26.dp, teinte, if (appuye) force + 0.2f else force)
            .clickable(source, null, role = Role.Button, onClick = action),
        contentAlignment = Alignment.Center
    ) { Text(texte, color = Color.White, fontSize = taille, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** 1 appui : note. 2 appuis : note altérée. Appui long : gamme. Appui puis appui long : gamme altérée. */
@Composable
private fun BoutonNote(note: String, modifier: Modifier, envoyer: (String, Long) -> Unit) {
    var appuye by remember { mutableStateOf(false) }
    val envoi by rememberUpdatedState(envoyer)
    Box(
        modifier
            .pointerInput(note) {
                awaitEachGesture {
                    try {
                        val premier = awaitFirstDown()
                        premier.consume()
                        // Le temps musical est celui du premier contact, pas celui où le geste est reconnu.
                        val instant = premier.uptimeMillis
                        appuye = true
                        when (typeAppui()) {
                            Appui.LONG -> envoi(gamme(note), instant)
                            Appui.COURT -> {
                                appuye = false
                                val second = withTimeoutOrNull(DOUBLE_APPUI_MS) { awaitFirstDown() }
                                if (second == null) {
                                    envoi(note, instant)
                                } else {
                                    second.consume()
                                    appuye = true
                                    when (typeAppui()) {
                                        Appui.LONG -> envoi(gamme(alteree(note)), instant)
                                        Appui.COURT -> envoi(alteree(note), instant)
                                        Appui.ANNULE -> Unit
                                    }
                                }
                            }
                            Appui.ANNULE -> Unit
                        }
                    } finally {
                        appuye = false
                    }
                }
            }
            .enfonce(appuye)
            .verre(22.dp, if (appuye) teintes(Famille.NOTE).vive else Color.White, if (appuye) 0.5f else 0.10f),
        contentAlignment = Alignment.Center
    ) { Text(note, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
}

/** Glisser vers le haut : plus fort. Vers le bas : plus doux. Simple appui : nuance. */
@Composable
private fun BoutonNuance(modifier: Modifier, envoyer: (String, Long) -> Unit) {
    var appuye by remember { mutableStateOf(false) }
    val envoi by rememberUpdatedState(envoyer)
    Column(
        modifier
            .pointerInput(Unit) {
                val seuil = 28.dp.toPx()
                awaitEachGesture {
                    try {
                        val premier = awaitFirstDown()
                        premier.consume()
                        appuye = true
                        while (true) {
                            val doigt = awaitPointerEvent().changes.firstOrNull { it.id == premier.id } ?: break
                            doigt.consume()
                            val course = doigt.position.y - premier.position.y
                            if (abs(course) > seuil) {
                                envoi(if (course < 0) PLUS_FORT else PLUS_DOUX, premier.uptimeMillis)
                                break
                            }
                            if (!doigt.pressed) {
                                envoi(NUANCE, premier.uptimeMillis)
                                break
                            }
                        }
                    } finally {
                        appuye = false
                    }
                }
            }
            .enfonce(appuye)
            .verre(26.dp, teintes(Famille.NUANCE).seconde, if (appuye) 0.70f else 0.50f)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("▲ plus fort", color = Color.White, fontSize = 15.sp)
        Text("NUANCE", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("▼ plus doux", color = Color.White, fontSize = 15.sp)
    }
}

/** Réagit dès le contact : couper ou relancer ne doit pas attendre que le doigt se lève. */
@Composable
private fun BoutonBlocage(bloque: Boolean, modifier: Modifier, envoyer: (String, Long) -> Unit) {
    var appuye by remember { mutableStateOf(false) }
    val signal by rememberUpdatedState(if (bloque) RELANCE else BLOQUEZ)
    val envoi by rememberUpdatedState(envoyer)
    Box(
        modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    try {
                        val contact = awaitFirstDown()
                        contact.consume()
                        appuye = true
                        envoi(signal, contact.uptimeMillis)
                        waitForUpOrCancellation()
                    } finally {
                        appuye = false
                    }
                }
            }
            .enfonce(appuye)
            .verre(26.dp, teintes(if (bloque) Famille.RELANCE else Famille.BLOCAGE).seconde, if (appuye) 0.72f else 0.52f),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (bloque) "RELANCER" else "BLOQUER",
            color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1
        )
    }
}

/** Taper en rythme pour donner le tempo, appui long pour l'effacer. */
@Composable
private fun BoutonTempo(texte: String, modifier: Modifier, taper: (Long) -> Unit, effacer: () -> Unit) {
    var appuye by remember { mutableStateOf(false) }
    val surTape by rememberUpdatedState(taper)
    val surEfface by rememberUpdatedState(effacer)
    Box(
        modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    try {
                        val contact = awaitFirstDown()
                        contact.consume()
                        appuye = true
                        surTape(contact.uptimeMillis)
                        if (typeAppui(700L) == Appui.LONG) surEfface()
                    } finally {
                        appuye = false
                    }
                }
            }
            .enfonce(appuye)
            .verre(26.dp, if (appuye) teintes(Famille.GAMME).vive else Color.White, if (appuye) 0.5f else 0.10f),
        contentAlignment = Alignment.Center
    ) { Text(texte, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

private suspend fun AwaitPointerEventScope.typeAppui(duree: Long = APPUI_LONG_MS): Appui =
    try {
        if (withTimeout(duree) { waitForUpOrCancellation() } == null) Appui.ANNULE else Appui.COURT
    } catch (_: PointerEventTimeoutCancellationException) {
        Appui.LONG
    }
