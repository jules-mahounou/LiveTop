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
            CompositionLocalProvider(LocalTempsFige provides 3f, content = contenu)
        }

    private val morceaux = listOf(Morceau("Louange du matin", "Fa", 96), Morceau("Valse du port", "Si bémol", 140, 3), Morceau("Final"))
    private val vue = VueChef(
        roles = listOf(EtatRole("Basse", 1, REP_OK), EtatRole("Chant", 2, REP_ENTENDS_PAS), EtatRole("Batterie", 1, null)),
        cible = "Basse", signal = gamme("Si bémol"), tempo = "♩ 96", morceau = morceaux[0], suivant = morceaux[1],
        mots = listOf("On rallonge", "Dernier tour", "Regardez-moi")
    )
    private val actions = object : ActionsChef {}

    private fun musicien(nom: String, signal: String, connecte: Boolean = true, decompte: String = "", reponse: String? = null) =
        capturer(nom) {
            EcranMusicien(connecte, "Basse", signal, 0, decompte, EtatScene(morceau = "Louange du matin  ·  Fa"), reponse, {}, {}, {})
        }

    @Test fun chargement() = capturer("00-chargement") { Chargement(0.64f, gamme("Fa")) {} }
    @Test fun accueil() = capturer("01-accueil") { Accueil("", {}, {}, {}) }
    @Test fun role() = capturer("02-role") { ChoixRole("Basse", {}, {}) }
    @Test fun chefNotes() = capturer("03-chef-notes") { EcranChef(vue, actions) }
    @Test fun chefStructure() = capturer("04-chef-structure") { EcranChef(vue.copy(signal = BLOQUEZ, bloque = true), actions, 1) }
    @Test fun chefMots() = capturer("05-chef-mots") { EcranChef(vue.copy(signal = "On rallonge", destinataire = "Basse"), actions, 2) }
    @Test fun chefVide() = capturer("06-chef-vide") { EcranChef(VueChef(tempo = "Tempo ×4"), actions) }
    @Test fun gammeSib() = musicien("07-gamme", gamme("Si bémol"), reponse = REP_OK)
    @Test fun solo() = musicien("08-solo", soloDe("Percussions"))
    @Test fun decompte() = musicien("09-decompte", "Refrain", decompte = "3")
    @Test fun bloquez() = musicien("10-bloquez", BLOQUEZ)
    @Test fun relance() = musicien("11-relance", RELANCE)
    @Test fun recherche() = musicien("12-recherche", "", connecte = false)
    @Test fun liste() = capturer("13-morceaux") { PanneauMorceaux(morceaux, morceaux[0], true, {}, {}, {}) }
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
