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
 * synthèse vocale. Tant qu'un mot n'est pas prêt, la synthèse directe prend le relais.
 */
class Voix(context: Context, private val surPret: (Boolean) -> Unit) {
    private val principal = Handler(Looper.getMainLooper())
    private val dossier = File(context.cacheDir, "voix").apply { mkdirs() }
    private val mots = TOUS_LES_MOTS + listOf("3", "4")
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
                if (etat == 0 && mot != null) prets[mot] = id
            }
        }

    private val tts = TextToSpeech(context) { etat -> principal.post { initialiser(etat) } }

    private fun initialiser(etat: Int) {
        if (ferme) return
        disponible = etat == TextToSpeech.SUCCESS && tts.setLanguage(Locale.FRENCH) >= 0
        surPret(disponible)
        if (!disponible) return
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            @Deprecated("Deprecated in Java")
            override fun onError(id: String) = Unit
            override fun onDone(id: String) {
                if (id.startsWith(PREPARATION)) charger(id.removePrefix(PREPARATION).toInt())
            }
        })
        preparer()
    }

    private fun fichier(i: Int) = File(dossier, "$i.wav")

    private fun preparer() {
        mots.forEachIndexed { i, mot ->
            if (mot !in prets && !enChargement.containsValue(mot))
                tts.synthesizeToFile(mot, null, fichier(i), "$PREPARATION$i")
        }
    }

    private fun charger(i: Int) {
        val coupe = File(dossier, "$i-pret.wav")
        try {
            coupe.writeBytes(rogner(fichier(i).readBytes()) ?: return)
        } catch (_: IOException) {
            return
        }
        principal.post {
            if (!ferme && mots[i] !in prets) enChargement[sons.load(coupe.path, 1)] = mots[i]
        }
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
