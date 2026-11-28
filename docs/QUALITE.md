# Morched — Exigences de qualité : légère, stable, sans fuite mémoire

Ce document complète la [spécification](SPECIFICATION.md) (§8). Ses règles s'appliquent à **chaque ligne de code**
et sont **vérifiées automatiquement** : une modification qui ne les respecte pas n'est pas fusionnée.

---

## 1. Objectifs chiffrés

| Domaine | Objectif | Comment c'est mesuré |
|---|---|---|
| **Taille** | Téléchargement ≤ 20 Mo (App Bundle, par architecture) ; ≤ 60 Mo installée hors cartes hors ligne | Vérification de taille en CI, échec si +5 % |
| **Démarrage** | Démarrage à froid ≤ 1,5 s ; carte visible ≤ 2 s | Macrobenchmark sur téléphone de milieu de gamme |
| **Fluidité** | ≥ 95 % des images affichées en moins de 16 ms pendant le guidage | Macrobenchmark `FrameTimingMetric` |
| **Mémoire** | ≤ 200 Mo (PSS) en guidage ; **aucune croissance > 10 % après 2 h de guidage** | Test d'endurance + `dumpsys meminfo` |
| **Fuites** | **0 fuite** détectée | LeakCanary (développement et tests instrumentés) |
| **Stabilité** | ≥ 99,9 % des sessions sans crash ; **0 ANR** (blocage de l'interface) | Journal de crash local + StrictMode |
| **Batterie** | ≤ 8 %/h en guidage écran allumé ; ≈ 0 % en arrière-plan sans guidage | Battery Historian |
| **Réseau** | ≤ 5 Mo/h en guidage ; aucune requête en arrière-plan sans guidage | Network Inspector |

---

## 2. Rester léger

1. **Peu de dépendances.** Chaque nouvelle bibliothèque doit être justifiée (taille ajoutée, alternative native). Pas de bibliothèque « couteau suisse » pour une seule fonction.
2. **R8 activé** (réduction et optimisation du code) en version publiée, ressources inutilisées supprimées (`shrinkResources`).
3. **Android App Bundle** : le Play Store n'envoie que le code natif de l'architecture du téléphone (MapLibre représente l'essentiel du poids).
4. **Images en vectoriel** (VectorDrawable) ; photos éventuelles en WebP.
5. **Fonctionnalités rares en modules à la demande** (Play Feature Delivery) : scanner d'adresse (M7), carnet de trajets (N3).
6. **Langues** : seules FR, AR, EN sont embarquées (`resourceConfigurations`).
7. **Baseline Profile** fourni avec l'appli pour un démarrage et un défilement plus rapides.

---

## 3. Ne pas planter

### 3.1 Règles de code
- **Kotlin strict** : pas d'opérateur `!!`, pas de `lateinit` sur des données pouvant manquer. Les absences sont modélisées (`null`, types scellés).
- **Toute erreur attendue est un état, pas une exception** : chaque appel réseau, base ou capteur renvoie un `Result` (succès / erreur typée) que l'écran sait afficher (« Pas de réseau — Réessayer »).
- **Les données externes ne sont jamais fiables** : réponses d'API, texte partagé (M2), agenda (M4), presse-papiers (M6) sont validés avant usage ; une donnée invalide est ignorée, jamais fatale.
- **Permissions vérifiées à chaque usage** (l'utilisateur peut les retirer à tout moment), avec un repli prévu pour chaque refus.
- **Le guidage ne s'arrête jamais à cause d'une fonction secondaire** : une erreur dans les lieux sur la route, le parking ou le trafic désactive cette fonction et laisse le guidage continuer.
- **Délais et reprises** : chaque requête a un délai maximal (10 s), avec nouvel essai progressif ; l'itinéraire en cours est gardé en mémoire et sur disque.
- **Mort du processus** : Android peut tuer l'appli à tout moment. L'état utile (destination, itinéraire, étape) est sauvegardé (`SavedStateHandle` + Room) et le guidage reprend au redémarrage.

### 3.2 Pas de blocage de l'interface (ANR)
- **Rien de lent sur le fil principal** : réseau, base de données, lecture de fichiers, calculs géographiques sur `Dispatchers.IO` / `Dispatchers.Default`.
- **StrictMode** activé en développement : un accès réseau sur le fil principal fait planter volontairement la version de développement ; les lectures / écritures disque sur le fil principal sont signalées dans les journaux (certaines bibliothèques, comme MapLibre, en font au démarrage).

### 3.3 Mises à jour Android
- `targetSdk` toujours à la dernière version exigée par Google ; tests sur la version minimale (API 26) et la plus récente.

---

## 4. Pas de fuite mémoire

### 4.1 Règles de code
| Règle | Pourquoi |
|---|---|
| Jamais de `Activity`, `View`, `Fragment` ou `Context` d'écran stocké dans un objet qui vit plus longtemps (singleton, `ViewModel`, `companion object`) | Cause n° 1 des fuites Android |
| Si un contexte est nécessaire hors écran : uniquement `applicationContext`, injecté par Hilt | Il vit aussi longtemps que l'appli, sans fuite |
| Jamais de `GlobalScope` ; coroutines lancées dans `viewModelScope`, `lifecycleScope` ou une portée de service annulée à l'arrêt | Une coroutine oubliée garde tout ce qu'elle référence |
| Flux collectés avec `collectAsStateWithLifecycle()` / `repeatOnLifecycle` | Arrête la collecte quand l'écran n'est plus visible |
| Chaque abonnement a son désabonnement au même endroit : GPS (`removeLocationUpdates`), capteurs (`unregisterListener`), récepteurs, Bluetooth, callbacks réseau | Les écouteurs système retiennent l'objet qui les a enregistrés |
| La carte MapLibre suit le cycle de vie de l'écran (`onStart/onStop/onDestroy` relayés), dans un seul composant réutilisable | La carte native consomme beaucoup de mémoire si elle n'est pas libérée |
| Pas de cache sans limite : caches de tuiles, d'icônes et de résultats avec taille maximale (`LruCache`) | Un cache illimité est une fuite lente |
| Le service de guidage s'arrête (`stopSelf`) et libère tout à la fin du trajet | Évite un service fantôme qui garde GPS et mémoire |
| Compose : pas d'objets lourds recréés à chaque recomposition (`remember`), paramètres stables | Fluidité et moins de pression sur la mémoire |

### 4.2 Détection
- **LeakCanary** dans la version de développement : signale toute fuite dès qu'elle apparaît.
- **Tests instrumentés LeakCanary** (`leakcanary-android-instrumentation`) : chaque test échoue si une fuite est détectée.
- **Test d'endurance** avant chaque version : 2 h de guidage simulé (trajet GPX rejoué), relevé mémoire toutes les 5 min ; la courbe doit rester plate.

---

## 5. Bien fait : architecture et lisibilité

- **Architecture en couches** (ui / domain / data, voir SPECIFICATION §7.2) : les écrans ne connaissent pas les API, les API ne connaissent pas les écrans.
- **Un état unique par écran** (`StateFlow` d'une `data class` immuable) : l'écran ne fait qu'afficher cet état, ce qui supprime les incohérences.
- **Modules Gradle séparés** (`:core`, `:feature:search`, `:feature:navigation`, `:feature:places`…) : compilation plus rapide, dépendances maîtrisées.
- **Interfaces pour les services externes** (`RoutingRepository`, `PlacesRepository`…) : on change de fournisseur sans toucher au reste.
- **Noms en anglais dans le code**, textes de l'interface uniquement dans les fichiers de ressources (traductions FR / AR / EN).

---

## 6. Vérifications automatiques (CI GitHub Actions)

À chaque modification :

| Étape | Outil | Échec si… |
|---|---|---|
| Style | ktlint | code mal formaté |
| Analyse statique | Detekt + Android Lint (avertissements = erreurs) | `!!`, `GlobalScope`, contexte statique, fuite potentielle signalée par Lint |
| Tests unitaires | JUnit + Turbine (flux) | un test échoue ; couverture < 80 % sur `domain` et `navigation` |
| Tests d'interface | Compose UI Test sur émulateur | un parcours principal échoue (rechercher, partir, signaler, parking) |
| Fuites | LeakCanary instrumenté | une fuite détectée |
| Taille | comparaison de l'App Bundle | +5 % sans justification |

Avant chaque version : Macrobenchmark (démarrage, fluidité), test d'endurance 2 h, test sur un téléphone d'entrée de gamme (3 Go de RAM).

---

## 7. Suivi des crashs (usage personnel)

- Pas de service tiers au départ : les crashs sont enregistrés **sur le téléphone** (fichier journal) et consultables dans Paramètres → « À propos » → « Journal des erreurs », avec bouton « Partager ».
- Plus tard, si l'appli est publiée : Firebase Crashlytics ou Sentry, avec consentement.
