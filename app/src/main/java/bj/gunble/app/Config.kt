package bj.gunble.app

import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/*
 * Le récepteur : app.json, publié avec le dictionnaire (dist/v1/app.json) et scellé par OFLIN (app.json.sig), dit à
 * l'application quelles langues proposer, quels textes, annonces, boutons et pages montrer, sans nouvel APK.
 *
 * Il ne peut qu'assembler des briques déjà dans l'application (titre, texte, bouton, image, liste de mots), et un
 * bouton ne peut faire que ce qui est dans la liste fermée des actions ci-dessous : ouvrir un lien https, ouvrir un
 * écran ou une page reçue, chercher, ouvrir un mot, partager un texte, changer de langue, mettre à jour.
 * Jamais de code, jamais de base de données. Un fichier mal scellé est ignoré.
 */

/** Code ISO 639-3 du gun : ses données restent à la racine de dist/v1, comme avant les autres langues. */
const val GUN = "guw"

data class Langue(
    val code: String,
    val nom: String,                                   // « Gun », « Bariba »
    val local: String = "",                            // nom dans la langue : « Gungbe », « Baatɔnum »
    val dossier: String = "",                          // sous-dossier de dist/v1 ; vide pour le gun
    val accroche: String = "",                         // « LE GUN DANS TA POCHE »
    val prete: Boolean = true,                         // false : annoncée, données pas encore publiées
    val lettres: List<String> = LETTRES_GUN,           // touches du clavier de l'application
    val recherche: List<Pair<String, String>> = RECHERCHE_GUN,   // lettres confondues dans la recherche, après les tons
) {
    /** « gun », « bariba » : dans « le mot en gun ». */
    val mot get() = nom.lowercase()
}

val LETTRES_GUN = listOf("ɛ", "ɔ", "ɖ", "ẹ", "ọ", "ŋ")

/** « Ohù », « oxu » et « ohu » se cherchent pareil ; ɛ = e, ɔ = o ; graphie du Bénin x = h. */
val RECHERCHE_GUN = listOf("ɛ" to "e", "ɔ" to "o", "ɖ" to "d", "ŋ" to "n", "x" to "h", "'" to "", "’" to "")

val LANGUE_GUN = Langue(GUN, "Gun", "Gungbe", accroche = "LE GUN DANS TA POCHE")

/** Ce qu'un bouton reçu peut faire. `type` : lien, page, ecran, chercher, mot, partager, langue, mettre_a_jour. */
data class Action(val type: String, val valeur: String = "")

sealed interface Brique {
    data class Titre(val texte: String) : Brique
    data class Texte(val texte: String) : Brique
    data class Bouton(val texte: String, val couleur: String, val action: Action) : Brique
    data class Image(val url: String, val ratio: Float, val action: Action?) : Brique
    data class Mots(val titre: String, val ids: List<String>) : Brique
    data class Son(val texte: String, val url: String) : Brique
}

data class Annonce(
    val id: String, val titre: String, val texte: String, val bouton: Brique.Bouton?,
    val jusqua: String = "",                  // aaaa-mm-jj inclus ; vide = toujours
    val pages: Set<String> = setOf("accueil"),  // accueil, reglages, profil
    val langues: Set<String> = emptySet(),    // vide = toutes
)

data class PageRecue(val id: String, val titre: String, val briques: List<Brique>)

data class NouvelleVersion(val code: Int, val nom: String, val lien: String, val message: String)

