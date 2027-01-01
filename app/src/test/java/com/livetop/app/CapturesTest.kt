package com.livetop.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Test
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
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

    private val chant = """
        Intro
        C   G   Am   F
        Couplet 1
        C            G/B
        Le jour se lève sur la ville
        Am          F
        Et la musique nous réveille
        Refrain
        [C]Chantons en[G]semble, [Am7]frères et [Fmaj7]sœurs
        [C]Que la joie [G]monte de nos [C]cœurs
        Couplet 2
        C            G
        La route est longue et belle
    """.trimIndent()
    private val morceaux = listOf(Morceau("Louange du matin", "Fa", 96, audio = "x", demiTons = -2, reperes = listOf(Repere("Intro", 0), Repere("Couplet", 14_000), Repere("Refrain", 46_000), Repere("Couplet", 78_000)), paroles = chant, gammeTexte = "Do", piste = "p"), Morceau("Valse du port", "Si bémol", 140, 3), Morceau("Final"))
    private val vue = VueChef(
        roles = listOf(EtatRole("Basse", 1, REP_OK), EtatRole("Chant", 2, REP_ENTENDS_PAS), EtatRole("Batterie", 1, null)),
        cible = "Basse", signal = gamme("Si bémol"), tempo = "96 BPM", morceau = morceaux[0], suivant = morceaux[1],
        mots = listOf("On rallonge", "Dernier tour", "Regardez-moi")
    )
    private val actions = object : ActionsChef {}

    private fun musicien(nom: String, signal: String, connecte: Boolean = true, numero: Int = 0, decompte: String = "", reponse: String? = null, vue: ReglageVue = ReglageVue(), attente: Boolean = false) =
        capturer(nom) {
            EcranMusicien(connecte, "Basse", signal, numero, decompte, EtatScene(morceau = morceaux[0].affichage), morceaux[0], attente, vue, {}, reponse, {}, {}, {})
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
    private val actionsMorceau = object : ActionsMorceau {}
    @Test fun morceau() = capturer("17-morceau") {
        PanneauMorceau(VueEcoute(morceaux[0], pret = true, vitesse = 0.75f, duree = 245_000), { 46_000 }, actionsMorceau)
    }
    @Test fun morceauSansAudio() = capturer("18-morceau-sans-audio") { PanneauMorceau(VueEcoute(morceaux[1]), { 0 }, actionsMorceau) }
    private val accords = ReglageVue(Affichage.ACCORDS)
    @Test fun musicienAccords() = musicien("20-musicien-accords", "", vue = accords)
    @Test fun musicienParoles() = musicien("21-musicien-paroles", "", vue = ReglageVue(Affichage.PAROLES, taille = 26))
    @Test fun musicienSignalSurParoles() = musicien("22-signal-sur-paroles", BLOQUEZ, vue = accords, numero = 1)
    @Test fun chefAccords() = capturer("23-chef-accords") { EcranChef(vue.copy(vue = accords, signal = ""), actions) }
    @Test fun saisie() = capturer("24-saisie-paroles") { PanneauParoles(morceaux[0], {}, {}) }
    @Test fun qr() = capturer("25-qr") { ImageQr(Wifi("LiveTop scène", "motdepasse;1").enQr, androidx.compose.ui.Modifier.size(240.dp)) }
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
        val fusion = Carnet(listOf("A"), listOf(Morceau("final", "Ré"))).completer(c)
        assertEquals(listOf("final", "Louange du matin", "Valse du port"), fusion.morceaux.map { it.titre })
        assertEquals("Ré", fusion.morceaux[0].gamme)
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
