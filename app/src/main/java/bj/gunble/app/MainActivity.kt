package bj.gunble.app

import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer

/** Adresse publique du projet (README de gunble), proposée comme destinataire de l'envoi. */
private const val CONTACT = "julestodjinou1@gmail.com"

class Etat(app: Application) : AndroidViewModel(app) {
    private val depot = Depot(app)
    val carnet = Carnet(app)
    var dico by mutableStateOf<Dictionnaire?>(null)
        private set
    var message by mutableStateOf("")
        private set

    /** Augmente à chaque réponse : les écrans se redessinent. */
    var tour by mutableIntStateOf(0)
        private set

    init {
        viewModelScope.launch {
            dico = withContext(Dispatchers.IO) { depot.charger() }
            actualiser(silencieux = true)
        }
    }

    fun actualiser(silencieux: Boolean = false) {
        val actuel = dico ?: return
        if (!silencieux) message = "Recherche d'une mise à jour…"
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { depot.mettreAJour(actuel.version) } }
            r.getOrNull()?.let { dico = it }
            message = when {
                r.isFailure -> if (silencieux) "" else "Pas de mise à jour possible (réseau). Le dictionnaire reste utilisable."
                r.getOrNull() != null -> "Dictionnaire mis à jour."
                else -> if (silencieux) "" else "Le dictionnaire est à jour."
            }
        }
    }

    fun repondre(r: Reponse) {
        carnet.reponses[carnet.clef(r.bloc, r.cle)] = r
        sauver()
    }

    fun annuler(r: Reponse) {
        carnet.reponses.remove(carnet.clef(r.bloc, r.cle))
        sauver()
    }

    fun sauver() {
        carnet.enregistrer()
        tour++
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Theme { Ecran() } }
    }
}

@Composable
fun Theme(contenu: @Composable () -> Unit) {
    val couleurs = if (isSystemInDarkTheme())
        darkColorScheme(primary = Color(0xFF95A6FF), secondary = Color(0xFFE2B85C), background = Color(0xFF0F1220), surface = Color(0xFF171B2D))
    else
        lightColorScheme(primary = Color(0xFF2B3C9B), secondary = Color(0xFFB5842A), background = Color(0xFFF2F3F8), surface = Color.White)
    MaterialTheme(colorScheme = couleurs, content = contenu)
}

private val ONGLETS = listOf("Chercher" to "⌕", "Vérifier" to "✓", "Questions" to "?", "Moi" to "☺")

@Composable
fun Ecran(etat: Etat = viewModel()) {
    var onglet by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                ONGLETS.forEachIndexed { i, (nom, signe) ->
                    NavigationBarItem(selected = onglet == i, onClick = { onglet = i }, icon = { Text(signe, fontSize = 20.sp) }, label = { Text(nom) })
                }
            }
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges).imePadding()) {
            val dico = etat.dico
            if (dico == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else when (onglet) {
                0 -> Chercher(dico)
                1 -> Verifier(etat, dico)
                2 -> Questions(etat, dico)
                else -> Moi(etat, dico)
            }
        }
    }
}

// --- Champs de saisie en gun ----------------------------------------------------------------------

private val LETTRES = listOf("ɛ", "ɔ", "ɖ", "ẹ", "ọ", "ŋ")
private val TONS = listOf("´" to "́", "`" to "̀", "ˆ" to "̂", "˜" to "̃")

@Composable
fun ChampGun(valeur: TextFieldValue, change: (TextFieldValue) -> Unit, titre: String, lignes: Int = 1) {
    fun inserer(t: String) {
        val avant = valeur.text.substring(0, valeur.selection.min)
        val apres = valeur.text.substring(valeur.selection.max)
        val debut = Normalizer.normalize(avant + t, Normalizer.Form.NFC)
        change(TextFieldValue(debut + apres, TextRange(debut.length)))
    }
    Column {
        OutlinedTextField(valeur, change, Modifier.fillMaxWidth(), label = { Text(titre) }, singleLine = lignes == 1, minLines = lignes)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LETTRES.forEach { l -> AssistChip(onClick = { inserer(l) }, label = { Text(l, fontSize = 18.sp) }) }
            TONS.forEach { (vu, t) -> AssistChip(onClick = { inserer(t) }, label = { Text("◌$vu", fontSize = 18.sp) }) }
        }
    }
}

