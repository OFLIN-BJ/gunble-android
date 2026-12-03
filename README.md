# Gunble pour Android

Dictionnaire gun – français **hors ligne**, et outil de contribution pour les locuteurs.
Projet de **Jules TODJINOU**. Données : [gunble](https://github.com/OFLIN-BJ/gunble).

- **Chercher** en gun ou en français, sans avoir à taper les tons.
- **Vérifier** les mots proposés : juste, faux, corriger.
- **Questions** : expliquer un mot gun, ou dire un mot français en gun.
- **Moi** : nom ou pseudonyme, région, envoi des réponses (WhatsApp, e-mail…). Rien ne part sans l'utilisateur.

## Données

`app/src/main/assets/v1/` contient une copie de l'API (`dist/v1` de gunble). L'application se met à jour depuis le CDN
jsDelivr et vérifie chaque fichier (sha256) avant de le remplacer.

## Compiler

GitHub Actions (`.github/workflows/apk.yml`) :

- **chaque envoi sur `main`** : tests et APK de test (`gunble-test`, onglet Actions). Il s'installe à côté de la vraie
  application ; sa signature change à chaque fois, il faut désinstaller l'ancien test avant d'installer le nouveau ;
- **chaque étiquette `v…`** (ex : `v0.1.0`) : APK **signé**, publié dans les Releases. Il faut les secrets
  `ANDROID_KEYSTORE_BASE64` et `ANDROID_KEYSTORE_PASSWORD`.

L'adresse des données suit le propriétaire du dépôt (`<propriétaire>/gunble`). En local : JDK 17, SDK Android 35,
Gradle 8.10.2, puis `gradle assembleDebug`.

## Intégrer un envoi

Dans le dépôt gunble : `python scripts/avis.py --app gunble-contributions.txt`, puis `data/avis/decisions.yaml` et régénération.

## Licence

Code : MIT. Données : CC BY-SA 4.0 (Gunble et contributeurs, ECC-Cantiques, Wiktionnaire, Wikipédia en gun).
