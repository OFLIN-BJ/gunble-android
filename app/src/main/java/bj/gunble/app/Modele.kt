package bj.gunble.app

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** `audio` : lien https, ou chemin publié avec le dictionnaire (dist/v1/…) ; vide tant qu'il n'y a pas d'enregistrement. */
data class Exemple(val gun: String, val fr: String, val source: String, val audio: String = "")
data class Sens(val fr: String, val en: String, val domaine: String, val exemples: List<Exemple>)

data class Entree(
    val id: String,
    val mot: String,
    val categorie: String,
    val statut: String,
    val sens: List<Sens>,
    val frequence: Int,
    val variantes: List<String>,
    val prononciation: String,
    val reluPar: List<String>,
    val confirme: Boolean,
    val discute: Boolean = false,      // contesté par au moins deux locuteurs
    val audio: List<String> = emptyList(),   // voix qui disent le mot (liens https ou chemins de dist/v1)
    val revu: Revu? = null,                  // définition remplacée par une proposition plus aimée (« Revoir »)
) {
    val nomPropre get() = categorie == "nom_propre"
    val relue get() = statut == "review" || statut == "validated"
    val resume get() = sens.joinToString(" ; ") { it.fr }
    val resumeEn get() = sens.map { it.en }.filter { it.isNotEmpty() }.joinToString(" ; ")

    /** Clés de recherche : le mot et ses graphies, sans tons. */
    val clesGun: List<String> = (listOf(mot) + variantes).map(Recherche::cleGun).distinct()

    /** Chaque sens découpé en mots ou groupes : « terre, pays » -> terre / pays. */
    val clesFr: List<String> = sens.flatMap { it.fr.split(';', ',', '(', ')') }
        .map(Recherche::cleFr).filter { it.isNotEmpty() }

    /** Pareil en anglais ; « to believe » se trouve aussi par « believe ». */
    val clesEn: List<String> = sens.flatMap { it.en.split(';', ',', '(', ')', '.') }
        .map { Recherche.cleFr(it).removePrefix("to ") }.filter { it.isNotEmpty() }
}

data class Expression(
    val id: String, val gun: String, val fr: String, val motAMot: List<Pair<String, String>>,
    val en: String = "", val statut: String = "", val exemples: List<Exemple> = emptyList(),
)
data class ACollecter(val fr: String, val en: String, val domaine: String)
data class AExpliquer(val mot: String, val exemples: List<Exemple>)

data class Dictionnaire(
    val version: String,
    val date: String,
    val entrees: List<Entree>,
    val expressions: List<Expression>,
    val aCollecter: List<ACollecter>,
    val aExpliquer: List<AExpliquer>,
    val communaute: Communaute = Communaute(emptyMap(), emptyList()),
    val formes: List<Forme> = emptyList(),
)

/** Mot relevé dans la Bible gun 1923 ou les cantiques, encore sans définition (fichier formes.json). */
data class Forme(val mot: String, val bible: Int, val cantiques: Int, val nomPropre: Boolean) {
    val cle = Recherche.cleGun(mot)
}

/** La définition d'avant, quand une proposition plus aimée l'a remplacée. */
data class Revu(val avant: String, val date: String, val par: String, val aime: Int)

/** Autre définition ou exemple proposé depuis une fiche (« Revoir ») ; `aime` compte aussi son auteur. */
data class Proposition(
    val id: String, val sens: String, val exemple: String, val traduction: String, val date: String, val par: String, val aime: Int,
)

/** Décision de la communauté OFLIN : en_cours, en_attente, propose, valide, relu, discute, refuse. */
data class Vote(val etat: String, val pour: Int, val contre: Int, val aime: Int = 0)

/** Mot nouveau proposé par des locuteurs ; `cle` = cleGun(gun) + "=" + cleFr(sens), comme dans l'application. */
data class Nouveau(
    val cle: String, val id: String, val gun: String, val fr: String, val exemple: String, val vote: Vote,
    val date: String = "", val par: String = "",   // première proposition : jour (aaaa-mm-jj) et pseudo
) {
    /** Pour le montrer dans Vérifier comme un mot du dictionnaire. */
    fun enEntree() = Entree(
        id = PREFIXE_NOUVEAU + cle, mot = gun, categorie = "", statut = "en_attente",
        sens = listOf(Sens(fr, "", "", if (exemple.isEmpty()) emptyList() else listOf(Exemple(exemple, "", "proposé par un locuteur")))),
        frequence = 0, variantes = emptyList(), prononciation = "", reluPar = emptyList(), confirme = false,
    )
}

const val PREFIXE_NOUVEAU = "nouveau:"

