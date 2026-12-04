package bj.gunble.app

import android.app.Application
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
    private val depot = Depot(app)
    val carnet = Carnet(app)
    var dico by mutableStateOf<Dictionnaire?>(null)
        private set
    var message by mutableStateOf("")
        private set

    /** Augmente à chaque réponse : les écrans se redessinent. */
    var tour by mutableIntStateOf(0)
        private set

    init {
        viewModelScope.launch {
            dico = withContext(Dispatchers.IO) { depot.charger() }
            actualiser(silencieux = true)
            envoyer()
        }
    }

    fun actualiser(silencieux: Boolean = false) {
        val actuel = dico ?: return
        if (!silencieux) message = "Recherche d'une mise à jour…"
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { depot.mettreAJour(actuel.version) } }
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

    fun repondre(r: Reponse) {
        carnet.reponses[carnet.clef(r.bloc, r.cle)] = r
        sauver()
        if (Serveur.actif && !carnet.accord && !carnet.accordDemande) demanderAccord = true
        envoyer()
    }

    fun annuler(r: Reponse) {
        val k = carnet.clef(r.bloc, r.cle)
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
    // « Nouveau mot » : mot de départ (sinon le texte cherché), langue choisie (gun, fr ou à choisir), sens, proposition améliorée
    var depart by rememberSaveable { mutableStateOf("") }
    var langue by rememberSaveable { mutableStateOf("") }
    var departSens by rememberSaveable { mutableStateOf("") }
    var ameliore by rememberSaveable { mutableStateOf("") }
    fun ajouter(mot: String = "", lg: String = "", sens: String = "", cle: String = "") {
        depart = mot; langue = lg; departSens = sens; ameliore = cle
        aller(Page.AJOUTER)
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
    Column(Modifier.fillMaxSize()) {
        Entete(
            page, texte, { texte = it },
            accueil = { texte = ""; aller(Page.RECHERCHE) },
            profil = { aller(Page.PROFIL) },
            retour = { aller(Page.RECHERCHE) },
        )
        Crossfade(vue, Modifier.weight(1f), animationSpec = tween(220), label = "page") { v ->
            if (dico != null) when (v) {
                "accueil" -> Accueil(dico) { aller(Page.VERIFIER) }
                "resultats" -> Resultats(etat, dico, texte, liste, { ouverte = it; aller(Page.DEFINITION) }) { ajouter() }
                Page.VERIFIER.name -> Verifier(etat, dico)
                Page.QUESTIONS.name -> Questions(etat, dico)
                Page.PROFIL.name -> Profil(etat, dico)
                Page.REGLAGES.name -> Reglages(etat, dico)
                Page.AJOUTER.name -> Ajouter(etat, depart.ifEmpty { texte.trim() }, langue, departSens, ameliore) { aller(Page.RECHERCHE) }
                else -> {
                    val e = dico.entrees.find { "mot:${it.id}" == v }
                    val f = if (v.startsWith("mot:$PREFIXE_FORME")) dico.formes.find { "mot:$PREFIXE_FORME${it.mot}" == v } else null
                    val x = if (v.startsWith("mot:$PREFIXE_EXPR")) dico.expressions.find { "mot:$PREFIXE_EXPR${it.id}" == v } else null
                    when {
                        e != null -> Definition(e, etat, dico)
                        f != null -> SansDefinition(f) { ajouter(f.mot, "gun") }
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
    }
    BackHandler(menu || page != Page.RECHERCHE || texte.isNotEmpty()) {
        when {
            menu -> menu = false
            page != Page.RECHERCHE -> aller(Page.RECHERCHE)
            else -> texte = ""
        }
    }
    if (etat.demanderAccord) Accord(etat)
    Menu(page, menu, { menu = !menu; focus.clearFocus() }, ::aller)
}
