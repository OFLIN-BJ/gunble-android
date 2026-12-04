package bj.gunble.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

/** 1777 -> « 1 777 » (espace insécable). */
fun nombre(n: Int) = n.toString().reversed().chunked(3).joinToString(" ").reversed()

// --- Accueil : rien n'est encore écrit dans la recherche ----------------------------------------------------------

/** Le globe, derrière tout l'écran d'accueil ; sa place suit la hauteur du téléphone. */
@Composable
fun Globe() = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
    val u = LocalU.current
    val haut = maxHeight * 0.2437f
    // un peu plus large que l'écran : le bord coupé du dessin reste dehors. Le décalage compense requiredSize, qui centre.
    val l = u * 606f
    val h = l * (803.42f / 599.33f)
    Box(Modifier.fillMaxWidth().offset(y = haut).height(h)) {
        Image(
            painterResource(R.drawable.globe), null, Modifier.align(Alignment.Center).requiredSize(l, h),
            contentScale = ContentScale.FillBounds,
        )
        Box(
            Modifier.padding(top = u * 285f).fillMaxSize()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.74f to Color.Black, 1f to Color.Black)),
        )
    }
}

@Composable
fun Accueil(etat: Etat, dico: Dictionnaire, agir: (Action) -> Unit, participer: () -> Unit) = Box(Modifier.fillMaxSize().navigationBarsPadding()) {
    val langue = etat.langue
    Annonces(etat, "accueil", agir, Modifier.align(Alignment.TopCenter).padding(start = MARGE.u, end = MARGE.u, top = 20.u))
    Column(
        Modifier.align(Alignment.BottomEnd).padding(start = MARGE.u, end = (MARGE + 8).u, bottom = 150.u)
            // voile sombre derrière le texte : sur les petits écrans, l'accroche passe sur le globe
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent),
                        center = Offset(size.width * 0.6f, size.height * 0.5f), radius = size.maxDimension * 0.75f,
                    ),
                    topLeft = Offset(-size.width * 0.2f, -size.height * 0.3f), size = Size(size.width * 1.4f, size.height * 1.6f),
                )
            },
        horizontalAlignment = Alignment.End,
    ) {
        // plusieurs langues publiées : on choisit ici (la liste vient d'app.json, sans nouvel APK)
        if (etat.config.pretes.size > 1) Column(Modifier.padding(bottom = 26.u)) { SelecteurLangue(etat) }
        if (etat.avisLangue.isNotEmpty()) Dur(etat.avisLangue, Modifier.padding(bottom = 14.u), taille = 22, couleur = Doux, alignement = TextAlign.End)
        Dur(
            langue.accroche.ifBlank { "LE ${langue.nom.uppercase()} DANS TA POCHE" },
            taille = 39.6, gras = true, couleur = Color.White.copy(alpha = 0.9f), alignement = TextAlign.End,
        )
        val sans = dico.formes.size
        Dur(
            etat.config.texte(
                "accueil.texte",
                "{mots} mots, même sans réseau.\n" +
                    (if (sans > 0) "{sans_definition} attendent encore leur sens :\n" else "") + "chaque réponse rend Gunble plus sûr.",
                mapOf("mots" to nombre(dico.entrees.size + sans), "sans_definition" to nombre(sans), "langue" to langue.mot),
            ),
            Modifier.padding(top = 14.u), taille = 27, couleur = Color(0xFFCCCCCC).copy(alpha = 0.81f), alignement = TextAlign.End,
            interligne = 1.2.em,
        )
        Bouton(etat.config.texte("accueil.bouton", "Participer avec OFLIN"), Modifier.padding(top = 26.u), Vert, action = participer)
        etat.config.emplacements["accueil"]?.takeIf { it.isNotEmpty() }?.let {
            Column(Modifier.padding(top = 16.u), Arrangement.spacedBy(12.u), Alignment.End) { Briques(it, dico, agir, aDroite = true) }
        }
    }
}

// --- Résultats -----------------------------------------------------------------------------------------------------

/** Mots nouveaux pas encore dans le dictionnaire : ceux des autres (en attente ou discutés) et les miens. */
fun propositionsOuvertes(etat: Etat, dico: Dictionnaire): List<Nouveau> {
    val admis = dico.communaute.admis
    val miens = etat.carnet.reponsesIci().filter { it.bloc == "ajouts" && it.verdict == "propose" && it.cle !in admis }
        .map { Nouveau(it.cle, "", it.gun, it.sens, it.exemple, Vote("en_attente", 1, 0), it.date.take(10), etat.carnet.nom.trim()) }
    return (dico.communaute.ouverts + miens).distinctBy { it.cle }
}

