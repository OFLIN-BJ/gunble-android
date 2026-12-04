package bj.gunble.app

import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** La langue choisie : son nom, son clavier, l'adresse de ses fichiers. */
val LocalLangue = staticCompositionLocalOf { LANGUE_GUN }

/** app.json : celui de l'application, remplacé par le dernier reçu s'il est bien scellé et plus récent. */
class Reception(private val ctx: Context) {
    private val fichier = File(ctx.filesDir, "app.json")
    private val sceau = File(ctx.filesDir, "app.json.sig")

    fun charger(): Config {
        val embarquee = runCatching {
            LectureConfig.lire(ctx.assets.open("app.json").bufferedReader().use { it.readText() })
        }.getOrDefault(Config())
        val recue = runCatching {
            val d = fichier.readBytes()
            if (Sceau.verifier(d, sceau.readText())) LectureConfig.lire(String(d, Charsets.UTF_8)) else null
        }.getOrNull()
        return if (recue != null && recue.version >= embarquee.version) recue else embarquee
    }

    /** Le nouveau app.json, ou null s'il n'y a rien de neuf. Un fichier mal scellé est refusé. */
    fun mettreAJour(actuelle: Int): Config? {
        val d = telecharger("$API/app.json", 1_000_000)
        val s = String(telecharger("$API/app.json.sig", 10_000), Charsets.UTF_8)
        check(Sceau.verifier(d, s)) { "app.json mal scellé" }
        val c = LectureConfig.lire(String(d, Charsets.UTF_8))
        if (c.version <= actuelle) return null
        sceau.writeText(s)
        val tmp = File(ctx.filesDir, "app.json.tmp")
        tmp.writeBytes(d)
        if (!tmp.renameTo(fichier)) fichier.writeBytes(d)
        return c
    }
}

/** Fichier publié avec le dictionnaire de cette langue (son, image), ou lien https tel quel. */
fun adresse(langue: Langue, chemin: String): String =
    if (chemin.startsWith("https://")) chemin
    else "$API/" + (if (langue.dossier.isEmpty()) "" else langue.dossier + "/") + chemin.trimStart('/')

fun aujourdhui(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

// --- Les voix --------------------------------------------------------------------------------------------------

/** Lit une voix à la fois, depuis le réseau. */
object Lecteur {
    var joue by mutableStateOf("")
        private set
    private var joueur: MediaPlayer? = null

    fun basculer(url: String) = if (joue == url) arreter() else jouer(url)

    private fun jouer(url: String) {
        arreter()
        if (!url.startsWith("https://")) return
        joue = url
        joueur = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).setUsage(AudioAttributes.USAGE_MEDIA).build()
            )
            setOnPreparedListener { it.start() }
            setOnCompletionListener { arreter() }
            setOnErrorListener { _, _, _ -> arreter(); true }
            runCatching { setDataSource(url); prepareAsync() }.onFailure { arreter() }
        }
    }

    fun arreter() {
        joueur?.let { runCatching { it.stop() }; it.release() }
        joueur = null
        joue = ""
    }
}

/** Rond ▶ : écoute ; ■ pendant la lecture. */
@Composable
fun BoutonSon(chemin: String, nom: String = "Écouter", taille: Number = 64) {
    val url = adresse(LocalLangue.current, chemin)
    val joue = Lecteur.joue == url
    DisposableEffect(url) { onDispose { if (Lecteur.joue == url) Lecteur.arreter() } }
    Box(
        Modifier.size(taille.u.coerceAtLeast(44.dp)).clip(CircleShape).background(if (joue) Orange else Gris)
            .clickable(role = Role.Button) { Lecteur.basculer(url) }
            .semantics { contentDescription = if (joue) "Arrêter" else nom },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size((taille.toFloat() * 0.36f).u)) {
            if (joue) drawRect(Color.White)
            else drawPath(
                Path().apply {
                    moveTo(size.width * 0.12f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * 0.12f, size.height); close()
                },
                Color.White,
            )
        }
    }
}

// --- Briques reçues -----------------------------------------------------------------------------------------------

fun couleur(nom: String) = when (nom) {
    "vert" -> Vert
    "orange" -> Orange
    "gris" -> Gris
    else -> Color.White
}

