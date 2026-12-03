package bj.gunble.app

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.content.FileProvider
import java.io.File

/** Adresse publique du projet (README de gunble), proposée comme destinataire de l'envoi. */
private const val CONTACT = "julestodjinou1@gmail.com"

/** Page qui défile sous l'ombre du bas. */
@Composable
private fun Defilante(actions: (@Composable BoxScope.() -> Unit)? = null, contenu: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(start = MARGE.u, end = MARGE_D.u, top = 32.u, bottom = 270.u),
        verticalArrangement = Arrangement.spacedBy(16.u), content = contenu,
    )
    OmbreHaute()
    OmbreBasse(if (actions != null) 290 else 235)
    if (actions != null) actions()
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
    val choix = @Composable { Choix(listOf("Mots", "Noms propres"), if (noms) 1 else 0) { noms = it == 1; saut = 0 } }
    if (file.isEmpty()) {
        Defilante {
            choix()
            Dur("Tout est vérifié ici. Merci !")
        }
        return
    }
    val e = file[saut % file.size]
    var mode by remember(e.id) { mutableStateOf("") }
    var sens by remember(e.id) { mutableStateOf("") }
    var exemple by remember(e.id) { mutableStateOf(TextFieldValue("")) }
    var note by remember(e.id) { mutableStateOf("") }
    fun repondre(v: String) = etat.repondre(
        Reponse("reponses", e.id, e.mot, v, sens = sens.trim(), exemple = exemple.text.trim(), note = note.trim())
    )
    // à droite du G, toujours sous le pouce
    val actions: @Composable BoxScope.() -> Unit = {
        Column(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(start = 186.u, end = MARGE_D.u, bottom = 66.u),
            verticalArrangement = Arrangement.spacedBy(9.u),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.u)) {
                Bouton("Juste", Modifier.weight(1f), Vert, formeGrille(true, false, true, false)) { repondre("juste") }
                Bouton("Faux", Modifier.weight(1f), Orange, formeGrille(true, false, false, true)) { mode = "faux" }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(9.u)) {
                Bouton("Corriger", Modifier.weight(1f), Gris, formeGrille(false, true, true, false)) { sens = e.resume; mode = "corrige" }
                Bouton("Passer", Modifier.weight(1f), Gris, formeGrille(false, true, false, true)) { saut = (saut + 1) % file.size }
            }
        }
    }
    // chaque mot repart du haut de la page
    key(e.id) {
        Defilante(if (mode.isEmpty()) actions else null) {
            choix()
            Dur("${nombre(file.size)} à vérifier", taille = 22, couleur = Doux)
            Fiche(e)
            if (mode.isNotEmpty()) {
                ChampTexte(sens, { sens = it }, if (mode == "faux") "Le bon sens, si tu le connais" else "Le sens juste")
                ChampGun(exemple, { exemple = it }, "Une phrase en gun (facultatif)", 2)
                ChampTexte(note, { note = it }, "Ton, autre forme, région… (facultatif)")
                Row(horizontalArrangement = Arrangement.spacedBy(9.u)) {
                    Bouton("Annuler", Modifier.weight(1f), Gris, formeGrille(true, true, true, false)) { mode = "" }
                    Bouton("Enregistrer", Modifier.weight(1f), forme = formeGrille(true, true, false, true)) { repondre(mode) }
                }
            }
        }
    }
}

// --- Questions : collecter et expliquer -----------------------------------------------------------------

