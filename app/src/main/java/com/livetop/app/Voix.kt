package com.livetop.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.io.IOException
import java.util.Locale

private const val PREPARATION = "prep:"

/**
 * Tous les mots sont synthétisés d'avance puis gardés en mémoire : ils partent sans l'attente de la
 * synthèse vocale. Ils restent sur le téléphone pour les ouvertures suivantes. Tant qu'un mot n'est pas prêt, la synthèse directe prend le relais.
 */
class Voix(
    context: Context,
    private val surPret: (Boolean) -> Unit,
    private val surProgres: (faits: Int, total: Int, mot: String) -> Unit
) {
    private val principal = Handler(Looper.getMainLooper())
    private val dossier = File(context.filesDir, "voix").apply { mkdirs() }
    private val mots = TOUS_LES_MOTS + listOf("3", "4")

    /** Vrai si toutes les voix sont déjà sur le téléphone. */
    val complet = mots.all { fichierPret(it).exists() }
    private val impossibles = HashSet<String>()
    private val prets = HashMap<String, Int>()
    private val enChargement = HashMap<Int, String>()
    private var flux = 0
    private var disponible = false
    private var ferme = false

    private val sons = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        ).build().apply {
            setOnLoadCompleteListener { _, id, etat ->
                val mot = enChargement.remove(id)
                if (mot != null) {
                    if (etat == 0) prets[mot] = id else impossibles += mot
                    avancer(mot)
                }
            }
        }

    private val tts = TextToSpeech(context) { etat -> principal.post { initialiser(etat) } }

    init {
        mots.filter { fichierPret(it).exists() }.forEach(::memoriser)
    }

    private fun avancer(mot: String) = surProgres(prets.size + impossibles.size, mots.size, mot)

    private fun memoriser(mot: String) {
        if (!ferme && mot !in prets && !enChargement.containsValue(mot))
            enChargement[sons.load(fichierPret(mot).path, 1)] = mot
    }

    private fun initialiser(etat: Int) {
        if (ferme) return
        disponible = etat == TextToSpeech.SUCCESS && tts.setLanguage(Locale.FRENCH) >= 0
        surPret(disponible || complet)
        if (!disponible) return
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            @Deprecated("Deprecated in Java")
            override fun onError(id: String) {
                if (id.startsWith(PREPARATION)) renoncer(id.removePrefix(PREPARATION).toInt())
            }
            override fun onDone(id: String) {
                if (id.startsWith(PREPARATION)) charger(id.removePrefix(PREPARATION).toInt())
            }
        })
        preparer()
    }

    private fun fichier(i: Int) = File(dossier, "$i.wav")
    private fun fichierPret(mot: String) = File(dossier, "$mot.pret")

    private fun renoncer(i: Int) {
        principal.post {
            if (!ferme && mots[i] !in prets && impossibles.add(mots[i])) avancer(mots[i])
        }
    }

    private fun preparer() {
        mots.forEachIndexed { i, mot ->
            if (mot !in prets && mot !in impossibles && !enChargement.containsValue(mot))
                tts.synthesizeToFile(mot, null, fichier(i), "$PREPARATION$i")
        }
    }

    private fun charger(i: Int) {
        try {
            val coupe = rogner(fichier(i).readBytes()) ?: return renoncer(i)
            // Écrit puis renommé : une fermeture en plein milieu ne laisse pas de fichier abîmé.
            fichier(i).writeBytes(coupe)
            if (!fichier(i).renameTo(fichierPret(mots[i]))) return renoncer(i)
        } catch (_: IOException) {
            return renoncer(i)
        }
        principal.post { memoriser(mots[i]) }
    }

    fun dire(mot: String) {
        taire()
        val son = prets[mot]
        if (son != null) {
            flux = sons.play(son, 1f, 1f, 1, 0, 1f)
        } else if (disponible) {
            tts.speak(mot, TextToSpeech.QUEUE_FLUSH, null, "direct")
            // Parler vide la file d'attente : on y remet les mots qui manquent.
            preparer()
        }
    }

    /** Ne coupe pas le mot en cours. */
    fun compter(temps: Int) {
        val son = prets["$temps"]
        if (son != null) sons.play(son, 1f, 1f, 2, 0, 1f)
        else if (disponible) {
            tts.speak("$temps", TextToSpeech.QUEUE_FLUSH, null, "direct")
            preparer()
        }
    }

    fun taire() {
        if (flux != 0) sons.stop(flux)
        flux = 0
        if (disponible && tts.isSpeaking) {
            tts.stop()
            preparer()
        }
    }

    fun fermer() {
        ferme = true
        principal.removeCallbacksAndMessages(null)
        tts.shutdown()
        sons.release()
    }
}
