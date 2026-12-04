package bj.gunble.app

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RecepteurTest {
    private val json = File("src/main/assets/app.json")
    private val sceau = File("src/main/assets/app.json.sig")

    @After
    fun gun() {
        Recherche.regles = RECHERCHE_GUN
    }

    @Test
    fun leRecepteurEmbarqueSeLitEtEstScelle() {
        val c = LectureConfig.lire(json.readText())
        assertEquals(GUN, c.langues.first().code)
        assertTrue(c.langues.first().prete)
        assertEquals(GUN, c.pretes.first().code)
        assertEquals("bba", c.langue("bba")!!.dossier)
        assertEquals("a", Recherche.run { regles = c.langue("bba")!!.recherche; cleGun("ɑ") })   // ɑ de la Bible SIM = a
        assertTrue(Sceau.verifier(json.readBytes(), sceau.readText()))
        val falsifie = json.readText().replace("\"Gun\"", "\"Gux\"").toByteArray()
        assertFalse(Sceau.verifier(falsifie, sceau.readText()))
        assertFalse(Sceau.verifier(json.readBytes(), "00"))
    }

    @Test
    fun seulesLesActionsPermisesPassent() {
        fun a(s: String) = LectureConfig.action(org.json.JSONObject(s))
        assertEquals(Action("lien", "https://oflin.bj"), a("""{"type":"lien","url":"https://oflin.bj"}"""))
        assertNull(a("""{"type":"lien","url":"http://oflin.bj"}"""))
        assertNull(a("""{"type":"lien","url":"javascript:alert(1)"}"""))
        assertNull(a("""{"type":"lien","url":"file:///data/data"}"""))
        assertNull(a("""{"type":"sql","requete":"delete from contributions"}"""))
        assertNull(a("""{"type":"ecran","nom":"inconnu"}"""))
        assertEquals(Action("ecran", "verifier"), a("""{"type":"ecran","nom":"verifier"}"""))
        assertNull(a("""{"type":"langue","code":"../x"}"""))
    }

    @Test
    fun briquesEtPagesInconnuesSontIgnorees() {
        val c = LectureConfig.lire(
            """{"version":3,"langues":[{"code":"bba","nom":"Bariba","dossier":"../../etc"}],
            "emplacements":{"reglages":[{"type":"titre","texte":"OFLIN"},{"type":"carrousel"},
              {"type":"bouton","texte":"Site","action":{"type":"lien","url":"http://x"}},
              {"type":"bouton","texte":"Aide","couleur":"vert","action":{"type":"page","id":"aide"}},
              {"type":"son","url":"sons/bonjour.mp3"},{"type":"son","url":"../secret"}]},
            "pages":{"aide":{"titre":"Aide","briques":[{"type":"texte","texte":"Bonjour"},{"type":"mots","ids":["goun-1"]}]}}}"""
        )
        assertEquals(listOf(GUN, "bba"), c.langues.map { it.code })     // le gun est toujours là
        assertEquals("bba", c.langue("bba")!!.dossier)                   // jamais hors de dist/v1
        val r = c.emplacements["reglages"]!!
        assertEquals(3, r.size)
        assertEquals(Brique.Bouton("Aide", "vert", Action("page", "aide")), r[1])
        assertEquals(Brique.Son("Écouter", "sons/bonjour.mp3"), r[2])
        assertEquals(2, c.pages["aide"]!!.briques.size)
    }

    @Test
    fun annoncesEtNouvelleVersion() {
        val c = LectureConfig.lire(
            """{"version":2,"annonces":[
              {"id":"a","texte":"Concours","jusqua":"2026-12-31"},
              {"id":"b","texte":"Vieux","jusqua":"2026-01-01"},
              {"id":"c","texte":"Bariba","langues":["bba"],"pages":["accueil","profil"]}],
            "version_app":{"code":20,"nom":"0.6.0","lien":"https://example.org/gunble.apk"}}"""
        )
        val vues = c.annonces("accueil", GUN, "2026-12-04", emptySet(), 15).map { it.id }
        assertEquals(listOf("version-20", "a"), vues)
        assertEquals(listOf("a"), c.annonces("accueil", GUN, "2026-12-04", setOf("version-20"), 15).map { it.id })
        assertEquals(listOf("a"), c.annonces("accueil", GUN, "2026-12-04", emptySet(), 20).map { it.id })   // déjà à jour
        assertEquals(listOf("c"), c.annonces("profil", "bba", "2026-12-04", emptySet(), 20).map { it.id })
        assertEquals("3 mots en gun", c.copy(textes = mapOf("t" to "{n} mots en {langue}")).texte("t", "", mapOf("n" to "3", "langue" to "gun")))
    }

    @Test
    fun chaqueLangueASesReglesDeRecherche() {
        assertEquals("ohu", Recherche.cleGun("Oxù"))
        Recherche.regles = listOf("ɛ" to "e", "ɔ" to "o")
        assertEquals("oxu", Recherche.cleGun("Oxù"))     // x = h n'est vrai qu'en gun
        assertEquals("bo", Recherche.cleGun("bɔ̀"))
    }

    @Test
    fun lesReponsesDesAutresLanguesSontMarquees() {
        assertEquals("goun-1", Reponse("reponses", "goun-1", "x", "juste").cleEnvoyee)
        assertEquals("bba:eau", Reponse("collecte", "eau", "eau", "propose", langue = "bba").cleEnvoyee)
    }

    @Test
    fun lesVoixSeLisent() {
        val d = Lecture.lire(
            """{"version":"1","date":"2026-12-04"}""",
            """{"entrees":[{"id":"goun-1","mot":"ɖɔ","sens":[{"fr":"dire","exemples":[{"gun":"ɖɔ ɖɛ","fr":"dis","audio":"sons/x.mp3"}]}],
               "audio":[{"url":"sons/do-1.mp3","par":"Jules"},"https://example.org/do.ogg"]},
              {"id":"goun-2","mot":"wa","sens":[{"fr":"faire"}]}]}""",
            "[]", "[]",
        )
        assertEquals(listOf("sons/do-1.mp3", "https://example.org/do.ogg"), d.entrees[0].audio)
        assertEquals("sons/x.mp3", d.entrees[0].sens[0].exemples[0].audio)
        assertTrue(d.entrees[1].audio.isEmpty())
    }
}