@Composable
fun Questions(etat: Etat, dico: Dictionnaire) = Defilante {
    var expliquer by rememberSaveable { mutableStateOf(true) }
    var saut by rememberSaveable { mutableIntStateOf(0) }
    Choix(listOf("Expliquer", "Dire en gun"), if (expliquer) 0 else 1) { expliquer = it == 0; saut = 0 }
    if (expliquer) {
        val file = remember(dico, etat.tour) { dico.aExpliquer.filter { !etat.carnet.aRepondu("explications", it.mot) } }
        if (file.isEmpty()) {
            Dur("Tous les mots ont une réponse. Merci !")
            return@Defilante
        }
        val w = file[saut % file.size]
        var sens by remember(w.mot) { mutableStateOf("") }
        var note by remember(w.mot) { mutableStateOf("") }
        Dur("Que veut dire… (${nombre(file.size)} restants)", taille = 22, couleur = Doux)
        Mot(w.mot, taille = if (w.mot.length > 12) 52 else 71, gras = true, couleur = Color.White.copy(alpha = 0.81f))
        Column(verticalArrangement = Arrangement.spacedBy(9.u)) {
            w.exemples.forEachIndexed { i, x -> Citation(x, i == 0, i == w.exemples.lastIndex) }
        }
        ChampTexte(sens, { sens = it }, "Son sens en français")
        ChampTexte(note, { note = it }, "Remarque (facultatif)")
        fun repondre(v: String) = etat.repondre(Reponse("explications", w.mot, w.mot, v, sens = sens.trim(), note = note.trim()))
        Bouton("Enregistrer", Modifier.fillMaxWidth(), actif = sens.isNotBlank()) { repondre("propose") }
        Row(horizontalArrangement = Arrangement.spacedBy(9.u)) {
            Bouton("Je ne sais pas", Modifier.weight(1f), Gris, formeGrille(true, false, true, false)) { repondre("sais_pas") }
            Bouton("Pas du gun", Modifier.weight(1f), Gris, formeGrille(true, false, false, true)) { repondre("pas_gun") }
        }
        Bouton("Passer", Modifier.fillMaxWidth(), Gris, formeGrille(false, true, true, true)) { saut = (saut + 1) % file.size }
    } else {
        val file = remember(dico, etat.tour) { dico.aCollecter.filter { !etat.carnet.aRepondu("collecte", it.fr) } }
        if (file.isEmpty()) {
            Dur("Tous les mots ont une réponse. Merci !")
            return@Defilante
        }
        val w = file[saut % file.size]
        var gun by remember(w.fr) { mutableStateOf(TextFieldValue("")) }
        var exemple by remember(w.fr) { mutableStateOf(TextFieldValue("")) }
        Dur("Comment dit-on en gun… (${nombre(file.size)} restants)", taille = 22, couleur = Doux)
        Mot(w.fr, taille = if (w.fr.length > 12) 52 else 66, gras = true, couleur = Color.White.copy(alpha = 0.81f))
        ChampGun(gun, { gun = it }, "Le mot en gun")
        ChampGun(exemple, { exemple = it }, "Une phrase (facultatif)", 2)
        fun repondre(v: String) = etat.repondre(Reponse("collecte", w.fr, w.fr, v, gun = gun.text.trim(), exemple = exemple.text.trim()))
        Bouton("Enregistrer", Modifier.fillMaxWidth(), actif = gun.text.isNotBlank()) { repondre("propose") }
        Row(horizontalArrangement = Arrangement.spacedBy(9.u)) {
            Bouton("Je ne sais pas", Modifier.weight(1f), Gris, formeGrille(true, true, true, false)) { repondre("sais_pas") }
            Bouton("Passer", Modifier.weight(1f), Gris, formeGrille(true, true, false, true)) { saut = (saut + 1) % file.size }
        }
    }
}

// --- Profil : identité, envoi, réponses ------------------------------------------------------------------------

