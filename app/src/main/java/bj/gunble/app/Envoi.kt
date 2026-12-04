package bj.gunble.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Envoi automatique des réponses vers la base OFLIN (Supabase), dès qu'il y a du réseau.
 *
 * L'application n'utilise que la clé publique de Supabase : elle ne peut qu'appeler les fonctions `envoyer` et `retirer`
 * (voir supabase/schema.sql dans le dépôt gunble). Lire la base ou la modifier autrement est refusé.
 * Sans adresse configurée à la compilation, l'envoi reste manuel (partage d'un fichier).
 */
object Serveur {
    val actif get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_CLE.isNotBlank()

    /** Envoie ce qui ne l'a pas encore été. Renvoie le nombre de réponses parties. Lève une exception sans réseau. */
    fun synchroniser(c: Carnet): Int {
        if (!actif || !c.accord) return 0
        for (k in c.aRetirer.toList()) {
            val (bloc, cle) = k.split("|", limit = 2)
            appeler("retirer", JSONObject().put("p_appareil", c.appareil).put("p_bloc", bloc).put("p_cle", cle))
            c.aRetirer.remove(k)
            c.enregistrer()
        }
        var total = 0
        while (true) {
            val lot = c.reponses.values.filter { it.date > c.envoyeJusqua }.sortedBy { it.date }.take(400)
            if (lot.isEmpty()) return total
            val a = JSONArray()
            for (r in lot) a.put(
                JSONObject().put("bloc", r.bloc).put("cle", r.cleEnvoyee).put("mot", r.mot).put("verdict", r.verdict).put("sens", r.sens)
                    .put("gun", r.gun).put("exemple", r.exemple).put("note", r.note).put("date", r.date)
            )
            appeler(
                "envoyer",
                JSONObject().put("p_appareil", c.appareil).put("p_pseudo", c.nom.trim()).put("p_region", c.region.trim())
                    .put("p_accord", true).put("p_version", BuildConfig.VERSION_NAME).put("p_reponses", a),
            )
            c.envoyeJusqua = lot.last().date
            c.dernierEnvoi = maintenant()
            c.enregistrer()
            total += lot.size
        }
    }

    private fun appeler(fonction: String, corps: JSONObject) {
        val c = URL("${BuildConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/rpc/$fonction").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("apikey", BuildConfig.SUPABASE_CLE)
        // ancienne clé « anon » (un JWT) : Supabase la veut aussi ici ; la nouvelle clé publiable n'en a pas besoin
        if (BuildConfig.SUPABASE_CLE.startsWith("eyJ")) c.setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_CLE}")
        try {
            c.outputStream.use { it.write(corps.toString().toByteArray(Charsets.UTF_8)) }
            check(c.responseCode in 200..299) { "Réponse ${c.responseCode}" }
        } finally {
            c.disconnect()
        }
    }
}