/** Assemble ce que app.json demande ; `aDroite` sur l'accueil, où tout s'aligne à droite. */
@Composable
fun Briques(briques: List<Brique>, dico: Dictionnaire?, agir: (Action) -> Unit, aDroite: Boolean = false) {
    val aligne = if (aDroite) TextAlign.End else null
    for (b in briques) when (b) {
        is Brique.Titre -> Dur(b.texte, Modifier.padding(top = 8.u), taille = 30, gras = true, alignement = aligne)
        is Brique.Texte -> Dur(b.texte, taille = 22, couleur = Doux, alignement = aligne)
        is Brique.Bouton -> Bouton(b.texte, if (aDroite) Modifier else Modifier.fillMaxWidth(), couleur(b.couleur)) { agir(b.action) }
        is Brique.Image -> ImageRecue(b, agir)
        is Brique.Son -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.u)) {
            BoutonSon(b.url, b.texte)
            Dur(b.texte, Modifier.recentre(24), taille = 24)
        }
        is Brique.Mots -> {
            if (b.titre.isNotBlank()) Dur(b.titre, Modifier.padding(top = 8.u), taille = 30, gras = true, alignement = aligne)
            val mots = b.ids.mapNotNull { id -> dico?.entrees?.find { it.id == id } }
            Column(verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
                mots.forEachIndexed { i, e ->
                    Column(
                        Modifier.fillMaxWidth().clip(formeBloc(i == 0, i == mots.lastIndex)).background(Gris)
                            .clickable { agir(Action("mot", e.id)) }.heightIn(min = 84.u).padding(horizontal = 22.u, vertical = 12.u),
                    ) {
                        Mot(e.mot, taille = 28, gras = true, lignes = 1)
                        Mot(e.resume, taille = 22, couleur = Doux, lignes = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageRecue(b: Brique.Image, agir: (Action) -> Unit) {
    val ctx = LocalContext.current
    val url = adresse(LocalLangue.current, b.url)
    val image by produceState<ImageBitmap?>(null, url) {
        value = withContext(Dispatchers.IO) { runCatching { imageEnCache(ctx, url) }.getOrNull() }
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(b.ratio).clip(formeBloc()).background(Gris)
            .then(if (b.action != null) Modifier.clickable { agir(b.action) } else Modifier),
    ) { image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

private fun imageEnCache(ctx: Context, url: String): ImageBitmap? {
    val nom = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
    val f = File(File(ctx.cacheDir, "images").apply { mkdirs() }, nom)
    if (!f.exists()) {
        val tmp = File(f.path + ".tmp")
        tmp.writeBytes(telecharger(url, 3_000_000))
        tmp.renameTo(f)
    }
    return BitmapFactory.decodeFile(f.path)?.asImageBitmap()
}

/** Annonces reçues, et nouvelle version de l'application ; chacune se ferme d'une croix, pour de bon. */
@Composable
fun Annonces(etat: Etat, page: String, agir: (Action) -> Unit, modifier: Modifier = Modifier) {
    val liste = remember(etat.config, etat.langue, etat.fermees) {
        etat.config.annonces(page, etat.langue.code, aujourdhui(), etat.fermees, BuildConfig.VERSION_CODE)
    }
    if (liste.isNotEmpty()) Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(JOINT.u)) {
        liste.forEach { a ->
            Box(Modifier.fillMaxWidth().clip(formeBloc()).background(Color(0xF01E1E1E)).border(1.dp, Gris, formeBloc())) {
                Column(Modifier.padding(start = 26.u, end = 64.u, top = 20.u, bottom = 20.u), verticalArrangement = Arrangement.spacedBy(10.u)) {
                    if (a.titre.isNotBlank()) Dur(a.titre, taille = 28, gras = true)
                    if (a.texte.isNotBlank()) Dur(a.texte, taille = 22, couleur = Doux)
                    a.bouton?.let { Bouton(it.texte, Modifier.padding(top = 4.u), couleur(it.couleur)) { agir(it.action) } }
                }
                Croix("Fermer l'annonce", Modifier.align(Alignment.TopEnd).padding(6.u)) { etat.fermer(a.id) }
            }
        }
    }
}

/** Gun, Bariba, Ditammari… : seulement les langues dont le dictionnaire est publié. */
@Composable
fun SelecteurLangue(etat: Etat) {
    val pretes = etat.config.pretes
    if (pretes.size > 1) Choix(pretes.map { it.nom }, pretes.indexOfFirst { it.code == etat.langue.code }) {
        etat.changerLangue(pretes[it].code)
    }
}

/** Page entièrement décrite par app.json (« pages »). */
@Composable
fun PageDistante(p: PageRecue?, dico: Dictionnaire?, agir: (Action) -> Unit) = Defilante {
    if (p == null) Dur("Cette page n'est plus disponible.", taille = 24, couleur = Doux)
    else Briques(p.briques, dico, agir)
}