/** Ma proposition (pas encore comptée par les autres) ? */
fun estMienne(etat: Etat, cle: String) = etat.carnet.reponses[etat.carnet.clef("ajouts", cle)]?.verdict == "propose"

@Composable
fun Resultats(etat: Etat, dico: Dictionnaire, texte: String, liste: LazyListState, ouvrir: (String) -> Unit, proposer: () -> Unit) {
    // les mots proposés se rangent avec les autres : même recherche, même ordre (pertinence, puis alphabet)
    val ouverts = remember(etat.tour, dico) { propositionsOuvertes(etat, dico).map { it.enEntree() }.distinctBy { it.id } }
    val mots = remember(texte, dico, ouverts) { Recherche.chercher(dico.entrees + ouverts, texte) }
    // mots de la Bible et des cantiques encore sans définition
    val formes = remember(texte, dico) { Recherche.chercherFormes(dico.formes, texte) }
    val expressions = remember(texte, dico) {
        val g = Recherche.cleGun(texte)
        val f = Recherche.cleFr(texte)
        if (f.length < 3) emptyList() else dico.expressions.filter { g in Recherche.cleGun(it.gun) || f in Recherche.cleFr(it.fr) }
    }
    val total = mots.size + formes.size + expressions.size
    val touches = LocalSoftwareKeyboardController.current
    LaunchedEffect(liste.isScrollInProgress) { if (liste.isScrollInProgress) touches?.hide() }
    val clavier = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(), liste,
            contentPadding = PaddingValues(start = MARGE.u, end = MARGE.u, top = 28.u, bottom = maxOf(250.u, clavier + 20.u)),
            verticalArrangement = Arrangement.spacedBy(9.4.u),
        ) {
            if (total == 0) item {
                Dur("« ${texte.trim()} » n'est pas encore dans le dictionnaire.", Modifier.padding(bottom = 14.u), taille = 26, couleur = Doux)
            }
            itemsIndexed(mots, key = { _, e -> e.id }) { i, e ->
                if (e.id.startsWith(PREFIXE_NOUVEAU)) {
                    val cle = e.id.removePrefix(PREFIXE_NOUVEAU)
                    val marque = if (estMienne(etat, cle)) "en attente" to GRIS_ATTENTE else etiquette(e)
                    Carte(i == 0, i == total - 1, e.mot, e.resume, marque, Modifier.clickable { ouvrir(PREFIXE_PROP + Recherche.cleGun(e.mot)) })
                } else {
                    Carte(i == 0, i == total - 1, e.mot, if (Recherche.parAnglais(e, texte)) e.resume + " · " + e.resumeEn else e.resume, etiquette(e), Modifier.clickable { ouvrir(e.id) })
                }
            }
            itemsIndexed(formes, key = { _, f -> "forme:" + f.mot }) { i, f ->
                val n = mots.size + i
                Carte(n == 0, n == total - 1, f.mot, provenance(f), "sans définition" to GRIS_ATTENTE, Modifier.clickable { ouvrir(PREFIXE_FORME + f.mot) })
            }
            itemsIndexed(expressions, key = { _, x -> x.id }) { i, x ->
                val n = mots.size + formes.size + i
                Carte(n == 0, n == total - 1, x.gun, x.fr, null, Modifier.clickable { ouvrir(PREFIXE_EXPR + x.id) }, x.motAMot.joinToString("  ") { (m, g) -> "$m « $g »" })
            }
            item {
                Bouton(
                    if (total == 0) "Ajouter ce mot" else "Proposer un autre mot",
                    Modifier.padding(top = 18.u).fillMaxWidth(), Vert, action = proposer,
                )
            }
        }
        OmbreHaute()
        OmbreBasse()
    }
}

val GRIS_ATTENTE = Color(0xFF7A7A7A)
const val PREFIXE_PROP = "prop:"
const val PREFIXE_EXPR = "expr:"

