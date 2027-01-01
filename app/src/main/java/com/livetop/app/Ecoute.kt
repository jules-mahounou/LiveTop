package com.livetop.app

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.IOException
import kotlin.math.pow

/** Lit l'audio d'origine, avec vitesse et hauteur réglables séparément. À utiliser depuis le fil principal. */
class Lecteur {
    private var lecteur: MediaPlayer? = null
    private var demiTons = 0

    var pret by mutableStateOf(false)
        private set
    var enLecture by mutableStateOf(false)
        private set
    var vitesse by mutableFloatStateOf(1f)
        private set
    var duree by mutableIntStateOf(0)
        private set
    var erreur by mutableStateOf("")
        private set

    val position get() = lecteur?.takeIf { pret }?.currentPosition ?: 0

    fun ouvrir(fichier: File, decalage: Int) {
        fermer()
        demiTons = decalage
        val l = MediaPlayer()
        lecteur = l
        l.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        )
        l.setOnPreparedListener {
            duree = l.duration.coerceAtLeast(0)
            pret = true
        }
        l.setOnCompletionListener { enLecture = false }
        l.setOnErrorListener { _, _, _ ->
            abandonner("Ce fichier ne peut pas être lu. Essaie un MP3 ou un M4A.")
            true
        }
        try {
            l.setDataSource(fichier.path)
            l.prepareAsync()
        } catch (_: IOException) {
            abandonner("Ce fichier ne peut pas être lu. Essaie un MP3 ou un M4A.")
        }
    }

    private fun abandonner(raison: String) {
        fermer()
        erreur = raison
    }

    fun basculer() {
        val l = lecteur?.takeIf { pret } ?: return
        if (enLecture) l.pause() else {
            appliquer(l)
            l.start()
        }
        enLecture = !enLecture
    }

    fun pause() { if (enLecture) basculer() }

    fun regler(nouvelleVitesse: Float = vitesse, decalage: Int = demiTons) {
        vitesse = nouvelleVitesse
        demiTons = decalage
        // Régler un lecteur en pause le ferait démarrer : on attend la lecture.
        if (enLecture) lecteur?.let(::appliquer)
    }

    private fun appliquer(l: MediaPlayer) {
        try {
            l.playbackParams = PlaybackParams().setSpeed(vitesse).setPitch(2f.pow(demiTons / 12f))
            erreur = ""
        } catch (_: RuntimeException) {
            erreur = "Ce téléphone ne sait pas changer la vitesse ou la gamme de ce fichier."
        }
    }

    fun aller(ms: Int) {
        lecteur?.takeIf { pret }?.seekTo(ms.coerceIn(0, duree).toLong(), MediaPlayer.SEEK_CLOSEST)
    }

    fun fermer() {
        lecteur?.release()
        lecteur = null
        pret = false
        enLecture = false
        vitesse = 1f
        duree = 0
        erreur = ""
    }
}

fun minutes(ms: Int) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

data class VueEcoute(
    val morceau: Morceau, val pret: Boolean = false, val enLecture: Boolean = false, val vitesse: Float = 1f,
    val duree: Int = 0, val import: Boolean = false, val avis: String = ""
)

