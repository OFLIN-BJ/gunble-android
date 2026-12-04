package bj.gunble.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.text.Normalizer

// --- Mesures : les maquettes (assets/it) font 598 unités de large ----------------------------------------

const val LARGEUR_MAQUETTE = 598f

/** Une unité de la maquette, sur cet écran. */
val LocalU = staticCompositionLocalOf { 0.6.dp }

val Number.u: Dp
    @Composable @ReadOnlyComposable get() = LocalU.current * toFloat()

/** Taille de texte lue sur la maquette ; suit aussi le réglage de taille du téléphone. */
val Number.t: TextUnit
    @Composable @ReadOnlyComposable get() = (LocalU.current.value * toFloat()).sp

const val MARGE = 15      // bords gauche et droit, du logo au contenu des pages

// --- Couleurs -------------------------------------------------------------------------------------------

val Gris = Color(0xFF3F3F3F)
val GrisClair = Color(0xFFE6E6E6)
val Vert = Color(0xFF009245)
val Orange = Color(0xFFF15A24)
val Fort = Color.White.copy(alpha = 0.87f)
val Doux = Color.White.copy(alpha = 0.67f)
val Pale = Color.White.copy(alpha = 0.55f)

// --- Polices --------------------------------------------------------------------------------------------

/** Textes fixes de l'application : TeX Gyre Adventor, cousine libre de Century Gothic. */
val Adventor = FontFamily(Font(R.font.adventor_regular), Font(R.font.adventor_bold, FontWeight.Bold))

/** Mots et textes du dictionnaire : Noto Sans, qui place bien les tons sur ɛ, ɔ et ɖ. */
val Noto = FontFamily(Font(R.font.noto_regular), Font(R.font.noto_bold, FontWeight.Bold))

@Composable
fun Theme(contenu: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Color.White, onPrimary = Color.Black, secondary = GrisClair, background = Color.Black, onBackground = Fort,
        surface = Color.Black, onSurface = Fort, onSurfaceVariant = Doux,
    ),
    content = contenu,
)

/** Texte fixe de l'application. */
@Composable
fun Dur(
    texte: String, modifier: Modifier = Modifier, taille: Number = 24, gras: Boolean = false, couleur: Color = Fort,
    alignement: TextAlign? = null, interligne: TextUnit = 1.25.em, espace: TextUnit = 0.02.em, lignes: Int = Int.MAX_VALUE,
) = Text(
    texte, modifier, color = couleur, fontSize = taille.t, fontFamily = Adventor, fontWeight = if (gras) FontWeight.Bold else FontWeight.Normal,
    textAlign = alignement, lineHeight = interligne, letterSpacing = espace, maxLines = lignes, overflow = TextOverflow.Ellipsis,
)

/** Adventor est dessinée haut dans sa ligne : à ajouter quand un texte est centré dans un cadre. */
@Composable
fun Modifier.recentre(taille: Number) = offset(y = (taille.toFloat() * 0.1f).u)

/** Texte venu du dictionnaire (mots, sens, phrases). */
@Composable
fun Mot(
    texte: String, modifier: Modifier = Modifier, taille: Number = 24, gras: Boolean = false, couleur: Color = Fort,
    lignes: Int = Int.MAX_VALUE,
) = Text(
    texte, modifier, color = couleur, fontSize = taille.t, fontFamily = Noto, fontWeight = if (gras) FontWeight.Bold else FontWeight.Normal,
    lineHeight = 1.3.em, letterSpacing = 0.em, maxLines = lignes, overflow = TextOverflow.Ellipsis,
)

// --- Formes ---------------------------------------------------------------------------------------------

/**
 * Carte d'une liste. La première : angle haut gauche droit, haut droite très arrondi. La dernière est son reflet :
 * bas gauche droit, bas droite très arrondi. Tous les autres angles sont un peu arrondis.
 */
@Composable
@ReadOnlyComposable
fun formeItem(premier: Boolean, dernier: Boolean) = RoundedCornerShape(
    topStart = if (premier) 0.dp else 14.u,
    topEnd = if (premier) 58.8.u else 14.u,
    bottomEnd = if (dernier) 58.8.u else 14.u,
    bottomStart = if (dernier) 0.dp else 14.u,
)

/**
 * Champs, boutons, lignes de chiffres : un bord est très arrondi s'il est à l'extérieur du bloc, droit s'il touche un voisin.
 * Seul, un composant est arrondi partout.
 */
@Composable
@ReadOnlyComposable
fun formeBloc(haut: Boolean = true, bas: Boolean = true, gauche: Boolean = true, droite: Boolean = true) = RoundedCornerShape(
    topStart = if (haut && gauche) 36.u else 0.dp,
    topEnd = if (haut && droite) 36.u else 0.dp,
    bottomEnd = if (bas && droite) 36.u else 0.dp,
    bottomStart = if (bas && gauche) 36.u else 0.dp,
)

/** Écart entre les morceaux d'un même bloc. */
const val JOINT = 8

// --- Composants -------------------------------------------------------------------------------------------

@Composable
fun Bouton(
    texte: String, modifier: Modifier = Modifier, fond: Color = Color.White, forme: Shape = formeBloc(), actif: Boolean = true,
    action: () -> Unit,
) {
    val c by animateColorAsState(if (actif) fond else if (fond == Vert || fond == Orange) lerp(Color.Black, fond, 0.4f) else Gris, label = "bouton")
    val encre = if (!actif) Color.White.copy(alpha = 0.35f) else if (fond == Color.White || fond == GrisClair) Color.Black else Color.White
    Box(
        modifier.clip(forme).background(c).clickable(enabled = actif, role = Role.Button, onClick = action)
            .heightIn(min = 48.dp).padding(horizontal = 16.u, vertical = 10.u),
        contentAlignment = Alignment.Center,
    ) { Dur(texte, Modifier.recentre(25), taille = 25, couleur = encre, alignement = TextAlign.Center) }
}