/** « 2026-12-04 » -> « 4 déc. 2026 » */
fun jour(iso: String): String {
    val m = Regex("(\\d{4})-(\\d{2})-(\\d{2})").find(iso) ?: return iso
    val (a, mo, j) = m.destructured
    val mois = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
    return "${j.toInt()} ${mois.getOrElse(mo.toInt() - 1) { mo }} $a"
}

/** Un mot proposé, pas encore dans le dictionnaire : toutes ses propositions, datées ; on vote, on améliore, ou on propose un autre sens. */
@Composable
fun Propositions(etat: Etat, dico: Dictionnaire, cleMot: String, ameliorer: (Nouveau) -> Unit, autreSens: (String) -> Unit) = Box(Modifier.fillMaxSize()) {
    val props = remember(etat.tour, dico, cleMot) {
        propositionsOuvertes(etat, dico).filter { Recherche.cleGun(it.gun) == cleMot }.sortedBy { it.date }
    }
    val gun = props.lastOrNull()?.gun ?: cleMot
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = (MARGE + 12).u, end = MARGE.u, top = 28.u, bottom = 260.u),
        verticalArrangement = Arrangement.spacedBy(10.u),
    ) {
        Mot(gun, taille = if (gun.length > 12) 52 else 71, gras = true, couleur = Color.White.copy(alpha = 0.81f))
        Etiquette("nouveau mot", GRIS_ATTENTE, forme = RoundedCornerShape(50))
        Dur(
            "Proposé par des locuteurs, pas encore vérifié. Dis si c'est juste, améliore le sens, ou propose-en un autre.",
            taille = 23, couleur = Doux,
        )
        props.forEach { p -> Proposition(etat, p) { ameliorer(p) } }
        Bouton("Proposer un autre sens", Modifier.padding(top = 18.u).fillMaxWidth(), Vert) { autreSens(gun) }
    }
    OmbreHaute()
    OmbreBasse(190)
}

@Composable
private fun Proposition(etat: Etat, p: Nouveau, ameliorer: () -> Unit) {
    val c = etat.carnet
    val moi = c.reponses[c.clef("ajouts", p.cle)]
    Column(
        Modifier.padding(top = 14.u).fillMaxWidth().clip(formeBloc(bas = moi != null)).background(Gris)
            .padding(start = 22.u, end = 22.u, top = 16.u, bottom = 16.u),
        verticalArrangement = Arrangement.spacedBy(6.u),
    ) {
        Mot(p.fr, taille = 32, gras = true)
        if (p.exemple.isNotEmpty()) Mot(p.exemple, taille = 25, couleur = Doux)
        Dur(
            listOfNotNull(
                if (p.par.isNotEmpty()) "proposé par ${p.par}" else "proposé",
                if (p.date.isNotEmpty()) "le ${jour(p.date)}" else null,
            ).joinToString(" ") + " · ${p.vote.pour} pour · ${p.vote.contre} contre" + if (p.vote.etat == "discute") " · discuté" else "",
            taille = 20, couleur = Pale,
        )
        if (moi != null) Dur(
            when (moi.verdict) {
                "propose" -> "C'est ta proposition. Les autres locuteurs vont la vérifier."
                "juste" -> "Tu as dit : juste. Merci !"
                else -> "Tu as dit : ${moi.verdict}. Merci !"
            },
            taille = 21, couleur = Doux,
        )
    }
    // pas encore d'avis de ce téléphone : voter, ou améliorer (une nouvelle proposition, datée)
    if (moi == null) Row(horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
        fun voter(v: String) = etat.repondre(Reponse("ajouts", p.cle, p.gun, v, sens = if (v == "juste") p.fr else "", gun = p.gun))
        Bouton("Juste", Modifier.weight(1f), Vert, formeBloc(haut = false, droite = false)) { voter("juste") }
        Bouton("Faux", Modifier.weight(1f), Orange, formeBloc(haut = false, gauche = false, droite = false)) { voter("faux") }
        Bouton("Améliorer", Modifier.weight(1f), Gris, formeBloc(haut = false, gauche = false), action = ameliorer)
    }
}

