package com.livetop.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class CapturesTest {
    private fun capturer(nom: String, contenu: @Composable () -> Unit) =
        captureRoboImage("build/captures/$nom.png") {
            CompositionLocalProvider(LocalTempsFige provides 3f) {
                androidx.compose.material3.MaterialTheme(androidx.compose.material3.darkColorScheme(primary = Bleu, onPrimary = androidx.compose.ui.graphics.Color.White), content = contenu)
            }
        }

    private val morceaux = listOf(Morceau("Louange du matin", "Fa", 96, audio = "x", demiTons = -2, reperes = listOf(Repere("Intro", 0), Repere("Couplet", 14_000), Repere("Refrain", 46_000), Repere("Couplet", 78_000))), Morceau("Valse du port", "Si bémol", 140, 3), Morceau("Final"))
    private val vue = VueChef(
        roles = listOf(EtatRole("Basse", 1, REP_OK), EtatRole("Chant", 2, REP_ENTENDS_PAS), EtatRole("Batterie", 1, null)),
        cible = "Basse", signal = gamme("Si bémol"), tempo = "96 BPM", morceau = morceaux[0], suivant = morceaux[1],
        mots = listOf("On rallonge", "Dernier tour", "Regardez-moi")
    )
    private val actions = object : ActionsChef {}

    private fun musicien(nom: String, signal: String, connecte: Boolean = true, decompte: String = "", reponse: String? = null) =
        capturer(nom) {
            EcranMusicien(connecte, "Basse", signal, 0, decompte, EtatScene(morceau = morceaux[0].affichage), morceaux[0].structure, reponse, {}, {}, {})
        }

    @Test fun chargement() = capturer("00-chargement") { Chargement(0.64f, gamme("Fa")) {} }
    @Test fun accueil() = capturer("01-accueil") { Accueil("", {}, {}, {}) }
    @Test fun role() = capturer("02-role") { ChoixRole("Basse", {}, {}) }
    @Test fun chefNotes() = capturer("03-chef-notes") { EcranChef(vue, actions) }
    @Test fun chefStructure() = capturer("04-chef-structure") { EcranChef(vue.copy(signal = BLOQUEZ, bloque = true), actions, 1) }
    @Test fun chefMots() = capturer("05-chef-mots") { EcranChef(vue.copy(signal = "On rallonge", destinataire = "Basse"), actions, 2) }
    @Test fun chefVide() = capturer("06-chef-vide") { EcranChef(VueChef(tempo = "Tempo"), actions) }
    @Test fun gammeSib() = musicien("07-gamme", gamme("Si bémol"), reponse = REP_OK)
    @Test fun solo() = musicien("08-solo", soloDe("Percussions"))
    @Test fun decompte() = musicien("09-decompte", "Refrain", decompte = "3")
    @Test fun bloquez() = musicien("10-bloquez", BLOQUEZ)
    @Test fun relance() = musicien("11-relance", RELANCE)
    @Test fun recherche() = musicien("12-recherche", "", connecte = false)
    @Test fun liste() = capturer("13-morceaux") { PanneauMorceaux(morceaux, morceaux[0], true, {}, {}, {}, {}) }
    @Test fun voixDefilee() = capturer("19-voix-defilee") {
        PanneauVoix(MOTS_DE_BASE, setOf(NUANCE), null, "", {}, {}, {}, {}, {}, androidx.compose.foundation.lazy.LazyListState(9, 60))
    }
    @Test fun listePreparation() = capturer("16-morceaux-preparation") { PanneauMorceaux(morceaux, null, false, {}, {}, {}, {}) }
    @Test fun ecoute() = capturer("17-ecoute") {
        PanneauEcoute(VueEcoute(morceaux[0], pret = true, vitesse = 0.75f, duree = 245_000), { 46_000 }, {}, {}, {}, {}, {}, {}, {})
    }
    @Test fun ecouteVide() = capturer("18-ecoute-vide") {
        PanneauEcoute(VueEcoute(morceaux[1]), { 0 }, {}, {}, {}, {}, {}, {}, {})
    }
    @Test fun reglages() = capturer("14-reglages") {
        PanneauReglages(true, false, mapOf(ActionPedale.BLOQUER to 93), ActionPedale.FORT, {}, {}, {}, {}, {}, {})
    }
    @Test fun voix() = capturer("15-voix") {
        PanneauVoix(MOTS_DE_BASE, setOf(NUANCE), PLUS_FORT, "", {}, {}, {}, {}, {})
    }

    @Test
    fun carnetAllerRetour() {
        val c = Carnet(listOf("On \"rallonge\" ; vite"), morceaux)
        assertEquals(c, Carnet.lire(c.enJson()))
        assertEquals(Carnet(), Carnet.lire("n'importe quoi"))
        assertEquals("", c.sansAudio().morceaux[0].audio)
        assertEquals("Intro › Couplet › Refrain › Couplet", c.sansAudio().morceaux[0].structure)
        assertEquals("Mi bémol", transposer("Fa", -2))
        assertEquals("Do", transposer("Si", 1))
        assertEquals("Mi", transposer("Ré dièse", 1))
        assertEquals("", transposer("", 3))
        assertEquals("Valse du port, en Si bémol", morceaux[1].annonce)
    }

    @Test
    fun lAppDemarreEtOuvreUneScene() {
        val c = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
        c.get().setTheme(R.style.Theme_LiveTop)
        c.create().start()
        c.stop().destroy()
    }
}
