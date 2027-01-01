package com.livetop.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private const val APPUI_LONG_MS = 450L
private const val DOUBLE_APPUI_MS = 250L

private enum class Appui { COURT, LONG, ANNULE }

/** Barre de titre classique. */
@Composable
fun Barre(titre: String, retour: (() -> Unit)? = null, point: Color? = null, fin: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically
) {
    if (retour != null) Icone("‹", 30.sp, action = retour)
    if (point != null) Box(Modifier.padding(start = 6.dp, end = 10.dp).size(8.dp).aplat(4.dp, point, 1f))
    Text(
        titre, Modifier.weight(1f), color = Color.White, fontSize = if (retour != null) 19.sp else 15.sp,
        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
    )
    fin()
}

/** Petit symbole à toucher, sans cadre. */
@Composable
fun Icone(symbole: String, taille: TextUnit = 20.sp, couleur: Color = Color.White, action: () -> Unit) = Box(
    Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = action),
    contentAlignment = Alignment.Center
) { Text(symbole, color = couleur, fontSize = taille) }

@Composable
fun Lien(texte: String, couleur: Color = Gris, action: () -> Unit) = Text(
    texte, Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = action).padding(14.dp, 12.dp),
    color = couleur, fontSize = 15.sp
)

/** Le mot surgit d'un flou, même si le même signal est envoyé deux fois. */
@Composable
fun MotAnime(mot: String, numero: Int, taille: TextUnit) = AnimatedContent(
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
fun BoutonVerre(
    texte: String, taille: TextUnit, modifier: Modifier,
    teinte: Color = Color.White, force: Float = 0.07f, rayon: Dp = 14.dp, action: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val appuye by source.collectIsPressedAsState()
    Box(
        modifier.enfonce(appuye)
            .aplat(rayon, teinte, if (appuye) force + 0.2f else force)
            .clickable(source, null, role = Role.Button, onClick = action)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            texte, color = Color.White, fontSize = taille, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Bouton de signal : transmet l'instant du contact, qui donne le 1. [auContact] envoie sans attendre que
 * le doigt se lève ; à éviter dans une page qu'on fait glisser.
 */
@Composable
fun BoutonSignal(
    texte: String, taille: TextUnit, modifier: Modifier, teinte: Color, force: Float,
    auContact: Boolean = false, surLong: (() -> Unit)? = null, action: (Long) -> Unit
) {
    var appuye by remember { mutableStateOf(false) }
    val agir by rememberUpdatedState(action)
    val long by rememberUpdatedState(surLong)
    Box(
        modifier
            .pointerInput(auContact) {
                awaitEachGesture {
                    try {
                        val contact = awaitFirstDown()
                        contact.consume()
                        appuye = true
                        if (auContact) {
                            agir(contact.uptimeMillis)
                            waitForUpOrCancellation()
                        } else when (typeAppui(if (long == null) 5000L else APPUI_LONG_MS)) {
                            Appui.COURT -> agir(contact.uptimeMillis)
                            Appui.LONG -> long?.invoke()
                            Appui.ANNULE -> Unit
                        }
                    } finally {
                        appuye = false
                    }
                }
            }
            .enfonce(appuye)
            .aplat(14.dp, teinte, if (appuye) force + 0.2f else force)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            texte, color = Color.White, fontSize = taille, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

/** Actif tant que le doigt reste posé. */
@Composable
fun BoutonMaintenu(texte: String, modifier: Modifier, teinte: Color, debut: () -> Unit, fin: () -> Unit) {
    var appuye by remember { mutableStateOf(false) }
    val surDebut by rememberUpdatedState(debut)
    val surFin by rememberUpdatedState(fin)
    Box(
        modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    appuye = true
                    surDebut()
                    try {
                        do {
                            val e = awaitPointerEvent()
                            e.changes.forEach { it.consume() }
                        } while (e.changes.any { it.pressed })
                    } finally {
                        appuye = false
                        surFin()
                    }
                }
            }
            .enfonce(appuye)
            .aplat(22.dp, teinte, if (appuye) 1f else 0f),
        contentAlignment = Alignment.Center
    ) { Text(texte, color = if (appuye) Color.White else teinte, fontSize = 20.sp) }
}

/** 1 appui : note. 2 appuis : note altérée. Appui long : gamme. Appui puis appui long : gamme altérée. */
@Composable
fun BoutonNote(note: String, modifier: Modifier, envoyer: (String, Long) -> Unit) {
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
            .aplat(14.dp, if (appuye) teintes(Famille.NOTE).vive else Color.White, if (appuye) 0.5f else 0.07f),
        contentAlignment = Alignment.Center
    ) { Text(note, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
}

/** Glisser vers le haut : plus fort. Vers le bas : plus doux. Simple appui : nuance. */
@Composable
fun BoutonNuance(modifier: Modifier, envoyer: (String, Long) -> Unit) {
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
            .aplat(14.dp, teintes(Famille.NUANCE).seconde, if (appuye) 0.50f else 0.22f)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("▲", color = teintes(Famille.NUANCE).vive, fontSize = 11.sp, lineHeight = 13.sp)
        Text("Nuance", color = Color.White, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text("▼", color = teintes(Famille.NUANCE).vive, fontSize = 11.sp, lineHeight = 13.sp)
    }
}

/** Taper en rythme pour donner le tempo, appui long pour l'effacer. */
@Composable
fun BoutonTempo(texte: String, modifier: Modifier, taper: (Long) -> Unit, effacer: () -> Unit) {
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
            .aplat(14.dp, if (appuye) teintes(Famille.GAMME).vive else Color.White, if (appuye) 0.5f else 0.07f),
        contentAlignment = Alignment.Center
    ) { Text(texte, color = Color.White, fontSize = 15.sp, maxLines = 1) }
}

private suspend fun AwaitPointerEventScope.typeAppui(duree: Long = APPUI_LONG_MS): Appui =
    try {
        if (withTimeout(duree) { waitForUpOrCancellation() } == null) Appui.ANNULE else Appui.COURT
    } catch (_: PointerEventTimeoutCancellationException) {
        Appui.LONG
    }