/** Ce que la communauté a décidé, recalculé chaque nuit par GunbleOFLIN (bloc « communaute » du dictionnaire). */
data class Communaute(
    val mots: Map<String, Vote>, val nouveaux: List<Nouveau>,
    val propositions: Map<String, List<Proposition>> = emptyMap(),   // id du mot -> propositions, les plus aimées d'abord
) {
    private val parCle = nouveaux.associateBy { it.cle }

    /** Proposés par une seule personne : les autres doivent les vérifier. */
    val enAttente: List<Nouveau> get() = nouveaux.filter { it.vote.etat == "en_attente" }

    /** Pas encore dans le dictionnaire, mais visibles de tous : en attente ou contestés. */
    val ouverts: List<Nouveau> get() = nouveaux.filter { it.vote.etat == "en_attente" || it.vote.etat == "discute" }

    /** Déjà entrés dans le dictionnaire. */
    val admis: Set<String> get() = nouveaux.filter { it.vote.etat in setOf("propose", "valide", "relu") }.map { it.cle }.toSet()

    /** Le vote auquel une réponse de ce téléphone a pris part ; null si elle n'est pas encore comptée. */
    fun vote(r: Reponse): Vote? = when (r.bloc) {
        "reponses", "aime" -> mots[r.cle]
        "collecte" -> parCle[Recherche.cleGun(r.gun) + "=" + Recherche.cleFr(r.cle)]?.vote
        "explications" -> parCle[Recherche.cleGun(r.cle) + "=" + Recherche.cleFr(r.sens)]?.vote
        else -> parCle[r.cle]?.vote
    }

    /** Où en est une réponse : validée, en cours, discutée, pas retenue ; null pour « je ne sais pas ». */
    fun suivi(r: Reponse): String? {
        if (r.verdict == "sais_pas" || r.verdict == "pas_gun") return null
        val pour = r.verdict == "juste" || r.verdict == "propose"
        return when (vote(r)?.etat) {
            "valide", "relu" -> if (pour) "validée" else "pas retenue"
            "refuse" -> if (pour) "pas retenue" else "validée"
            "discute" -> "discutée"
            else -> "en cours"
        }
    }
}

object Recherche {
    private val marques = Regex("\\p{Mn}+")
    private val espaces = Regex("\\s+")

    private fun sansAccents(s: String) =
        marques.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")

/** Lettres confondues dans la recherche, propres à la langue choisie (app.json) ; celles du gun par défaut. */
    @Volatile
    var regles: List<Pair<String, String>> = RECHERCHE_GUN

    /** Gun : « Ohù », « oxu » et « ohu » se cherchent pareil ; ɛ = e, ɔ = o ; graphie du Bénin x = h. */
    fun cleGun(s: String): String = regles.fold(sansAccents(s)) { r, (a, b) -> r.replace(a, b) }.trim()

    fun cleFr(s: String): String = espaces.replace(sansAccents(s).replace("œ", "oe").replace('’', '\''), " ").trim()

    /** Plus le score est petit, meilleur est le résultat ; null = ne correspond pas. */
    fun score(e: Entree, gun: String, fr: String): Int? = when {
        e.clesGun.any { it == gun } -> 0
        e.clesFr.any { it == fr } -> 1
        e.clesEn.any { it == anglais(fr) } -> 2
        e.clesGun.any { it.startsWith(gun) } -> 3
        e.clesFr.any { it.startsWith(fr) } -> 4
        fr.length >= 3 && e.clesEn.any { it.startsWith(anglais(fr)) } -> 5
        gun.length >= 3 && e.clesGun.any { gun in it } -> 6
        fr.length >= 3 && e.clesFr.any { fr in it } -> 7
        fr.length >= 4 && e.clesEn.any { anglais(fr) in it } -> 8
        else -> null
    }

    private fun anglais(s: String) = s.removePrefix("to ")

    /** Le mot n'a été trouvé que par son sens anglais : la liste montre alors aussi l'anglais. */
    fun parAnglais(e: Entree, texte: String): Boolean = score(e, cleGun(texte), cleFr(texte)) in listOf(2, 5, 8)

    /** Mots sans définition : le gun seulement, mot exact, puis début, puis milieu ; puis par ordre alphabétique. */
    fun chercherFormes(formes: List<Forme>, texte: String, max: Int = 20): List<Forme> {
        val gun = cleGun(texte)
        if (gun.isEmpty()) return emptyList()
        return formes.mapNotNull { f ->
            when {
                f.cle == gun -> 0
                f.cle.startsWith(gun) -> 1
                gun.length >= 3 && gun in f.cle -> 2
                else -> null
            }?.let { it to f }
        }.sortedWith(compareBy<Pair<Int, Forme>> { it.first }.thenBy { it.second.cle }.thenBy { it.second.mot })
            .take(max).map { it.second }
    }

