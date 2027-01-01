package com.livetop.app

import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ActionPedale(val nom: String, val parDefaut: Int = 0) {
    BLOQUER("Bloquer / Relancer", KeyEvent.KEYCODE_PAGE_DOWN),
    DOUX("Plus doux", KeyEvent.KEYCODE_PAGE_UP),
    FORT("Plus fort"),
    REFRAIN("Refrain"),
    FIN("Fin"),
    SUIVANT("Morceau suivant")
}

@Composable
fun Panneau(titre: String, retour: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) {
    val temps = horloge()
    Box(Modifier.fillMaxSize()) {
        FondAnime(Famille.REPOS, temps, 0.6f)
        Column(
            Modifier.fillMaxSize().cadre().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Barre(titre, teintes(Famille.REPOS).vive, "Retour", retour)
            contenu()
        }
    }
}

/** Liste qui défile sous l'en-tête fixe du panneau. */
@Composable
fun ColumnScope.Liste(
    verticalArrangement: Arrangement.Vertical, etat: LazyListState = rememberLazyListState(),
    contenu: LazyListScope.() -> Unit
) = LazyColumn(
    Modifier.weight(1f).fonduSousEnTete { etat.canScrollBackward }, etat,
    verticalArrangement = verticalArrangement, content = contenu
)

@Composable
fun Aide(texte: String) =
    Text(texte, Modifier.padding(horizontal = 6.dp), color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)

// ---------- Morceaux ----------

@Composable
fun PanneauMorceaux(
    morceaux: List<Morceau>, enCours: Morceau?, surScene: Boolean,
    lancer: (Morceau) -> Unit, changer: (List<Morceau>) -> Unit, ecouter: (Int) -> Unit, retour: () -> Unit
) {
    // Indice modifié, -1 pour un nouveau morceau.
    var edite by remember { mutableStateOf<Int?>(null) }
    Panneau("Morceaux", retour) {
        Aide(if (surScene) "Touche un morceau pour le lancer chez tout le monde." else "Touche un morceau pour le modifier, ♫ pour travailler avec l'audio d'origine.")
        Liste(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(morceaux) { i, m ->
                Row(
                    Modifier.fillMaxWidth()
                        .verre(20.dp, if (m == enCours) teintes(Famille.REPOS).vive else Color.White, if (m == enCours) 0.35f else 0.08f)
                        .clickable { if (surScene) lancer(m) else edite = i }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(
                            "${i + 1}. ${m.titre}", color = Color.White, fontSize = 18.sp,
                            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        if (m.resume.isNotEmpty()) Text(m.resume, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                    }
                    if (!surScene) BoutonVerre(
                        "♫", 20.sp, Modifier.size(48.dp),
                        if (m.audio.isEmpty()) Color.White else teintes(Famille.GAMME).seconde,
                        if (m.audio.isEmpty()) 0.10f else 0.50f, 16.dp
                    ) { ecouter(i) }
                    if (i > 0) BoutonVerre("↑", 18.sp, Modifier.size(48.dp), rayon = 16.dp) {
                        changer(morceaux.toMutableList().apply { add(i - 1, removeAt(i)) })
                    }
                    if (surScene) BoutonVerre("✎", 18.sp, Modifier.size(48.dp), rayon = 16.dp) { edite = i }
                }
            }
        }
        BoutonVerre(
            "+ Ajouter un morceau", 18.sp, Modifier.fillMaxWidth().height(60.dp), teintes(Famille.REPOS).vive, 0.35f
        ) { edite = -1 }
    }
    edite?.let { i ->
        FicheMorceau(
            morceaux.getOrNull(i),
            garder = { m ->
                changer(if (i < 0) morceaux + m else morceaux.toMutableList().apply { this[i] = m })
                edite = null
            },
            supprimer = {
                changer(morceaux.filterIndexed { j, _ -> j != i })
                edite = null
            },
            fermer = { edite = null }
        )
    }
}

@Composable
private fun FicheMorceau(m: Morceau?, garder: (Morceau) -> Unit, supprimer: () -> Unit, fermer: () -> Unit) {
    var titre by remember { mutableStateOf(m?.titre ?: "") }
    var gamme by remember { mutableStateOf(m?.gamme ?: "") }
    var tempo by remember { mutableStateOf(m?.bpm?.takeIf { it > 0 }?.toString() ?: "") }
    var mesure by remember { mutableIntStateOf(m?.mesure ?: 4) }
    val choix = listOf("") + TOUTES_LES_NOTES
    fun decaler(pas: Int) { gamme = choix[(choix.indexOf(gamme) + pas).mod(choix.size)] }
    val bpm = tempo.toIntOrNull()
    val tempoValide = tempo.isEmpty() || (bpm != null && bpm in 34..240)
    AlertDialog(
        onDismissRequest = fermer,
        title = { Text(if (m == null) "Nouveau morceau" else "Modifier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(titre, { titre = it.take(60) }, label = { Text("Titre") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ decaler(-1) }) { Text("‹", fontSize = 28.sp) }
                    Text(
                        "Gamme : ${afficher(gamme).ifEmpty { "aucune" }}", Modifier.weight(1f), fontSize = 18.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    TextButton({ decaler(1) }) { Text("›", fontSize = 28.sp) }
                }
                OutlinedTextField(
                    tempo, { tempo = it.filter(Char::isDigit).take(3) }, label = { Text("Tempo, de 34 à 240") },
                    singleLine = true, isError = !tempoValide,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                TextButton({ mesure = if (mesure == 4) 3 else 4 }) { Text("Mesure à $mesure temps (toucher pour changer)") }
                if (m != null) TextButton(supprimer) { Text("Supprimer ce morceau", color = teintes(Famille.BLOCAGE).vive) }
            }
        },
        confirmButton = {
            TextButton(
                { garder((m ?: Morceau("")).copy(titre = titre.trim(), gamme = gamme, bpm = bpm ?: 0, mesure = mesure)) }, enabled = titre.isNotBlank() && tempoValide
            ) { Text("Garder") }
        },
        dismissButton = { TextButton(fermer) { Text("Annuler") } }
    )
}

@Composable
fun FicheMot(garder: (String) -> Unit, fermer: () -> Unit) {
    var mot by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = fermer,
        title = { Text("Nouveau mot") },
        text = {
            OutlinedTextField(
                mot, { mot = it.take(30) }, label = { Text("Par exemple : On rallonge") }, singleLine = true
            )
        },
        confirmButton = { TextButton({ garder(mot.trim()) }, enabled = mot.isNotBlank()) { Text("Ajouter") } },
        dismissButton = { TextButton(fermer) { Text("Annuler") } }
    )
}

// ---------- Réglages ----------

@Composable
fun PanneauReglages(
    maVoix: Boolean, battementVisuel: Boolean, touches: Map<ActionPedale, Int>, apprentissage: ActionPedale?,
    basculerVoix: () -> Unit, basculerBattement: () -> Unit, apprendre: (ActionPedale?) -> Unit,
    ouvrirMorceaux: () -> Unit, ouvrirVoix: () -> Unit, retour: () -> Unit
) = Panneau("Préparer le concert", retour) {
    Liste(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val m = Modifier.weight(1f).height(72.dp)
                BoutonVerre("Morceaux", 18.sp, m, teintes(Famille.REPOS).vive, 0.35f, action = ouvrirMorceaux)
                BoutonVerre("Voix du groupe", 18.sp, m, teintes(Famille.GAMME).seconde, 0.35f, action = ouvrirVoix)
            }
        }
        item { Bascule("Ma voix", "Le chef entend les mots. Sinon, son téléphone vibre.", maVoix, basculerVoix) }
        item {
            Bascule(
                "Battement visuel",
                "Tous les écrans pulsent au tempo. Il se recale chaque fois que tu appuies sur le 1.",
                battementVisuel, basculerBattement
            )
        }
        item {
            Text(
                "Pédale Bluetooth", Modifier.padding(start = 6.dp, top = 10.dp),
                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold
            )
        }
        item { Aide("Connecte-la dans les réglages Bluetooth du téléphone. Touche une action, puis appuie sur la pédale.") }
        items(ActionPedale.entries) { a ->
            val attente = apprentissage == a
            Row(
                Modifier.fillMaxWidth().verre(18.dp).padding(8.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Text(a.nom, Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 17.sp)
                BoutonVerre(
                    when {
                        attente -> "Appuie…"
                        touches[a] == null -> "Associer"
                        else -> nomTouche(touches.getValue(a))
                    },
                    14.sp, Modifier.width(136.dp).height(46.dp),
                    if (attente) teintes(Famille.NUANCE).seconde else Color.White, if (attente) 0.6f else 0.10f, 16.dp
                ) { apprendre(if (attente) null else a) }
            }
        }
    }
}

