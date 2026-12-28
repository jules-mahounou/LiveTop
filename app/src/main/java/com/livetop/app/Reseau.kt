package com.livetop.app

import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

const val PORT = 5050
private const val PING = "."
private const val SILENCE_MAX_MS = 6000

private fun Socket.ecrire(ligne: String) {
    getOutputStream().write("$ligne\n".toByteArray())
}

/** Téléphone du chef : accepte les musiciens et leur envoie les signaux. */
class SceneChef(private val port: Int = PORT, private val surNombre: (Int) -> Unit) {
    private val musiciens = CopyOnWriteArrayList<Socket>()
    private val envoi = Executors.newSingleThreadScheduledExecutor()
    private val serveur = ServerSocket()

    @Throws(IOException::class)
    fun ouvrir() {
        serveur.reuseAddress = true
        serveur.bind(InetSocketAddress(port))
        envoi.scheduleWithFixedDelay({ diffuser(PING) }, 1500, 1500, TimeUnit.MILLISECONDS)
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
            try {
                s.tcpNoDelay = true
                s.soTimeout = SILENCE_MAX_MS
                musiciens.add(s)
                surNombre(musiciens.size)
                // Chaque musicien répond aux pings : son silence signale une coupure.
                while (s.getInputStream().read() != -1) Unit
            } catch (_: IOException) {
            } finally {
                s.close()
                musiciens.remove(s)
                surNombre(musiciens.size)
            }
        }
        if (serveur.isClosed) s.close()
    }

    fun envoyer(signal: String) {
        try {
            envoi.execute { diffuser(signal) }
        } catch (_: RejectedExecutionException) {
        }
    }

    private fun diffuser(ligne: String) {
        for (s in musiciens) {
            try {
                s.ecrire(ligne)
            } catch (_: IOException) {
                s.close()
            }
        }
    }

    fun fermer() {
        serveur.close()
        envoi.shutdown()
        musiciens.forEach { it.close() }
    }
}

/** Téléphone d'un musicien : se connecte, et se reconnecte seul après une coupure. */
class SceneMusicien(
    private val connecter: () -> Socket,
    private val surEtat: (connecte: Boolean) -> Unit,
    private val surSignal: (String) -> Unit
) {
    @Volatile private var actif = true
    @Volatile private var socket: Socket? = null

    fun rejoindre() {
        thread(isDaemon = true) {
            while (actif) {
                try {
                    connecter().use { s ->
                        socket = s
                        if (!actif) return@use
                        s.tcpNoDelay = true
                        s.soTimeout = SILENCE_MAX_MS
                        surEtat(true)
                        s.getInputStream().bufferedReader().forEachLine {
                            if (it == PING) s.ecrire(PING) else if (actif) surSignal(it)
                        }
                    }
                } catch (_: IOException) {
                }
                if (actif) {
                    surEtat(false)
                    Thread.sleep(1000)
                }
            }
        }
    }

    fun quitter() {
        actif = false
        socket?.close()
    }
}
