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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
fun Panneau(titre: String, retour: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
    FondAnime(Famille.REPOS, horloge(), 0.75f)
    Column(Modifier.fillMaxSize().cadre().padding(12.dp, 0.dp, 12.dp, 12.dp)) {
        Barre(titre, retour)
        contenu()
    }
}

/** Ligne de liste classique. */
@Composable
fun Ligne(
    titre: String, detail: String = "", couleur: Color = Color.White, action: (() -> Unit)? = null,
    fin: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (action != null) Modifier.clickable(onClick = action) else Modifier)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(titre, color = couleur, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, color = Gris, fontSize = 14.sp)
        }
        fin()
    }
    Trait()
}

@Composable
fun Section(texte: String) =
    Text(texte, Modifier.padding(start = 12.dp, top = 22.dp, bottom = 4.dp), color = Bleu, fontSize = 14.sp)

/** Liste qui défile sous l'en-tête fixe du panneau. */
@Composable
fun ColumnScope.Liste(
    etat: LazyListState = rememberLazyListState(),
    contenu: LazyListScope.() -> Unit
) = LazyColumn(
    Modifier.weight(1f, fill = false).aplat(22.dp, force = 0.08f).fonduSousEnTete { etat.canScrollBackward }, etat, content = contenu
)

@Composable
fun Aide(texte: String) =
    Text(texte, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = Gris, fontSize = 14.sp)

// ---------- Morceaux ----------

@Composable
fun PanneauMorceaux(
    morceaux: List<Morceau>, enCours: Morceau?, surScene: Boolean,
    lancer: (Morceau) -> Unit, changer: (List<Morceau>) -> Unit, ouvrir: (Int) -> Unit, retour: () -> Unit
) {
    // Indice modifié, -1 pour un nouveau morceau.
    var edite by remember { mutableStateOf<Int?>(null) }
    Panneau("Morceaux", retour) {
        Liste {
            itemsIndexed(morceaux) { i, m ->
                Ligne(
                    m.titre, m.resume, if (m == enCours) Bleu else Color.White,
                    action = { if (surScene) lancer(m) else ouvrir(i) }
                ) { if (surScene) Icone("✎", 18.sp, Gris) { edite = i } else Valeur("›") }
            }
            item { Ligne("+ Ajouter", couleur = Bleu, action = { edite = -1 }) }
        }
    }
    if (edite == -1 && !surScene) {
        FicheTitre("", { titre ->
            edite = null
            changer(morceaux + Morceau(titre))
            ouvrir(morceaux.size)
        }) { edite = null }
    } else edite?.let { i ->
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
            monter = if (i > 0) ({
                changer(morceaux.toMutableList().apply { add(i - 1, removeAt(i)) })
                edite = null
            }) else null,
            fermer = { edite = null }
        )
    }
}

@Composable
private fun FicheMorceau(m: Morceau?, garder: (Morceau) -> Unit, supprimer: () -> Unit, monter: (() -> Unit)?, fermer: () -> Unit) {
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
                    tempo, { tempo = it.filter(Char::isDigit).take(3) }, label = { Text("Tempo (34 à 240)") },
                    singleLine = true, isError = !tempoValide,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                TextButton({ mesure = if (mesure == 4) 3 else 4 }) { Text("Mesure : $mesure temps") }
                Row {
                    if (monter != null) TextButton(monter) { Text("↑ Monter") }
                    if (m != null) TextButton(supprimer) { Text("Supprimer", color = teintes(Famille.BLOCAGE).vive) }
                }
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
fun FicheTitre(ancien: String, garder: (String) -> Unit, fermer: () -> Unit) {
    var titre by remember { mutableStateOf(ancien) }
    AlertDialog(
        onDismissRequest = fermer,
        title = { Text("Titre du morceau") },
        text = { OutlinedTextField(titre, { titre = it.take(60) }, singleLine = true) },
        confirmButton = { TextButton({ garder(titre.trim()) }, enabled = titre.isNotBlank()) { Text("OK") } },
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
    ouvrirMorceaux: () -> Unit, ouvrirVoix: () -> Unit, retour: () -> Unit,
    separation: Boolean = false, basculerSeparation: () -> Unit = {}, avis: String = "",
    sauvegarder: (() -> Unit)? = null, restaurer: () -> Unit = {}
) = Panneau("Préparer le concert", retour) {
    if (avis.isNotEmpty()) Aide(avis)
    Liste {
        item { Ligne("Morceaux", action = ouvrirMorceaux) { Text("›", Modifier.padding(end = 12.dp), color = Gris, fontSize = 22.sp) } }
        item { Ligne("Voix du groupe", action = ouvrirVoix) { Text("›", Modifier.padding(end = 12.dp), color = Gris, fontSize = 22.sp) } }
        item { Ligne("M'annoncer les mots", if (maVoix) "" else "Ton téléphone vibre", action = basculerVoix) { Switch(maVoix, { basculerVoix() }, Modifier.padding(end = 8.dp)) } }
        item { Ligne("Battement visuel", action = basculerBattement) { Switch(battementVisuel, { basculerBattement() }, Modifier.padding(end = 8.dp)) } }
        item {
            Ligne("Piste à gauche, voix à droite", "Le public n'entend pas les annonces", action = basculerSeparation) {
                Switch(separation, { basculerSeparation() }, Modifier.padding(end = 8.dp))
            }
        }
        if (sauvegarder != null) {
            item { Ligne("Sauvegarder", action = sauvegarder) { Valeur("›") } }
            item { Ligne("Restaurer", action = restaurer) { Valeur("›") } }
        }
        item { Section("Pédale Bluetooth") }
        items(ActionPedale.entries) { a ->
            val attente = apprentissage == a
            Ligne(a.nom, action = { apprendre(if (attente) null else a) }) {
                Text(
                    when {
                        attente -> "Appuie sur la pédale"
                        touches[a] == null -> "—"
                        else -> nomTouche(touches.getValue(a))
                    },
                    Modifier.padding(end = 12.dp), color = if (attente) teintes(Famille.NUANCE).vive else Gris, fontSize = 15.sp
                )
            }
        }
    }
}

private fun nomTouche(code: Int) =
    KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").replace('_', ' ').lowercase()

// ---------- Voix du groupe ----------

@Composable
fun PanneauVoix(
    mots: List<String>, enregistres: Set<String>, enCours: String?, avis: String,
    debut: (String) -> Unit, fin: () -> Unit, ecouter: (String) -> Unit, effacer: (String) -> Unit, retour: () -> Unit,
    etat: LazyListState = rememberLazyListState()
) = Panneau("Voix du groupe", retour) {
    if (avis.isNotEmpty()) Text(avis, Modifier.padding(12.dp, 6.dp), color = teintes(Famille.NUANCE).vive, fontSize = 14.sp)
    else Aide("Maintiens ● et parle.")
    Liste(etat) {
        items(mots, key = { it }) { mot ->
            val fait = mot in enregistres
            Ligne(afficher(mot)) {
                if (fait) {
                    Icone("✕", 16.sp, Gris) { effacer(mot) }
                    Icone("▶", 16.sp, teintes(Famille.RELANCE).vive) { ecouter(mot) }
                }
                BoutonMaintenu("●", Modifier.size(44.dp), teintes(Famille.BLOCAGE).vive, { debut(mot) }, fin)
            }
        }
    }
}
