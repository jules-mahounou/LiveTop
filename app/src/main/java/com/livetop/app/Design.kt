package com.livetop.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

val Nuit = Color(0xFF05070F)

/** Deux teintes par famille de signal : la couleur dit déjà de quoi il s'agit. */
class Teintes(val vive: Color, val seconde: Color)

fun teintes(f: Famille) = when (f) {
    Famille.REPOS -> Teintes(Color(0xFF2F7BFF), Color(0xFF19C5A3))
    Famille.NOTE -> Teintes(Color(0xFF38A8FF), Color(0xFF2456FF))
    Famille.GAMME -> Teintes(Color(0xFFB46BFF), Color(0xFFFF4FA3))
    Famille.NUANCE -> Teintes(Color(0xFFFFB13B), Color(0xFFFF6A2B))
    Famille.BLOCAGE -> Teintes(Color(0xFFFF3B4E), Color(0xFFC4002F))
    Famille.RELANCE -> Teintes(Color(0xFF4CC23A), Color(0xFF12994A))
    Famille.STRUCTURE -> Teintes(Color(0xFF2FE6D0), Color(0xFF0E8FA8))
    Famille.MOT -> Teintes(Color(0xFFE8ECFF), Color(0xFF7C8BC9))
}

/** Temps figé pour les captures d'écran des tests. */
val LocalTempsFige = staticCompositionLocalOf<Float?> { null }

/** Horloge d'animation en secondes, limitée à ~30 images/s pour ménager la batterie sur un concert. */
@Composable
fun horloge(): State<Float> {
    val fige = LocalTempsFige.current
    val temps = remember { mutableFloatStateOf(fige ?: 0f) }
    if (fige == null) LaunchedEffect(Unit) {
        var debut = 0L
        var derniere = 0L
        while (true) withFrameNanos { t ->
            if (debut == 0L) debut = t
            if (t - derniere >= 30_000_000L) {
                derniere = t
                temps.floatValue = (t - debut) / 1_000_000_000f
            }
        }
    }
    return temps
}

/** Fond sombre traversé de lueurs mobiles. [force] monte pour les signaux à voir de loin. */
@Composable
fun FondAnime(famille: Famille, temps: State<Float>, force: Float) {
    val c = teintes(famille)
    val vive by animateColorAsState(c.vive, tween(350), label = "vive")
    val seconde by animateColorAsState(c.seconde, tween(350), label = "seconde")
    val intensite by animateFloatAsState(force, tween(350), label = "force")
    Canvas(Modifier.fillMaxSize()) {
        val t = temps.value
        drawRect(Nuit)
        fun lueur(couleur: Color, x: Float, y: Float, rayon: Float, a: Float) {
            val centre = Offset(size.width * x, size.height * y)
            val r = size.height * rayon
            drawRect(
                Brush.radialGradient(
                    0f to couleur.copy(alpha = (a * intensite).coerceIn(0f, 1f)),
                    0.5f to couleur.copy(alpha = (a * intensite * 0.38f).coerceIn(0f, 1f)),
                    1f to Color.Transparent,
                    center = centre, radius = r
                )
            )
        }
        lueur(vive, 0.15f + 0.25f * sin(t * 0.31f), 0.02f + 0.08f * cos(t * 0.23f), 0.62f, 0.60f)
        lueur(seconde, 0.85f + 0.20f * cos(t * 0.27f), 0.98f + 0.07f * sin(t * 0.35f), 0.66f, 0.65f)
        lueur(vive, 0.5f + 0.45f * sin(t * 0.19f + 2f), 0.55f + 0.2f * cos(t * 0.29f), 0.40f, 0.20f)
    }
}

val Fond = Color(0xFF0E1116)
val Gris = Color(0xFFB4BED0)
val Bleu = Color(0xFF4C8DFF)

/** Verre plat : voile translucide uni et liseré fin qui accroche la lumière. */
fun Modifier.aplat(rayon: Dp, teinte: Color = Color.White, force: Float = 0.07f): Modifier =
    clip(RoundedCornerShape(rayon)).background(teinte.copy(alpha = force.coerceIn(0f, 1f))).then(
        if (force == 0f || rayon < 8.dp) Modifier else Modifier.border(
            1.dp,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.14f))
            ),
            RoundedCornerShape(rayon)
        )
    )

