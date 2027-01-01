package com.livetop.app

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

    /** Ne joue qu'à gauche, pour laisser la droite aux annonces. */
    var aGauche = false
        set(valeur) {
            field = valeur
            lecteur?.setVolume(1f, if (valeur) 0f else 1f)
        }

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
            l.setVolume(1f, if (aGauche) 0f else 1f)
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

interface ActionsMorceau {
    fun changer(m: Morceau) {}
    fun choisirAudio() {}
    fun retirerAudio() {}
    fun choisirPiste() {}
    fun retirerPiste() {}
    fun basculer() {}
    fun aller(ms: Int) {}
    fun vitesse(v: Float) {}
    fun ouvrirParoles() {}
    fun monter() {}
    fun supprimer() {}
    fun retour() {}
}

/** Tout ce qui concerne un morceau. Le lecteur n'apparaît que s'il y a une chanson d'origine. */
@Composable
fun PanneauMorceau(v: VueEcoute, position: () -> Int, a: ActionsMorceau) = Panneau(v.morceau.titre, a::retour) {
    val m = v.morceau
    val changer = a::changer
    var renomme by remember { mutableStateOf(false) }
    var supprime by remember { mutableStateOf(false) }
    if (renomme) FicheTitre(m.titre, { changer(m.copy(titre = it)); renomme = false }) { renomme = false }
    if (supprime) AlertDialog(
        onDismissRequest = { supprime = false },
        title = { Text("Supprimer « ${m.titre} » ?") },
        confirmButton = { TextButton(a::supprimer) { Text("Supprimer", color = teintes(Famille.BLOCAGE).vive) } },
        dismissButton = { TextButton({ supprime = false }) { Text("Annuler") } }
    )
    if (v.avis.isNotEmpty()) Text(v.avis, Modifier.padding(12.dp, 6.dp), color = teintes(Famille.NUANCE).vive, fontSize = 14.sp)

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
        a.aller(ici)
    }

    if (m.audio.isNotEmpty()) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(minutes(glisse?.toInt() ?: ici), Modifier.width(42.dp), color = Gris, fontSize = 13.sp)
            Slider(
                glisse ?: ici.toFloat(), { glisse = it }, Modifier.weight(1f),
                valueRange = 0f..v.duree.coerceAtLeast(1).toFloat(),
                onValueChangeFinished = {
                    glisse?.let { sauter(it.toInt()) }
                    glisse = null
                }
            )
            Text(minutes(v.duree), Modifier.width(42.dp), color = Gris, fontSize = 13.sp, textAlign = TextAlign.End)
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)
        ) {
            Lien("−5 s") { sauter(position() - 5000) }
            BoutonVerre(if (!v.pret) "…" else if (v.enLecture) "❚❚" else "▶", 20.sp, Modifier.size(60.dp), Bleu, 0.65f, 30.dp, a::basculer)
            Lien("+5 s") { sauter(position() + 5000) }
        }
    }
    Liste {
        if (m.audio.isNotEmpty()) item {
            Ligne("Vitesse", action = { a.vitesse(if (v.vitesse == 1f) 0.75f else if (v.vitesse == 0.75f) 0.5f else 1f) }) {
                Valeur("${(v.vitesse * 100).toInt()} %")
            }
        }
        item {
            Ligne("Gamme") {
                PlusMoins(
                    afficher(m.gamme).ifEmpty { "—" },
                    { changer(m.copy(gamme = gammeVoisine(m.gamme, -1))) }, { changer(m.copy(gamme = gammeVoisine(m.gamme, 1))) }
                )
            }
        }
        if (m.audio.isNotEmpty()) item {
            val d = m.demiTons
            Ligne("Transposer") {
                PlusMoins(
                    if (d > 0) "+$d" else if (d < 0) "−${-d}" else "0",
                    { if (d > -6) changer(m.copy(demiTons = d - 1, gamme = transposer(m.gamme, -1))) },
                    { if (d < 6) changer(m.copy(demiTons = d + 1, gamme = transposer(m.gamme, 1))) }
                )
            }
        }
        item { Ligne("Tempo") { TempoDuMorceau(m, v.vitesse, changer) } }
        item { Ligne("Mesure", action = { changer(m.copy(mesure = if (m.mesure == 4) 3 else 4)) }) { Valeur("${m.mesure} temps") } }
        item { Ligne("Paroles et accords", action = a::ouvrirParoles) { Valeur(if (m.paroles.isBlank()) "Ajouter" else "›") } }
        item {
            Ligne("Chanson d'origine", if (m.audio.isEmpty()) "Pour travailler le morceau" else "", action = { if (!v.import) a.choisirAudio() }) {
                if (v.import) Valeur("…") else if (m.audio.isEmpty()) Valeur("Ajouter") else Icone("✕", 15.sp, Gris, a::retirerAudio)
            }
        }
        item {
            Ligne("Piste de scène", if (m.piste.isEmpty()) "Accompagnement joué en concert" else "", action = { if (!v.import) a.choisirPiste() }) {
                if (v.import) Valeur("…") else if (m.piste.isEmpty()) Valeur("Ajouter") else Icone("✕", 15.sp, Gris, a::retirerPiste)
            }
        }
        if (m.audio.isNotEmpty()) {
            item { Section("Structure : touche quand la partie commence") }
            for (ligne in STRUCTURE.chunked(3)) item {
                Row(Modifier.padding(12.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (nom in ligne) BoutonVerre(nom, 15.sp, Modifier.weight(1f).height(44.dp)) {
                        if (v.pret) changer(m.copy(reperes = (m.reperes + Repere(nom, position())).sortedBy { it.ms }))
                    }
                }
            }
            itemsIndexed(m.reperes) { i, r ->
                Ligne(r.nom, action = { sauter(r.ms) }) {
                    Text(minutes(r.ms), color = Gris, fontSize = 15.sp)
                    Icone("✕", 15.sp, Gris) { changer(m.copy(reperes = m.reperes.filterIndexed { j, _ -> j != i })) }
                }
            }
        }
        item {
            Row {
                Lien("Renommer") { renomme = true }
                Lien("↑ Monter", action = a::monter)
                Lien("Supprimer", teintes(Famille.BLOCAGE).vive) { supprime = true }
            }
        }
    }
}

fun gammeVoisine(gamme: String, pas: Int) = if (gamme.isEmpty()) "Do" else transposer(gamme, pas)

@Composable
fun Valeur(texte: String) = Text(texte, Modifier.padding(end = 12.dp), color = Gris, fontSize = 16.sp)

@Composable
fun PlusMoins(valeur: String, moins: () -> Unit, plus: () -> Unit) {
    Icone("−", 22.sp, Gris, moins)
    Text(valeur, Modifier.width(48.dp), color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center)
    Icone("+", 22.sp, Gris, plus)
}

/** Taper en rythme pendant l'écoute ; appui long pour effacer. */
@Composable
private fun TempoDuMorceau(m: Morceau, vitesse: Float, changer: (Morceau) -> Unit) {
    val tape = remember(vitesse) { TempoTape() }
    var reste by remember(vitesse) { mutableIntStateOf(0) }
    BoutonTempo(
        when {
            reste > 0 -> "encore $reste"
            m.bpm > 0 -> "${m.bpm} BPM"
            else -> "Tape ici"
        },
        Modifier.padding(end = 8.dp).width(104.dp).height(40.dp),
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
}
