package com.livetop.app

import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SceneTest {
    private fun <T> LinkedBlockingQueue<T>.suivant(): T = poll(8, TimeUnit.SECONDS) ?: error("rien reçu")
    private fun <T> LinkedBlockingQueue<T>.jusqua(ok: (T) -> Boolean): T {
        while (true) suivant().let { if (ok(it)) return it }
    }

    private val port = ServerSocket(0).use { it.localPort }
    private val presences = LinkedBlockingQueue<List<Presence>>()
    private val reponses = LinkedBlockingQueue<Pair<Int, String>>()

    private inner class Tel(role: String) {
        val signaux = LinkedBlockingQueue<Signal>()
        val etats = LinkedBlockingQueue<EtatScene>()
        val paquets = LinkedBlockingQueue<Paquet>()
        val scene = SceneMusicien(
            role, { Socket("127.0.0.1", port) }, {}, { signaux.add(it) }, { etats.add(it) }, { paquets.add(it) }
        ).apply { rejoindre() }
    }

    private fun chef(paquet: Paquet = Paquet("", emptyMap())) =
        SceneChef(port, { presences.add(it) }, { id, r -> reponses.add(id to r) }, { paquet }).apply { ouvrir() }

    @Test
    fun lesMusiciensRecoiventPuisSeReconnectent() {
        var chef = chef()
        val tels = listOf(Tel("Basse"), Tel("Chant"))
        presences.jusqua { it.size == 2 }
        chef.envoyer(Signal(gamme(alteree("Si"))))
        chef.envoyer(Signal(BLOQUEZ))
        for (t in tels) {
            assertEquals("Gamme Si bémol", t.signaux.suivant().texte)
            assertEquals(BLOQUEZ, t.signaux.suivant().texte)
        }
        // La liaison tient au-delà du délai de silence.
        Thread.sleep(7000)
        chef.envoyer(Signal(NUANCE))
        for (t in tels) assertEquals(NUANCE, t.signaux.suivant().texte)
        // Le chef disparaît, un autre reprend la scène : tout le monde revient seul.
        chef.fermer()
        presences.jusqua { it.isEmpty() }
        chef = chef()
        presences.jusqua { it.size == 2 }
        chef.envoyer(Signal(RELANCE))
        for (t in tels) assertEquals(RELANCE, t.signaux.suivant().texte)
        tels[0].scene.quitter()
        assertEquals("Chant", presences.jusqua { it.size == 1 }.single().role)
        tels[1].scene.quitter()
        chef.fermer()
    }

    @Test
    fun viserUnRoleEtRecevoirSaReponse() {
        val chef = chef()
        val basse = Tel("Basse")
        val chant = Tel("Chant")
        val tous = presences.jusqua { it.size == 2 }
        chef.envoyer(Signal("Mot ; avec ; points"), "Basse")
        chef.envoyer(Signal("Fin"))
        assertEquals("Mot ; avec ; points", basse.signaux.suivant().texte)
        assertEquals("Fin", basse.signaux.suivant().texte)
        assertEquals("Fin", chant.signaux.suivant().texte)
        basse.scene.repondre(REP_PROBLEME)
        assertEquals(tous.first { it.role == "Basse" }.id to REP_PROBLEME, reponses.suivant())
        basse.scene.quitter()
        chant.scene.quitter()
        chef.fermer()
    }

    @Test
    fun etatEtPaquetArriventSurChaqueTelephone() {
        val son = ByteArray(200_000) { it.toByte() }
        val chef = chef(Paquet("{carnet}", mapOf("Refrain" to son)))
        val t = Tel("Clavier")
        presences.jusqua { it.size == 1 }
        val phase = maintenant()
        chef.etat = EtatScene(500, phase, 3, 42, "Titre; Fa")
        val e = t.etats.jusqua { it.paquet == 42L }
        assertEquals("Titre; Fa", e.morceau)
        assertEquals(3, e.mesure)
        assertEquals(phase.toDouble(), e.phase.toDouble(), 100.0)
        val p = t.paquets.suivant()
        assertEquals("{carnet}", p.carnet)
        assertArrayEquals(son, p.voix["Refrain"])
        t.scene.quitter()
        chef.fermer()
    }

    @Test
    fun leChangementTombeAuMemeMoment() {
        val chef = chef()
        val t = Tel("Batterie")
        presences.jusqua { it.size == 1 }
        val changement = maintenant() + 2000
        chef.envoyer(Signal(RELANCE, changement, 500, 3))
        val s = t.signaux.suivant()
        assertEquals(500L, s.battement)
        assertEquals(3, s.mesure)
        assertEquals(changement.toDouble(), s.changement.toDouble(), 100.0)
        t.scene.quitter()
        chef.fermer()
    }

    @Test
    fun heureDuChefIgnoreLesRetards() {
        val h = HeureDuChef()
        h.noter(1000, 51_005)
        h.noter(2000, 52_300)
        assertEquals(53_005L, h.enLocal(3000))
        assertEquals(0L, h.enLocal(0))
    }

    @Test
    fun tempoTapeEtCompteARebours() {
        val t = TempoTape()
        assertNull(t.taper(0))
        assertNull(t.taper(610))
        assertNull(t.taper(1190))
        assertEquals(600L, t.taper(1800))
        assertEquals(0L, t.dernierUn(600, 4))
        assertEquals(1800L, t.dernierUn(600, 3))
        assertEquals(100, bpm(600))
        assertNull(t.taper(9000))
        assertEquals(4000L, instantDuChangement(0, 450, 1000, "Gamme Fa"))
        assertEquals(4000L, instantDuChangement(0, 450, 500, "Gamme Fa"))
        assertEquals(2400L, instantDuChangement(0, 0, 600, RELANCE))
        assertEquals(3000L, instantDuChangement(0, 0, 1000, "Refrain", 3))
    }

    @Test
    fun leSilenceEstCoupe() {
        val f = 22050
        val pcm = ShortArray(f) { if (it < f / 2) 0 else 8000 }
        assertEquals(44 + 2 * (f / 2 + f / 200), rogner(wav(pcm, f))!!.size)
        assertNull(rogner(ByteArray(10)))
        val prise = ShortArray(3 * f) { if (it in f until 2 * f) 3000 else 20 }
        val propre = nettoyerPrise(prise, f)!!
        assertEquals((44 + 2 * f).toDouble(), propre.size.toDouble(), 0.12 * 2 * f)
        assertNull(nettoyerPrise(ShortArray(f) { 50 }, f))
        assertNull(nettoyerPrise(ShortArray(0), f))
    }

    @Test
    fun motsEtFamilles() {
        assertEquals("Gamme Si♭", afficher(gamme(alteree("Si"))))
        assertEquals(
            listOf("Do♯", "Ré♯", "Mi♭", "Fa♯", "Sol♯", "La♭", "Si♭"),
            LIGNES_NOTES.flatten().map { afficher(alteree(it)) }
        )
        assertEquals(Famille.STRUCTURE, famille(soloDe("Guitare")))
        assertEquals(Famille.MOT, famille("On rallonge"))
        assertEquals(MOTS_DE_BASE.size, MOTS_DE_BASE.toSet().size)
    }

    @Test
    fun accordsTransposes() {
        assertEquals("Fa", transposerAccord("C", 5, false))
        assertEquals("F/A", transposerAccord("C/E", 5, true))
        assertEquals("Solm7", transposerAccord("Lam7", -2, false))
        assertEquals("Si♭maj7", transposerAccord("Bbmaj7", 0, false))
        assertEquals("Sol♯", transposerAccord("G#", 0, false))
        assertEquals("Bonjour", transposerAccord("Bonjour", 3, false))
    }

    @Test
    fun parolesLues() {
        val l = lireParoles("[Refrain]\nDo      Sol7\nChantez tous\n[C]Al[G]lons\nLa la la\nAm | F\n{soc}")
        assertEquals("Refrain", l[0].partie)
        assertEquals(LigneTexte("Chantez tous", listOf(0 to "Do", 8 to "Sol7")), l[1])
        assertEquals(LigneTexte("Allons", listOf(0 to "C", 2 to "G")), l[2])
        assertEquals(LigneTexte("La la la"), l[3])
        assertEquals(listOf(0 to "Am", 5 to "F"), l[4].accords)
        assertEquals("Refrain", l[5].partie)
        assertEquals(listOf(listOf(Syllabe("C", "Al", true), Syllabe("G", "lons"))), l[2].mots())
        assertEquals("Do", gammeDevinee("[C]Salut"))
        assertEquals("Si bémol", gammeDevinee("Bb  F\nSalut à tous"))
        assertEquals("", gammeDevinee("Sans accords"))
    }

    @Test
    fun qrCodeDuWifi() {
        assertEquals("WIFI:T:WPA;S:Mon\\;tel;P:a\\:b\\\\cdefg;;", Wifi("Mon;tel", "a:b\\cdefg").enQr)
        assertEquals("WIFI:T:nopass;S:Libre;;", Wifi("Libre", "").enQr)
    }
}