/** Choix entre deux ou trois vues. */
@Composable
fun Choix(noms: List<String>, choisi: Int, change: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
        noms.forEachIndexed { i, nom ->
            Bouton(
                nom, Modifier.weight(1f), fond = if (i == choisi) GrisClair else Gris,
                forme = formeBloc(gauche = i == 0, droite = i == noms.lastIndex),
            ) { change(i) }
        }
    }

@Composable
fun Etiquette(texte: String, couleur: Color, modifier: Modifier = Modifier, forme: Shape) = Box(
    modifier.clip(forme).background(couleur).defaultMinSize(minWidth = 112.u, minHeight = 36.u).padding(start = 16.u, end = 20.u),
    contentAlignment = Alignment.Center,
) { Dur(texte, Modifier.recentre(27), taille = 27, couleur = Color.White, interligne = 1.2.em, lignes = 1) }

@Composable
fun Croix(nom: String, modifier: Modifier = Modifier, action: () -> Unit) = Box(
    modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = action).semantics { contentDescription = nom },
    contentAlignment = Alignment.Center,
) {
    Canvas(Modifier.size(20.u)) {
        val e = size.width * 0.12f
        drawLine(Doux, Offset(0f, 0f), Offset(size.width, size.height), e, StrokeCap.Round)
        drawLine(Doux, Offset(size.width, 0f), Offset(0f, size.height), e, StrokeCap.Round)
    }
}

// --- Champs de saisie ---------------------------------------------------------------------------------------

@Composable
fun styleChamp(taille: Number = 28) = TextStyle(color = Color.White, fontFamily = Noto, fontSize = taille.t, lineHeight = 1.3.em)

@Composable
private fun CadreChamp(forme: Shape = formeBloc(), champ: @Composable () -> Unit) = Box(
    Modifier.fillMaxWidth().clip(forme).background(Gris).heightIn(min = 52.dp).padding(horizontal = 24.u, vertical = 14.u),
    contentAlignment = Alignment.CenterStart,
) { champ() }

@Composable
fun ChampTexte(valeur: String, change: (String) -> Unit, titre: String) = Column(verticalArrangement = Arrangement.spacedBy(6.u)) {
    Dur(titre, taille = 22, couleur = Doux)
    BasicTextField(
        valeur, change, Modifier.fillMaxWidth().semantics { contentDescription = titre }, textStyle = styleChamp(),
        cursorBrush = SolidColor(Color.White), decorationBox = { CadreChamp(champ = it) },
    )
}

/** Petit champ de recherche dans une page. */
@Composable
fun ChampFiltre(valeur: String, change: (String) -> Unit, titre: String) = BasicTextField(
    valeur, change, Modifier.fillMaxWidth().semantics { contentDescription = titre }, textStyle = styleChamp(26), singleLine = true,
    cursorBrush = SolidColor(Color.White),
    decorationBox = { champ ->
        CadreChamp {
            if (valeur.isEmpty()) Dur(titre, Modifier.recentre(24), taille = 24, couleur = Pale, lignes = 1)
            champ()
        }
    },
)

private val TONS = listOf("á" to "́", "à" to "̀", "â" to "̂", "ã" to "̃")

@Composable
fun ChampGun(valeur: TextFieldValue, change: (TextFieldValue) -> Unit, titre: String, lignes: Int = 1) {
    fun inserer(t: String) {
        val avant = valeur.text.substring(0, valeur.selection.min)
        val apres = valeur.text.substring(valeur.selection.max)
        val debut = Normalizer.normalize(avant + t, Normalizer.Form.NFC)
        change(TextFieldValue(debut + apres, TextRange(debut.length)))
    }
    Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
        Dur(titre, taille = 22, couleur = Doux)
        BasicTextField(
            valeur, change, Modifier.fillMaxWidth().semantics { contentDescription = titre }, textStyle = styleChamp(30),
            cursorBrush = SolidColor(Color.White), singleLine = lignes == 1, minLines = lignes, decorationBox = { CadreChamp(formeBloc(bas = false), it) },
        )
        // lettres de la langue choisie (app.json), puis les tons
        val rangs = (LocalLangue.current.lettres.map { it to it } + TONS).chunked(5)
        rangs.forEachIndexed { i, rang ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JOINT.u)) {
                rang.forEachIndexed { j, (vu, t) ->
                    val ton = vu != t
                    val forme = formeBloc(haut = false, bas = i == rangs.lastIndex, gauche = j == 0, droite = j == rang.lastIndex)
                    Touche(vu, if (ton) "ton de $vu" else vu, if (ton) Color(0xFF2A2A2A) else Gris, forme, Modifier.weight(1f)) { inserer(t) }
                }
            }
        }
    }
}

@Composable
private fun Touche(signe: String, nom: String, fond: Color, forme: Shape, modifier: Modifier, action: () -> Unit) = Box(
    modifier.height(42.dp).clip(forme).background(fond).clickable(role = Role.Button, onClick = action)
        .semantics { contentDescription = nom },
    contentAlignment = Alignment.Center,
) { Mot(signe, taille = 30) }
