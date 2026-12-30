package com.livetop.app

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.concurrent.thread

/** Nom de fichier sûr pour n'importe quel mot, y compris ceux reçus d'un autre téléphone. */
fun nomDeFichier(mot: String): String =
    MessageDigest.getInstance("SHA-1").digest(mot.toByteArray()).joinToString("") { "%02x".format(it) }

/** Mots enregistrés avec une vraie voix, un fichier WAV par mot. */
class VoixGroupe(val dossier: File) {
    fun fichier(mot: String) = File(dossier, nomDeFichier(mot) + ".wav")

    fun lire(mots: List<String>): Map<String, ByteArray> = buildMap {
        for (mot in mots.distinct()) try {
            fichier(mot).takeIf { it.exists() }?.let { put(mot, it.readBytes()) }
        } catch (_: IOException) {
        }
    }

    @Throws(IOException::class)
    fun garder(mot: String, son: ByteArray) {
        dossier.mkdirs()
        fichier(mot).writeBytes(son)
    }

    @Throws(IOException::class)
    fun remplacerTout(voix: Map<String, ByteArray>) {
        dossier.deleteRecursively()
        voix.forEach { (mot, son) -> garder(mot, son) }
    }
}

/** Enregistre tant que [arreter] n'est pas appelé, 4 secondes au plus. */
class Enregistreur(private val surFin: (ByteArray?) -> Unit) {
    @Volatile private var actif = true

    @SuppressLint("MissingPermission")
    fun demarrer() {
        thread(isDaemon = true) {
            surFin(try { enregistrer() } catch (_: RuntimeException) { null })
        }
    }

    @SuppressLint("MissingPermission")
    private fun enregistrer(): ByteArray? {
        val f = 44_100
        val mono = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val tampon = maxOf(AudioRecord.getMinBufferSize(f, mono, format), 8192)
        val micro = AudioRecord(MediaRecorder.AudioSource.MIC, f, mono, format, tampon)
        val pcm = ShortArray(f * 4)
        var n = 0
        try {
            micro.startRecording()
            while (actif && n < pcm.size) {
                val lu = micro.read(pcm, n, minOf(1024, pcm.size - n))
                if (lu <= 0) break
                n += lu
            }
            micro.stop()
        } finally {
            micro.release()
        }
        // Moitié moins d'échantillons : largement assez pour une voix, et deux fois plus léger à partager.
        return nettoyerPrise(ShortArray(n / 2) { ((pcm[2 * it] + pcm[2 * it + 1]) / 2).toShort() }, f / 2)
    }

    fun arreter() { actif = false }
}