/** Une expression : le sens, le mot à mot, des exemples. */
@Composable
fun FicheExpression(x: Expression) = Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = (MARGE + 12).u, end = MARGE.u, top = 28.u, bottom = 260.u),
        verticalArrangement = Arrangement.spacedBy(10.u),
    ) {
        Mot(x.gun, taille = if (x.gun.length > 14) 44 else 60, gras = true, couleur = Color.White.copy(alpha = 0.81f))
        Etiquette(
            when (x.statut) { "validated" -> "validé"; "review" -> "relu"; else -> "expression" },
            if (x.statut == "validated" || x.statut == "review") Vert else GRIS_ATTENTE, forme = RoundedCornerShape(50),
        )
        Mot(x.fr, Modifier.padding(top = 12.u), taille = 34)
        if (x.en.isNotEmpty()) Mot(x.en, taille = 24, couleur = Doux)
        if (x.motAMot.isNotEmpty()) {
            Dur("Mot à mot", Modifier.padding(top = 20.u), taille = 26, gras = true)
            Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
                x.motAMot.forEachIndexed { i, (m, g) ->
                    Row(
                        Modifier.fillMaxWidth().clip(formeBloc(i == 0, i == x.motAMot.lastIndex)).background(Gris)
                            .padding(horizontal = 22.u, vertical = 12.u),
                        horizontalArrangement = Arrangement.spacedBy(16.u), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Mot(m, taille = 27, gras = true)
                        Mot(g, taille = 23, couleur = Doux)
                    }
                }
            }
        }
        x.exemples.forEachIndexed { i, ex -> Citation(ex, i == 0, i == x.exemples.lastIndex) }
    }
    OmbreHaute()
    OmbreBasse(190)
}

const val PREFIXE_FORME = "forme:"

/** « nom propre · 4 799 fois dans la Bible gun · 20 fois dans les cantiques » */
fun provenance(f: Forme) = listOfNotNull(
    if (f.nomPropre) "nom propre" else null,
    if (f.bible > 0) "${nombre(f.bible)} fois dans la Bible" else null,
    if (f.cantiques > 0) "${nombre(f.cantiques)} fois dans les cantiques" else null,
).joinToString(" · ")

/** Mot trouvé dans les textes, sans définition : on invite à en proposer une. */
@Composable
fun SansDefinition(f: Forme, proposer: () -> Unit) = Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = (MARGE + 12).u, end = MARGE.u, top = 28.u, bottom = 260.u),
        verticalArrangement = Arrangement.spacedBy(10.u),
    ) {
        Mot(f.mot, taille = if (f.mot.length > 12) 52 else 71, gras = true, couleur = Color.White.copy(alpha = 0.81f))
        Etiquette("sans définition", Color(0xFF7A7A7A), forme = RoundedCornerShape(50))
        Dur(provenance(f), taille = 23, couleur = Doux)
        Dur("Ce mot n'a pas encore de définition. Tu sais ce qu'il veut dire ?", Modifier.padding(top = 30.u), taille = 30)
        Bouton("Proposer une définition", Modifier.padding(top = 12.u).fillMaxWidth(), Vert, action = proposer)
    }
    OmbreHaute()
    OmbreBasse(190)
}

fun etiquette(e: Entree) = when {
    e.statut == "en_attente" -> "nouveau mot" to Color(0xFF7A7A7A)
    e.statut == "validated" -> "validé" to Vert
    e.discute -> "discuté" to Orange
    e.relue -> "relu" to Vert
    else -> "proposé" to Orange
}

@Composable
private fun Carte(premier: Boolean, dernier: Boolean, titre: String, texte: String, marque: Pair<String, Color>?, modifier: Modifier, note: String = "") = Box(
    Modifier.fillMaxWidth().clip(formeItem(premier, dernier)).background(Gris).then(modifier).heightIn(min = 103.7.u),
) {
    Column(
        Modifier.align(Alignment.CenterStart).padding(start = 22.u, end = if (dernier) 50.u else 22.u, top = 8.u, bottom = 12.u),
    ) {
        Mot(
            titre, Modifier.padding(end = if (marque != null) 120.u else 0.dp), taille = if (marque == null || titre.length > 14) 32 else 44,
            gras = true, lignes = 3,
        )
        Mot(texte, taille = 23, couleur = Doux, lignes = 2)
        if (note.isNotEmpty()) Mot(note, Modifier.padding(top = 4.u), taille = 19, couleur = Pale)
    }
    if (marque != null) marque.let { (nom, couleur) ->
        Etiquette(nom, couleur, Modifier.align(Alignment.TopEnd), RoundedCornerShape(bottomStart = 13.u))
    }
}

// --- Définition ------------------------------------------------------------------------------------------------------