private fun nomTouche(code: Int) =
    KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").replace('_', ' ').lowercase()

@Composable
private fun Bascule(titre: String, detail: String, actif: Boolean, action: () -> Unit) = Row(
    Modifier.fillMaxWidth().verre(20.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f).padding(end = 10.dp)) {
        Text(titre, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
    }
    BoutonVerre(
        if (actif) "Oui" else "Non", 16.sp, Modifier.width(72.dp).height(48.dp),
        if (actif) teintes(Famille.RELANCE).seconde else Color.White, if (actif) 0.55f else 0.10f, 16.dp, action
    )
}

// ---------- Voix du groupe ----------

@Composable
fun PanneauVoix(
    mots: List<String>, enregistres: Set<String>, enCours: String?, avis: String,
    debut: (String) -> Unit, fin: () -> Unit, ecouter: (String) -> Unit, effacer: (String) -> Unit, retour: () -> Unit,
    etat: LazyListState = rememberLazyListState()
) = Panneau("Voix du groupe", retour) {
    Aide("Maintiens « Parler », dis le mot dans ta langue, puis relâche. Les musiciens le recevront tout seuls. Sans enregistrement, la voix du téléphone reste.")
    if (avis.isNotEmpty()) Text(avis, Modifier.padding(horizontal = 6.dp), color = teintes(Famille.NUANCE).vive, fontSize = 15.sp)
    Liste(verticalArrangement = Arrangement.spacedBy(8.dp), etat) {
        items(mots, key = { it }) { mot ->
            Row(
                Modifier.fillMaxWidth().verre(18.dp).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    afficher(mot), Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (mot in enregistres) {
                    BoutonVerre("▶", 16.sp, Modifier.size(46.dp), teintes(Famille.RELANCE).seconde, 0.45f, 16.dp) { ecouter(mot) }
                    BoutonVerre("✕", 16.sp, Modifier.size(46.dp), rayon = 16.dp) { effacer(mot) }
                }
                BoutonMaintenu(
                    if (enCours == mot) "● Parle" else "Parler", Modifier.width(84.dp).height(46.dp),
                    teintes(Famille.BLOCAGE).seconde, { debut(mot) }, fin
                )
            }
        }
    }
}
