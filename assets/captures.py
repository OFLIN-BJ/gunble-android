"""Captures d'écran sur émulateur (lancé par .github/workflows/captures.yml) : python3 assets/captures.py DOSSIER"""
import re
import subprocess
import sys
import time
from pathlib import Path

DOSSIER = Path(sys.argv[1])
DOSSIER.mkdir(parents=True, exist_ok=True)
APP = "bj.gunble.app.test"


def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True, check=False).stdout


def sh(cmd):
    return adb("shell", cmd).decode("utf-8", "replace")


def photo(nom, attente=1.5):
    time.sleep(attente)
    (DOSSIER / f"{nom}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    print("photo", nom, flush=True)


def trouver(texte, dernier=False):
    for _ in range(4):
        sh("uiautomator dump /sdcard/ui.xml")
        xml = sh("cat /sdcard/ui.xml")
        noeuds = [n for n in re.findall(r"<node [^>]*>", xml) if f'text="{texte}"' in n or f'content-desc="{texte}"' in n]
        if noeuds:
            # dernier : le résultat de la liste plutôt que le champ de recherche qui contient le même texte
            noeud = noeuds[-1] if dernier else noeuds[0]
            x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', noeud).groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
        time.sleep(1)
    print("introuvable :", texte, flush=True)
    return None


def toucher(texte, dernier=False):
    p = trouver(texte, dernier)
    if p:
        sh(f"input tap {p[0]} {p[1]}")
        time.sleep(1.2)


def menu(nom):
    toucher("Ouvrir le menu")
    toucher(nom)


def parcours(p, clavier):
    sh(f"am force-stop {APP}")
    sh(f"pm clear {APP}")
    sh(f"am start -W -n {APP}/bj.gunble.app.MainActivity")
    trouver("Ouvrir le menu")
    photo(f"{p}-1-accueil", 8)
    toucher("Ouvrir le menu")
    photo(f"{p}-2-accueil-menu")
    sh("input keyevent 4")
    toucher("Rechercher un mot en gun, en français ou en anglais")
    if clavier:
        photo(f"{p}-3-clavier", 3)
    sh("input text ohu")
    photo(f"{p}-4-resultats-ohu", 2)
    sh("input keyevent 66")
    photo(f"{p}-5-resultats-ohu-sans-clavier", 2)
    toucher("Effacer")
    toucher("Rechercher un mot en gun, en français ou en anglais")
    sh("input text ma")
    sh("input keyevent 66")
    photo(f"{p}-6-resultats-ma", 2)
    toucher("Ouvrir le menu")
    photo(f"{p}-7-resultats-menu")
    sh("input keyevent 4")
    l, h = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
    for _ in range(8):
        sh(f"input swipe {l // 2} {int(h * .7)} {l // 2} {int(h * .2)} 120")
    photo(f"{p}-8-fin-de-liste", 2)
    for _ in range(8):
        sh(f"input swipe {l // 2} {int(h * .35)} {l // 2} {int(h * .85)} 120")
    # une définition, avec son bouton J'aime
    toucher("Effacer")
    toucher("Rechercher un mot en gun, en français ou en anglais")
    sh("input text matin")
    sh("input keyevent 66")
    time.sleep(1)
    # faire défiler un peu ferme le clavier (sa barre de suggestions contient aussi « matin »)
    sh(f"input swipe {l // 2} {int(h * .6)} {l // 2} {int(h * .55)} 200")
    time.sleep(1)
    toucher("matin", dernier=True)
    photo(f"{p}-9-definition", 2)
    # Revoir : autre définition ou exemple (on regarde la page sans rien envoyer)
    toucher("Revoir")
    photo(f"{p}-9-revoir")
    sh("input keyevent 4")
    time.sleep(1)
    toucher("Retour")
    toucher("Effacer")
    toucher("Rechercher un mot en gun, en français ou en anglais")
    sh("input text zzqahwe")
    sh("input keyevent 66")
    photo(f"{p}-9b-mot-absent", 2)
    toucher("Ajouter ce mot")
    photo(f"{p}-9c-nouveau-mot")
    toucher("gun")
    p2 = trouver("Son sens en français")
    if p2:
        sh(f"input tap {p2[0]} {p2[1] + 90}")
        time.sleep(1)
    sh("input text essai")
    photo(f"{p}-9c2-saisie")
    for _ in range(3):
        sh(f"input swipe {l // 2} {int(h * .5)} {l // 2} {int(h * .15)} 300")
    toucher("Proposer ce mot")
    toucher("Plus tard")      # l'émulateur ne partage rien avec la base
    photo(f"{p}-9d-mot-propose")
    toucher("zzqahwe", dernier=True)
    photo(f"{p}-9d2-page-proposition")
    toucher("Retour")
    toucher("Effacer")
    toucher("Rechercher un mot en gun, en français ou en anglais")
    sh("input text sea")
    sh("input keyevent 66")
    photo(f"{p}-9e-liste-courte", 2)
    # un mot de la Bible sans définition
    toucher("Effacer")
    toucher("Rechercher un mot en gun, en français ou en anglais")
    sh("input text domo")
    sh("input keyevent 66")
    photo(f"{p}-9f-sans-definition", 2)
    toucher("dɔmɔ", dernier=True)
    photo(f"{p}-9g-fiche-sans-definition")
    toucher("Proposer une définition")
    photo(f"{p}-9h-proposer-definition")
    toucher("Annuler")
    menu("Vérifier")
    photo(f"{p}-10-verifier")
    for _ in range(6):
        toucher("Juste")
    toucher("Corriger")
    sh(f"input swipe {l // 2} {int(h * .7)} {l // 2} {int(h * .3)} 300")
    photo(f"{p}-11-corriger", 2)
    menu("Questions")
    photo(f"{p}-12-questions")
    toucher("Dire en gun")
    photo(f"{p}-13-dire-en-gun")
    toucher("Je ne sais pas")
    menu("Réglages")
    photo(f"{p}-14-reglages")
    toucher("Profil")
    photo(f"{p}-15-profil")
    if p == "a":
        # une autre langue, reçue par le réseau : le bariba
        menu("Réglages")
        toucher("Bariba")
        photo(f"{p}-16-reglages-bariba", 12)
        toucher("Gunble, accueil")
        photo(f"{p}-17-accueil-bariba")
        toucher("Rechercher un mot en bariba, en français ou en anglais")
        sh("input text gbee")
        sh("input keyevent 66")
        photo(f"{p}-18-recherche-bariba", 2)
        toucher("gbee", dernier=True)
        photo(f"{p}-19-fiche-bariba")
        toucher("Retour")
        toucher("Effacer")
        toucher("Rechercher un mot en bariba, en français ou en anglais")
        sh("input text abraham")
        sh("input keyevent 66")
        photo(f"{p}-20-nom-propre-bariba", 2)
        toucher("Effacer")
        toucher("Ditammari")
        photo(f"{p}-21-accueil-ditammari", 12)
        toucher("Mina")
        photo(f"{p}-22-accueil-mina", 12)
        toucher("Rechercher un mot en mina, en français ou en anglais")
        sh("input text eau")
        sh("input keyevent 66")
        photo(f"{p}-23-recherche-mina", 2)


sh("settings put secure show_ime_with_hard_keyboard 1")
parcours("a", True)
sh("wm size 720x1280")
sh("wm density 320")
time.sleep(4)
parcours("b", False)
sh("wm size reset")
sh("wm density reset")
(DOSSIER / "journal.txt").write_text(sh("logcat -d -t 400 AndroidRuntime:E *:S"), encoding="utf-8")