@Composable
fun Definition(e: Entree, etat: Etat, dico: Dictionnaire, revoir: () -> Unit) = Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = (MARGE + 12).u, end = MARGE.u, top = 28.u, bottom = 260.u),
        verticalArrangement = Arrangement.spacedBy(10.u),
    ) {
        Fiche(e)
        val n = dico.communaute.mots[e.id]?.aime ?: 0
        Aime(etat, e, n, revoir)
        AutresPropositions(etat, e, dico.communaute.propositions[e.id].orEmpty(), n)
    }
    OmbreHaute()
    OmbreBasse(190)
}

/** Bouton rond de la fiche : J'aime, Revoir, et le J'aime d'une proposition. */
@Composable
private fun Pilule(texte: String, allume: Boolean, petit: Boolean = false, icone: Boolean = true, action: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(50)).background(if (allume) Orange else Gris).clickable(role = Role.Button, onClick = action)
        .padding(start = (if (petit) 18 else 26).u, end = (if (petit) 22 else 30).u, top = (if (petit) 9 else 14).u, bottom = (if (petit) 9 else 14).u),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.u),
) {
    if (icone) Icon(painterResource(R.drawable.ic_aime), null, Modifier.size((if (petit) 24 else 34).u), tint = Color.White)
    Dur(texte, Modifier.recentre(if (petit) 21 else 27), taille = if (petit) 21 else 27, couleur = Color.White)
}

/**
 * J'aime : plus un sens est aimé, plus il est sûr (une voix pour, comptée chaque nuit).
 * Revoir : proposer une autre définition ou un exemple ; la proposition la plus aimée finit par passer devant.
 */
@Composable
private fun Aime(etat: Etat, e: Entree, n: Int, revoir: () -> Unit) {
    val c = etat.carnet
    val aime = remember(etat.tour, e.id) { c.reponses[c.clef("aime", e.id)] }
    Row(Modifier.padding(top = 26.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.u)) {
        Pilule(if (aime != null) "Tu aimes" else "J'aime", aime != null) {
            if (aime != null) etat.annuler(aime) else etat.repondre(Reponse("aime", e.id, e.mot, "juste"))
        }
        Pilule("Revoir", false, icone = false, action = revoir)
    }
    if (n > 0) Dur(if (n == 1) "1 personne aime ce sens" else "${nombre(n)} personnes aiment ce sens", taille = 22, couleur = Doux)
}

/** Les autres définitions et exemples proposés pour ce mot, les plus aimés d'abord, chacun daté. */
@Composable
private fun AutresPropositions(etat: Etat, e: Entree, props: List<Proposition>, actuel: Int) {
    val c = etat.carnet
    val miennes = remember(etat.tour, e.id, props) {
        val comptees = props.map { Recherche.cleFr(it.sens) to Recherche.cleGun(it.exemple) }.toSet()
        c.reponses.values.filter {
            it.bloc == "revoir" && it.langue == etat.langue.code && it.cle.startsWith(e.id + "~") &&
                (Recherche.cleFr(it.sens) to Recherche.cleGun(it.exemple)) !in comptees
        }.sortedBy { it.date }
    }
    if (props.isEmpty() && miennes.isEmpty()) return
    Dur("Propositions de la communauté", Modifier.padding(top = 30.u), taille = 22, couleur = Doux)
    Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
        val tout = props.size + miennes.size
        props.forEachIndexed { i, p ->
            val cle = "${e.id}#${p.id}"
            val aime = remember(etat.tour, cle) { c.reponses[c.clef("aime", cle)] }
            val plusAimee = i == 0 && p.sens.isNotEmpty() && p.aime > actuel
            CartePropo(i == 0, i == tout - 1, p.sens, p.exemple, p.traduction,
                listOfNotNull(p.par.ifEmpty { "un locuteur" }, p.date, if (plusAimee) "la plus aimée" else null).joinToString(" · ")) {
                Pilule(if (aime != null) "Tu aimes · ${p.aime}" else "J'aime · ${p.aime}", aime != null, petit = true) {
                    if (aime != null) etat.annuler(aime) else etat.repondre(Reponse("aime", cle, e.mot, "juste"))
                }
            }
        }
        miennes.forEachIndexed { j, r ->
            val i = props.size + j
            CartePropo(i == 0, i == tout - 1, r.sens, r.exemple, r.note, "ta proposition · comptée chaque nuit") {
                Pilule("Retirer", false, petit = true, icone = false) { etat.annuler(r) }
            }
        }
    }
}