@Composable
fun Modifier.enfonce(appuye: Boolean): Modifier {
    val echelle by animateFloatAsState(if (appuye) 0.97f else 1f, spring(stiffness = 900f), label = "appui")
    return scale(echelle)
}

/**
 * Sphère de points parcourue par une onde. Elle bondit à chaque nouveau signal ([numero]).
 * [creuse] atténue le centre pour qu'un mot posé devant reste lisible.
 */
@Composable
fun Sphere(famille: Famille, numero: Int, temps: State<Float>, modifier: Modifier, creuse: Boolean = true) {
    val c = teintes(famille)
    val vive by animateColorAsState(c.vive, tween(250), label = "vive")
    val seconde by animateColorAsState(c.seconde, tween(250), label = "seconde")
    val elan = remember { Animatable(0f) }
    LaunchedEffect(numero) {
        if (numero > 0) {
            elan.snapTo(1f)
            elan.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    Canvas(modifier) {
        val t = temps.value
        val e = elan.value
        val rayon = size.minDimension * 0.36f
        val rangs = 15
        val colonnes = 30
        for (i in 1 until rangs) {
            val lat = PI.toFloat() * i / rangs - PI.toFloat() / 2
            for (j in 0 until colonnes) {
                val lon = 2 * PI.toFloat() * j / colonnes + t * 0.25f
                val onde = sin(lon * 3 + t * 1.7f) * cos(lat * 2 - t * 1.1f)
                val r = rayon * (1f + onde * (0.06f + 0.16f * e) + 0.10f * e)
                val z = cos(lat) * cos(lon)
                val devant = (z + 1f) / 2f
                val eclat = ((onde + 1f) / 2f)
                val dx = r * cos(lat) * sin(lon)
                val dy = r * sin(lat)
                val bord = ((sqrt(dx * dx + dy * dy) / rayon - 0.45f) / 0.45f).coerceIn(0f, 1f)
                val voile = if (creuse) 0.15f + 0.85f * bord else 1f
                drawCircle(
                    color = lerp(seconde, vive, eclat),
                    radius = rayon * (0.010f + 0.022f * devant * (0.5f + eclat)),
                    center = Offset(center.x + dx, center.y + dy),
                    alpha = (voile * (0.10f + 0.90f * devant * (0.35f + 0.65f * eclat))).coerceIn(0f, 1f)
                )
            }
        }
    }
}

/** L'écran s'éclaire sur chaque temps, plus fort sur le 1. */
@Composable
fun Pulsation(etat: EtatScene, temps: State<Float>) {
    if (etat.battement <= 0 || etat.phase == 0L) return
    Canvas(Modifier.fillMaxSize()) {
        temps.value // redessine à chaque image
        val ecoule = maintenant() - etat.phase
        val reste = 1f - ecoule.mod(etat.battement).toFloat() / etat.battement
        val premier = ecoule.floorDiv(etat.battement).mod(etat.mesure) == 0
        val epaisseur = (if (premier) 14.dp else 7.dp).toPx()
        drawRect(
            Color.White.copy(alpha = (if (premier) 0.9f else 0.5f) * reste * reste),
            style = Stroke(epaisseur)
        )
    }
}

/**
 * Garde le contenu hors des barres d'Android. Certains téléphones n'annoncent pas la hauteur de la barre
 * du haut : on lui réserve donc toujours une place minimale.
 */
@Composable
fun Modifier.cadre(): Modifier {
    val haut = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    return safeDrawingPadding().padding(top = (28.dp - haut).coerceAtLeast(0.dp))
}

/** Une liste qui défile s'efface sous l'en-tête au lieu d'être coupée net. */
fun Modifier.fonduSousEnTete(defile: () -> Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (defile()) drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = 28.dp.toPx()),
            blendMode = BlendMode.DstIn
        )
    }
