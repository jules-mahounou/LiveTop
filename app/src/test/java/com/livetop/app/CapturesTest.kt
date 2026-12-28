package com.livetop.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.github.takahirom.roborazzi.captureRoboImage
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

    private fun musicien(nom: String, signal: String, connecte: Boolean = true, decompte: String = "") =
        capturer(nom) { EcranMusicien(connecte, signal, 0, decompte) {} }

    @Test fun chargement() = capturer("0-chargement") { Chargement(0.64f, gamme("Fa")) {} }
    @Test fun accueil() = capturer("1-accueil") { Accueil("", {}, {}) }
    @Test fun chef() = capturer("2-chef") { EcranChef(3, gamme("Si bémol"), 0, "", false, "Tempo : 96", true, { _, _ -> }, {}, {}, {}, {}) }
    @Test fun chefBloque() = capturer("3-chef-bloque") { EcranChef(3, BLOQUEZ, 0, "", true, "Tempo : tape 4×", false, { _, _ -> }, {}, {}, {}, {}) }
    @Test fun note() = musicien("4-note", "Fa dièse")
    @Test fun gammeSib() = musicien("5-gamme", gamme("Si bémol"))
    @Test fun nuance() = musicien("6-nuance", NUANCE)
    @Test fun bloquez() = musicien("7-bloquez", BLOQUEZ)
    @Test fun relance() = musicien("8-relance", RELANCE)
    @Test fun recherche() = musicien("9-recherche", "", connecte = false)
    @Test fun decompte() = musicien("10-decompte", gamme("Fa"), decompte = "3")
}
