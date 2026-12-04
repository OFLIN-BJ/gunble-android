package bj.gunble.app

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

internal val API = "https://cdn.jsdelivr.net/gh/${BuildConfig.DEPOT_DONNEES}@main/dist/v1"
/** Secours quand jsDelivr sert des fichiers de deux versions à la fois (cache) : GitHub directement. */
internal val API_SECOURS = "https://raw.githubusercontent.com/${BuildConfig.DEPOT_DONNEES}/main/dist/v1"
private val FICHIERS = listOf("dictionnaire.json", "a-collecter.json", "a-expliquer.json")
/** Publiés plus tard : pris s'ils existent (meta.json les annonce). */
private val FACULTATIFS = listOf("formes.json")

/**
 * Dictionnaire d'une langue. Le gun est embarqué dans l'application et remplacé par une version plus récente quand il y
 * a du réseau ; les autres langues (dist/v1/<dossier>/) sont reçues la première fois qu'on les choisit.
 */
class Depot(private val ctx: Context, private val langue: Langue = LANGUE_GUN) {
    private val gun = langue.code == GUN
    private val dossier = File(ctx.filesDir, if (gun) "v1" else "v1-${langue.code}")
    private val sousDossier = if (gun) "" else "/${langue.dossier.ifBlank { langue.code }}"
    private val api = API + sousDossier

    private fun embarque(n: String) = ctx.assets.open("v1/$n").bufferedReader().use { it.readText() }
    private fun lire(source: (String) -> String) = Lecture.lire(
        source("meta.json"), source(FICHIERS[0]), source(FICHIERS[1]), source(FICHIERS[2]),
        runCatching { source(FACULTATIFS[0]) }.getOrNull(),
    )

    /** Null pour une langue pas encore reçue. */
    fun charger(): Dictionnaire? {
        if (!gun) return runCatching { if (File(dossier, "meta.json").exists()) lire { File(dossier, it).readText() } else null }.getOrNull()
        val dansApk = lire(::embarque)
        // un dictionnaire reçu avant formes.json reprend celui de l'application
        val recu = runCatching {
            if (dossier.exists()) lire { n -> File(dossier, n).let { if (it.exists() || n !in FACULTATIFS) it.readText() else embarque(n) } } else null
        }.getOrNull()
        // une mise à jour de l'application peut contenir des données plus récentes que celles déjà reçues
        return if (recu != null && recu.date >= dansApk.date) recu else dansApk
    }

    /**
     * Renvoie le nouveau dictionnaire, ou null s'il n'y a rien de neuf. jsDelivr d'abord ; si ses fichiers ne
     * correspondent pas à meta.json (cache pas encore rafraîchi), GitHub directement.
     */
    fun mettreAJour(actuelle: String): Dictionnaire? =
        try {
            mettreAJour(actuelle, api)
        } catch (e: Exception) {
            mettreAJour(actuelle, API_SECOURS + sousDossier)
        }

    private fun mettreAJour(actuelle: String, api: String): Dictionnaire? {
        fun recevoir(n: String) = telecharger("$api/$n")
        val meta = recevoir("meta.json")
        val m = JSONObject(String(meta, Charsets.UTF_8))
        if (m.optInt("api") != 1 || m.getString("version") == actuelle) return null
        val tmp = File(ctx.filesDir, "${dossier.name}-nouveau").apply { deleteRecursively(); mkdirs() }
        val fichiers = m.getJSONObject("fichiers")
        for (n in FICHIERS + FACULTATIFS.filter { fichiers.has(it) }) {
            val octets = recevoir(n)
            check(sha256(octets) == fichiers.getJSONObject(n).getString("sha256")) { "Fichier $n incomplet" }
            File(tmp, n).writeBytes(octets)
        }
        File(tmp, "meta.json").writeBytes(meta)
        val dico = lire { File(tmp, it).readText() }   // vérifie que tout se lit avant de remplacer
        dossier.deleteRecursively()
        check(tmp.renameTo(dossier)) { "Enregistrement impossible" }
        return dico
    }


    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}

/** Télécharge une adresse https ; `max` octets au plus. */
internal fun telecharger(url: String, max: Int = 50_000_000): ByteArray {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15_000
    c.readTimeout = 30_000
    try {
        check(c.responseCode == 200) { "Réponse ${c.responseCode}" }
        val o = c.inputStream.use { it.readBytes() }
        check(o.size <= max) { "Fichier trop gros" }
        return o
    } finally {
        c.disconnect()
    }
}

data class Reponse(
    val bloc: String,              // reponses | collecte | explications | ajouts
    val cle: String,               // id d'entrée, mot français ou mot gun
    val mot: String,
    val verdict: String,           // juste | faux | corrige | propose | sais_pas | pas_gun
    val sens: String = "",
    val gun: String = "",
    val exemple: String = "",
    val note: String = "",
    val date: String = maintenant(),
    val langue: String = GUN,      // langue du dictionnaire où la réponse a été donnée
) {
    /** Clé envoyée à OFLIN : celle d'une autre langue que le gun porte son code (« bba:… »), pour ne pas se mélanger. */
    val cleEnvoyee get() = if (langue == GUN) cle else "$langue:$cle"
}

