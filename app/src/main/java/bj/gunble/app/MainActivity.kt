package bj.gunble.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Etat(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("gunble", Context.MODE_PRIVATE)
    private val reception = Reception(app)
    private val depots = HashMap<String, Depot>()
    private fun depot(l: Langue) = depots.getOrPut(l.code + "/" + l.dossier) { Depot(getApplication(), l) }
    val carnet = Carnet(app)
    var dico by mutableStateOf<Dictionnaire?>(null)
        private set
    var message by mutableStateOf("")
        private set

    /** Le récepteur : langues, textes, annonces, boutons et pages décidés à distance (app.json). */
    var config by mutableStateOf(Config())
        private set
    var langue by mutableStateOf(LANGUE_GUN)
        private set

    /** Pendant qu'une autre langue arrive, et ce qui en est dit. */
    var chargement by mutableStateOf(false)
        private set
    var avisLangue by mutableStateOf("")
        private set
    var fermees by mutableStateOf(prefs.getStringSet("annonces_fermees", null)?.toSet() ?: emptySet())
        private set

    /** Augmente à chaque réponse : les écrans se redessinent. */
    var tour by mutableIntStateOf(0)
        private set

    init {
        viewModelScope.launch {
            config = withContext(Dispatchers.IO) { reception.charger() }
            // la langue choisie la dernière fois, si son dictionnaire est là ; sinon le gun
            val voulue = config.langue(prefs.getString("langue", GUN) ?: GUN)?.takeIf { it.prete && it.code != GUN }
            val autre = voulue?.let { l ->
                withContext(Dispatchers.IO) { runCatching { Recherche.regles = l.recherche; depot(l).charger() }.getOrNull() }?.let { l to it }
            }
            if (autre != null) choisir(autre.first, autre.second)
            else {
                val g = config.langue(GUN) ?: LANGUE_GUN
                choisir(g, withContext(Dispatchers.IO) { Recherche.regles = g.recherche; depot(g).charger()!! })
            }
            actualiser(silencieux = true)
            envoyer()
            recevoir()
        }
    }

    private fun choisir(l: Langue, d: Dictionnaire) {
        langue = l
        carnet.langue = l.code
        dico = d
        tour++
    }

    /** Nouveau app.json : nouvelles langues, annonces, pages… sans nouvel APK. */
    private fun recevoir() = viewModelScope.launch {
        val c = withContext(Dispatchers.IO) { runCatching { reception.mettreAJour(config.version) }.getOrNull() } ?: return@launch
        config = c
        // nom, accroche, clavier de la langue choisie ; ses règles de recherche attendent le prochain lancement
        c.langue(langue.code)?.takeIf { it.recherche == langue.recherche }?.let { langue = it }
    }

    fun changerLangue(code: String) {
        val l = config.langue(code) ?: return
        if (l.code == langue.code || chargement) return
        if (!l.prete) {
            avisLangue = "Le dictionnaire ${l.mot} arrive bientôt."
            return
        }
        chargement = true
        avisLangue = "Chargement du dictionnaire ${l.mot}…"
        val avant = Recherche.regles
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { Recherche.regles = l.recherche; depot(l).charger() ?: depot(l).mettreAJour("") }
            }
            val d = r.getOrNull()
            chargement = false
            if (d == null) {
                Recherche.regles = avant
                avisLangue = if (r.exceptionOrNull() is java.io.IOException)
                    "Il faut du réseau pour recevoir le dictionnaire ${l.mot} la première fois."
                else "Le dictionnaire ${l.mot} n'a pas pu être reçu en entier. Réessaie dans quelques minutes."
                return@launch
            }
            choisir(l, d)
            avisLangue = ""
            prefs.edit().putString("langue", l.code).apply()
            actualiser(silencieux = true)
        }
    }

    fun fermer(annonce: String) {
        fermees = fermees + annonce
        prefs.edit().putStringSet("annonces_fermees", fermees).apply()
    }

    fun actualiser(silencieux: Boolean = false) {
        val actuel = dico ?: return
        if (chargement) return
        val l = langue
        if (!silencieux) message = "Recherche d'une mise à jour…"
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { depot(l).mettreAJour(actuel.version) } }
            if (l.code != langue.code) return@launch     // on a changé de langue entre-temps
            r.getOrNull()?.let { dico = it }
            message = when {
                r.isFailure -> if (silencieux) "" else "Pas de mise à jour possible (réseau). Le dictionnaire reste utilisable."
                r.getOrNull() != null -> "Dictionnaire mis à jour."
                else -> if (silencieux) "" else "Le dictionnaire est à jour."
            }
        }
    }

    /** Première réponse sans accord : on demande, une fois, la permission de partager. */
    var demanderAccord by mutableStateOf(false)

    fun repondre(reponse: Reponse) {
        val r = reponse.copy(langue = langue.code)
        carnet.reponses[carnet.clef(r.bloc, r.cle, r.langue)] = r
        sauver()
        if (Serveur.actif && !carnet.accord && !carnet.accordDemande) demanderAccord = true
        envoyer()
    }

    fun annuler(r: Reponse) {
        val k = carnet.clef(r.bloc, r.cle, r.langue)
        carnet.reponses.remove(k)
        if (r.date <= carnet.envoyeJusqua) carnet.aRetirer.add(k)
        sauver()
        envoyer()
    }

    fun accepter(oui: Boolean) {
        carnet.accord = oui
        carnet.accordDemande = true
        demanderAccord = false
        sauver()
        envoyer()
    }

    private var envoi: Job? = null

    /** Envoi automatique, en silence : sans réseau, on réessaiera à la prochaine réponse ou au prochain lancement. */
    fun envoyer() {
        if (!Serveur.actif || envoi?.isActive == true) return
        envoi = viewModelScope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { Serveur.synchroniser(carnet) }.getOrDefault(0) }
            if (n > 0) tour++
        }
    }

    fun sauver() {
        carnet.enregistrer()
        tour++
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        setContent { Theme { Gunble() } }
    }
}

