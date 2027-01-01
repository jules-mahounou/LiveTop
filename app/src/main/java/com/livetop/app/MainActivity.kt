package com.livetop.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

private val SIGNATURE = "LIVETOP1\n".toByteArray()

private enum class Ecran { ACCUEIL, ROLE, CHEF, MUSICIEN }
private enum class Page { REGLAGES, MORCEAUX, VOIX, ECOUTE, PAROLES }

class MainActivity : ComponentActivity(), ActionsChef {
    private var chef: SceneChef? = null
    private var musicien: SceneMusicien? = null
    private var verrouWifi: WifiManager.WifiLock? = null
    private lateinit var voix: Voix
    private val minuteur = Handler(Looper.getMainLooper())
    private val tempoTape = TempoTape()
    private val reglages by lazy { getSharedPreferences("reglages", MODE_PRIVATE) }

    private var ecran by mutableStateOf(Ecran.ACCUEIL)
    private var panneau by mutableStateOf<Page?>(null)
    private var demandeQuitter by mutableStateOf(false)
    private var demandeReprise by mutableStateOf(false)
    private var nouveauMot by mutableStateOf(false)
    private var motARetirer by mutableStateOf<String?>(null)

    private var chargement by mutableStateOf(false)
    private var progres by mutableFloatStateOf(0f)
    private var motPret by mutableStateOf("")
    private var voixAbsente by mutableStateOf(false)
    private var erreur by mutableStateOf("")

    // Signal en cours, chez le chef comme chez le musicien
    private var signal by mutableStateOf("")
    private var destinataire by mutableStateOf<String?>(null)
    private var decompte by mutableStateOf("")
    private var numero by mutableIntStateOf(0)

    // Chef
    private var presences by mutableStateOf(emptyList<Presence>())
    private var reponses by mutableStateOf(emptyMap<Int, String>())
    private var cible by mutableStateOf<String?>(null)
    private var bloque by mutableStateOf(false)
    private var battement by mutableLongStateOf(0L)
    private var phase by mutableLongStateOf(0L)
    private var mesure by mutableIntStateOf(4)
    private var frappes by mutableIntStateOf(0)
    private var morceau by mutableStateOf<Morceau?>(null)
    private var maVoix by mutableStateOf(true)
    private var battementVisuel by mutableStateOf(false)
    private var touches by mutableStateOf(emptyMap<ActionPedale, Int>())
    private var apprentissage by mutableStateOf<ActionPedale?>(null)
    private var versionPaquet = 0L

    // Carnet et voix : les miens, ou ceux reçus du chef quand je reprends sa scène
    private var carnet by mutableStateOf(Carnet())
    private var emprunte by mutableStateOf(false)
    private var carnetRecu by mutableStateOf<Carnet?>(null)
    private val mesVoix by lazy { VoixGroupe(File(filesDir, "groupe")) }
    private val voixRecues by lazy { VoixGroupe(File(filesDir, "recu")) }
    private val voixActives get() = if (emprunte) voixRecues else mesVoix
    private var enregistres by mutableStateOf(emptySet<String>())
    private var enregistreur: Enregistreur? = null
    private var motEnregistre by mutableStateOf<String?>(null)
    private var avisVoix by mutableStateOf("")

    // Musicien
    private var connecte by mutableStateOf(false)
    private var role by mutableStateOf(ROLES[0])
    private var etatRecu by mutableStateOf(EtatScene())
    private var maReponse by mutableStateOf<String?>(null)

