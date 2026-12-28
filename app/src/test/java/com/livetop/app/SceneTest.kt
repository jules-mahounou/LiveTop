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
        val recus = List(2) { LinkedBlockingQueue<Signal>() }
        val musiciens = recus.map { file ->
            SceneMusicien({ Socket("127.0.0.1", port) }, {}, { file.add(it) }).apply { rejoindre() }
        }
        attendre(2)
        chef.envoyer(Signal(gamme(alteree("Si"))))
        chef.envoyer(Signal(BLOQUEZ))
        for (r in recus) {
            assertEquals("Gamme Si bémol", r.suivant()?.texte)
            assertEquals(BLOQUEZ, r.suivant()?.texte)
        }

        // La liaison tient au-delà du délai de silence, sans signal parasite.
        Thread.sleep(7000)
        chef.envoyer(Signal(NUANCE))
        for (r in recus) assertEquals(NUANCE, r.suivant()?.texte)

        // Le chef coupe puis revient : tout le monde se reconnecte seul.
        chef.fermer()
        attendre(0)
        nombres.clear()
        chef = SceneChef(port) { nombres.add(it) }.apply { ouvrir() }
        attendre(2)
        chef.envoyer(Signal(RELANCE))
        for (r in recus) assertEquals(RELANCE, r.suivant()?.texte)

        musiciens[0].quitter()
        attendre(1)
        musiciens[1].quitter()
        chef.fermer()
    }

    @Test
    fun leChangementTombeAuMemeMoment() {
        val port = ServerSocket(0).use { it.localPort }
        val arrivee = LinkedBlockingQueue<Int>()
        val recus = LinkedBlockingQueue<Signal>()
        val chef = SceneChef(port) { arrivee.add(it) }.apply { ouvrir() }
        val m = SceneMusicien({ Socket("127.0.0.1", port) }, {}, { recus.add(it) }).apply { rejoindre() }
        arrivee.suivant()
        val changement = maintenant() + 2000
        chef.envoyer(Signal(RELANCE, changement, 500))
        val s = recus.suivant()!!
        assertEquals(500L, s.battement)
        assertEquals(changement.toDouble(), s.changement.toDouble(), 100.0)
        m.quitter()
        chef.fermer()
    }

    @Test
    fun heureDuChefIgnoreLesRetards() {
        val h = HeureDuChef()
        h.noter(1000, 51_005)
        h.noter(2000, 52_300)
        assertEquals(53_005L, h.enLocal(3000))
    }

    @Test
    fun tempoTapeEtCompteARebours() {
        val t = TempoTape()
        assertEquals(null, t.taper(0))
        assertEquals(null, t.taper(610))
        assertEquals(null, t.taper(1190))
        assertEquals(600L, t.taper(1800))
        assertEquals(100, bpm(600))
        assertEquals(null, t.taper(9000))
        // Tempo lent : le 1 suivant. Tempo rapide : une mesure de plus pour laisser parler.
        assertEquals(4000L, instantDuChangement(0, 450, 1000, "Gamme Fa"))
        assertEquals(4000L, instantDuChangement(0, 450, 500, "Gamme Fa"))
        assertEquals(2400L, instantDuChangement(0, 0, 600, RELANCE))
    }

    @Test
    fun leSilenceDuDebutEstCoupe() {
        val pcm = ShortArray(22050) { if (it < 11025) 0 else 8000 }
        val coupe = rogner(wav(pcm, 22050))!!
        val attendu = 44 + 2 * (11025 + 22050 / 200)
        assertEquals(attendu, coupe.size)
        assertEquals(null, rogner(ByteArray(10)))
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
