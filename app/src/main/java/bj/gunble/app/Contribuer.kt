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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
fun Defilante(actions: (@Composable BoxScope.() -> Unit)? = null, contenu: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(start = MARGE.u, end = MARGE.u, top = 28.u, bottom = 270.u),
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
        // d'abord les mots nouveaux proposés par d'autres locuteurs : il leur manque un deuxième avis
        val nouveaux = if (noms) emptyList()
        else dico.communaute.enAttente.filter { !etat.carnet.aRepondu("ajouts", it.cle) }.map { it.enEntree() }
        nouveaux + dico.entrees.filter { it.nomPropre == noms && it.statut != "validated" && !etat.carnet.aRepondu("reponses", it.id) }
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
    val nouveau = e.id.startsWith(PREFIXE_NOUVEAU)
    fun repondre(v: String) = etat.repondre(
        if (nouveau) Reponse(
            // même clé que la proposition : le vote s'y ajoute ; « juste » reprend le sens proposé
            "ajouts", e.id.removePrefix(PREFIXE_NOUVEAU), e.mot, v, sens = if (v == "juste") e.resume else sens.trim(),
            gun = e.mot, exemple = exemple.text.trim(), note = note.trim(),
        )
        else Reponse("reponses", e.id, e.mot, v, sens = sens.trim(), exemple = exemple.text.trim(), note = note.trim())
    )
    // à droite du G, toujours sous le pouce
    val actions: @Composable BoxScope.() -> Unit = {
        Column(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(start = 164.u, end = MARGE.u, bottom = 66.u),
            verticalArrangement = Arrangement.spacedBy(JOINT.u),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
                Bouton("Juste", Modifier.weight(1f), Vert, formeBloc(true, false, true, false)) { repondre("juste") }
                Bouton("Faux", Modifier.weight(1f), Orange, formeBloc(true, false, false, true)) { mode = "faux" }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
                Bouton("Corriger", Modifier.weight(1f), Gris, formeBloc(false, true, true, false)) { sens = e.resume; mode = "corrige" }
                Bouton("Passer", Modifier.weight(1f), Gris, formeBloc(false, true, false, true)) { saut = (saut + 1) % file.size }
            }
        }
    }
    // chaque mot repart du haut de la page
    key(e.id) {
        Defilante(if (mode.isEmpty()) actions else null) {
            choix()
            Dur("${nombre(file.size)} à vérifier", taille = 22, couleur = Doux)
            if (nouveau) Dur("Un locuteur propose ce mot. Est-il juste, avec ce sens ?", taille = 22, couleur = Doux)
            Fiche(e)
            if (mode.isNotEmpty()) {
                ChampTexte(sens, { sens = it }, if (mode == "faux") "Le bon sens, si tu le connais" else "Le sens juste")
                ChampGun(exemple, { exemple = it }, "Une phrase en ${etat.langue.mot} (facultatif)", 2)
                ChampTexte(note, { note = it }, "Ton, autre forme, région… (facultatif)")
                Row(horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
                    Bouton("Annuler", Modifier.weight(1f), Gris, formeBloc(true, true, true, false)) { mode = "" }
                    Bouton("Enregistrer", Modifier.weight(1f), Vert, formeBloc(true, true, false, true)) { repondre(mode) }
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
    Choix(listOf("Expliquer", "Dire en ${etat.langue.mot}"), if (expliquer) 0 else 1) { expliquer = it == 0; saut = 0 }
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
        Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
            Bouton("Enregistrer", Modifier.fillMaxWidth(), Vert, formeBloc(bas = false), actif = sens.isNotBlank()) { repondre("propose") }
            Row(horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
                Bouton("Je ne sais pas", Modifier.weight(1f), GrisClair, formeBloc(false, false)) { repondre("sais_pas") }
                Bouton("Pas du ${etat.langue.mot}", Modifier.weight(1f), Orange, formeBloc(false, false)) { repondre("pas_gun") }
            }
            Bouton("Passer", Modifier.fillMaxWidth(), Gris, formeBloc(haut = false)) { saut = (saut + 1) % file.size }
        }
    } else {
        val file = remember(dico, etat.tour) { dico.aCollecter.filter { !etat.carnet.aRepondu("collecte", it.fr) } }
        if (file.isEmpty()) {
            Dur("Tous les mots ont une réponse. Merci !")
            return@Defilante
        }
        val w = file[saut % file.size]
        var gun by remember(w.fr) { mutableStateOf(TextFieldValue("")) }
        var exemple by remember(w.fr) { mutableStateOf(TextFieldValue("")) }
        Dur("Comment dit-on en ${etat.langue.mot}… (${nombre(file.size)} restants)", taille = 22, couleur = Doux)
        Mot(w.fr, taille = if (w.fr.length > 12) 52 else 66, gras = true, couleur = Color.White.copy(alpha = 0.81f))
        ChampGun(gun, { gun = it }, "Le mot en ${etat.langue.mot}")
        ChampGun(exemple, { exemple = it }, "Une phrase (facultatif)", 2)
        fun repondre(v: String) = etat.repondre(Reponse("collecte", w.fr, w.fr, v, gun = gun.text.trim(), exemple = exemple.text.trim()))
        Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
            Bouton("Enregistrer", Modifier.fillMaxWidth(), Vert, formeBloc(bas = false), actif = gun.text.isNotBlank()) { repondre("propose") }
            Row(horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
                Bouton("Je ne sais pas", Modifier.weight(1f), GrisClair, formeBloc(haut = false, droite = false)) { repondre("sais_pas") }
                Bouton("Passer", Modifier.weight(1f), Gris, formeBloc(haut = false, gauche = false)) { saut = (saut + 1) % file.size }
            }
        }
    }
}