    fun chercher(entrees: List<Entree>, texte: String, max: Int = 80): List<Entree> {
        val gun = cleGun(texte)
        val fr = cleFr(texte)
        if (gun.isEmpty() || fr.isEmpty()) return emptyList()
        return entrees.mapNotNull { e -> score(e, gun, fr)?.let { it to e } }
            .sortedWith(compareBy<Pair<Int, Entree>> { it.first }.thenBy { it.second.nomPropre }
                .thenBy { cleGun(it.second.mot) }.thenBy { it.second.mot })
            .take(max).map { it.second }
    }
}

object Lecture {
    private fun JSONArray?.objets(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }
    private fun JSONArray?.textes(): List<String> = if (this == null) emptyList() else List(length()) { getString(it) }
    private fun JSONObject.txt(k: String): String = if (isNull(k)) "" else optString(k, "")

    private fun exemples(o: JSONObject) = o.optJSONArray("exemples").objets()
        .map { Exemple(it.txt("gun"), it.txt("fr"), it.txt("source"), audios(it).firstOrNull() ?: "") }

    /** « audio » : un lien, une liste de liens, ou une liste d'objets {"url": …}. */
    private fun audios(o: JSONObject): List<String> {
        if (o.isNull("audio")) return emptyList()
        val a = o.optJSONArray("audio") ?: return listOf(o.txt("audio")).filter { it.isNotBlank() }
        return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.txt("url") ?: a.optString(i) }.filter { it.isNotBlank() }
    }

    fun lire(meta: String, dico: String, collecter: String, expliquer: String, formes: String? = null): Dictionnaire {
        val m = JSONObject(meta)
        val d = JSONObject(dico)
        val entrees = d.getJSONArray("entrees").objets().map { o ->
            Entree(
                id = o.getString("id"), mot = o.getString("mot"), categorie = o.txt("categorie"), statut = o.txt("statut"),
                sens = o.getJSONArray("sens").objets().map { Sens(it.txt("fr"), it.txt("en"), it.txt("domaine"), exemples(it)) },
                frequence = o.optInt("frequence"), variantes = o.optJSONArray("variantes").textes(),
                prononciation = o.txt("prononciation"), reluPar = o.optJSONArray("relu_par").textes(),
                confirme = o.optJSONArray("confirme_par") != null, discute = o.optBoolean("discute"), audio = audios(o),
                revu = o.optJSONObject("revu")?.let { Revu(it.txt("avant"), it.txt("date"), it.txt("par"), it.optInt("aime")) },
            )
        }
        val c = d.optJSONObject("communaute")
        val votes = c?.optJSONObject("mots")
        val communaute = Communaute(
            mots = votes?.keys()?.asSequence()?.associateWith { k ->
                votes.getJSONArray(k).let { Vote(it.getString(0), it.getInt(1), it.getInt(2), it.optInt(3)) }
            } ?: emptyMap(),
            nouveaux = c?.optJSONArray("nouveaux").objets().map {
                Nouveau(it.getString("cle"), it.txt("id"), it.getString("gun"), it.txt("fr"), it.txt("exemple"),
                    Vote(it.getString("etat"), it.optInt("pour"), it.optInt("contre")), it.txt("date"), it.txt("par"))
            },
            propositions = c?.optJSONObject("propositions")?.let { ps ->
                ps.keys().asSequence().associateWith { k ->
                    ps.optJSONArray(k).objets().map {
                        Proposition(it.txt("id"), it.txt("sens"), it.txt("exemple"), it.txt("traduction"), it.txt("date"), it.txt("par"), it.optInt("aime"))
                    }
                }
            } ?: emptyMap(),
        )
        val expressions = d.optJSONArray("expressions").objets().map { o ->
            val mm = o.optJSONArray("mot_a_mot")
            val paires = if (mm == null) emptyList() else List(mm.length()) { i ->
                mm.getJSONArray(i).let { it.getString(0) to it.getString(1) }
            }
            Expression(o.getString("id"), o.getString("gun"), o.txt("fr"), paires, o.txt("en"), o.txt("statut"), exemples(o))
        }
        return Dictionnaire(
            version = m.getString("version"), date = m.txt("date"), entrees = entrees, expressions = expressions,
            aCollecter = JSONArray(collecter).objets().map { ACollecter(it.getString("fr"), it.txt("en"), it.txt("domaine")) },
            aExpliquer = JSONArray(expliquer).objets().map { AExpliquer(it.getString("mot"), exemples(it)) },
            communaute = communaute,
            formes = if (formes == null) emptyList() else JSONObject(formes).getJSONArray("formes").let { a ->
                List(a.length()) { i -> a.getJSONArray(i).let { Forme(it.getString(0), it.optInt(1), it.optInt(2), it.optInt(3) == 1) } }
            },
        )
    }
}
