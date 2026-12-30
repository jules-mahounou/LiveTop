package com.livetop.app

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** WAV mono 16 bits. */
fun wav(pcm: ShortArray, frequence: Int, canaux: Int = 1): ByteArray {
    val taille = pcm.size * 2
    val b = ByteBuffer.allocate(44 + taille).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()).putInt(36 + taille).put("WAVEfmt ".toByteArray())
    b.putInt(16).putShort(1).putShort(canaux.toShort()).putInt(frequence)
    b.putInt(frequence * canaux * 2).putShort((canaux * 2).toShort()).putShort(16)
    b.put("data".toByteArray()).putInt(taille)
    pcm.forEach { b.putShort(it) }
    return b.array()
}

/** Enlève le silence du début, pour que le mot parte à l'instant voulu. Null si le format est inattendu. */
fun rogner(fichier: ByteArray): ByteArray? {
    if (fichier.size < 44 || String(fichier, 0, 4) != "RIFF" || String(fichier, 8, 4) != "WAVE") return null
    val b = ByteBuffer.wrap(fichier).order(ByteOrder.LITTLE_ENDIAN)
    var pos = 12
    var canaux = 0
    var frequence = 0
    while (pos + 8 <= fichier.size) {
        val nom = String(fichier, pos, 4)
        val taille = b.getInt(pos + 4)
        val debut = pos + 8
        if (nom == "fmt " && debut + 16 <= fichier.size) {
            if (b.getShort(debut).toInt() != 1 || b.getShort(debut + 14).toInt() != 16) return null
            canaux = b.getShort(debut + 2).toInt()
            frequence = b.getInt(debut + 4)
        } else if (nom == "data") {
            if (canaux !in 1..2 || frequence <= 0) return null
            // Certains moteurs laissent une taille fausse dans l'en-tête : on se fie au fichier.
            val reste = fichier.size - debut
            val octets = if (taille in 1..reste) taille else reste
            val pcm = ShortArray(octets / 2) { b.getShort(debut + it * 2) }
            val premier = pcm.indexOfFirst { abs(it.toInt()) > 500 }
            if (premier < 0) return null
            val marge = frequence / 200 * canaux
            val depart = (premier - marge).coerceAtLeast(0) / canaux * canaux
            return wav(pcm.copyOfRange(depart, pcm.size), frequence, canaux)
        }
        if (taille < 0) return null
        pos = debut + taille + (taille and 1)
    }
    return null
}

/**
 * Prépare une prise micro : garde la partie parlée et la monte à pleine puissance.
 * Null si on n'entend rien.
 */
fun nettoyerPrise(pcm: ShortArray, frequence: Int): ByteArray? {
    val crete = pcm.maxOfOrNull { abs(it.toInt()) } ?: return null
    if (crete < 1000) return null
    val seuil = maxOf(500, crete / 10)
    val marge = frequence / 50
    val debut = (pcm.indexOfFirst { abs(it.toInt()) > seuil } - marge / 4).coerceAtLeast(0)
    val fin = (pcm.indexOfLast { abs(it.toInt()) > seuil } + 4 * marge).coerceAtMost(pcm.size)
    val gain = 30_000f / crete
    return wav(ShortArray(fin - debut) { (pcm[debut + it] * gain).toInt().toShort() }, frequence)
}