// --- Revoir : une autre définition, un exemple ------------------------------------------------------------------

/**
 * Depuis une fiche : proposer une autre définition, un exemple, ou les deux. Chaque proposition est une ligne datée
 * (aucune n'en écrase une autre) ; les autres l'aiment ou non, et la plus aimée passe devant la définition actuelle.
 */
@Composable
fun Revoir(etat: Etat, e: Entree, fini: () -> Unit) = Defilante {
    var sens by rememberSaveable(e.id) { mutableStateOf("") }
    var exemple by remember(e.id) { mutableStateOf(TextFieldValue("")) }
    var traduction by rememberSaveable(e.id) { mutableStateOf("") }
    Dur("Revoir…", taille = 22, couleur = Doux)
    Mot(e.mot, taille = if (e.mot.length > 12) 52 else 71, gras = true, couleur = Color.White.copy(alpha = 0.81f))
    if (e.resume.isNotEmpty()) Mot("Aujourd'hui : " + e.resume, taille = 25, couleur = Doux)
    Dur(
        "Propose une autre définition, un exemple, ou les deux. Plus une proposition est aimée, plus elle compte : " +
            "la plus aimée passe devant. Toutes restent visibles et datées.",
        taille = 23, couleur = Doux,
    )
    ChampTexte(sens, { sens = it }, "Une autre définition en français (facultatif)")
    ChampGun(exemple, { exemple = it }, "Un exemple en ${etat.langue.mot} (facultatif)", 2)
    ChampTexte(traduction, { traduction = it }, "Sa traduction en français (facultatif)")
    Bouton("Envoyer ma proposition", Modifier.fillMaxWidth(), Vert, actif = sens.isNotBlank() || exemple.text.isNotBlank()) {
        // une clé par proposition : <id du mot>~<horodatage>
        etat.repondre(
            Reponse("revoir", "${e.id}~${System.currentTimeMillis().toString(36)}", e.mot, "propose",
                sens = sens.trim(), exemple = exemple.text.trim(), note = traduction.trim()),
        )
        fini()
    }
}

// --- Profil : identité, envoi, réponses ------------------------------------------------------------------------

