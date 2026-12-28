package com.livetop.app

import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class SceneTest {
    private fun <T> LinkedBlockingQueue<T>.suivant(): T? = poll(8, TimeUnit.SECONDS)

    @Test
    fun deuxMusiciensRecoiventPuisSeReconnectent() {
        val port = ServerSocket(0).use { it.localPort }
        val nombres = LinkedBlockingQueue<Int>()
        fun attendre(n: Int) { while (true) if ((nombres.suivant() ?: error("jamais $n")) == n) return }

        var chef = SceneChef(port) { nombres.add(it) }.apply { ouvrir() }
        val recus = List(2) { LinkedBlockingQueue<String>() }
        val musiciens = recus.map { file ->
            SceneMusicien({ Socket("127.0.0.1", port) }, {}, { file.add(it) }).apply { rejoindre() }
        }
        attendre(2)
        chef.envoyer(gamme(alteree("Si")))
        chef.envoyer(BLOQUEZ)
        for (r in recus) {
            assertEquals("Gamme Si bémol", r.suivant())
            assertEquals(BLOQUEZ, r.suivant())
        }

        // La liaison tient au-delà du délai de silence, sans signal parasite.
        Thread.sleep(7000)
        chef.envoyer(NUANCE)
        for (r in recus) assertEquals(NUANCE, r.suivant())

        // Le chef coupe puis revient : tout le monde se reconnecte seul.
        chef.fermer()
        attendre(0)
        nombres.clear()
        chef = SceneChef(port) { nombres.add(it) }.apply { ouvrir() }
        attendre(2)
        chef.envoyer(RELANCE)
        for (r in recus) assertEquals(RELANCE, r.suivant())

        musiciens[0].quitter()
        attendre(1)
        musiciens[1].quitter()
        chef.fermer()
    }

    @Test
    fun affichageDesAlterations() {
        assertEquals("Gamme Si♭", afficher(gamme(alteree("Si"))))
        assertEquals(
            listOf("Do♯", "Ré♯", "Mi♭", "Fa♯", "Sol♯", "La♭", "Si♭"),
            LIGNES_NOTES.flatten().map { afficher(alteree(it)) }
        )
    }
}
