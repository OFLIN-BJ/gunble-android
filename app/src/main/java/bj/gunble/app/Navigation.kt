package bj.gunble.app

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp

enum class Page(val titre: String) {
    RECHERCHE(""), DEFINITION(""), VERIFIER("Vérifier"), QUESTIONS("Questions"), PROFIL("Profil"), REGLAGES("Réglages"),
    AJOUTER("Nouveau mot"), RECUE(""), REVOIR("Revoir")
}

// --- En-tête : logo, profil, barre de recherche ----------------------------------------------------------------

/** Recherche sur l'accueil et les résultats ; sur une définition, la barre se replie en bouton Retour ; ailleurs, rien. */
@Composable
fun Entete(page: Page, texte: String, change: (String) -> Unit, accueil: () -> Unit, profil: () -> Unit, retour: () -> Unit) {
    val court = page == Page.DEFINITION
    val debut by animateDpAsState(if (court) 372.u else MARGE.u, tween(320), label = "barre")
    val clavier = LocalSoftwareKeyboardController.current
    val langue = LocalLangue.current
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 16.u)) {
        Row(
            Modifier.fillMaxWidth().padding(start = MARGE.u, end = (MARGE - 2).u).height(66.u),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(R.drawable.logo), "Gunble, accueil",
                Modifier.width(160.4.u).fillMaxHeight()
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = accueil),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.weight(1f))
            IconeRonde(R.drawable.ic_profil, "Profil", 46.u, Modifier, true, profil)
        }
        if (court || page == Page.RECHERCHE) Box(Modifier.padding(top = 20.u).fillMaxWidth().height(74.u.coerceAtLeast(44.dp))) {
            val barre = Modifier.fillMaxSize().padding(start = debut, end = MARGE.u).clip(RoundedCornerShape(50)).background(Gris)
            if (court) Row(
                barre.clickable(role = Role.Button, onClick = retour).padding(start = 24.u),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.u),
            ) {
                Canvas(Modifier.size(26.u, 22.u)) {
                    val e = 2.6.dp.toPx()
                    val m = size.height / 2
                    drawLine(Color.White, Offset(0f, m), Offset(size.width, m), e, StrokeCap.Round)
                    drawLine(Color.White, Offset(0f, m), Offset(m, 0f), e, StrokeCap.Round)
                    drawLine(Color.White, Offset(0f, m), Offset(m, size.height), e, StrokeCap.Round)
                }
                Dur("Retour", Modifier.recentre(26), taille = 26, lignes = 1)
            } else Row(barre.padding(start = 36.u, end = 6.u), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    texte, change,
                    Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "Rechercher un mot en ${langue.mot}, en français ou en anglais" },
                    singleLine = true, textStyle = styleChamp(31), cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(onSearch = { clavier?.hide() }),
                    decorationBox = { champ ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            if (texte.isEmpty()) Dur(
                                "Rechercher", Modifier.recentre(28), taille = 28, couleur = Color.White.copy(alpha = 0.5f), lignes = 1, espace = 0.24.em,
                            )
                            champ()
                        }
                    },
                )
                if (texte.isNotEmpty()) Croix("Effacer") { change("") }
            }
        }
    }
}

@Composable
fun IconeRonde(@DrawableRes dessin: Int, nom: String, taille: Dp, modifier: Modifier, actif: Boolean, action: () -> Unit) = Box(
    // zone de toucher plus large que le rond dessiné
    modifier.size(taille.coerceAtLeast(44.dp))
        .clickable(remember { MutableInteractionSource() }, null, enabled = actif, role = Role.Button, onClick = action),
    contentAlignment = Alignment.Center,
) {
    Box(Modifier.size(taille).clip(CircleShape).background(GrisClair).border(1.dp, Color.White, CircleShape)) {
        Image(painterResource(dessin), nom, Modifier.fillMaxSize())
    }
}

// --- Ombre du bas : donne de la profondeur et détache le menu de la liste ------------------------------------------

@Composable
fun BoxScope.OmbreBasse(hauteur: Number = 235) {
    val barre = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(hauteur.u + barre)
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.69f to Color.Black, 1f to Color.Black)),
    )
}

@Composable
fun BoxScope.OmbreHaute() = Box(
    Modifier.align(Alignment.TopCenter).fillMaxWidth().height(30.u)
        .background(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent)),
)

// --- Menu : le G --------------------------------------------------------------------------------------------------

// place du G dans son dessin (assets/iconeMenu.svg)
private const val G_X = 79f
private const val G_Y = 24.15f
private const val G_L = 449.28f
private const val G_H = 1030.85f

private class IconeMenu(val page: Page, val dessin: Int, val x: Float, val y: Float)

// centres d'après la maquette : x depuis le bord de l'écran, y depuis le milieu du G
private val ICONES = listOf(
    IconeMenu(Page.VERIFIER, R.drawable.ic_verifier, 103f, -72f),
    IconeMenu(Page.QUESTIONS, R.drawable.ic_questions, 122f, 0f),
    IconeMenu(Page.REGLAGES, R.drawable.ic_reglages, 116f, 72f),
)

/** Fermé : gros, collé au bord, fondu dans le noir à gauche. Ouvert : plus petit, sans ombre, icônes en arc autour. */
@Composable
fun Menu(page: Page, ouvert: Boolean, bascule: () -> Unit, va: (Page) -> Unit, titre: String = page.titre) {
    val p by animateFloatAsState(if (ouvert) 1f else 0f, spring<Float>(0.72f, Spring.StiffnessMediumLow), label = "menu")
    val traces = remember { TRACE_G.map { PathParser().parsePathString(it).toPath() } }
    val barre = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (ouvert) Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = bascule))
        val milieu = maxHeight - barre - 154.u
        // titre de la page, juste sous le G
        Crossfade(titre, Modifier.offset(MARGE.u, milieu + 110.u), label = "titre") {
            if (it.isNotEmpty()) Dur(it, taille = 40, gras = true, interligne = 1.2.em, lignes = 1)
        }
        val l = lerp(92.u, 59.6.u, p)
        val h = l * (G_H / G_L)
        val zone = 56.u.coerceAtLeast(44.dp)
        ICONES.forEachIndexed { i, e ->
            val q by animateFloatAsState(
                if (ouvert) 1f else 0f,
                if (ouvert) spring<Float>(0.62f, Spring.StiffnessMediumLow - 60f * i) else tween<Float>(140),
                label = "icone",
            )
            if (q > 0.01f) {
                val x = lerp(46.u, e.x.u, q)
                val y = milieu + (e.y * q).u
                IconeRonde(
                    e.dessin, e.page.titre, 56.u,
                    Modifier.offset(x - zone / 2, y - zone / 2).graphicsLayer {
                        alpha = q.coerceIn(0f, 1f)
                        scaleX = 0.4f + 0.6f * q
                        scaleY = 0.4f + 0.6f * q
                    },
                    ouvert,
                ) { va(e.page) }
            }
        }
        Canvas(
            Modifier.offset(lerp(0.dp, MARGE.u, p), milieu - h / 2).size(l, h)
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = bascule)
                .semantics { contentDescription = if (ouvert) "Fermer le menu" else "Ouvrir le menu" },
        ) {
            val bord = lerp(Color.Black, Color.White, p.coerceIn(0f, 1f))
            val encre = Brush.horizontalGradient(0f to bord, 0.79f to Color.White, startX = G_X, endX = G_X + G_L)
            val k = size.width / G_L
            scale(k, k, Offset.Zero) {
                translate(-G_X, -G_Y) { traces.forEach { drawPath(it, encre) } }
            }
        }
    }
}
