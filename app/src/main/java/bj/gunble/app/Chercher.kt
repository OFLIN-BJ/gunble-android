package bj.gunble.app

import androidx.compose.foundation.Image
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
fun Accueil(dico: Dictionnaire, participer: () -> Unit) = Box(Modifier.fillMaxSize().navigationBarsPadding()) {
    Column(
        Modifier.align(Alignment.BottomEnd).padding(start = MARGE.u, end = (MARGE + 8).u, bottom = 232.u)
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
        Dur("LE GUN DANS TA POCHE", taille = 39.6, gras = true, couleur = Color.White.copy(alpha = 0.9f), alignement = TextAlign.End)
        Dur(
            "${nombre(dico.entrees.size)} mots, même sans réseau.\nEt il grandit avec toi : chaque mot\nque tu vérifies le rend plus sûr.",
            Modifier.padding(top = 14.u), taille = 27, couleur = Color(0xFFCCCCCC).copy(alpha = 0.81f), alignement = TextAlign.End,
            interligne = 1.2.em,
        )
        Bouton("Participer avec OFLIN", Modifier.padding(top = 26.u), Vert, action = participer)
    }
}

// --- Résultats -----------------------------------------------------------------------------------------------------

@Composable
fun Resultats(etat: Etat, dico: Dictionnaire, texte: String, liste: LazyListState, ouvrir: (String) -> Unit, proposer: () -> Unit) {
    val mots = remember(texte, dico) { Recherche.chercher(dico.entrees, texte) }
    // mots de la Bible et des cantiques encore sans définition
    val formes = remember(texte, dico) { Recherche.chercherFormes(dico.formes, texte) }
    val expressions = remember(texte, dico) {
        val g = Recherche.cleGun(texte)
        val f = Recherche.cleFr(texte)
        if (f.length < 3) emptyList() else dico.expressions.filter { g in Recherche.cleGun(it.gun) || f in Recherche.cleFr(it.fr) }
    }
    // mots nouveaux pas encore dans le dictionnaire : proposés sur ce téléphone, ou par un autre locuteur (cle, gun, sens)
    val ajouts = remember(texte, etat.tour, dico) {
        val g = Recherche.cleGun(texte)
        val f = Recherche.cleFr(texte)
        val admis = dico.communaute.admis
        val miens = etat.carnet.reponses.values.filter { it.bloc == "ajouts" && it.verdict == "propose" && it.cle !in admis }
            .map { Triple(it.cle, it.gun, it.sens) }
        (miens + dico.communaute.enAttente.map { Triple(it.cle, it.gun, it.fr) }).distinctBy { it.first }
            .filter { (_, gun, sens) -> g in Recherche.cleGun(gun) || f in Recherche.cleFr(sens) }
    }
    val total = mots.size + formes.size + expressions.size + ajouts.size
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
            itemsIndexed(ajouts, key = { _, r -> "ajout:" + r.first }) { i, (_, gun, sens) ->
                Carte(i == 0, i == total - 1, gun, sens, "en attente" to Color(0xFF7A7A7A), Modifier)
            }
            itemsIndexed(mots, key = { _, e -> e.id }) { i, e ->
                val n = ajouts.size + i
                Carte(n == 0, n == total - 1, e.mot, if (Recherche.parAnglais(e, texte)) e.resume + " · " + e.resumeEn else e.resume, etiquette(e), Modifier.clickable { ouvrir(e.id) })
            }
            itemsIndexed(formes, key = { _, f -> "forme:" + f.mot }) { i, f ->
                val n = ajouts.size + mots.size + i
                Carte(n == 0, n == total - 1, f.mot, provenance(f), "sans définition" to Color(0xFF7A7A7A), Modifier.clickable { ouvrir(PREFIXE_FORME + f.mot) })
            }
            itemsIndexed(expressions, key = { _, x -> x.id }) { i, x ->
                val n = ajouts.size + mots.size + formes.size + i
                Carte(n == 0, n == total - 1, x.gun, x.fr, null, Modifier, x.motAMot.joinToString("  ") { (m, g) -> "$m « $g »" })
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

const val PREFIXE_FORME = "forme:"

/** « nom propre · 4 799 fois dans la Bible gun · 20 fois dans les cantiques » */
fun provenance(f: Forme) = listOfNotNull(
    if (f.nomPropre) "nom propre" else null,
    if (f.bible > 0) "${nombre(f.bible)} fois dans la Bible gun" else null,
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
fun Definition(e: Entree) = Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = (MARGE + 12).u, end = MARGE.u, top = 28.u, bottom = 260.u),
        verticalArrangement = Arrangement.spacedBy(10.u),
    ) { Fiche(e) }
    OmbreHaute()
    OmbreBasse(190)
}

@Composable
fun Fiche(e: Entree) {
    Mot(e.mot, taille = if (e.mot.length > 12) 52 else 71, gras = true, couleur = Color.White.copy(alpha = 0.81f))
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
    Mot(x.gun, taille = 27)
    if (x.fr.isNotEmpty()) Mot(x.fr, taille = 23, couleur = Doux)
    if (x.source.isNotEmpty()) Mot(x.source, taille = 19, couleur = Pale)
}