data class Config(
    val version: Int = 0,
    val langues: List<Langue> = listOf(LANGUE_GUN),
    val textes: Map<String, String> = emptyMap(),
    val annonces: List<Annonce> = emptyList(),
    val emplacements: Map<String, List<Brique>> = emptyMap(),
    val pages: Map<String, PageRecue> = emptyMap(),
    val versionApp: NouvelleVersion? = null,
) {
    val pretes get() = langues.filter { it.prete }
    fun langue(code: String) = langues.find { it.code == code }

    /** Texte remplacé à distance ; `{mots}`, `{langue}`… sont remplis par l'application. */
    fun texte(cle: String, defaut: String, valeurs: Map<String, String> = emptyMap()): String {
        var t = textes[cle]?.takeIf { it.isNotBlank() } ?: defaut
        for ((k, v) in valeurs) t = t.replace("{$k}", v)
        return t
    }

    /** Annonces à montrer sur cette page ; la nouvelle version de l'application en est une. */
    fun annonces(page: String, langue: String, aujourdhui: String, fermees: Set<String>, versionInstallee: Int): List<Annonce> {
        val v = versionApp?.takeIf { it.code > versionInstallee }?.let {
            Annonce(
                "version-${it.code}", "Nouvelle version ${it.nom}".trim(),
                it.message.ifBlank { "Une nouvelle version de Gunble est prête." },
                Brique.Bouton("Télécharger", "vert", Action("lien", it.lien)), pages = setOf("accueil", "reglages"),
            )
        }
        return (listOfNotNull(v) + annonces).filter {
            it.id !in fermees && page in it.pages && (it.langues.isEmpty() || langue in it.langues) &&
                (it.jusqua.isEmpty() || aujourdhui <= it.jusqua)
        }
    }
}

object LectureConfig {
    private val ECRANS = setOf("verifier", "questions", "profil", "reglages", "ajouter", "accueil")
    private val LIENS = Regex("^(https://|mailto:|tel:|sms:|whatsapp://)", RegexOption.IGNORE_CASE)
    private val CODE = Regex("^[a-z]{3}$")

    private fun JSONArray?.objets(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray?.textes(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotEmpty() } }
    private fun JSONObject.txt(k: String): String = if (isNull(k)) "" else optString(k, "")

    /** Son ou image : lien https, ou chemin relatif sous dist/v1 (sans « .. »). */
    fun cheminPermis(c: String) = c.isNotBlank() && c.length <= 500 &&
        (c.startsWith("https://") || (!c.contains("..") && !c.contains(':') && !c.startsWith("/")))

    fun lienPermis(url: String) = LIENS.containsMatchIn(url.trim()) && url.length <= 2000

    /** Action inconnue ou mal formée : null, et le bouton n'est pas montré. */
    fun action(o: JSONObject?): Action? {
        o ?: return null
        return when (val type = o.txt("type")) {
            "lien" -> o.txt("url").trim().takeIf(::lienPermis)?.let { Action(type, it) }
            "page" -> o.txt("id").takeIf { it.isNotBlank() }?.let { Action(type, it) }
            "ecran" -> o.txt("nom").takeIf { it in ECRANS }?.let { Action(type, it) }
            "chercher" -> o.txt("texte").takeIf { it.isNotBlank() }?.let { Action(type, it) }
            "mot" -> o.txt("id").takeIf { it.isNotBlank() }?.let { Action(type, it) }
            "partager" -> o.txt("texte").takeIf { it.isNotBlank() }?.let { Action(type, it) }
            "langue" -> o.txt("code").takeIf { CODE.matches(it) }?.let { Action(type, it) }
            "mettre_a_jour" -> Action(type)
            else -> null
        }
    }

    private fun bouton(o: JSONObject): Brique.Bouton? = action(o.optJSONObject("action"))?.let {
        o.txt("texte").takeIf { t -> t.isNotBlank() }?.let { t -> Brique.Bouton(t, o.txt("couleur"), it) }
    }

    /** Brique inconnue (venue d'une version plus récente) : null, ignorée. */
    fun brique(o: JSONObject): Brique? = when (o.txt("type")) {
        "titre" -> o.txt("texte").takeIf { it.isNotBlank() }?.let { Brique.Titre(it) }
        "texte" -> o.txt("texte").takeIf { it.isNotBlank() }?.let { Brique.Texte(it) }
        "bouton" -> bouton(o)
        "image" -> o.txt("url").takeIf { it.startsWith("https://") }?.let {
            Brique.Image(it, o.optDouble("ratio", 16.0 / 9).toFloat().coerceIn(0.3f, 4f), action(o.optJSONObject("action")))
        }
        "son" -> o.txt("url").takeIf(::cheminPermis)?.let { Brique.Son(o.txt("texte").ifBlank { "Écouter" }, it) }
        "mots" -> o.optJSONArray("ids").textes().takeIf { it.isNotEmpty() }?.let { Brique.Mots(o.txt("titre"), it.take(50)) }
        else -> null
    }

