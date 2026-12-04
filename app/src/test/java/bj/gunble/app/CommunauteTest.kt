package bj.gunble.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le bloc « communaute » publié chaque nuit par GunbleOFLIN, et ce qu'il dit des réponses de ce téléphone. */
class CommunauteTest {
    private val dico = Lecture.lire(
        """{"api":1,"version":"t","date":"2026-12-04"}""",
        """{"entrees":[{"id":"goun-x-001","mot":"x","statut":"proposed","sens":[{"fr":"x"}],"discute":true}],
            "communaute":{"mots":{"goun-x-001":["discute",0,2],"goun-y-001":["valide",3,0,2]},
            "nouveaux":[{"cle":"aya=ciel","id":"goun-oflin-1","gun":"ayá","fr":"ciel","etat":"en_attente","pour":1,"contre":0,"date":"2026-12-04","par":"Afi"},
                        {"cle":"to=pere","id":"goun-oflin-2","gun":"tɔ̀","fr":"père","etat":"valide","pour":3,"contre":0}]}}""",
        "[]", "[]",
    )
    private val c = dico.communaute

    @Test
    fun leBlocSeLit() {
        assertTrue(dico.entrees.single().discute)
        assertEquals(listOf("aya=ciel"), c.enAttente.map { it.cle })
        assertEquals(setOf("to=pere"), c.admis)
        assertEquals("en_attente", c.enAttente.single().enEntree().statut)
        assertEquals(2, c.mots.getValue("goun-y-001").aime)
        assertEquals("Afi", c.enAttente.single().par)
        assertEquals("4 déc. 2026", jour(c.enAttente.single().date))
    }

    @Test
    fun ouEnSontMesReponses() {
        assertEquals("validée", c.suivi(Reponse("reponses", "goun-y-001", "y", "juste")))
        assertEquals("pas retenue", c.suivi(Reponse("reponses", "goun-y-001", "y", "faux")))
        assertEquals("discutée", c.suivi(Reponse("reponses", "goun-x-001", "x", "juste")))
        assertEquals("en cours", c.suivi(Reponse("reponses", "goun-z-001", "z", "juste")))
        // même mot, tons et majuscules différents : collecte et explication retrouvent la proposition
        assertEquals("validée", c.suivi(Reponse("collecte", "Père", "Père", "propose", gun = "tɔ")))
        assertEquals("validée", c.suivi(Reponse("explications", "to", "to", "propose", sens = "père")))
        assertEquals("en cours", c.suivi(Reponse("ajouts", "aya=ciel", "ayá", "propose")))
        assertEquals(null, c.suivi(Reponse("collecte", "lune", "lune", "sais_pas")))
        // un J'aime compte comme un « juste » sur le même mot
        assertEquals("validée", c.suivi(Reponse("aime", "goun-y-001", "y", "juste")))
    }

    @Test
    fun anciennesDonneesSansBloc() {
        val vieux = Lecture.lire("""{"api":1,"version":"t"}""", """{"entrees":[]}""", "[]", "[]")
        assertTrue(vieux.communaute.mots.isEmpty() && vieux.communaute.nouveaux.isEmpty())
    }
}