@Composable
fun Profil(etat: Etat, dico: Dictionnaire, agir: (Action) -> Unit = {}) = Defilante {
    Annonces(etat, "profil", agir)
    val c = etat.carnet
    var nom by remember { mutableStateOf(c.nom) }
    var region by remember { mutableStateOf(c.region) }
    var accord by remember { mutableStateOf(c.accord) }
    val reponses = remember(etat.tour) { c.reponsesIci().sortedByDescending { it.date } }
    fun noter() {
        c.nom = nom
        c.region = region
        c.accord = accord
        etat.sauver()
    }
    val justes = reponses.count { it.verdict == "juste" }
    val corriges = reponses.count { it.verdict == "corrige" || it.verdict == "faux" }
    val proposes = reponses.count { it.verdict == "propose" }
    val attente = if (Serveur.actif) c.enAttente() else reponses.count { it.date > c.dernierEnvoi }
    // où en est chaque réponse auprès des autres locuteurs (le point est fait chaque nuit)
    val suivis = remember(etat.tour, dico) {
        reponses.associate { r -> c.clef(r.bloc, r.cle) to if (r.date > c.envoyeJusqua) "à envoyer" else dico.communaute.suivi(r) }
    }
    val validees = suivis.values.count { it == "validée" }
    if (Serveur.actif) Chiffres(
        listOf(
            listOf(validees to "validées", suivis.values.count { it == "en cours" } to "en cours"),
            listOf(suivis.values.count { it == "discutée" } to "discutées", attente to "à envoyer"),
        )
    )
    else Chiffres(listOf(listOf(justes to "confirmés", corriges to "corrigés"), listOf(proposes to "proposés", attente to "à envoyer")))
    ChampTexte(nom, { nom = it; noter() }, "Nom ou pseudonyme")
    ChampTexte(region, { region = it; noter() }, "Région (Porto-Novo, Adjarra, Badagry…)")
    if (Serveur.actif) Dur(
        when {
            !accord -> "Tes réponses restent sur ce téléphone : coche l'accord ci-dessous pour les partager avec OFLIN."
            attente > 0 -> "Tes réponses partent toutes seules vers OFLIN dès qu'il y a du réseau. ${nombre(attente)} en attente."
            validees == 1 -> "Merci ! Une de tes réponses est déjà validée par les locuteurs d'OFLIN. Le point est fait chaque nuit."
            validees > 1 -> "Merci ! ${nombre(validees)} de tes réponses sont déjà validées par les locuteurs d'OFLIN. Le point est fait chaque nuit."
            reponses.isNotEmpty() -> "Merci ! Toutes tes réponses sont arrivées chez OFLIN. Les autres locuteurs vont les vérifier ; le point est fait chaque nuit."
            else -> "Tes réponses partiront toutes seules vers OFLIN dès qu'il y a du réseau."
        },
        taille = 22, couleur = if (accord && attente == 0 && reponses.isNotEmpty()) Vert.copy(alpha = 1f) else Doux,
    )
    Row(Modifier.clickable { accord = !accord; noter() }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            accord, { accord = it; noter() },
            colors = CheckboxDefaults.colors(checkedColor = Vert, checkmarkColor = Color.White, uncheckedColor = Doux),
        )
        Dur("J'accepte que mes réponses et ce nom soient publiés avec le dictionnaire (licence CC BY-SA 4.0).", taille = 22, couleur = Doux)
    }
    if (!Serveur.actif) EnvoiManuel(etat, reponses, nom, accord)
    else if (accord && attente > 0) Bouton("Envoyer maintenant", Modifier.fillMaxWidth(), Vert) { etat.envoyer() }
    if (reponses.isNotEmpty()) ListeReponses(etat, reponses) { r -> if (Serveur.actif) suivis[c.clef(r.bloc, r.cle)] else null }
    etat.config.emplacements["profil"]?.let { Briques(it, dico, agir) }
}

/** Sans base configurée : le fichier part par WhatsApp, l'e-mail… */
@Composable
private fun EnvoiManuel(etat: Etat, reponses: List<Reponse>, nom: String, accord: Boolean) {
    val ctx = LocalContext.current
    val c = etat.carnet
    val libelle = when (reponses.size) {
        0 -> "Aucune réponse à envoyer"
        1 -> "Envoyer ma réponse"
        else -> "Envoyer mes ${nombre(reponses.size)} réponses"
    }
    Bouton(libelle, Modifier.fillMaxWidth(), Vert, actif = reponses.isNotEmpty() && nom.isNotBlank() && accord) {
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
}

@Composable
private fun ColumnScope.ListeReponses(etat: Etat, reponses: List<Reponse>, suivi: (Reponse) -> String?) {
    run {
        var filtre by rememberSaveable { mutableStateOf("") }
        val trouvees = remember(filtre, reponses) {
            val g = Recherche.cleGun(filtre)
            val f = Recherche.cleFr(filtre)
            if (filtre.isBlank()) reponses
            else reponses.filter { g in Recherche.cleGun(it.mot + " " + it.gun) || f in Recherche.cleFr(it.mot + " " + it.sens + " " + it.note) }
        }
        val vues = trouvees.take(5)
        Dur("Mes dernières réponses", Modifier.padding(top = 14.u), taille = 30, gras = true)
        if (reponses.size > 5) ChampFiltre(filtre, { filtre = it }, "Retrouver une réponse")
        Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
            vues.forEachIndexed { i, r ->
                Row(
                    Modifier.fillMaxWidth().clip(formeBloc(i == 0, i == vues.lastIndex)).background(Gris).heightIn(min = 84.u)
                        .padding(start = 22.u, end = 14.u, top = 10.u, bottom = 10.u),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Mot(r.mot, taille = 28, gras = true, lignes = 1)
                        Mot(
                            listOf(if (r.bloc == "aime") "j'aime" else if (r.bloc == "revoir") "revoir" else r.verdict.replace('_', ' '), suivi(r) ?: "", r.gun, r.sens, r.exemple, r.note)
                                .filter { it.isNotBlank() }.distinct().joinToString(" · "),
                            taille = 21, couleur = Doux, lignes = 2,
                        )
                    }
                    Croix("Annuler cette réponse") { etat.annuler(r) }
                }
            }
        }
        val reste = trouvees.size - vues.size
        if (trouvees.isEmpty()) Dur("Aucune réponse pour « ${filtre.trim()} ».", taille = 22, couleur = Doux)
        else if (reste > 0) Dur("et ${nombre(reste)} autres", taille = 22, couleur = Doux)
    }
}