@Composable
fun Profil(etat: Etat) = Defilante {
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
    ChampTexte(nom, { nom = it; noter() }, "Nom ou pseudonyme")
    ChampTexte(region, { region = it; noter() }, "Région (Porto-Novo, Adjarra, Badagry…)")
    Row(Modifier.clickable { accord = !accord; noter() }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            accord, { accord = it; noter() },
            colors = CheckboxDefaults.colors(checkedColor = Vert, checkmarkColor = Color.White, uncheckedColor = Doux),
        )
        Dur("J'accepte que mes réponses et ce nom soient publiés avec le dictionnaire (licence CC BY-SA 4.0).", taille = 22, couleur = Doux)
    }
    val libelle = when (reponses.size) {
        0 -> "Aucune réponse à envoyer"
        1 -> "Envoyer ma réponse"
        else -> "Envoyer mes ${nombre(reponses.size)} réponses"
    }
    Bouton(libelle, Modifier.fillMaxWidth(), actif = reponses.isNotEmpty() && nom.isNotBlank() && accord) {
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
    }
    Dur(
        "Rien ne part sans toi : l'envoi ouvre WhatsApp, l'e-mail ou une autre application de ton choix." +
            if (c.dernierEnvoi.isNotEmpty()) " Dernier envoi préparé : ${c.dernierEnvoi.take(10)}." else "",
        taille = 21, couleur = Doux,
    )
    if (reponses.isNotEmpty()) {
        Dur("Mes réponses", Modifier.padding(top = 14.u), taille = 30, gras = true)
        var combien by rememberSaveable { mutableIntStateOf(30) }
        val vues = reponses.take(combien)
        Column(verticalArrangement = Arrangement.spacedBy(9.u)) {
            vues.forEachIndexed { i, r ->
                Row(
                    Modifier.fillMaxWidth().clip(formeItem(i == 0, i == vues.lastIndex)).background(Gris).heightIn(min = 84.u)
                        .padding(start = 22.u, end = 18.u, top = 10.u, bottom = 10.u),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Mot(r.mot, taille = 30, gras = true)
                        Mot(
                            listOf(r.verdict.replace('_', ' '), r.gun, r.sens, r.exemple, r.note).filter { it.isNotBlank() }.joinToString(" · "),
                            taille = 21, couleur = Doux,
                        )
                    }
                    Croix("Annuler cette réponse") { etat.annuler(r) }
                }
            }
        }
        if (reponses.size > combien) Bouton("Voir la suite", Modifier.fillMaxWidth(), Gris) { combien += 50 }
    }
}

// --- Réglages : données et crédits -------------------------------------------------------------------------------

@Composable
fun Reglages(etat: Etat, dico: Dictionnaire) = Defilante {
    val lignes = listOf(
        nombre(dico.entrees.size) to "mots et noms",
        nombre(dico.entrees.count { it.relue }) to "relus par des locuteurs",
        nombre(dico.expressions.size) to "expressions",
    )
    Column(verticalArrangement = Arrangement.spacedBy(9.u)) {
        lignes.forEachIndexed { i, (n, nom) ->
            Row(
                Modifier.fillMaxWidth().clip(formeItem(i == 0, i == lignes.lastIndex)).background(Gris).heightIn(min = 84.u)
                    .padding(horizontal = 22.u),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.u),
            ) {
                Dur(n, taille = 38, gras = true)
                Dur(nom, taille = 24, couleur = Doux)
            }
        }
    }
    Dur("Dictionnaire du ${dico.date}, version ${dico.version}", taille = 22, couleur = Doux)
    Bouton("Mettre à jour le dictionnaire", Modifier.fillMaxWidth()) { etat.actualiser() }
    if (etat.message.isNotEmpty()) Dur(etat.message, taille = 24)
    Dur("À propos", Modifier.padding(top = 14.u), taille = 30, gras = true)
    Dur(
        "Gunble ${BuildConfig.VERSION_NAME}, projet de Jules TODJINOU.\n\n" +
            "Données CC BY-SA 4.0 : Gunble et ses contributeurs, ECC-Cantiques, Wiktionnaire, Wikipédia en gun.\n\n" +
            "Polices : TeX Gyre Adventor (licence GUST) et Noto Sans (licence OFL).",
        taille = 22, couleur = Doux,
    )
}