@Composable
fun ChampTexte(valeur: String, change: (String) -> Unit, titre: String) =
    OutlinedTextField(valeur, change, Modifier.fillMaxWidth(), label = { Text(titre) })

// --- Chercher ---------------------------------------------------------------------------------------

@Composable
fun Chercher(dico: Dictionnaire) {
    var texte by rememberSaveable { mutableStateOf("") }
    var ouverte by rememberSaveable { mutableStateOf<String?>(null) }
    val fiche = remember(ouverte, dico) { dico.entrees.find { it.id == ouverte } }
    if (fiche != null) {
        BackHandler { ouverte = null }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = { ouverte = null }) { Text("‹ Retour") }
            Fiche(fiche)
        }
        return
    }
    val resultats = remember(texte, dico) { Recherche.chercher(dico.entrees, texte) }
    val expressions = remember(texte, dico) {
        val g = Recherche.cleGun(texte)
        val f = Recherche.cleFr(texte)
        if (f.length < 3) emptyList() else dico.expressions.filter { g in Recherche.cleGun(it.gun) || f in Recherche.cleFr(it.fr) }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            texte, { texte = it }, Modifier.fillMaxWidth().padding(vertical = 12.dp), singleLine = true,
            label = { Text("Un mot en gun ou en français") },
            supportingText = { Text("Les tons ne sont pas nécessaires : « ohu » trouve ohù et ohú.") },
            trailingIcon = { if (texte.isNotEmpty()) TextButton(onClick = { texte = "" }) { Text("✕") } },
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (texte.isBlank()) item {
                Text("${dico.entrees.size} mots, dont ${dico.entrees.count { it.relue }} relus par un locuteur.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (resultats.isEmpty() && expressions.isEmpty()) item { Text("Aucun résultat pour « $texte ».") }
            items(resultats, key = { it.id }) { e ->
                Card(Modifier.fillMaxWidth().clickable { ouverte = e.id }) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MotGun(e.mot, 22)
                            Text(if (e.relue) "relu" else "proposé", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                        }
                        Text(e.resume)
                    }
                }
            }
            items(expressions, key = { it.id }) { x ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        MotGun(x.gun, 20)
                        Text(x.fr)
                        Text(x.motAMot.joinToString("  ") { (m, g) -> "$m « $g »" }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun MotGun(mot: String, taille: Int) = Text(mot, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = taille.sp)

@Composable
fun Fiche(e: Entree) {
    MotGun(e.mot, 38)
    if (e.prononciation.isNotEmpty()) Text(e.prononciation, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
        listOfNotNull(
            e.categorie.replace('_', ' '),
            if (e.relue) "relu par " + e.reluPar.joinToString().ifEmpty { "un locuteur" } else "proposé, à vérifier",
            if (e.confirme) "confirmé par le Wiktionnaire" else null,
        ).joinToString(" · "),
        fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary,
    )
    e.sens.forEachIndexed { i, s ->
        HorizontalDivider()
        Text((if (e.sens.size > 1) "${i + 1}. " else "") + s.fr, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        if (s.en.isNotEmpty()) Text(s.en, color = MaterialTheme.colorScheme.onSurfaceVariant)
        s.exemples.forEach { Citation(it) }
    }
    if (e.variantes.isNotEmpty()) Text("Autres graphies : " + e.variantes.take(6).joinToString(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Citation(x: Exemple) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(12.dp)) {
        Text(x.gun, fontFamily = FontFamily.Serif, fontSize = 17.sp)
        if (x.fr.isNotEmpty()) Text(x.fr)
        if (x.source.isNotEmpty()) Text(x.source, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// --- Vérifier ----------------------------------------------------------------------------------------

@Composable
fun Verifier(etat: Etat, dico: Dictionnaire) {
    var noms by rememberSaveable { mutableStateOf(false) }
    var saut by rememberSaveable { mutableIntStateOf(0) }
    val file = remember(dico, noms, etat.tour) {
        dico.entrees.filter { it.nomPropre == noms && it.statut != "validated" && !etat.carnet.aRepondu("reponses", it.id) }
            .sortedWith(compareBy<Entree> { it.relue }.thenByDescending { it.frequence }.thenBy { it.mot })
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(noms, { noms = !noms; saut = 0 }, label = { Text("Noms propres") })
            Text("${file.size} à vérifier", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (file.isEmpty()) {
            Text("Tout est vérifié ici. Merci !")
            return@Column
        }
        val e = file[saut % file.size]
        var mode by remember(e.id) { mutableStateOf("") }
        var sens by remember(e.id) { mutableStateOf("") }
        var exemple by remember(e.id) { mutableStateOf(TextFieldValue("")) }
        var note by remember(e.id) { mutableStateOf("") }
        fun repondre(v: String) = etat.repondre(
            Reponse("reponses", e.id, e.mot, v, sens = sens.trim(), exemple = exemple.text.trim(), note = note.trim())
        )
        Fiche(e)
        HorizontalDivider()
        if (mode.isEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ repondre("juste") }, Modifier.weight(1f)) { Text("✓ Juste") }
                OutlinedButton({ mode = "faux" }, Modifier.weight(1f)) { Text("✗ Faux") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ sens = e.resume; mode = "corrige" }, Modifier.weight(1f)) { Text("Corriger") }
                OutlinedButton({ saut = (saut + 1) % file.size }, Modifier.weight(1f)) { Text("Passer") }
            }
        } else {
            ChampTexte(sens, { sens = it }, if (mode == "faux") "Le bon sens, si tu le connais" else "Le sens juste")
            ChampGun(exemple, { exemple = it }, "Une phrase en gun (facultatif)", 2)
            ChampTexte(note, { note = it }, "Ton, autre forme, région… (facultatif)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ repondre(mode) }) { Text("Enregistrer") }
                TextButton({ mode = "" }) { Text("Annuler") }
            }
        }
    }
}

// --- Questions : collecter et expliquer -----------------------------------------------------------------

@Composable
fun Questions(etat: Etat, dico: Dictionnaire) {
    var expliquer by rememberSaveable { mutableStateOf(true) }
    var saut by rememberSaveable { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(expliquer, { expliquer = true; saut = 0 }, label = { Text("Expliquer un mot gun") })
            FilterChip(!expliquer, { expliquer = false; saut = 0 }, label = { Text("Dire en gun") })
        }
        if (expliquer) {
            val file = remember(dico, etat.tour) { dico.aExpliquer.filter { !etat.carnet.aRepondu("explications", it.mot) } }
            if (file.isEmpty()) {
                Text("Tous les mots ont une réponse. Merci !")
                return@Column
            }
            val w = file[saut % file.size]
            var sens by remember(w.mot) { mutableStateOf("") }
            var note by remember(w.mot) { mutableStateOf("") }
            Text("Que veut dire… (${file.size} restants)", color = MaterialTheme.colorScheme.onSurfaceVariant)
            MotGun(w.mot, 38)
            w.exemples.forEach { Citation(it) }
            ChampTexte(sens, { sens = it }, "Son sens en français")
            ChampTexte(note, { note = it }, "Remarque (facultatif)")
            fun repondre(v: String) = etat.repondre(Reponse("explications", w.mot, w.mot, v, sens = sens.trim(), note = note.trim()))
            Button({ repondre("propose") }, enabled = sens.isNotBlank()) { Text("Enregistrer") }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ repondre("sais_pas") }) { Text("Je ne sais pas") }
                OutlinedButton({ repondre("pas_gun") }) { Text("Pas un mot gun") }
                TextButton({ saut = (saut + 1) % file.size }) { Text("Passer") }
            }
        } else {
            val file = remember(dico, etat.tour) { dico.aCollecter.filter { !etat.carnet.aRepondu("collecte", it.fr) } }
            if (file.isEmpty()) {
                Text("Tous les mots ont une réponse. Merci !")
                return@Column
            }
            val w = file[saut % file.size]
            var gun by remember(w.fr) { mutableStateOf(TextFieldValue("")) }
            var exemple by remember(w.fr) { mutableStateOf(TextFieldValue("")) }
            Text("Comment dit-on en gun… (${file.size} restants)", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(w.fr, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            ChampGun(gun, { gun = it }, "Le mot en gun")
            ChampGun(exemple, { exemple = it }, "Une phrase (facultatif)", 2)
            fun repondre(v: String) = etat.repondre(Reponse("collecte", w.fr, w.fr, v, gun = gun.text.trim(), exemple = exemple.text.trim()))
            Button({ repondre("propose") }, enabled = gun.text.isNotBlank()) { Text("Enregistrer") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ repondre("sais_pas") }) { Text("Je ne sais pas") }
                TextButton({ saut = (saut + 1) % file.size }) { Text("Passer") }
            }
        }
    }
}

// --- Moi : identité, envoi, réponses ------------------------------------------------------------------------

@Composable
fun Moi(etat: Etat, dico: Dictionnaire) {
    val ctx = LocalContext.current
    val c = etat.carnet
    var nom by remember { mutableStateOf(c.nom) }
    var region by remember { mutableStateOf(c.region) }
    var accord by remember { mutableStateOf(c.accord) }
    val reponses = remember(etat.tour) { c.reponses.values.sortedByDescending { it.date } }
    fun noter() {
        c.nom = nom
        c.region = region
        c.accord = accord
        etat.sauver()
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Mes contributions", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                ChampTexte(nom, { nom = it; noter() }, "Nom ou pseudonyme")
                ChampTexte(region, { region = it; noter() }, "Région (Porto-Novo, Adjarra, Badagry…)")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(accord, { accord = it; noter() })
                    Text("J'accepte que mes réponses et ce nom soient publiés avec le dictionnaire (licence CC BY-SA 4.0).", fontSize = 14.sp)
                }
                Button(
                    enabled = reponses.isNotEmpty() && nom.isNotBlank() && accord,
                    onClick = {
                        val f = File(File(ctx.cacheDir, "envoi").apply { mkdirs() }, "gunble-contributions.txt")
                        f.writeText(c.export())
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fichiers", f)
                        val envoi = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_EMAIL, arrayOf(CONTACT))
                            putExtra(Intent.EXTRA_SUBJECT, "Contributions Gunble de ${nom.trim()}")
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newRawUri("", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(Intent.createChooser(envoi, "Envoyer à Gunble"))
                        c.dernierEnvoi = maintenant()
                        etat.sauver()
                    },
                ) { Text("Envoyer mes ${reponses.size} réponses") }
                Text(
                    "Rien ne part sans toi : l'envoi ouvre WhatsApp, l'e-mail ou une autre application de ton choix." +
                        if (c.dernierEnvoi.isNotEmpty()) " Dernier envoi préparé : ${c.dernierEnvoi.take(10)}." else "",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()
                Text("Dictionnaire du ${dico.date} (version ${dico.version})", fontSize = 13.sp)
                OutlinedButton({ etat.actualiser() }) { Text("Mettre à jour le dictionnaire") }
                if (etat.message.isNotEmpty()) Text(etat.message)
                Text(
                    "Gunble, projet de Jules TODJINOU. Données CC BY-SA 4.0 : Gunble et ses contributeurs, ECC-Cantiques, Wiktionnaire, Wikipédia en gun.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()
            }
        }
        items(reponses, key = { c.clef(it.bloc, it.cle) }) { r ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.mot, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOf(r.verdict.replace('_', ' '), r.gun, r.sens, r.exemple, r.note).filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton({ etat.annuler(r) }) { Text("Annuler") }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