@Composable
private fun CartePropo(premier: Boolean, dernier: Boolean, sens: String, exemple: String, traduction: String, note: String, bouton: @Composable () -> Unit) =
    Column(
        Modifier.fillMaxWidth().clip(formeItem(premier, dernier)).background(Gris).padding(start = 22.u, end = 22.u, top = 16.u, bottom = 16.u),
        verticalArrangement = Arrangement.spacedBy(6.u),
    ) {
        if (sens.isNotEmpty()) Mot(sens, taille = 30)
        if (exemple.isNotEmpty()) Mot(exemple, taille = 25)
        if (traduction.isNotEmpty()) Mot(traduction, taille = 22, couleur = Doux)
        Dur(note, taille = 19, couleur = Pale)
        Box(Modifier.padding(top = 6.u)) { bouton() }
    }

@Composable
fun Fiche(e: Entree) {
    if (e.audio.isEmpty()) Mot(e.mot, taille = if (e.mot.length > 12) 52 else 71, gras = true, couleur = Color.White.copy(alpha = 0.81f))
    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u)) {
        Mot(e.mot, Modifier.weight(1f, fill = false), taille = if (e.mot.length > 12) 52 else 71, gras = true, couleur = Color.White.copy(alpha = 0.81f))
        // une voix par locuteur enregistré
        e.audio.take(3).forEachIndexed { i, a -> BoutonSon(a, if (e.audio.size > 1) "Écouter, voix ${i + 1}" else "Écouter « ${e.mot} »", 72) }
    }
    etiquette(e).let { (nom, couleur) ->
        Etiquette(nom, couleur, forme = RoundedCornerShape(50))
    }
    // trois tailles qui montent, comme sur la maquette : nature du mot, prononciation, sens
    Dur(
        listOfNotNull(
            e.categorie.replace('_', ' ').ifEmpty { null },
            if (e.relue && e.reluPar.isNotEmpty()) "relu par " + e.reluPar.joinToString() else null,
            if (e.confirme) "confirmé par le Wiktionnaire" else null,
        ).joinToString(" · "),
        taille = 23, couleur = Doux,
    )
    if (e.prononciation.isNotEmpty()) Mot(e.prononciation, taille = 28, couleur = Doux)
    e.sens.forEachIndexed { i, s ->
        Column(Modifier.padding(top = if (i > 0) 14.u else 0.dp), verticalArrangement = Arrangement.spacedBy(8.u)) {
            Mot((if (e.sens.size > 1) "${i + 1}. " else "") + s.fr, taille = 34)
            if (s.en.isNotEmpty()) Mot(s.en, taille = 24, couleur = Doux)
            s.exemples.forEachIndexed { j, x -> Citation(x, j == 0, j == s.exemples.lastIndex) }
        }
    }
    e.revu?.let { r ->
        Dur(
            "Définition revue par la communauté" + (if (r.date.isNotEmpty()) " le ${r.date}" else "") + " (${nombre(r.aime)} j'aime)" +
                (if (r.avant.isNotEmpty()) ". Avant : « ${r.avant} »" else ""),
            taille = 21, couleur = Pale,
        )
    }
    if (e.variantes.isNotEmpty()) {
        Dur("Autres graphies", Modifier.padding(top = 12.u), taille = 22, couleur = Doux)
        Mot(e.variantes.take(6).joinToString(), taille = 26)
    }
}

@Composable
fun Citation(x: Exemple, premier: Boolean, dernier: Boolean) = Column(
    Modifier.fillMaxWidth().clip(formeItem(premier, dernier)).background(Gris).padding(start = 22.u, end = 36.u, top = 16.u, bottom = 16.u),
    verticalArrangement = Arrangement.spacedBy(4.u),
) {
    if (x.audio.isEmpty()) Mot(x.gun, taille = 27)
    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.u)) {
        Mot(x.gun, Modifier.weight(1f), taille = 27)
        BoutonSon(x.audio, "Écouter la phrase", 56)
    }
    if (x.fr.isNotEmpty()) Mot(x.fr, taille = 23, couleur = Doux)
    if (x.source.isNotEmpty()) Mot(x.source, taille = 19, couleur = Pale)
}
