<p align="center"><img src="branding/play-store-icon-512.png" width="128" alt="Icône Morched"></p>

# Morched

Application Android de navigation GPS (France et Tunisie) : itinéraires, guidage vocal, limitations de
vitesse, péages, parkings, lieux sur la route, mosquées et horaires de prière, navigation dans les tunnels.

[![CI](https://github.com/b-badis/Morched/actions/workflows/ci.yml/badge.svg)](https://github.com/b-badis/Morched/actions/workflows/ci.yml)

## Documentation
- [Spécification](docs/SPECIFICATION.md) : vision, ergonomie, parcours, écrans, architecture, cadre légal, feuille de route.
- [Fonctionnalités](docs/FEATURES.md) : catalogue priorisé avec critères d'acceptation.
- [Qualité](docs/QUALITE.md) : légèreté, stabilité, absence de fuite mémoire, vérifications automatiques.

## Compiler en local
Prérequis : JDK 17 ou plus, Android SDK (platform 36).

```bash
./gradlew assembleDebug                 # APK de debug dans app/build/outputs/apk/debug/
./gradlew ktlintCheck detekt lintDebug  # vérifications de qualité
./gradlew testDebugUnitTest             # tests unitaires
./gradlew connectedDebugAndroidTest     # tests sur téléphone / émulateur branché (avec détection de fuites)
./gradlew ktlintFormat                  # corriger automatiquement le style
```

## Pipeline GitHub Actions
| Workflow | Déclenchement | Contenu |
|---|---|---|
| [`ci.yml`](.github/workflows/ci.yml) | Chaque push et pull request | ktlint, Detekt, Android Lint (avertissements = erreurs), tests unitaires → compilation debug + release, contrôle de la taille de l'APK (≤ 20 Mo) → tests d'interface sur émulateur avec LeakCanary (échec en cas de fuite mémoire) |
| [`release.yml`](.github/workflows/release.yml) | Tag `v*` (ex. `v0.1.0`) | Vérifications, APK signés par architecture + App Bundle, publication dans GitHub Releases |
| [`dependabot.yml`](.github/dependabot.yml) | Chaque semaine | Mises à jour des dépendances Gradle et des actions GitHub |

L'APK de debug de chaque build est téléchargeable dans l'onglet **Actions** (artefact `morched-debug-apk`).

### Publier une version
```bash
git tag v0.1.0
git push origin v0.1.0
```
L'APK à installer sur le téléphone est `app-arm64-v8a-release.apk` (la quasi-totalité des téléphones récents).

### Signature (recommandé)
Sans clé, la version est signée avec une clé de debug : elle s'installe, mais les mises à jour devront
toujours venir du même poste de build. Pour une clé définitive :

```bash
keytool -genkeypair -v -keystore morched.jks -alias morched -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 morched.jks   # à copier dans le secret MORCHED_KEYSTORE_BASE64
```
Puis, dans **Settings → Secrets and variables → Actions** du dépôt : `MORCHED_KEYSTORE_BASE64`,
`MORCHED_KEYSTORE_PASSWORD`, `MORCHED_KEY_ALIAS` (`morched`), `MORCHED_KEY_PASSWORD`.
Conserver `morched.jks` en lieu sûr : il ne doit jamais être ajouté au dépôt.

## Icône
Source : [`branding/icon-source.jpg`](branding/icon-source.jpg). Icône adaptative Android (avec version
monochrome pour les icônes à thème) dans `app/src/main/res/mipmap-*`, icône Play Store 512 px dans `branding/`.
