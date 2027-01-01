package com.livetop.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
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
 * synthèse vocale. Ils restent sur le téléphone pour les ouvertures suivantes. Tant qu'un mot n'est pas
 * prêt, la synthèse directe prend le relais. Une voix enregistrée par le groupe passe avant tout.
 */
class Voix(
    context: Context,
    private val surPret: (Boolean) -> Unit,
    private val surProgres: (faits: Int, total: Int, mot: String) -> Unit
) {
    private val principal = Handler(Looper.getMainLooper())
    private val dossier = File(context.filesDir, "voix").apply { mkdirs() }
    private val mots = ArrayList(MOTS_DE_BASE)

    /** Vrai si toutes les voix de base sont déjà sur le téléphone. */
    val complet = mots.all { fichierPret(it).exists() }
    private val impossibles = HashSet<String>()
    private val prets = HashMap<String, Int>()
    private val enregistres = HashMap<String, Int>()
    private val enChargement = HashMap<Int, (reussi: Boolean) -> Unit>()
    private val attendus = HashSet<String>()
    private var flux = 0

    /** Annonces à droite seulement, quand la piste de scène joue à gauche. */
    var aDroite = false
    private val gauche get() = if (aDroite) 0f else 1f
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
            setOnLoadCompleteListener { _, id, etat -> enChargement.remove(id)?.invoke(etat == 0) }
        }

    private val tts = TextToSpeech(context) { etat -> principal.post { initialiser(etat) } }

    init {
        mots.filter { fichierPret(it).exists() }.forEach(::memoriser)
    }

    /** Mots propres au groupe : préparés comme les autres. */
    fun ajouter(nouveaux: List<String>) {
        for (mot in nouveaux.distinct()) if (mot !in mots) {
            mots += mot
            if (fichierPret(mot).exists()) memoriser(mot)
        }
        if (disponible) preparer()
    }

    /** Choisit les enregistrements à utiliser ; null pour revenir à la voix du téléphone. */
    fun utiliser(groupe: VoixGroupe?, candidats: List<String> = emptyList()) {
        enregistres.values.forEach(sons::unload)
        enregistres.clear()
        val choix = groupe ?: return
        for (mot in candidats.distinct()) {
            val f = choix.fichier(mot)
            if (!f.exists()) continue
            val id = sons.load(f.path, 1)
            enregistres[mot] = id
            enChargement[id] = { ok -> if (!ok && enregistres[mot] == id) enregistres.remove(mot) }
        }
    }

    private fun avancer(mot: String) = surProgres(prets.size + impossibles.size, mots.size, mot)

    private fun memoriser(mot: String) {
        if (ferme || mot in prets || !attendus.add(mot)) return
        val id = sons.load(fichierPret(mot).path, 1)
        enChargement[id] = { ok ->
            attendus -= mot
            if (ok) prets[mot] = id else impossibles += mot
            avancer(mot)
        }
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
                if (id.startsWith(PREPARATION)) renoncer(id.removePrefix(PREPARATION))
            }
            override fun onDone(id: String) {
                if (id.startsWith(PREPARATION)) charger(id.removePrefix(PREPARATION))
            }
        })
        preparer()
    }

    private fun fichierBrut(mot: String) = File(dossier, nomDeFichier(mot) + ".brut")
    private fun fichierPret(mot: String) = File(dossier, nomDeFichier(mot) + ".wav")

    private fun renoncer(mot: String) {
        principal.post {
            if (!ferme && mot !in prets && impossibles.add(mot)) avancer(mot)
        }
    }

    private fun preparer() {
        for (mot in mots) if (mot !in prets && mot !in impossibles && mot !in attendus)
            tts.synthesizeToFile(mot, null, fichierBrut(mot), PREPARATION + mot)
    }

    private fun charger(mot: String) {
        val brut = fichierBrut(mot)
        try {
            // Écrit puis renommé : une fermeture en plein milieu ne laisse pas de fichier abîmé.
            brut.writeBytes(rogner(brut.readBytes()) ?: return renoncer(mot))
            if (!brut.renameTo(fichierPret(mot))) return renoncer(mot)
        } catch (_: IOException) {
            // Mot préparé deux fois : la première copie a déjà été rangée.
            if (!fichierPret(mot).exists()) return renoncer(mot)
        }
        principal.post { memoriser(mot) }
    }

    fun dire(mot: String) {
        taire()
        val son = enregistres[mot] ?: prets[mot]
        if (son != null) flux = sons.play(son, gauche, 1f, 1, 0, 1f) else direct(mot)
    }

    /** Ne coupe pas le mot en cours. */
    fun compter(temps: Int) {
        val son = enregistres["$temps"] ?: prets["$temps"]
        if (son != null) sons.play(son, gauche, 1f, 2, 0, 1f) else direct("$temps")
    }

    private fun direct(mot: String) {
        if (!disponible) return
        val options = Bundle().apply { if (aDroite) putFloat(TextToSpeech.Engine.KEY_PARAM_PAN, 1f) }
        tts.speak(mot, TextToSpeech.QUEUE_FLUSH, options, "direct")
        // Parler vide la file d'attente : on y remet les mots qui manquent.
        preparer()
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
