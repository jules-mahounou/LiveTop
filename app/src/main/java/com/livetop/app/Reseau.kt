package com.livetop.app

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/*
 * Une ligne par message.
 * Musicien vers chef : "R;rôle" en arrivant, "P" (toujours là), "A;réponse", ou "PAQUET" sur une connexion à part.
 * Chef vers musicien : "E;heure;battement;phase;mesure;paquet;morceau" (état, répété en continu)
 *                      "S;heure;changement;battement;mesure;texte" (signal)
 */
const val PORT = 5051
private const val SILENCE_MAX_MS = 6000

private fun Socket.ecrire(ligne: String) = getOutputStream().write("$ligne\n".toByteArray())
private fun uneLigne(s: String) = s.replace('\n', ' ').replace('\r', ' ')

/**
 * [phase] : instant d'un « 1 » (0 = pas de battement visuel). [paquet] change quand le carnet ou les voix changent.
 */
data class EtatScene(
    val battement: Long = 0, val phase: Long = 0, val mesure: Int = 4,
    val paquet: Long = 0, val morceau: String = ""
)

data class Presence(val id: Int, val role: String)

/** Le carnet du chef et les voix enregistrées par le groupe, copiés sur chaque téléphone. */
class Paquet(val carnet: String, val voix: Map<String, ByteArray>) {
    fun ecrire(sortie: OutputStream) = DataOutputStream(sortie.buffered()).run {
        fun bloc(b: ByteArray) { writeInt(b.size); write(b) }
        bloc(carnet.toByteArray())
        writeInt(voix.size)
        voix.forEach { (mot, son) -> bloc(mot.toByteArray()); bloc(son) }
        flush()
    }

    companion object {
        private const val BLOC_MAX = 1_000_000

        @Throws(IOException::class)
        fun lire(entree: InputStream) = DataInputStream(entree.buffered()).run {
            fun bloc(): ByteArray {
                val taille = readInt()
                if (taille !in 0..BLOC_MAX) throw IOException("Bloc invalide")
                return ByteArray(taille).also { readFully(it) }
            }
            val carnet = String(bloc())
            val nombre = readInt()
            if (nombre !in 0..300) throw IOException("Paquet invalide")
            Paquet(carnet, buildMap { repeat(nombre) { put(String(bloc()), bloc()) } })
        }
    }
}

/** Traduit l'heure du chef en heure locale : le plus petit écart observé est celui du message le moins retardé. */
internal class HeureDuChef {
    private val ecarts = ArrayDeque<Long>()

    fun noter(envoye: Long, recu: Long) {
        ecarts.addLast(recu - envoye)
        if (ecarts.size > 20) ecarts.removeFirst()
    }

    /** 0 veut dire « aucun instant » et reste 0. */
    fun enLocal(instant: Long) = if (instant == 0L) 0L else instant + ecarts.min()
}

/** Téléphone du chef : accepte les musiciens, leur envoie les signaux et reçoit leurs réponses. */
class SceneChef(
    private val port: Int = PORT,
    private val surPresences: (List<Presence>) -> Unit,
    private val surReponse: (id: Int, reponse: String) -> Unit = { _, _ -> },
    private val preparerPaquet: () -> Paquet = { Paquet("", emptyMap()) }
) {
    private class Lien(val qui: Presence, val socket: Socket)

    private val liens = CopyOnWriteArrayList<Lien>()
    private val envoi = Executors.newSingleThreadScheduledExecutor()
    private val serveur = ServerSocket()
    private val numeros = AtomicInteger()

    @Volatile
    var etat = EtatScene()
        set(valeur) {
            field = valeur
            executer { diffuser(null, ::ligneEtat) }
        }

    private fun ligneEtat() = etat.run {
        "E;${maintenant()};$battement;$phase;$mesure;$paquet;${uneLigne(morceau)}"
    }

    @Throws(IOException::class)
    fun ouvrir() {
        serveur.reuseAddress = true
        serveur.bind(InetSocketAddress(port))
        envoi.scheduleWithFixedDelay({ diffuser(null, ::ligneEtat) }, 1500, 1500, TimeUnit.MILLISECONDS)
        thread(isDaemon = true) {
            try {
                while (true) accueillir(serveur.accept())
            } catch (_: IOException) {
                // scène fermée
            }
        }
    }

    private fun accueillir(s: Socket) {
        thread(isDaemon = true) {
            var lien: Lien? = null
            try {
                s.tcpNoDelay = true
                s.soTimeout = SILENCE_MAX_MS
                val lecture = s.getInputStream().bufferedReader()
                val premiere = lecture.readLine() ?: return@thread
                if (premiere == "PAQUET") {
                    preparerPaquet().ecrire(s.getOutputStream())
                    return@thread
                }
                if (!premiere.startsWith("R;")) return@thread
                val role = premiere.removePrefix("R;").takeIf { it in ROLES } ?: return@thread
                lien = Lien(Presence(numeros.incrementAndGet(), role), s)
                liens.add(lien)
                if (serveur.isClosed) return@thread
                signalerPresences()
                executer { diffuser(null, ::ligneEtat) }
                // Chaque musicien répond aux états : son silence signale une coupure.
                while (true) {
                    val ligne = lecture.readLine() ?: break
                    if (ligne.startsWith("A;")) surReponse(lien.qui.id, ligne.removePrefix("A;"))
                }
            } catch (_: IOException) {
            } finally {
                s.close()
                if (lien != null) {
                    liens.remove(lien)
                    signalerPresences()
                }
            }
        }
    }

    private fun signalerPresences() = surPresences(liens.map { it.qui })

    /** [role] null : tout le monde. */
    fun envoyer(s: Signal, role: String? = null) = executer {
        diffuser(role) { "S;${maintenant()};${s.changement};${s.battement};${s.mesure};${uneLigne(s.texte)}" }
    }

    private fun executer(tache: () -> Unit) {
        try {
            envoi.execute(tache)
        } catch (_: RejectedExecutionException) {
        }
    }

    private fun diffuser(role: String?, ligne: () -> String) {
        for (l in liens) {
            if (role != null && l.qui.role != role) continue
            try {
                l.socket.ecrire(ligne())
            } catch (_: IOException) {
                l.socket.close()
            }
        }
    }

    fun fermer() {
        serveur.close()
        envoi.shutdown()
        liens.forEach { it.socket.close() }
    }
}