@Composable
fun PanneauEcoute(
    v: VueEcoute, position: () -> Int, changer: (Morceau) -> Unit, choisir: () -> Unit, retirer: () -> Unit,
    basculer: () -> Unit, aller: (Int) -> Unit, vitesse: (Float) -> Unit, retour: () -> Unit
) = Panneau(v.morceau.titre, retour) {
    val m = v.morceau
    if (v.avis.isNotEmpty()) Text(v.avis, Modifier.padding(horizontal = 6.dp), color = teintes(Famille.NUANCE).vive, fontSize = 15.sp)
    if (m.audio.isEmpty()) {
        Aide("Choisis la chanson d'origine sur ton téléphone (MP3, M4A…). Elle sert à trouver la gamme, le tempo et la structure.")
        Aide("L'audio reste sur ton téléphone. Les musiciens reçoivent seulement la gamme, le tempo et la structure.")
        BoutonVerre(
            if (v.import) "Import en cours…" else "Choisir un fichier audio", 19.sp, Modifier.fillMaxWidth().height(72.dp),
            teintes(Famille.GAMME).seconde, 0.45f
        ) { if (!v.import) choisir() }
        return@Panneau
    }

    var ici by remember { mutableIntStateOf(position()) }
    var glisse by remember { mutableStateOf<Float?>(null) }
    if (v.enLecture) LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { ici = position() }
            kotlinx.coroutines.delay(150)
        }
    }
    fun sauter(ms: Int) {
        ici = ms.coerceIn(0, v.duree)
        aller(ici)
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val b = Modifier.weight(1f).height(58.dp)
        BoutonVerre("− 5 s", 16.sp, b) { sauter(position() - 5000) }
        BoutonVerre(
            when { !v.pret -> "…"; v.enLecture -> "Pause"; else -> "Écouter" }, 19.sp, Modifier.weight(1.6f).height(58.dp),
            teintes(Famille.RELANCE).seconde, 0.55f, action = basculer
        )
        BoutonVerre("+ 5 s", 16.sp, b) { sauter(position() + 5000) }
    }
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(minutes(glisse?.toInt() ?: ici), Modifier.width(44.dp), color = Color.White, fontSize = 14.sp)
        Slider(
            glisse ?: ici.toFloat(), { glisse = it }, Modifier.weight(1f),
            valueRange = 0f..v.duree.coerceAtLeast(1).toFloat(),
            onValueChangeFinished = {
                glisse?.let { sauter(it.toInt()) }
                glisse = null
            }
        )
        Text(minutes(v.duree), Modifier.width(44.dp), color = Color.White, fontSize = 14.sp, textAlign = TextAlign.End)
    }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (x in listOf(0.5f, 0.75f, 1f)) BoutonVerre(
                    "Vitesse ${(x * 100).toInt()} %", 14.sp, Modifier.weight(1f).height(46.dp),
                    if (v.vitesse == x) teintes(Famille.REPOS).vive else Color.White, if (v.vitesse == x) 0.45f else 0.08f, 16.dp
                ) { vitesse(x) }
            }
        }
        item {
            Reglage(
                "Gamme du groupe", afficher(m.gamme).ifEmpty { "à trouver" },
                "Mets l'original à 0, cherche sa gamme au piano et règle-la ici.",
                { changer(m.copy(gamme = gammeVoisine(m.gamme, -1))) }, { changer(m.copy(gamme = gammeVoisine(m.gamme, 1))) }
            )
        }
        item {
            val d = m.demiTons
            Reglage(
                "Monter ou descendre", if (d == 0) "original (0)" else "${if (d > 0) "+" else "−"}${kotlin.math.abs(d)} demi-ton${if (kotlin.math.abs(d) > 1) "s" else ""}",
                "Pour la voix de ton chanteur. L'audio et la gamme du groupe suivent.",
                { if (d > -6) changer(m.copy(demiTons = d - 1, gamme = transposer(m.gamme, -1))) },
                { if (d < 6) changer(m.copy(demiTons = d + 1, gamme = transposer(m.gamme, 1))) }
            )
        }
        item { TempoDuMorceau(m, v.vitesse, changer) }
        item { Titre("Structure") ; Aide("Pendant l'écoute, touche la partie au moment où elle commence.") }
        for (ligne in STRUCTURE.chunked(3)) item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (nom in ligne) BoutonVerre(
                    "+ $nom", 16.sp, Modifier.weight(1f).height(52.dp), teintes(Famille.STRUCTURE).seconde, 0.35f, 16.dp
                ) { if (v.pret) changer(m.copy(reperes = (m.reperes + Repere(nom, position())).sortedBy { it.ms })) }
            }
        }
        itemsIndexed(m.reperes) { i, r ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BoutonVerre("${minutes(r.ms)}   ${r.nom}", 16.sp, Modifier.weight(1f).height(48.dp), rayon = 16.dp) { sauter(r.ms) }
                BoutonVerre("✕", 16.sp, Modifier.size(48.dp), rayon = 16.dp) {
                    changer(m.copy(reperes = m.reperes.filterIndexed { j, _ -> j != i }))
                }
            }
        }
        item {
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val b = Modifier.weight(1f).height(48.dp)
                BoutonVerre(if (v.import) "Import…" else "Changer le fichier", 14.sp, b, rayon = 16.dp) { if (!v.import) choisir() }
                BoutonVerre("Retirer l'audio", 14.sp, b, rayon = 16.dp, action = retirer)
            }
        }
    }
}

private fun gammeVoisine(gamme: String, pas: Int) = if (gamme.isEmpty()) "Do" else transposer(gamme, pas)

@Composable
private fun Titre(texte: String) = Text(
    texte, Modifier.padding(start = 6.dp, top = 4.dp), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold
)

@Composable
private fun Reglage(titre: String, valeur: String, detail: String, moins: () -> Unit, plus: () -> Unit) = Column(
    Modifier.fillMaxWidth().verre(20.dp).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BoutonVerre("−", 22.sp, Modifier.size(48.dp), rayon = 16.dp, action = moins)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(titre, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            Text(valeur, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        BoutonVerre("+", 22.sp, Modifier.size(48.dp), rayon = 16.dp, action = plus)
    }
    Aide(detail)
}

@Composable
private fun TempoDuMorceau(m: Morceau, vitesse: Float, changer: (Morceau) -> Unit) {
    val tape = remember(vitesse) { TempoTape() }
    var reste by remember(vitesse) { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoutonTempo(
            when {
                reste > 0 -> "encore $reste"
                m.bpm > 0 -> "Tempo : ${m.bpm} BPM"
                else -> "Tempo : tape en rythme"
            },
            Modifier.weight(1f).height(54.dp),
            taper = { instant ->
                // À 75 %, le temps tapé est plus long que dans l'original : on corrige.
                val battement = tape.taper(instant)
                if (battement != null) changer(m.copy(bpm = Math.round(60_000f / (battement * vitesse)).coerceIn(34, 240)))
                reste = (TempoTape.MINIMUM - tape.compte).coerceAtLeast(0)
            },
            effacer = {
                tape.effacer()
                reste = 0
                changer(m.copy(bpm = 0))
            }
        )
        BoutonVerre("${m.mesure} temps", 15.sp, Modifier.width(92.dp).height(54.dp), rayon = 18.dp) {
            changer(m.copy(mesure = if (m.mesure == 4) 3 else 4))
        }
    }
}