@Composable
fun Gunble() = BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.TopCenter) {
    // sur tablette ou en paysage, la maquette garde une largeur de téléphone
    val largeur = minOf(maxWidth, 520.dp)
    CompositionLocalProvider(LocalU provides largeur / LARGEUR_MAQUETTE) {
        Box(Modifier.width(largeur).fillMaxHeight()) { Ecran() }
    }
}

@Composable
fun Ecran(etat: Etat = viewModel()) {
    var page by rememberSaveable { mutableStateOf(Page.RECHERCHE) }
    var texte by rememberSaveable { mutableStateOf("") }
    var ouverte by rememberSaveable { mutableStateOf("") }
    var menu by rememberSaveable { mutableStateOf(false) }
    val liste = rememberLazyListState()
    val focus = LocalFocusManager.current

    fun aller(p: Page) {
        menu = false
        focus.clearFocus()
        page = p
    }

    val dico = etat.dico
    val ctx = LocalContext.current
    var recue by rememberSaveable { mutableStateOf("") }      // page décrite par app.json
    // « Nouveau mot » : mot de départ (sinon le texte cherché), langue choisie (gun, fr ou à choisir), sens, proposition améliorée
    var depart by rememberSaveable { mutableStateOf("") }
    var langue by rememberSaveable { mutableStateOf("") }
    var departSens by rememberSaveable { mutableStateOf("") }
    var ameliore by rememberSaveable { mutableStateOf("") }
    fun ajouter(mot: String = "", lg: String = "", sens: String = "", cle: String = "") {
        depart = mot; langue = lg; departSens = sens; ameliore = cle
        aller(Page.AJOUTER)
    }
    /** Ce que font les boutons reçus (app.json) : rien d'autre que cette liste. */
    fun agir(a: Action) {
        when (a.type) {
            "lien" -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.valeur))) }
            "page" -> { recue = a.valeur; aller(Page.RECUE) }
            "ecran" -> when (a.valeur) {
                "verifier" -> aller(Page.VERIFIER)
                "questions" -> aller(Page.QUESTIONS)
                "profil" -> aller(Page.PROFIL)
                "reglages" -> aller(Page.REGLAGES)
                "ajouter" -> ajouter()
                else -> { texte = ""; aller(Page.RECHERCHE) }
            }
            "chercher" -> { texte = a.valeur; aller(Page.RECHERCHE) }
            "mot" -> { ouverte = a.valeur; aller(Page.DEFINITION) }
            "partager" -> runCatching {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, a.valeur), null))
            }
            "langue" -> etat.changerLangue(a.valeur)
            "mettre_a_jour" -> etat.actualiser()
        }
    }
    val fiche = remember(ouverte, dico) { dico?.entrees?.find { it.id == ouverte } }
    val forme = remember(ouverte, dico) {
        if (ouverte.startsWith(PREFIXE_FORME)) dico?.formes?.find { it.mot == ouverte.removePrefix(PREFIXE_FORME) } else null
    }
    val vue = when {
        page == Page.DEFINITION && (fiche != null || forme != null || ouverte.startsWith(PREFIXE_PROP) || ouverte.startsWith(PREFIXE_EXPR)) -> "mot:$ouverte"
        page != Page.RECHERCHE && page != Page.DEFINITION -> page.name
        texte.isBlank() -> "accueil"
        else -> "resultats"
    }
    LaunchedEffect(texte) { liste.scrollToItem(0) }

    Crossfade(vue == "accueil", animationSpec = tween(260), label = "globe") { if (it) Globe() else Box(Modifier.fillMaxSize()) }
    CompositionLocalProvider(LocalLangue provides etat.langue) { Column(Modifier.fillMaxSize()) {
        Entete(
            page, texte, { texte = it },
            accueil = { texte = ""; aller(Page.RECHERCHE) },
            profil = { aller(Page.PROFIL) },
            retour = { aller(Page.RECHERCHE) },
        )
        Crossfade(vue, Modifier.weight(1f), animationSpec = tween(220), label = "page") { v ->
            if (dico != null) when (v) {
                "accueil" -> Accueil(etat, dico, ::agir) { aller(Page.VERIFIER) }
                "resultats" -> Resultats(etat, dico, texte, liste, { ouverte = it; aller(Page.DEFINITION) }) { ajouter() }
                Page.VERIFIER.name -> Verifier(etat, dico)
                Page.QUESTIONS.name -> Questions(etat, dico)
                Page.PROFIL.name -> Profil(etat, dico, ::agir)
                Page.REGLAGES.name -> Reglages(etat, dico, ::agir)
                Page.RECUE.name -> PageDistante(etat.config.pages[recue], dico, ::agir)
                Page.REVOIR.name -> fiche?.let { Revoir(etat, it) { aller(Page.DEFINITION) } }
                Page.AJOUTER.name -> Ajouter(etat, depart.ifEmpty { texte.trim() }, langue, departSens, ameliore) { aller(Page.RECHERCHE) }
                else -> {
                    val e = dico.entrees.find { "mot:${it.id}" == v }
                    val f = if (v.startsWith("mot:$PREFIXE_FORME")) dico.formes.find { "mot:$PREFIXE_FORME${it.mot}" == v } else null
                    val x = if (v.startsWith("mot:$PREFIXE_EXPR")) dico.expressions.find { "mot:$PREFIXE_EXPR${it.id}" == v } else null
                    when {
                        e != null -> Definition(e, etat, dico) { aller(Page.REVOIR) }
                        f != null -> SansDefinition(f) { ajouter(f.mot, "gun") }   // « gun » : la langue du dictionnaire
                        x != null -> FicheExpression(x)
                        v.startsWith("mot:$PREFIXE_PROP") -> Propositions(
                            etat, dico, v.removePrefix("mot:$PREFIXE_PROP"),
                            ameliorer = { ajouter(it.gun, "gun", it.fr, it.cle) },
                            autreSens = { ajouter(it, "gun") },
                        )
                    }
                }
            }
        }
    } }
    BackHandler(menu || page != Page.RECHERCHE || texte.isNotEmpty()) {
        when {
            menu -> menu = false
            page == Page.REVOIR -> aller(Page.DEFINITION)
            page != Page.RECHERCHE -> aller(Page.RECHERCHE)
            else -> texte = ""
        }
    }
    if (etat.demanderAccord) Accord(etat)
    Menu(page, menu, { menu = !menu; focus.clearFocus() }, ::aller, if (page == Page.RECUE) etat.config.pages[recue]?.titre ?: "" else page.titre)
}