/** Téléphone d'un musicien : se connecte, et se reconnecte seul après une coupure. */
class SceneMusicien(
    private val role: String,
    private val connecter: () -> Socket,
    private val surConnexion: (connecte: Boolean) -> Unit,
    private val surSignal: (Signal) -> Unit,
    private val surEtat: (EtatScene) -> Unit = {},
    private val surPaquet: (Paquet) -> Unit = {}
) {
    @Volatile private var actif = true
    @Volatile private var socket: Socket? = null
    @Volatile private var paquetRecu = 0L
    private val telechargement = AtomicBoolean()
    private val sortie = Executors.newSingleThreadExecutor()

    fun rejoindre() {
        thread(isDaemon = true) {
            while (actif) {
                try {
                    connecter().use { s ->
                        socket = s
                        if (!actif) return@use
                        s.tcpNoDelay = true
                        s.soTimeout = SILENCE_MAX_MS
                        ecrire("R;$role")
                        surConnexion(true)
                        val heure = HeureDuChef()
                        s.getInputStream().bufferedReader().forEachLine { recevoir(it, maintenant(), heure) }
                    }
                } catch (_: IOException) {
                }
                if (actif) {
                    surConnexion(false)
                    Thread.sleep(1000)
                }
            }
        }
    }

    private fun recevoir(ligne: String, recu: Long, heure: HeureDuChef) {
        val type = ligne.substringBefore(';')
        val m = ligne.split(";", limit = if (type == "E") 7 else 6)
        val envoye = m.getOrNull(1)?.toLongOrNull() ?: return
        fun nombre(i: Int) = m[i].toLongOrNull() ?: 0L
        fun mesure(i: Int) = if (m[i] == "3") 3 else 4
        heure.noter(envoye, recu)
        if (!actif) return
        if (type == "E" && m.size == 7) {
            ecrire("P")
            surEtat(EtatScene(nombre(2), heure.enLocal(nombre(3)), mesure(4), nombre(5), m[6]))
            if (nombre(5) != paquetRecu) telecharger(nombre(5))
        } else if (type == "S" && m.size == 6) {
            surSignal(Signal(m[5], heure.enLocal(nombre(2)), nombre(3), mesure(4)))
        }
    }

    /** Sur une connexion à part, pour ne jamais retarder un signal. */
    private fun telecharger(version: Long) {
        if (!telechargement.compareAndSet(false, true)) return
        thread(isDaemon = true) {
            try {
                val p = connecter().use { s ->
                    s.soTimeout = SILENCE_MAX_MS
                    s.ecrire("PAQUET")
                    Paquet.lire(s.getInputStream())
                }
                if (actif) {
                    surPaquet(p)
                    paquetRecu = version
                }
            } catch (_: IOException) {
                // le prochain état relancera la demande
            } finally {
                telechargement.set(false)
            }
        }
    }

    fun repondre(reponse: String) = ecrire("A;$reponse")

    private fun ecrire(ligne: String) {
        try {
            sortie.execute {
                try {
                    socket?.ecrire(ligne)
                } catch (_: IOException) {
                    socket?.close()
                }
            }
        } catch (_: RejectedExecutionException) {
        }
    }

    fun quitter() {
        actif = false
        sortie.shutdown()
        socket?.close()
    }
}