    private fun briques(a: JSONArray?) = a.objets().mapNotNull(::brique)

    private fun langue(o: JSONObject): Langue? {
        val code = o.txt("code")
        if (!CODE.matches(code) || o.txt("nom").isBlank()) return null
        val gun = code == GUN
        val r = o.optJSONArray("recherche")
        return Langue(
            code = code, nom = o.txt("nom"), local = o.txt("local"),
            // le gun reste à la racine ; un dossier ne sort jamais de dist/v1
            dossier = if (gun) "" else o.txt("dossier").ifBlank { code }.takeIf { CODE.matches(it) } ?: code,
            accroche = o.txt("accroche"), prete = gun || o.optBoolean("prete", true),
            lettres = o.optJSONArray("lettres")?.textes()?.filter { it.length <= 3 }?.take(10) ?: if (gun) LETTRES_GUN else emptyList(),
            // [["ɛ", "e"], ["x", "h"]…] : dans l'ordre ; absent = règles du gun
            recherche = r?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.takeIf { it.length() == 2 }?.let { it.optString(0) to it.optString(1) } }.filter { it.first.isNotEmpty() } } ?: RECHERCHE_GUN,
        )
    }

    fun lire(texte: String): Config {
        val o = JSONObject(texte)
        val langues = o.optJSONArray("langues").objets().mapNotNull(::langue).distinctBy { it.code }
        val textes = o.optJSONObject("textes")
        val emplacements = o.optJSONObject("emplacements")
        val pages = o.optJSONObject("pages")
        val v = o.optJSONObject("version_app")
        return Config(
            version = o.optInt("version"),
            // le gun est toujours là, et en premier
            langues = (langues.find { it.code == GUN } ?: LANGUE_GUN).let { g -> listOf(g) + langues.filter { it.code != GUN } },
            textes = textes?.keys()?.asSequence()?.associateWith { textes.optString(it) } ?: emptyMap(),
            annonces = o.optJSONArray("annonces").objets().mapNotNull { a ->
                val id = a.txt("id")
                if (id.isBlank() || (a.txt("texte").isBlank() && a.txt("titre").isBlank())) null
                else Annonce(
                    id, a.txt("titre"), a.txt("texte"), a.optJSONObject("bouton")?.let(::bouton), a.txt("jusqua"),
                    a.optJSONArray("pages").textes().toSet().ifEmpty { setOf("accueil") }, a.optJSONArray("langues").textes().toSet(),
                )
            },
            emplacements = emplacements?.keys()?.asSequence()?.associateWith { briques(emplacements.optJSONArray(it)) } ?: emptyMap(),
            pages = pages?.keys()?.asSequence()?.mapNotNull { id ->
                pages.optJSONObject(id)?.let { PageRecue(id, it.txt("titre"), briques(it.optJSONArray("briques"))) }
            }?.associateBy { it.id } ?: emptyMap(),
            versionApp = v?.takeIf { lienPermis(it.txt("lien")) && it.optInt("code") > 0 }?.let {
                NouvelleVersion(it.optInt("code"), it.txt("nom"), it.txt("lien"), it.txt("message"))
            },
        )
    }
}

/**
 * Sceau d'OFLIN : app.json est signé (ECDSA P-256, SHA-256) avec une clé gardée hors des dépôts ; l'application
 * n'a que la clé publique. Un app.json modifié par quelqu'un d'autre est refusé.
 */
object Sceau {
    // clé publique (X.509, en hexadécimal) ; la clé privée ne quitte jamais l'ordinateur d'OFLIN
    const val CLE = "3059301306072a8648ce3d020106082a8648ce3d03010703420004db8f4baaf04dd0f12f94edafdbb2cc801d12001f9915560bf46ac514b78823d42baf013fc75eab9f825382df31ea8b29dc94164b9506d329be3106877c80280c"

    private fun octets(hex: String): ByteArray {
        val h = hex.filter { !it.isWhitespace() }
        require(h.length % 2 == 0)
        return ByteArray(h.length / 2) { h.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    }

    fun verifier(donnees: ByteArray, signatureHex: String, cle: String = CLE): Boolean = runCatching {
        val k = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(octets(cle)))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(k)
            update(donnees)
            verify(octets(signatureHex))
        }
    }.getOrDefault(false)
}
