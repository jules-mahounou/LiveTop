package com.livetop.app

import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket

private enum class Ecran { ACCUEIL, CHEF, MUSICIEN }

class MainActivity : ComponentActivity() {
    private var chef: SceneChef? = null
    private var musicien: SceneMusicien? = null
    private var verrouWifi: WifiManager.WifiLock? = null
    private lateinit var voix: Voix
    private val minuteur = Handler(Looper.getMainLooper())
    private val tempoTape = TempoTape()
    private val reglages by lazy { getSharedPreferences("reglages", MODE_PRIVATE) }

    private var ecran by mutableStateOf(Ecran.ACCUEIL)
    private var signal by mutableStateOf("")
    private var decompte by mutableStateOf("")
    private var erreur by mutableStateOf("")
    private var chargement by mutableStateOf(false)
    private var progres by mutableFloatStateOf(0f)
    private var motPret by mutableStateOf("")
    private var voixAbsente by mutableStateOf(false)
    private var numero by mutableIntStateOf(0)
    private var nombre by mutableIntStateOf(0)
    private var connecte by mutableStateOf(false)
    private var bloque by mutableStateOf(false)
    private var battement by mutableLongStateOf(0L)
    private var frappes by mutableIntStateOf(0)
    private var maVoix by mutableStateOf(true)
    private var demandeQuitter by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        maVoix = reglages.getBoolean("maVoix", true)
        voix = Voix(
            this,
            surPret = { ok ->
                voixAbsente = !ok
                if (!ok) chargement = false
            },
            surProgres = { faits, total, mot ->
                progres = faits.toFloat() / total
                motPret = mot
            }
        )
        chargement = !voix.complet
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = teintes(Famille.REPOS).vive, background = Nuit, surface = Nuit)) {
                Surface(Modifier.fillMaxSize()) {
                    when (ecran) {
                        Ecran.ACCUEIL -> Crossfade(chargement, animationSpec = tween(500), label = "accueil") { enCours ->
                            if (enCours) Chargement(progres, motPret) { chargement = false }
                            else Accueil(avis(), ::creerScene, ::rejoindre)
                        }
                        Ecran.CHEF -> EcranChef(
                            nombre, signal, numero, decompte, bloque, texteTempo(), maVoix,
                            envoyer = ::envoyer,
                            taperTempo = ::taperTempo,
                            effacerTempo = ::effacerTempo,
                            basculerVoix = ::basculerVoix,
                            quitter = { demandeQuitter = true }
                        )
                        Ecran.MUSICIEN -> EcranMusicien(connecte, signal, numero, decompte) { demandeQuitter = true }
                    }
                    if (chargement) LaunchedEffect(progres) {
                        // Fini : on laisse voir le 100 %. Bloqué : on n'enferme personne ici.
                        delay(if (progres >= 1f) 700L else 10_000L)
                        chargement = false
                    }
                    BackHandler(enabled = ecran != Ecran.ACCUEIL) { demandeQuitter = true }
                    if (demandeQuitter) ConfirmerQuitter()
                }
            }
        }
    }

    override fun onDestroy() {
        quitter()
        voix.fermer()
        super.onDestroy()
    }

    // ---------- Scène ----------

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

    @Suppress("DEPRECATION")
    private fun preparer() {
        signal = ""
        decompte = ""
        numero = 0
        erreur = ""
        nombre = 0
        connecte = false
        bloque = false
        effacerTempo()
        // Sans ce verrou, l'économie d'énergie du Wi-Fi peut retarder les signaux.
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        verrouWifi = applicationContext.getSystemService(WifiManager::class.java)
            ?.createWifiLock(mode, "LiveTop:scene")?.apply { acquire() }
    }

    private fun quitter() {
        minuteur.removeCallbacksAndMessages(null)
        chef?.fermer()
        chef = null
        musicien?.quitter()
        musicien = null
        verrouWifi?.let { if (it.isHeld) it.release() }
        verrouWifi = null
        voix.taire()
        demandeQuitter = false
        ecran = Ecran.ACCUEIL
    }

    // ---------- Signaux ----------

    private fun envoyer(texte: String, appui: Long) {
        val s = if (battement > 0 && seCompte(texte))
            Signal(texte, instantDuChangement(appui, maintenant(), battement, texte), battement)
        else Signal(texte)
        chef?.envoyer(s)
        if (texte == BLOQUEZ) bloque = true
        if (texte == RELANCE) bloque = false
        annoncer(s)
    }

    private val muet get() = ecran == Ecran.CHEF && !maVoix

    private fun annoncer(s: Signal) {
        // Une nuance ou une note pendant un compte à rebours ne l'annule pas ; un blocage, si.
        if (s.changement > 0 || s.texte == BLOQUEZ) {
            minuteur.removeCallbacksAndMessages(null)
            decompte = ""
        }
        signal = s.texte
        numero++
        if (muet) vibrer(60) else voix.dire(s.texte)
        if (s.changement == 0L) return
        for (temps in listOf(3, 4)) {
            val instant = s.changement - (5 - temps) * s.battement
            if (instant < maintenant() - 50) continue
            minuteur.postAtTime({
                signal = s.texte
                decompte = "$temps"
                numero++
                if (muet) vibrer(30) else voix.compter(temps)
            }, instant)
        }
        minuteur.postAtTime({
            signal = s.texte
            decompte = ""
            numero++
            if (muet) vibrer(120)
        }, s.changement)
    }

    @Suppress("DEPRECATION")
    private fun vibrer(ms: Long) {
        getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun taperTempo(instant: Long) {
        tempoTape.taper(instant)?.let { battement = it }
        frappes = tempoTape.compte
    }

    private fun effacerTempo() {
        tempoTape.effacer()
        frappes = 0
        battement = 0
    }

    private fun texteTempo() = when {
        frappes in 1 until TempoTape.MINIMUM -> "Tempo : tape encore ${TempoTape.MINIMUM - frappes}"
        battement > 0 -> "Tempo : ${bpm(battement)}"
        else -> "Tempo : tape 4×"
    }

    private fun basculerVoix() {
        maVoix = !maVoix
        if (!maVoix) voix.taire()
        reglages.edit().putBoolean("maVoix", maVoix).apply()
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