/** Petit tableau de chiffres, en un seul bloc. */
@Composable
private fun Chiffres(rangs: List<List<Pair<Int, String>>>) = Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
    rangs.forEachIndexed { i, rang ->
        Row(horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
            rang.forEachIndexed { j, (n, nom) ->
                Row(
                    Modifier.weight(1f).clip(formeBloc(i == 0, i == rangs.lastIndex, j == 0, j == rang.lastIndex)).background(Gris)
                        .heightIn(min = 84.u).padding(horizontal = 26.u),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.u),
                ) {
                    Dur(nombre(n), Modifier.recentre(36), taille = 36, gras = true)
                    Dur(nom, Modifier.recentre(23), taille = 23, couleur = Doux, lignes = 1)
                }
            }
        }
    }
}

// --- Nouveau mot : le mot cherché n'existe pas, ou pas comme il faut ------------------------------------------------

/**
 * Proposer un mot. `langue` : « gun » si `depart` est du gun, « fr » si c'est du français, vide = à choisir
 * (sans choix, on se trompait de sens : « à moins que » proposé comme mot gun).
 * `ameliore` : clé de la proposition améliorée ; elle reçoit aussi la correction, datée.
 */
@Composable
fun Ajouter(etat: Etat, depart: String, langue: String = "", sensDepart: String = "", ameliore: String = "", fini: () -> Unit) = Defilante {
    var enGun by rememberSaveable { mutableStateOf(if (langue.isEmpty()) null else langue == "gun") }
    var gun by remember { mutableStateOf(TextFieldValue(if (langue == "gun") depart else "")) }
    var sens by rememberSaveable { mutableStateOf(if (langue == "fr") depart else sensDepart) }
    var exemple by remember { mutableStateOf(TextFieldValue("")) }
    var note by rememberSaveable { mutableStateOf("") }
    val choisi = enGun
    when {
        ameliore.isNotEmpty() -> Dur("Améliorer le sens de « $depart »", taille = 24, couleur = Doux)
        depart.isEmpty() -> Dur("Ton mot est en…", taille = 24, couleur = Doux)
        else -> Dur("« $depart » est un mot…", taille = 24, couleur = Doux)
    }
    if (ameliore.isEmpty()) Choix(listOf(etat.langue.mot, "français"), when (choisi) { true -> 0; false -> 1; null -> -1 }) {
        val versGun = it == 0
        when (choisi) {
            null -> if (versGun) gun = TextFieldValue(depart) else sens = depart   // premier choix : le mot va à sa place
            versGun -> {}
            else -> {                                                               // on change d'avis : on échange
                val (g, f) = gun.text to sens
                gun = TextFieldValue(f)
                sens = g
            }
        }
        enGun = versGun
    }
    if (choisi == null) {
        Dur("Choisis d'abord la langue du mot.", taille = 22, couleur = Doux)
        Bouton("Annuler", Modifier.fillMaxWidth(), Gris, action = fini)
        return@Defilante
    }
    ChampGun(gun, { gun = it }, "Le mot en ${etat.langue.mot}")
    ChampTexte(sens, { sens = it }, "Son sens en français")
    ChampGun(exemple, { exemple = it }, "Une phrase en ${etat.langue.mot} (facultatif)", 2)
    ChampTexte(note, { note = it }, "Remarque, région… (facultatif)")
    Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
        Bouton(
            if (ameliore.isNotEmpty()) "Proposer ce sens" else "Proposer ce mot", Modifier.fillMaxWidth(), Vert, formeBloc(bas = false),
            actif = gun.text.isNotBlank() && sens.isNotBlank(),
        ) {
            val g = gun.text.trim()
            if (ameliore.isNotEmpty()) etat.repondre(Reponse("ajouts", ameliore, g, "corrige", sens = sens.trim(), gun = g, note = note.trim()))
            etat.repondre(
                Reponse(
                    "ajouts", Recherche.cleGun(g) + "=" + Recherche.cleFr(sens), g, "propose",
                    sens = sens.trim(), gun = g, exemple = exemple.text.trim(), note = note.trim(),
                )
            )
            fini()
        }
        Bouton("Annuler", Modifier.fillMaxWidth(), Gris, formeBloc(haut = false), action = fini)
    }
}

