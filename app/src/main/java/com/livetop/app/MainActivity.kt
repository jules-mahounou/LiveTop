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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

private const val APPUI_LONG_MS = 450L
private const val DOUBLE_APPUI_MS = 250L

private val Orange = Color(0xFFFF9800)
private val Rouge = Color(0xFFD32F2F)
private val Vert = Color(0xFF2E7D32)
private val Fond = Color(0xFF121212)

private enum class Ecran { ACCUEIL, CHEF, MUSICIEN }
private enum class Appui { COURT, LONG, ANNULE }

class MainActivity : ComponentActivity() {
    private var chef: SceneChef? = null
    private var musicien: SceneMusicien? = null
    private var tts: TextToSpeech? = null

    private var ecran by mutableStateOf(Ecran.ACCUEIL)
    private var signal by mutableStateOf("")
    private var erreur by mutableStateOf("")
    private var voixAbsente by mutableStateOf(false)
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
            MaterialTheme(colorScheme = darkColorScheme(primary = Orange, background = Fond, surface = Fond)) {
                Surface(Modifier.fillMaxSize()) {
                    when (ecran) {
                        Ecran.ACCUEIL -> Accueil()
                        Ecran.CHEF -> EcranChef()
                        Ecran.MUSICIEN -> EcranMusicien()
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

    private fun preparer() {
        signal = ""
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

    // ---------- Écrans ----------

    @Composable
    private fun Accueil() = Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("LiveTop", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Orange)
        Button({ creerScene() }, Modifier.fillMaxWidth().height(88.dp)) {
            Text("Créer la scène", fontSize = 24.sp)
        }
        OutlinedButton({ rejoindre() }, Modifier.fillMaxWidth().height(88.dp)) {
            Text("Rejoindre", fontSize = 24.sp)
        }
        Text(
            "Le chef active son partage de connexion.\nLes musiciens se connectent à ce Wi-Fi.",
            textAlign = TextAlign.Center
        )
        if (voixAbsente) Text(
            "Voix française absente : installe-la dans les réglages de synthèse vocale du téléphone.",
            color = Orange, textAlign = TextAlign.Center
        )
        if (erreur.isNotEmpty()) Text(erreur, color = Orange, textAlign = TextAlign.Center)
    }

    @Composable
    private fun EcranChef() = Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$nombre connecté(s)", Modifier.weight(1f))
            Text(afficher(signal), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Orange)
            TextButton({ demandeQuitter = true }) { Text("Quitter") }
        }
        for (ligne in LIGNES_NOTES) {
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (note in ligne) BoutonNote(note, Modifier.weight(1f).fillMaxHeight())
            }
        }
        Row(
            Modifier.fillMaxWidth().weight(1.5f),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GrosBouton("NUANCE", Orange, Color.Black, Modifier.weight(1f)) { envoyer(NUANCE) }
            GrosBouton(
                if (bloque) "RELANCER" else "BLOQUER",
                if (bloque) Vert else Rouge, Color.White, Modifier.weight(1f)
            ) {
                envoyer(if (bloque) RELANCE else BLOQUEZ)
                bloque = !bloque
            }
        }
    }

    @Composable
    private fun GrosBouton(texte: String, fond: Color, encre: Color, modifier: Modifier, action: () -> Unit) =
        Button(
            onClick = action,
            modifier = modifier.fillMaxHeight(),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(4.dp),
            colors = ButtonDefaults.buttonColors(fond, encre)
        ) { Text(texte, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1) }

    /** 1 appui : note. 2 appuis : note altérée. Appui long : gamme. Appui puis appui long : gamme altérée. */
    @Composable
    private fun BoutonNote(note: String, modifier: Modifier) {
        var appuye by remember { mutableStateOf(false) }
        Surface(
            modifier = modifier.pointerInput(note) {
                awaitEachGesture {
                    try {
                        awaitFirstDown().consume()
                        appuye = true
                        when (typeAppui()) {
                            Appui.LONG -> envoyer(gamme(note))
                            Appui.COURT -> {
                                appuye = false
                                val second = withTimeoutOrNull(DOUBLE_APPUI_MS) { awaitFirstDown() }
                                if (second == null) {
                                    envoyer(note)
                                } else {
                                    second.consume()
                                    appuye = true
                                    when (typeAppui()) {
                                        Appui.LONG -> envoyer(gamme(alteree(note)))
                                        Appui.COURT -> envoyer(alteree(note))
                                        Appui.ANNULE -> Unit
                                    }
                                }
                            }
                            Appui.ANNULE -> Unit
                        }
                    } finally {
                        appuye = false
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            color = if (appuye) Orange else Color(0xFF2C2C2C),
            contentColor = if (appuye) Color.Black else Color.White
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(note, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    private suspend fun AwaitPointerEventScope.typeAppui(): Appui =
        try {
            if (withTimeout(APPUI_LONG_MS) { waitForUpOrCancellation() } == null) Appui.ANNULE else Appui.COURT
        } catch (_: PointerEventTimeoutCancellationException) {
            Appui.LONG
        }

    @Composable
    private fun EcranMusicien() {
        val fond = when {
            !connecte -> Fond
            signal == BLOQUEZ -> Rouge
            signal == RELANCE -> Vert
            else -> Fond
        }
        Surface(Modifier.fillMaxSize(), color = fond, contentColor = Color.White) {
            Box(Modifier.safeDrawingPadding().padding(12.dp)) {
                val texte = when {
                    !connecte -> "Recherche de la scène…\n\nVérifie que tu es sur le Wi-Fi du chef."
                    signal.isEmpty() -> "Prêt"
                    else -> afficher(signal).replace(" ", "\n")
                }
                val taille: TextUnit = if (connecte) 76.sp else 24.sp
                Text(
                    texte, Modifier.align(Alignment.Center),
                    fontSize = taille, lineHeight = taille * 1.2f,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
                TextButton({ demandeQuitter = true }, Modifier.align(Alignment.TopEnd)) {
                    Text("Quitter", color = Color.White)
                }
            }
        }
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
