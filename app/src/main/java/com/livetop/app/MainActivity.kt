package com.livetop.app

import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

private enum class Ecran { ACCUEIL, CHEF, MUSICIEN }

class MainActivity : ComponentActivity() {
    private var chef: SceneChef? = null
    private var musicien: SceneMusicien? = null
    private var tts: TextToSpeech? = null

    private var ecran by mutableStateOf(Ecran.ACCUEIL)
    private var signal by mutableStateOf("")
    private var erreur by mutableStateOf("")
    private var voixAbsente by mutableStateOf(false)
    private var numero by mutableIntStateOf(0)
    private var nombre by mutableIntStateOf(0)
    private var connecte by mutableStateOf(false)
    private var bloque by mutableStateOf(false)
    private var demandeQuitter by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        tts = TextToSpeech(this) { etat ->
            runOnUiThread {
                val langue = if (etat == TextToSpeech.SUCCESS) tts?.setLanguage(Locale.FRENCH) else null
                voixAbsente = langue == null || langue < 0
            }
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = teintes(Famille.REPOS).vive, background = Nuit, surface = Nuit)) {
                Surface(Modifier.fillMaxSize()) {
                    when (ecran) {
                        Ecran.ACCUEIL -> Accueil(avis(), ::creerScene, ::rejoindre)
                        Ecran.CHEF -> EcranChef(
                            nombre, signal, numero, bloque,
                            envoyer = ::envoyer,
                            basculerBlocage = {
                                envoyer(if (bloque) RELANCE else BLOQUEZ)
                                bloque = !bloque
                            },
                            quitter = { demandeQuitter = true }
                        )
                        Ecran.MUSICIEN -> EcranMusicien(connecte, signal, numero) { demandeQuitter = true }
                    }
                    BackHandler(enabled = ecran != Ecran.ACCUEIL) { demandeQuitter = true }
                    if (demandeQuitter) ConfirmerQuitter()
                }
            }
        }
    }

    override fun onDestroy() {
        quitter()
        tts?.shutdown()
        super.onDestroy()
    }

    // ---------- Actions ----------

    private fun creerScene() {
        val scene = SceneChef { n -> runOnUiThread { nombre = n } }
        try {
            scene.ouvrir()
        } catch (_: IOException) {
            scene.fermer()
            erreur = "Impossible de créer la scène. Ferme l'app et réessaie."
            return
        }
        preparer()
        chef = scene
        ecran = Ecran.CHEF
    }

    private fun rejoindre() {
        preparer()
        musicien = SceneMusicien(
            connecter = ::connecterAuChef,
            surEtat = { ok -> runOnUiThread { connecte = ok } },
            surSignal = { s -> runOnUiThread { if (ecran == Ecran.MUSICIEN) annoncer(s) } }
        ).also { it.rejoindre() }
        ecran = Ecran.MUSICIEN
    }

    private fun avis() = when {
        erreur.isNotEmpty() -> erreur
        voixAbsente -> "Voix française absente : installe-la dans les réglages de synthèse vocale du téléphone."
        else -> ""
    }

    private fun preparer() {
        signal = ""
        numero = 0
        erreur = ""
        nombre = 0
        connecte = false
        bloque = false
    }

    private fun quitter() {
        chef?.fermer()
        chef = null
        musicien?.quitter()
        musicien = null
        tts?.stop()
        demandeQuitter = false
        ecran = Ecran.ACCUEIL
    }

    private fun envoyer(s: String) {
        chef?.envoyer(s)
        annoncer(s)
    }

    private fun annoncer(s: String) {
        signal = s
        numero++
        tts?.speak(s, TextToSpeech.QUEUE_FLUSH, null, s)
    }

    /**
     * Le chef partage sa connexion : il est la passerelle du Wi-Fi. On passe par le réseau
     * Wi-Fi explicitement, sinon Android peut préférer les données mobiles.
     */
    @Suppress("DEPRECATION")
    private fun connecterAuChef(): Socket {
        val cm = getSystemService(ConnectivityManager::class.java)
        val wifi = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: throw IOException("Pas de Wi-Fi")
        val adresse = cm.getLinkProperties(wifi)?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway
            ?: throw IOException("Chef introuvable")
        val s = wifi.socketFactory.createSocket()
        try {
            s.connect(InetSocketAddress(adresse, PORT), 3000)
        } catch (e: IOException) {
            s.close()
            throw e
        }
        return s
    }

    @Composable
    private fun ConfirmerQuitter() = AlertDialog(
        onDismissRequest = { demandeQuitter = false },
        title = { Text("Quitter la scène ?") },
        text = { if (ecran == Ecran.CHEF) Text("Tous les musiciens seront déconnectés.") },
        confirmButton = { TextButton({ quitter() }) { Text("Quitter") } },
        dismissButton = { TextButton({ demandeQuitter = false }) { Text("Rester") } }
    )
}
