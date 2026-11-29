<p align="center"><img src="branding/play-store-icon-512.png" width="128" alt="Icône Masar"></p>

# Masar

Application Android de navigation GPS (France et Tunisie) : itinéraires, guidage vocal, limitations de
vitesse, péages, parkings, lieux sur la route, mosquées et horaires de prière, navigation dans les tunnels.

[![CI](https://github.com/b-badis/Masar/actions/workflows/ci.yml/badge.svg)](https://github.com/b-badis/Masar/actions/workflows/ci.yml)

## Documentation
- [Spécification](docs/SPECIFICATION.md) : vision, ergonomie, parcours, écrans, architecture, cadre légal, feuille de route.
- [Fonctionnalités](docs/FEATURES.md) : catalogue priorisé avec critères d'acceptation.
- [Qualité](docs/QUALITE.md) : légèreté, stabilité, absence de fuite mémoire, vérifications automatiques.

## État d'avancement

| Fonctionnalité (voir [FEATURES.md](docs/FEATURES.md)) | État |
|---|---|
| A1 Carte centrée sur ma position, « Recentrer » | ✅ |
| A2 / M1 Recherche multi-sources : adresses (BAN), entreprises (api.gouv.fr), lieux OSM (Photon) | ✅ |
| A4 / A5 Maison / Travail (appui long pour changer), historique | ✅ |
| A6 Catégories rapides (station, parking, pharmacie, mosquée…) | ✅ |
| B1 / B2 / B3 Itinéraires, 3 alternatives, éviter péages / autoroutes / ferries, départ auto | ✅ |
| C1 / C2 / C3 / C6 Guidage, annonces vocales, recalcul, arrière-plan | ✅ |
| D1 / D2 Limitation de vitesse et alerte (tolérance réglable) ; affichage : toujours / près de la limite ou si elle change / jamais | ✅ |
| C5 Carte de nuit automatique (coucher → lever du soleil, tunnels) ou forcée | ✅ |
| G1 Zones de danger (zones de 300 m à 4 km selon la route, conformes à la loi française ; rien n'indique ce qu'elles contiennent) | ✅ |
| H1 Tunnels : position estimée (filtre de Kalman 1D), positions GPS imprécises ignorées, balises Bluetooth (Eddystone-UID dont Waze, iBeacon) apprises automatiquement et mémorisées sur le téléphone, puis utilisées pour recaler la position | ✅ |
| C4 Voies : nombre de voies, voies conseillées (flèches) à l'approche des manœuvres, annonce vocale « Prenez les 2 voies de droite » | ✅ |
| C1 Bandeau : action en clair, rue, jauge d'approche, « Puis… » ; zoom automatique ; tracé restant uniquement | ✅ |
| F1–F4 Notes de route personnelles : signaler en 2 taps, « Annuler », alerte à l'approche, « Toujours là ? » | ✅ |
| H1 Tunnels : position estimée le long du trajet quand le GPS est perdu | ✅ |
| J1 / J3 Réglages, export et effacement des données, journal des erreurs | ✅ |
| J4 Partage de l'heure d'arrivée (toucher l'heure pendant le guidage) | ✅ |
| M2 « Partager vers Masar » (Doctolib, SMS, e-mail…) | ✅ |
| M3 « Ouvrir avec Masar » (liens geo:, Google Maps, OpenStreetMap) | ✅ |
| M4 Prochain rendez-vous de l'agenda (facultatif) | ✅ |
| M5 Adresse d'un contact (sans permission Contacts) | ✅ |
| M6 Adresse copiée détectée | ✅ |
| N1 Voiture garée mémorisée, retour à pied | ✅ |
| O1 Parkings près de la destination : Recommandé / Le plus proche / Le moins cher | ✅ |
| O2 / O3 Lieux sur la route (détour, ouvert à mon passage, ajout comme étape) et autour de moi | ✅ |
| O4 Urgences : guidage immédiat vers l'hôpital avec urgences le plus proche | ✅ |
| O5 Mosquées, horaires de prière hors ligne (UOIF / Tunisie / LIM, Asr standard / hanafite), qibla, « Mosquée avant Asr » | ✅ |
| L1 Données hors ligne par région (Île-de-France, Tunisie) : parkings, stations, grandes surfaces, boulangeries, pharmacies, hôpitaux, mosquées, points des zones de danger (jamais affichés), mises à jour chaque semaine ; recherches instantanées sans réseau, calques sur la carte | ✅ |
| O1 Stationnement en rue : zone et tarif indicatif à destination, zone voisine moins chère (Paris) | ✅ |
| N4 Prix des carburants par station (flux officiel prix-carburants, France) : mon carburant en premier, date de mise à jour, tri « Le moins cher » | ✅ |
| O1 Tarifs des parkings (1 h, 2 h, 24 h) : base nationale des lieux de stationnement et parkings de la Ville de Paris, dans les données hors ligne | ✅ |
| O5 Mosquées : prochaine prière à chaque mosquée — horaires saisis (heure fixe ou « +10 » après l'adhan, Joumoua) ou calculés ; lien vers son site quand OpenStreetMap le connaît | ✅ |
| E1 Péage estimé (longueur à péage × tarif moyen : ~0,13 €/km en France, ~0,025 DT/km en Tunisie) | ✅ estimation |
| K1 Android Auto : accueil (Maison, Travail, récents), guidage avec les modèles officiels (manœuvre, distance, arrivée), tracé dessiné sur l'écran de la voiture | ✅ (mode développeur Android Auto) |
| L1 Fond de carte hors ligne (Île-de-France, Tunisie) : la carte elle-même sans réseau, utilisée automatiquement dans la région | ✅ |
| N3 Carnet de trajets : totaux du mois, derniers trajets (Réglages) | ✅ |
| L3 Widget d'écran d'accueil « Maison · Travail » avec le temps de trajet | ✅ |
| O2 Station la moins chère sur le trajet (prix du jour et détour) | ✅ |
| O5 Rappel de prière en route : mosquée devant, atteignable avant l'heure, ajoutée comme étape en un toucher | ✅ |
| I1–I3 Circulation sur le trajet : accidents, bouchons, travaux, fermetures — TomTom (clé gratuite, trafic en direct, France et Tunisie) sinon Bison Futé (réseau national) et chantiers de la Ville de Paris ; résumé dans l'aperçu, bandeau et annonce vocale à 2 km puis 400 m, heure d'arrivée corrigée des bouchons | ✅ |
| M7 scan d'adresse | ⏳ à venir |

Services utilisés, tous gratuits et sans clé : carte OpenFreeMap, itinéraires Valhalla (FOSSGIS),
recherche BAN / Recherche d'entreprises / Photon, lieux Overpass (OpenStreetMap), circulation Bison Futé et
Open Data Paris. Facultatif : TomTom Traffic (clé gratuite saisie dans Réglages, gardée sur le téléphone).

Données hors ligne : fabriquées chaque semaine dans le dépôt public
[`masar-data`](https://github.com/b-badis/masar-data) (outils et tâche automatique), publiées dans sa release `data`.

## Compiler en local
Prérequis : JDK 17 ou plus, Android SDK (platform 36).

```bash
./gradlew assembleDebug                 # APK de debug dans app/build/outputs/apk/debug/
./gradlew ktlintCheck detekt lintDebug  # vérifications de qualité
./gradlew testDebugUnitTest             # tests unitaires
./gradlew connectedDebugAndroidTest     # tests sur téléphone / émulateur branché (avec détection de fuites)
./gradlew ktlintFormat                  # corriger automatiquement le style
./gradlew testDebugUnitTest -Pmasar.screenshots=true --tests '*ScreenshotsTest*'  # captures des écrans (app/build/screenshots/)
```

## Pipeline GitHub Actions
| Workflow | Déclenchement | Contenu |
|---|---|---|
| [`ci.yml`](.github/workflows/ci.yml) | Chaque push et pull request | ktlint, Detekt, Android Lint (avertissements = erreurs), tests unitaires → compilation debug + release, contrôle de la taille de l'APK (≤ 20 Mo) → tests d'interface sur émulateur avec LeakCanary (échec en cas de fuite mémoire) |
| [`release.yml`](.github/workflows/release.yml) | Tag `v*` (ex. `v0.1.0`) | Vérifications, APK signés par architecture + App Bundle, publication dans GitHub Releases |
| [`dependabot.yml`](.github/dependabot.yml) | Chaque semaine | Mises à jour des dépendances Gradle et des actions GitHub |

**Télécharger l'application** : page [Releases → « Version de test »](https://github.com/b-badis/Masar/releases/tag/dev),
fichier `Masar-telephone-arm64.apk`. Elle est mise à jour automatiquement à chaque modification validée par la CI.

### Publier une version
```bash
git tag v0.1.0
git push origin v0.1.0
```
L'APK à installer sur le téléphone est `app-arm64-v8a-release.apk` (la quasi-totalité des téléphones récents).

### Signature
La clé de signature des versions publiées n'est **jamais** dans le dépôt : la CI la lit dans des secrets GitHub.
Voir [docs/SIGNATURE.md](docs/SIGNATURE.md). Sans ces secrets, la CI construit et teste l'appli mais ne publie pas.

## Icône
Source : [`branding/icon-source.jpg`](branding/icon-source.jpg), image générée avec Gemini (Google) pour ce projet. Icône adaptative Android (avec version
monochrome pour les icônes à thème) dans `app/src/main/res/mipmap-*`, icône Play Store 512 px dans `branding/`.

## Sources de données
Masar n'a pas de serveur : le téléphone interroge directement des services publics et des données ouvertes.
Liste complète, licences et attributions : [docs/SOURCES.md](docs/SOURCES.md).
Cartes et lieux © contributeurs [OpenStreetMap](https://www.openstreetmap.org/copyright) (ODbL).

## Licence
Code sous licence [GNU GPL v3.0](LICENSE) : vous pouvez l'utiliser, l'étudier, le modifier et le redistribuer ;
toute version modifiée distribuée doit rester sous la même licence, avec son code source.