fun maintenant(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

/**
 * Identifiant du téléphone pour OFLIN (une voix par téléphone). Il reste le même après une réinstallation :
 * il est tiré de l'identifiant Android propre à l'application, qui ne change qu'avec une remise à zéro du téléphone.
 * Il est haché : l'identifiant Android lui-même ne sort jamais du téléphone.
 */
@SuppressLint("HardwareIds")
private fun identifiantStable(ctx: Context): String {
    val id = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
    // 9774d56d682e549c : valeur identique sur de vieux téléphones, inutilisable
    if (id.isNullOrBlank() || id == "9774d56d682e549c") return UUID.randomUUID().toString()
    return UUID.nameUUIDFromBytes("gunble-oflin:$id".toByteArray()).toString()
}

/** Contributions du locuteur : gardées sur le téléphone, envoyées seulement quand il le décide. */
class Carnet(ctx: Context) {
    private val fichier = File(ctx.filesDir, "carnet.json")
    var nom = ""
    var region = ""
    var accord = false
    var accordDemande = false
    var dernierEnvoi = ""

    /** Identifiant anonyme et tiré au hasard de cette installation : une voix par téléphone. */
    var appareil = identifiantStable(ctx)   // gardé tel quel s'il est déjà enregistré

    /** Date de la dernière réponse partie automatiquement ; les suivantes restent à envoyer. */
    var envoyeJusqua = ""

    /** Réponses déjà envoyées puis annulées : à retirer de la base. */
    val aRetirer = LinkedHashSet<String>()
    val reponses = LinkedHashMap<String, Reponse>()

    /** Langue choisie : les réponses de chaque langue se rangent à part. */
    var langue = GUN

    init {
        runCatching {
            val o = JSONObject(fichier.readText())
            nom = o.optString("nom")
            region = o.optString("region")
            accord = o.optBoolean("accord")
            accordDemande = o.optBoolean("accord_demande")
            dernierEnvoi = o.optString("dernier_envoi")
            o.optString("appareil").takeIf { it.isNotBlank() }?.let { appareil = it }
            envoyeJusqua = o.optString("envoye_jusqua")
            o.optJSONArray("a_retirer")?.let { r -> for (i in 0 until r.length()) aRetirer.add(r.getString(i)) }
            val a = o.getJSONArray("reponses")
            for (i in 0 until a.length()) a.getJSONObject(i).let { r ->
                val x = Reponse(
                    r.getString("bloc"), r.getString("cle"), r.getString("mot"), r.getString("verdict"), r.optString("sens"),
                    r.optString("gun"), r.optString("exemple"), r.optString("note"), r.getString("date"),
                    r.optString("langue").ifBlank { GUN },
                )
                reponses[clef(x.bloc, x.cle, x.langue)] = x
            }
        }
    }

    fun clef(bloc: String, cle: String, lg: String = langue) = if (lg == GUN) "$bloc|$cle" else "$bloc|$lg:$cle"

    /** Réponses données dans la langue choisie. */
    fun reponsesIci() = reponses.values.filter { it.langue == langue }
    fun aRepondu(bloc: String, cle: String) = clef(bloc, cle) in reponses

    /** Réponses pas encore parties. */
    fun enAttente() = reponses.values.count { it.date > envoyeJusqua }

    fun enregistrer() {
        val a = JSONArray()
        for (r in reponses.values) a.put(
            JSONObject().put("bloc", r.bloc).put("cle", r.cle).put("mot", r.mot).put("verdict", r.verdict).put("sens", r.sens)
                .put("gun", r.gun).put("exemple", r.exemple).put("note", r.note).put("date", r.date)
                .apply { if (r.langue != GUN) put("langue", r.langue) }
        )
        val o = JSONObject().put("nom", nom).put("region", region).put("accord", accord).put("accord_demande", accordDemande)
            .put("dernier_envoi", dernierEnvoi).put("appareil", appareil).put("envoye_jusqua", envoyeJusqua)
            .put("a_retirer", JSONArray(aRetirer.toList())).put("reponses", a)
        val tmp = File(fichier.path + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(fichier)) fichier.writeText(o.toString())
    }

    /** Format lu par GunbleAvis : python scripts/avis.py --app FICHIER */
    fun export(): String {
        val blocs = mapOf("reponses" to JSONArray(), "collecte" to JSONArray(), "explications" to JSONArray(), "ajouts" to JSONArray())
        for (r in reponses.values) {
            val o = JSONObject().put("verdict", r.verdict).put("date", r.date)
            when (r.bloc) {
                "reponses" -> o.put("entree", r.cle).put("mot", r.mot)
                "collecte" -> o.put("fr", r.cle)
                "ajouts" -> o.put("cle", r.cle).put("mot", r.mot)
                else -> o.put("mot", r.cle)
            }
            if (r.sens.isNotBlank()) o.put("sens", r.sens)
            if (r.gun.isNotBlank()) o.put("gun", r.gun)
            if (r.exemple.isNotBlank()) o.put("exemple", r.exemple)
            if (r.note.isNotBlank()) o.put("note", r.note)
            if (r.langue != GUN) o.put("langue", r.langue)
            blocs[r.bloc]?.put(o)   // les J'aime ne partent qu'avec l'envoi automatique
        }
        val racine = JSONObject().put("app", "gunble").put("format", 1).put("locuteur", nom.trim()).put("region", region.trim())
            .put("licence", "CC BY-SA 4.0").put("date", maintenant())
        for ((k, v) in blocs) racine.put(k, v)
        return racine.toString(1)
    }
}