    private val demanderMicro = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        avisVoix = if (ok) "C'est bon, maintiens « Parler »." else "Sans le micro, impossible d'enregistrer. Autorise-le dans les réglages du téléphone."
    }

    // Écoute de l'original
    private val lecteur = Lecteur()
    private var ecoute = -1
    private var importEnCours by mutableStateOf(false)
    private var avisEcoute by mutableStateOf("")
    private val dossierAudio by lazy { File(filesDir, "audio") }
    private var importPiste = false
    private val choisirFichier = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importer(uri, importPiste)
    }

    // Piste d'accompagnement jouée sur scène
    private val pisteScene = Lecteur()
    private var separation by mutableStateOf(false)
    private var attente by mutableStateOf(false)
    private var vue by mutableStateOf(ReglageVue())
    private var wifi by mutableStateOf<Wifi?>(null)
    private var avisSauvegarde by mutableStateOf("")
    private val creerSauvegarde =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) sauvegarder(uri)
        }
    private val ouvrirSauvegarde = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restaurer(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        maVoix = reglages.getBoolean("maVoix", true)
        battementVisuel = reglages.getBoolean("battementVisuel", false)
        touches = ActionPedale.entries
            .associateWith { reglages.getInt("pedale_${it.name}", it.parDefaut) }.filterValues { it != 0 }
        separation = reglages.getBoolean("separation", false)
        vue = ReglageVue(
            Affichage.entries.getOrElse(reglages.getInt("affichage", 0)) { Affichage.SIGNAUX },
            reglages.getBoolean("anglais", false), reglages.getInt("taille", 20).coerceIn(14, 36)
        )
        wifi = reglages.getString("wifiNom", null)?.let { Wifi(it, reglages.getString("wifiMdp", "") ?: "") }
        carnet = Carnet.lire(reglages.getString("carnet", "") ?: "")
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
        utiliserMesAffaires()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Bleu, onPrimary = Color.White, background = Fond, surface = Fond)) {
                Surface(Modifier.fillMaxSize()) {
                    if (panneau == null) Scene() else Panneaux()
                    if (chargement) LaunchedEffect(progres) {
                        // Fini : on laisse voir le 100 %. Bloqué : on n'enferme personne ici.
                        delay(if (progres >= 1f) 700L else 10_000L)
                        chargement = false
                    }
                    BackHandler(enabled = ecran != Ecran.ACCUEIL || panneau != null) { reculer() }
                    Dialogues()
                }
            }
        }
    }

    override fun onStop() {
        finEnregistrement()
        lecteur.pause()
        super.onStop()
    }

    override fun onDestroy() {
        quitterScene()
        voix.fermer()
        lecteur.fermer()
        pisteScene.fermer()
        super.onDestroy()
    }

    // ---------- Navigation ----------

    @Composable
    private fun Scene() = when (ecran) {
        Ecran.ACCUEIL -> Crossfade(chargement, animationSpec = tween(500), label = "accueil") { enCours ->
            if (enCours) Chargement(progres, motPret) { chargement = false }
            else Accueil(avis(), { creerScene() }, { ecran = Ecran.ROLE }, ::ouvrirReglages)
        }
        Ecran.ROLE -> ChoixRole(reglages.getString("role", null), ::rejoindre) { ecran = Ecran.ACCUEIL }
        Ecran.CHEF -> EcranChef(vueChef(), this)
        Ecran.MUSICIEN -> EcranMusicien(
            connecte, role, signal, numero, decompte, etatRecu,
            carnetRecu?.morceaux?.firstOrNull { it.affichage == etatRecu.morceau }, attente, vue, ::changerVue, maReponse,
            repondre = ::repondre, reprendre = { demandeReprise = true }, quitter = ::quitter
        )
    }

    @Composable
    private fun Panneaux() = when (panneau) {
        Page.MORCEAUX -> PanneauMorceaux(
            carnet.morceaux, morceau, ecran == Ecran.CHEF,
            lancer = { panneau = null; lancer(it) },
            changer = { garderCarnet(carnet.copy(morceaux = it)) }, ouvrir = ::ouvrirEcoute, retour = ::reculer
        )
        Page.VOIX -> PanneauVoix(
            aEnregistrer(), enregistres, motEnregistre, avisVoix,
            debut = ::debutEnregistrement, fin = ::finEnregistrement,
            ecouter = { voix.dire(it) }, effacer = ::effacerVoix, retour = ::reculer
        )
        Page.ECOUTE -> carnet.morceaux.getOrNull(ecoute)?.let { m ->
            PanneauMorceau(
                VueEcoute(
                    m, lecteur.pret, lecteur.enLecture, lecteur.vitesse, lecteur.duree, importEnCours,
                    avisEcoute.ifEmpty { lecteur.erreur }
                ),
                { lecteur.position }, actionsMorceau
            )
        }
        Page.PAROLES -> carnet.morceaux.getOrNull(ecoute)?.let { PanneauParoles(it, ::changerEcoute, ::reculer) }
        else -> PanneauReglages(
            maVoix, battementVisuel, touches, apprentissage,
            basculerVoix = {
                maVoix = !maVoix
                reglages.edit().putBoolean("maVoix", maVoix).apply()
            },
            basculerBattement = {
                battementVisuel = !battementVisuel
                reglages.edit().putBoolean("battementVisuel", battementVisuel).apply()
                publierEtat()
            },
            apprendre = { apprentissage = it },
            ouvrirMorceaux = { panneau = Page.MORCEAUX },
            ouvrirVoix = { avisVoix = ""; panneau = Page.VOIX },
            retour = ::reculer,
            separation = separation,
            basculerSeparation = {
                separation = !separation
                reglages.edit().putBoolean("separation", separation).apply()
                appliquerSeparation()
            },
            avis = avisSauvegarde,
            sauvegarder = if (ecran == Ecran.CHEF) null else ({ creerSauvegarde.launch("LiveTop.livetop") }),
            restaurer = { ouvrirSauvegarde.launch(arrayOf("*/*")) }
        )
    }

    private val actionsMorceau = object : ActionsMorceau {
        override fun changer(m: Morceau) = changerEcoute(m)
        override fun choisirAudio() { importPiste = false; choisirFichier.launch(arrayOf("audio/*")) }
        override fun choisirPiste() { importPiste = true; choisirFichier.launch(arrayOf("audio/*")) }
        override fun retirerAudio() {
            lecteur.fermer()
            carnet.morceaux.getOrNull(ecoute)?.let { changerEcoute(it.copy(audio = "", demiTons = 0)) }
        }
        override fun retirerPiste() { carnet.morceaux.getOrNull(ecoute)?.let { changerEcoute(it.copy(piste = "")) } }
        override fun basculer() = lecteur.basculer()
        override fun aller(ms: Int) = lecteur.aller(ms)
        override fun vitesse(v: Float) = lecteur.regler(v)
        override fun ouvrirParoles() { lecteur.pause(); panneau = Page.PAROLES }
        override fun monter() {
            if (ecoute <= 0) return
            carnet = carnet.copy(morceaux = carnet.morceaux.toMutableList().apply { add(ecoute - 1, removeAt(ecoute)) })
            ecoute--
            reculer()
        }
        override fun supprimer() {
            carnet = carnet.copy(morceaux = carnet.morceaux.filterIndexed { i, _ -> i != ecoute })
            reculer()
        }
        override fun retour() = reculer()
    }

    private fun reculer() {
        when {
            panneau == Page.PAROLES -> panneau = Page.ECOUTE
            panneau == Page.ECOUTE -> {
                lecteur.fermer()
                garderCarnet(carnet)
                panneau = Page.MORCEAUX
            }
            panneau == Page.VOIX -> panneau = Page.REGLAGES
            panneau == Page.MORCEAUX && ecran != Ecran.CHEF -> panneau = Page.REGLAGES
            panneau != null -> panneau = null
            ecran == Ecran.ROLE -> ecran = Ecran.ACCUEIL
            else -> demandeQuitter = true
        }
        apprentissage = null
        voix.taire()
    }

    private fun avis() = when {
        erreur.isNotEmpty() -> erreur
        voixAbsente -> "Voix française absente : installe-la dans les réglages de synthèse vocale du téléphone."
        else -> ""
    }

    override fun ouvrirMorceaux() { panneau = Page.MORCEAUX }
    override fun ouvrirReglages() { avisSauvegarde = ""; panneau = Page.REGLAGES }
    override fun quitter() { demandeQuitter = true }
    override fun ajouterMot() { nouveauMot = true }
    override fun retirerMot(mot: String) { motARetirer = mot }

    // ---------- Scène ----------

    private fun creerScene(): Boolean {
        val scene = SceneChef(
            surPresences = { p -> runOnUiThread { noterPresences(p) } },
            surReponse = { id, r -> runOnUiThread { noterReponse(id, r) } },
            preparerPaquet = { Paquet(carnet.sansAudio().enJson(), voixActives.lire(aEnregistrer())) }
        )
        try {
            scene.ouvrir()
        } catch (_: IOException) {
            scene.fermer()
            erreur = "Impossible de créer la scène. Ferme l'app et réessaie."
            return false
        }
        preparer()
        chef = scene
        nouveauPaquet()
        ecran = Ecran.CHEF
        appliquerSeparation()
        return true
    }

    private fun rejoindre(choix: String) {
        role = choix
        reglages.edit().putString("role", choix).apply()
        preparer()
        carnetRecu = null
        voix.utiliser(null)
        // Les rappels d'une scène quittée ne doivent plus rien changer.
        lateinit var scene: SceneMusicien
        fun siActive(action: () -> Unit) = runOnUiThread { if (musicien === scene) action() }
        scene = SceneMusicien(
            choix, ::connecterAuChef,
            surConnexion = { ok -> siActive { connecte = ok } },
            surSignal = { s -> siActive { maReponse = null; annoncer(s) } },
            surEtat = { e -> siActive { etatRecu = e } },
            surPaquet = { p ->
                val recu = Carnet.lire(p.carnet)
                try {
                    voixRecues.remplacerTout(p.voix)
                } catch (_: IOException) {
                    // plus de place : la voix du téléphone prend le relais
                }
                siActive {
                    carnetRecu = recu
                    voix.ajouter(recu.aPrononcer)
                    voix.utiliser(voixRecues, p.voix.keys.toList())
                }
            }
        )
        musicien = scene
        ecran = Ecran.MUSICIEN
        scene.rejoindre()
    }

    /** Le téléphone du chef a lâché : ce musicien continue avec son carnet, ses voix et son tempo. */
    private fun reprendreScene() {
        demandeReprise = false
        val etat = etatRecu
        val recu = carnetRecu
        quitterScene()
        if (recu != null) {
            emprunte = true
            carnet = recu
            rafraichirVoix()
        }
        if (!creerScene()) return
        battement = etat.battement
        mesure = etat.mesure
        phase = etat.phase
        morceau = carnet.morceaux.firstOrNull { it.affichage == etat.morceau }
        publierEtat()
    }

    private fun appliquerSeparation() {
        val active = separation && ecran == Ecran.CHEF
        voix.aDroite = active
        pisteScene.aGauche = active
    }

    override fun changerVue(vue: ReglageVue) {
        val v = vue
        this.vue = v
        reglages.edit().putInt("affichage", v.affichage.ordinal).putBoolean("anglais", v.anglais).putInt("taille", v.taille).apply()
    }

    override fun garderWifi(wifi: Wifi) {
        this.wifi = wifi
        reglages.edit().putString("wifiNom", wifi.nom).putString("wifiMdp", wifi.motDePasse).apply()
    }

    override fun basculerPiste() = pisteScene.basculer()

    @Suppress("DEPRECATION")
    private fun preparer() {
        signal = ""
        attente = false
        destinataire = null
        decompte = ""
        numero = 0
        erreur = ""
        presences = emptyList()
        reponses = emptyMap()
        cible = null
        bloque = false
        morceau = null
        mesure = 4
        connecte = false
        etatRecu = EtatScene()
        maReponse = null
        tempoTape.effacer()
        frappes = 0
        battement = 0
        phase = 0
        // Sans ce verrou, l'économie d'énergie du Wi-Fi peut retarder les signaux.
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        verrouWifi = applicationContext.getSystemService(WifiManager::class.java)
            ?.createWifiLock(mode, "LiveTop:scene")?.apply { acquire() }
    }

    private fun quitterScene() {
        minuteur.removeCallbacksAndMessages(null)
        chef?.fermer()
        chef = null
        musicien?.quitter()
        musicien = null
        verrouWifi?.let { if (it.isHeld) it.release() }
        verrouWifi = null
        voix.taire()
        pisteScene.fermer()
        demandeQuitter = false
        panneau = null
        ecran = Ecran.ACCUEIL
        appliquerSeparation()
        utiliserMesAffaires()
    }

    // ---------- Chef ----------

    private fun vueChef() = VueChef(
        roles = presences.groupBy { it.role }.map { (r, gens) ->
            val dites = gens.mapNotNull { reponses[it.id] }
            EtatRole(
                r, gens.size,
                when {
                    REP_PROBLEME in dites -> REP_PROBLEME
                    REP_ENTENDS_PAS in dites -> REP_ENTENDS_PAS
                    dites.size == gens.size -> REP_OK
                    else -> null
                }
            )
        },
        cible = cible, signal = signal, destinataire = destinataire, numero = numero, decompte = decompte,
        bloque = bloque, tempo = texteTempo(), mesure = mesure, morceau = morceau, suivant = suivant(),
        mots = carnet.mots, etat = etatScene(),
        attente = attente, vue = vue, pisteEnLecture = pisteScene.enLecture, wifi = wifi
    )

    private fun noterPresences(p: List<Presence>) {
        presences = p
        reponses = reponses.filterKeys { id -> p.any { it.id == id } }
        if (p.none { it.role == cible }) cible = null
    }

    private fun noterReponse(id: Int, reponse: String) {
        if (reponse !in listOf(REP_OK, REP_ENTENDS_PAS, REP_PROBLEME) || presences.none { it.id == id }) return
        reponses = reponses + (id to reponse)
        if (reponse != REP_OK) vibrer(250)
    }

    override fun viser(role: String?) {
        cible = role
        // Choisir quelqu'un, c'est avoir vu son alerte.
        val vus = presences.filter { it.role == role }.map { it.id }
        reponses = reponses.filterKeys { it !in vus }
    }

    override fun envoyer(texte: String, appui: Long) {
        val vise = cible
        val mot = if (texte == SOLO && vise != null) soloDe(vise) else texte
        val pour = if (pourTous(mot)) null else vise
        val s = if (battement > 0 && seCompte(mot)) {
            // Le chef a appuyé sur le 1 : le battement visuel se recale dessus.
            phase = appui
            publierEtat()
            Signal(mot, instantDuChangement(appui, maintenant(), battement, mot, mesure), battement, mesure)
        } else Signal(mot)
        chef?.envoyer(s, pour)
        if (mot == BLOQUEZ) bloque = true
        if (mot == RELANCE) bloque = false
        // La cible ne sert qu'une fois, pour ne pas oublier le reste du groupe au signal suivant.
        if (pour != null || mot != texte) cible = null
        reponses = reponses.filterValues { it != REP_OK }
        annoncer(s, pour)
    }

    override fun taperTempo(instant: Long) {
        tempoTape.taper(instant)?.let {
            battement = it
            phase = tempoTape.dernierUn(it, mesure)
            publierEtat()
        }
        frappes = tempoTape.compte
    }

    override fun effacerTempo() {
        tempoTape.effacer()
        frappes = 0
        battement = 0
        phase = 0
        publierEtat()
    }

    override fun changerMesure() {
        mesure = if (mesure == 4) 3 else 4
        publierEtat()
    }

    private fun texteTempo() = when {
        frappes in 1 until TempoTape.MINIMUM -> "encore ${TempoTape.MINIMUM - frappes}"
        battement > 0 -> "${bpm(battement)} BPM"
        else -> "Tempo"
    }

    private fun etatScene() = EtatScene(
        battement, if (battementVisuel) phase else 0, mesure, versionPaquet, morceau?.affichage ?: ""
    )

    private fun publierEtat() { chef?.etat = etatScene() }

    private fun lancer(m: Morceau) {
        morceau = m
        mesure = m.mesure
        tempoTape.effacer()
        frappes = 0
        battement = if (m.bpm > 0) 60_000L / m.bpm else 0
        phase = 0
        bloque = false
        minuteur.removeCallbacksAndMessages(null)
        decompte = ""
        attente = false
        pisteScene.fermer()
        if (m.piste.isNotEmpty()) pisteScene.ouvrir(File(dossierAudio, m.piste), 0)
        publierEtat()
        val s = Signal(m.annonce)
        chef?.envoyer(s)
        reponses = reponses.filterValues { it != REP_OK }
        annoncer(s)
    }

    private fun suivant(): Morceau? = carnet.morceaux.getOrNull(carnet.morceaux.indexOf(morceau) + 1)

    override fun morceauSuivant() { suivant()?.let(::lancer) }

    // ---------- Pédale ----------

    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val systeme = e.keyCode in listOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE
        )
        if (systeme) return super.dispatchKeyEvent(e)
        val appris = apprentissage
        if (appris != null) {
            if (e.action == KeyEvent.ACTION_DOWN) associer(appris, e.keyCode)
            return true
        }
        val action = touches.entries.firstOrNull { it.value == e.keyCode }?.key
        if (ecran != Ecran.CHEF || panneau != null || action == null) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) when (action) {
            ActionPedale.BLOQUER -> envoyer(if (bloque) RELANCE else BLOQUEZ, e.eventTime)
            ActionPedale.DOUX -> envoyer(PLUS_DOUX, e.eventTime)
            ActionPedale.FORT -> envoyer(PLUS_FORT, e.eventTime)
            ActionPedale.REFRAIN -> envoyer("Refrain", e.eventTime)
            ActionPedale.FIN -> envoyer("Fin", e.eventTime)
            ActionPedale.SUIVANT -> morceauSuivant()
        }
        return true
    }

    private fun associer(action: ActionPedale, code: Int) {
        // Une touche ne fait qu'une chose.
        touches = touches.filterValues { it != code } + (action to code)
        reglages.edit().apply {
            ActionPedale.entries.forEach { putInt("pedale_${it.name}", touches[it] ?: 0) }
        }.apply()
        apprentissage = null
    }

    // ---------- Carnet et voix du groupe ----------

    private fun aEnregistrer() = (carnet.mots + MOTS_DE_BASE + carnet.morceaux.map { it.annonce }).distinct()

    private fun utiliserMesAffaires() {
        emprunte = false
        carnet = Carnet.lire(reglages.getString("carnet", "") ?: "")
        rafraichirVoix()
    }

    private fun rafraichirVoix() {
        val mots = aEnregistrer()
        voix.ajouter(carnet.aPrononcer)
        voix.utiliser(voixActives, mots)
        enregistres = mots.filterTo(HashSet()) { voixActives.fichier(it).exists() }
    }

    private fun garderCarnet(c: Carnet) {
        carnet = c
        // Le carnet d'un autre chef ne remplace jamais le mien.
        if (!emprunte) {
            reglages.edit().putString("carnet", c.enJson()).apply()
            // Un morceau supprimé ou changé ne laisse pas son audio derrière lui.
            val utiles = c.morceaux.flatMap { listOf(it.audio, it.piste) }
            dossierAudio.listFiles()?.filter { it.name !in utiles }?.forEach { it.delete() }
        }
        rafraichirVoix()
        nouveauPaquet()
    }

    private fun ouvrirEcoute(i: Int) {
        val m = carnet.morceaux.getOrNull(i) ?: return
        ecoute = i
        avisEcoute = ""
        voix.taire()
        if (m.audio.isNotEmpty()) lecteur.ouvrir(File(dossierAudio, m.audio), m.demiTons)
        panneau = Page.ECOUTE
    }

    /** Garde tout de suite le réglage ; les voix et les musiciens sont mis à jour en quittant la page. */
    private fun changerEcoute(m: Morceau) {
        val avant = carnet.morceaux.getOrNull(ecoute) ?: return
        carnet = carnet.copy(morceaux = carnet.morceaux.toMutableList().apply { this[ecoute] = m })
        if (!emprunte) reglages.edit().putString("carnet", carnet.enJson()).apply()
        if (m.demiTons != avant.demiTons) lecteur.regler(decalage = m.demiTons)
    }

    private fun importer(uri: Uri, piste: Boolean) {
        val i = ecoute
        importEnCours = true
        avisEcoute = ""
        if (piste) lecteur.pause() else lecteur.fermer()
        thread {
            val nom = java.util.UUID.randomUUID().toString()
            val copie = File(dossierAudio, nom)
            val ok = try {
                dossierAudio.mkdirs()
                contentResolver.openInputStream(uri)?.use { entree -> copie.outputStream().use { entree.copyTo(it) } } != null
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }
            if (!ok) copie.delete()
            runOnUiThread {
                importEnCours = false
                val m = carnet.morceaux.getOrNull(i)
                if (isDestroyed || panneau != Page.ECOUTE || ecoute != i || m == null) {
                    copie.delete()
                } else if (ok && piste) {
                    changerEcoute(m.copy(piste = nom))
                } else if (ok) {
                    // Nouveau fichier : les anciens repères ne tombent plus au bon endroit.
                    changerEcoute(m.copy(audio = nom, demiTons = 0, reperes = emptyList()))
                    lecteur.ouvrir(copie, 0)
                } else {
                    avisEcoute = "Impossible de copier ce fichier. Vérifie la place libre sur le téléphone."
                    if (!piste && m.audio.isNotEmpty()) lecteur.ouvrir(File(dossierAudio, m.audio), m.demiTons)
                }
            }
        }
    }

    // ---------- Sauvegarde ----------

    /** Morceaux, mots et voix, sans les fichiers audio. */
    private fun sauvegarder(uri: Uri) {
        val paquet = Paquet(carnet.sansAudio().enJson(), voixActives.lire(aEnregistrer()))
        thread {
            val ok = try {
                contentResolver.openOutputStream(uri, "wt")?.use {
                    it.write(SIGNATURE)
                    paquet.ecrire(it)
                } != null
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }
            runOnUiThread { avisSauvegarde = if (ok) "Sauvegarde créée, sans les fichiers audio." else "La sauvegarde a échoué." }
        }
    }

    private fun restaurer(uri: Uri) {
        thread {
            val paquet = try {
                contentResolver.openInputStream(uri)?.buffered()?.use { entree ->
                    val debut = ByteArray(SIGNATURE.size)
                    java.io.DataInputStream(entree).readFully(debut)
                    if (debut.contentEquals(SIGNATURE)) Paquet.lire(entree) else null
                }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
            runOnUiThread {
                if (paquet == null) avisSauvegarde = "Ce fichier n'est pas une sauvegarde LiveTop."
                else if (!isDestroyed && ecran == Ecran.ACCUEIL) fusionner(paquet)
            }
        }
    }

    private fun fusionner(p: Paquet) {
        val avant = carnet.morceaux.size
        try {
            for ((mot, son) in p.voix) if (!mesVoix.fichier(mot).exists()) mesVoix.garder(mot, son)
        } catch (_: IOException) {
            avisSauvegarde = "Plus assez de place pour toutes les voix."
            return
        } finally {
            garderCarnet(carnet.completer(Carnet.lire(p.carnet).sansAudio()))
        }
        avisSauvegarde = "Restauré : ${carnet.morceaux.size - avant} morceau(x) ajouté(s). Rien n'a été remplacé."
    }

    /** Les musiciens voient la nouvelle version dans l'état et viennent la chercher. */
    private fun nouveauPaquet() {
        versionPaquet = maxOf(versionPaquet + 1, maintenant())
        publierEtat()
    }

    private fun debutEnregistrement(mot: String) {
        if (enregistreur != null) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            demanderMicro.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        voix.taire()
        avisVoix = ""
        motEnregistre = mot
        enregistreur = Enregistreur { son -> runOnUiThread { garderVoix(mot, son) } }.also { it.demarrer() }
    }

    private fun finEnregistrement() { enregistreur?.arreter() }

    private fun garderVoix(mot: String, son: ByteArray?) {
        enregistreur = null
        motEnregistre = null
        if (isDestroyed) return
        try {
            if (son == null) {
                avisVoix = "Je n'ai rien entendu. Maintiens le bouton pendant que tu parles."
                return
            }
            voixActives.garder(mot, son)
        } catch (_: IOException) {
            avisVoix = "Impossible de garder cette voix : le téléphone manque peut-être de place."
            return
        }
        rafraichirVoix()
        nouveauPaquet()
    }

    private fun effacerVoix(mot: String) {
        voixActives.fichier(mot).delete()
        rafraichirVoix()
        nouveauPaquet()
    }

    // ---------- Musicien ----------

    private fun repondre(r: String) {
        maReponse = r
        musicien?.repondre(r)
        vibrer(40)
    }

    // ---------- Annonce ----------

    /** Sans séparation gauche/droite, une annonce pendant la piste sortirait dans la sono. */
    private val muet get() = ecran == Ecran.CHEF && (!maVoix || (pisteScene.enLecture && !separation))

    private fun annoncer(s: Signal, pour: String? = null) {
        // Une nuance ou une note pendant un compte à rebours ne l'annule pas ; un blocage, si.
        if (s.changement > 0 || s.texte == BLOQUEZ) {
            minuteur.removeCallbacksAndMessages(null)
            decompte = ""
            attente = s.changement > 0
        }
        montrer(s.texte, "", pour)
        if (muet) vibrer(60) else voix.dire(s.texte)
        if (s.changement == 0L) return
        for (temps in listOf(s.mesure - 1, s.mesure)) {
            val instant = s.changement - (s.mesure + 1 - temps) * s.battement
            if (instant < maintenant() - 50) continue
            minuteur.postAtTime({
                montrer(s.texte, "$temps", null)
                if (muet) vibrer(30) else voix.compter(temps)
            }, instant)
        }
        minuteur.postAtTime({
            attente = false
            montrer(s.texte, "", null)
            if (muet) vibrer(120)
        }, s.changement)
    }

    private fun montrer(texte: String, compte: String, pour: String?) {
        signal = texte
        decompte = compte
        destinataire = pour
        numero++
    }

    @Suppress("DEPRECATION")
    private fun vibrer(ms: Long) {
        getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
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

    // ---------- Dialogues ----------

    @Composable
    private fun Dialogues() {
        if (demandeQuitter) Confirmer(
            "Quitter la scène ?", if (ecran == Ecran.CHEF) "Tous les musiciens seront déconnectés." else "",
            "Quitter", ::quitterScene
        ) { demandeQuitter = false }
        if (demandeReprise) Confirmer(
            "Devenir le chef ?",
            "Active d'abord ton partage de connexion. Les autres te rejoindront dès qu'ils seront sur ton Wi-Fi.",
            "Reprendre", ::reprendreScene
        ) { demandeReprise = false }
        motARetirer?.let { mot ->
            Confirmer("Retirer « $mot » ?", "", "Retirer", {
                garderCarnet(carnet.copy(mots = carnet.mots - mot))
                motARetirer = null
            }) { motARetirer = null }
        }
        if (nouveauMot) FicheMot(
            garder = { mot ->
                if (mot !in carnet.mots) garderCarnet(carnet.copy(mots = carnet.mots + mot))
                nouveauMot = false
            },
            fermer = { nouveauMot = false }
        )
    }

    @Composable
    private fun Confirmer(titre: String, detail: String, oui: String, action: () -> Unit, non: () -> Unit) = AlertDialog(
        onDismissRequest = non,
        title = { Text(titre) },
        text = { if (detail.isNotEmpty()) Text(detail) },
        confirmButton = { TextButton(action) { Text(oui) } },
        dismissButton = { TextButton(non) { Text("Annuler") } }
    )
}
