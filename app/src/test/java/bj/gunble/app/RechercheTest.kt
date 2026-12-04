package bj.gunble.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RechercheTest {
    private val dossier = File("src/main/assets/v1")
    private val dico = Lecture.lire(
        File(dossier, "meta.json").readText(), File(dossier, "dictionnaire.json").readText(),
        File(dossier, "a-collecter.json").readText(), File(dossier, "a-expliquer.json").readText(),
        File(dossier, "formes.json").readText(),
    )

    private fun mots(q: String) = Recherche.chercher(dico.entrees, q).map { it.id }

    @Test
    fun lesDonneesSeLisent() {
        assertTrue(dico.entrees.size > 1000)
        assertEquals(dico.entrees.size, dico.entrees.map { it.id }.toSet().size)
        assertTrue(dico.entrees.all { it.mot.isNotBlank() && it.sens.isNotEmpty() })
        assertTrue(dico.aExpliquer.isNotEmpty())
    }

    @Test
    fun onChercheSansTons() {
        assertEquals(Recherche.cleGun("ohù"), Recherche.cleGun("oxú"))
        assertEquals("gbeto", Recherche.cleGun("gbẹtọ"))
        assertEquals("gbeto", Recherche.cleGun("Gbɛtɔ"))
        val r = mots("ohu")
        assertTrue("goun-ohu-001" in r && "goun-ohu-002" in r)
    }

    @Test
    fun onChercheEnFrancais() {
        assertEquals("oeuf", Recherche.cleFr("œuf"))
        assertTrue("goun-ohu-001" in mots("mer"))
        assertTrue("goun-azin-001" in mots("oeuf"))
    }

    @Test
    fun onChercheEnAnglais() {
        assertTrue("goun-ohu-001" in mots("sea"))
        assertTrue("goun-ohu-002" in mots("Bone"))
        assertTrue(mots("to believe").isNotEmpty())
        assertEquals(mots("believe").first(), mots("to believe").first())
        assertTrue(Recherche.parAnglais(dico.entrees.first { it.id == "goun-ohu-001" }, "sea"))
        assertTrue(!Recherche.parAnglais(dico.entrees.first { it.id == "goun-ohu-001" }, "mer"))
    }

    @Test
    fun rechercheVide() = assertTrue(mots("   ").isEmpty())

    @Test
    fun aucunExtraitDeLaBibleGun() =
        assertTrue("bible-bwl23:" !in File(dossier, "dictionnaire.json").readText())

    @Test
    fun onTrouveLesMotsSansDefinition() {
        assertTrue(dico.formes.size > 10000)
        // aucun mot sans définition n'est déjà dans le dictionnaire
        val connus = dico.entrees.flatMap { it.clesGun }.toSet()
        assertTrue(dico.formes.none { it.cle in connus })
        // « domo » trouve dɔmɔ, sans les tons ni ɔ
        assertEquals("dɔmɔ", Recherche.chercherFormes(dico.formes, "domo").first().mot)
    }
}