// --- Réglages : données et crédits -------------------------------------------------------------------------------

@Composable
fun Reglages(etat: Etat, dico: Dictionnaire, agir: (Action) -> Unit = {}) = Defilante {
    Annonces(etat, "reglages", agir)
    // langues : la liste vient d'app.json ; une langue annoncée apparaît dès que son dictionnaire est publié
    val langues = etat.config.langues
    if (langues.size > 1) {
        Dur("Langue", taille = 30, gras = true)
        SelecteurLangue(etat)
        val bientot = langues.filter { !it.prete }.map { it.nom }
        if (bientot.isNotEmpty()) Dur("Bientôt : ${bientot.joinToString()}.", taille = 22, couleur = Doux)
        if (etat.avisLangue.isNotEmpty()) Dur(etat.avisLangue, taille = 22, couleur = Doux)
    }
    // les mêmes comptes que l'accueil : tous les mots, puis le détail
    val lignes = listOfNotNull(
        nombre(dico.entrees.size + dico.formes.size) to "mots en tout",
        nombre(dico.entrees.size) to "définis",
        nombre(dico.entrees.count { it.relue }) to "relus par des locuteurs",
        if (dico.formes.isNotEmpty()) nombre(dico.formes.size) to "sans définition" else null,
        if (dico.expressions.isNotEmpty()) nombre(dico.expressions.size) to "expressions" else null,
    )
    Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
        lignes.forEachIndexed { i, (n, nom) ->
            Row(
                Modifier.fillMaxWidth().clip(formeBloc(i == 0, i == lignes.lastIndex)).background(Gris).heightIn(min = 84.u)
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
    etat.config.emplacements["reglages"]?.let { Briques(it, dico, agir) }
    Dur("À propos", Modifier.padding(top = 14.u), taille = 30, gras = true)
    // modifiables à distance (app.json, textes « reglages.apropos » et « reglages.donnees »)
    val valeurs = mapOf("version" to BuildConfig.VERSION_NAME, "langue" to etat.langue.mot)
    Dur(
        etat.config.texte(
            "reglages.apropos",
            "Gunble {version}, projet porté par Jules TODJINOU, sous OFLIN " +
                "(Organisation privée du Fonds Linguistique et de l'Identité Nationale).",
            valeurs,
        ) + "\n\n" +
            etat.config.texte(
                "reglages.donnees",
                if (etat.langue.code == GUN) "Données CC BY-SA 4.0 : Gunble et ses contributeurs, ECC-Cantiques, Wiktionnaire, Wikipédia en gun."
                else "Données CC BY-SA 4.0 : Gunble et ses contributeurs ; correspondances tirées de la Bible en {langue} " +
                    "(formes seulement), de Louis Segond 1910 et de la King James ; Wiktionnaire.",
                valeurs,
            ) + "\n\n" +
            "Polices : TeX Gyre Adventor (licence GUST) et Noto Sans (licence OFL).",
        taille = 22, couleur = Doux,
    )
}

/** Demandé une seule fois, à la première réponse. */
@Composable
fun Accord(etat: Etat) = AlertDialog(
    onDismissRequest = { etat.accepter(false) },
    containerColor = Color(0xFF1E1E1E),
    shape = RoundedCornerShape(36.u),
    title = { Dur("Partager tes réponses ?", taille = 32, gras = true) },
    text = {
        Dur(
            "Elles partiront toutes seules vers OFLIN dès qu'il y a du réseau. D'autres locuteurs les vérifieront, " +
                "et elles entreront dans le dictionnaire de tous (licence CC BY-SA 4.0).\n\n" +
                "Ton nom n'est pas obligatoire : tu peux en mettre un, ou un pseudonyme, dans Profil.",
            taille = 24, couleur = Doux,
        )
    },
    confirmButton = { Bouton("Oui, partager", fond = Vert) { etat.accepter(true) } },
    dismissButton = { Bouton("Plus tard", fond = Gris) { etat.accepter(false) } },
)
