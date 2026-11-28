# Morched — Spécification de l'application Android

> **Morched** (مرشد, « le guide ») est une application de navigation GPS communautaire pour Android.
> Elle aide le conducteur à aller d'un point A à un point B par le meilleur chemin, en l'avertissant des
> dangers, des travaux, des limitations de vitesse et des péages, y compris dans les tunnels.

| Élément | Valeur |
|---|---|
| Version du document | 0.1 (brouillon initial) |
| Date | 28 novembre 2026 |
| Plateforme cible | Android 8.0 (API 26) et plus, Android Auto |
| Langues | Français (par défaut), Arabe, Anglais |
| Statut | À valider |

Le détail de chaque fonctionnalité (identifiant, priorité, critères d'acceptation) se trouve dans
[FEATURES.md](FEATURES.md).

---

## 1. Vision et objectifs

### 1.1 Le problème
Les applications de navigation existantes sont puissantes mais chargées : trop de boutons, trop de
notifications, des menus profonds. Au volant, chaque seconde passée à regarder l'écran est dangereuse.

### 1.2 La promesse
**« Une main, un coup d'œil, un tap. »** Morched doit pouvoir être utilisée sans apprentissage :

- lancer un itinéraire en **2 taps maximum** depuis l'ouverture de l'application ;
- signaler un incident en **2 taps maximum** pendant la conduite ;
- comprendre l'écran de guidage en **moins de 2 secondes** de regard.

### 1.3 Objectifs mesurables (6 mois après lancement)

| Objectif | Indicateur | Cible |
|---|---|---|
| Prise en main immédiate | % d'utilisateurs qui lancent un 1er trajet lors de la 1re session | ≥ 80 % |
| Rapidité | Temps médian entre ouverture et départ du guidage | < 10 s |
| Fiabilité | Trajets terminés sans crash | ≥ 99,5 % |
| Communauté | % de trajets avec au moins un signalement confirmé/infirmé | ≥ 15 % |
| Satisfaction | Note Play Store | ≥ 4,5 |

---

## 2. Utilisateurs cibles (personas)

| Persona | Profil | Besoin principal | Ce qui le ferait fuir |
|---|---|---|---|
| **Sami, 34 ans, commercial** | 40 000 km/an, autoroutes, péages | Arriver à l'heure, connaître le coût des péages | Une estimation d'arrivée fausse |
| **Leïla, 27 ans, citadine** | Trajets courts, bouchons, stationnement | Éviter les bouchons, être prévenue des travaux | Une interface compliquée |
| **Mohamed, 61 ans, retraité** | Peu à l'aise avec la technologie, grands trajets en été | Une voix claire, de gros boutons, éviter les autoroutes | Des menus en anglais, du texte trop petit |
| **Inès, 42 ans, chauffeuse VTC** | 10 h/jour au volant, Android Auto | Fiabilité, batterie, signalements rapides | Les pertes de GPS dans les tunnels |

---

## 3. Principes d'ergonomie (règles non négociables)

Ces règles s'appliquent à **chaque écran** et servent de grille de relecture des maquettes.

1. **Le pouce d'abord.** Toutes les actions de conduite sont dans le tiers inférieur de l'écran.
2. **Grandes cibles.** Taille minimale de 56 dp pour les boutons de conduite (48 dp ailleurs).
3. **Un écran = une décision.** Pas plus d'une action principale par écran.
4. **Lisible d'un coup d'œil.** Prochaine manœuvre en ≥ 32 sp, contraste WCAG AA minimum, mode nuit automatique.
5. **La voix avant l'écran.** Toute information critique est aussi annoncée à la voix.
6. **Pas de saisie au volant.** Au-dessus de 10 km/h, la saisie au clavier est remplacée par la voix ou désactivée (le passager peut confirmer « Je suis passager »).
7. **Des réglages par défaut intelligents.** L'application fonctionne bien sans jamais ouvrir les paramètres.
8. **Annuler plutôt que confirmer.** Les actions se font immédiatement, avec un bandeau « Annuler » de 5 s, plutôt qu'une fenêtre de confirmation.
9. **Pas de surprise.** Un changement d'itinéraire est toujours annoncé, avec le temps gagné.
10. **Accessible.** Compatible TalkBack, tailles de police système, daltonisme (jamais d'information portée uniquement par la couleur).

---

## 4. Périmètre fonctionnel

Les fonctionnalités sont regroupées en 15 modules. Les priorités suivent la méthode MoSCoW :
**M** = indispensable au MVP, **S** = version 1.0, **C** = version 1.x, **W** = plus tard.

| Module | Contenu | Priorité |
|---|---|---|
| A. Accueil et recherche | Carte, recherche, favoris (Maison, Travail), historique | M |
| B. Itinéraire | Calcul, alternatives, options (péages, autoroutes, ferries) | M |
| C. Guidage | Instructions tour par tour, voix, voies, recalcul | M |
| D. Vitesse | Limitation affichée, alerte de dépassement | M |
| E. Péages | Coût estimé, comparaison avec/sans péage | S |
| F. Signalements communautaires | Accidents, travaux, dangers, police, bouchons | M (base) / S (complet) |
| G. Zones de danger | Alertes conformes à la loi française | S |
| H. Tunnels et perte GPS | Navigation à l'estime | S |
| I. Trafic temps réel | Couleurs de trafic, ETA dynamique, re-routage | S |
| J. Compte et réglages | Profil véhicule, voix, unités, confidentialité | M (local) / S (compte) |
| K. Android Auto | Projection sur l'écran de la voiture | S |
| L. Hors ligne | Cartes téléchargées par région | C |
| M. Saisie simplifiée | Partager vers Morched, liens d'adresse, agenda (Doctolib), contacts | M / S |
| N. Outils personnels | Voiture garée, lieux personnels, carnet de trajets, carburant | S / C |
| O. Lieux sur la route | Parkings (distance / prix), stations, grandes surfaces, boulangeries, pharmacies, hôpitaux, mosquées et horaires de prière | M / S |

Détails dans [FEATURES.md](FEATURES.md).

---

## 5. Parcours utilisateur principaux

### 5.1 Premier lancement (onboarding en 3 écrans maximum)
1. **Bienvenue** : une phrase, une illustration, bouton « Commencer ».
2. **Localisation** : explication courte (« Pour vous guider, Morched a besoin de votre position ») puis demande de permission système. Si refus : l'application reste utilisable en recherche, avec un bandeau d'explication.
3. **Maison et Travail** (facultatif, bouton « Plus tard » bien visible).

Pas de création de compte obligatoire. Le compte n'est proposé qu'au moment d'une action qui en a besoin (ex. : premier signalement confirmé, synchronisation).

### 5.2 Aller quelque part (parcours principal)
```
Ouverture ──► Carte centrée sur ma position
                │
                ├─ Tap « Maison » / « Travail » / suggestion ──► Aperçu itinéraire ──► « Partir »
                │                                                    (départ auto après 10 s)
                └─ Tap barre « Où allez-vous ? » ──► saisie ou micro ──► résultat ──► Aperçu ──► « Partir »
```
- **Cible : 2 taps** pour un favori, **3 taps + saisie** pour une nouvelle adresse.
- L'aperçu montre au maximum **3 itinéraires**, chacun avec : durée, distance, péage (€), une étiquette (« Le plus rapide », « Sans péage », « Le plus court »).

### 5.3 Signaler un incident pendant la conduite
```
Bouton « Signaler » (orange, bas à droite) ──► grille de 6 grandes icônes ──► tap ──► envoyé
                                                                          (bandeau « Annuler » 5 s)
```
- Commande vocale équivalente : « Ok Morched, signaler un accident ».
- La position et le sens de circulation sont enregistrés **au moment du premier tap**, pas au moment de l'envoi.

### 5.4 Confirmer un incident signalé par d'autres
À l'approche d'un signalement, une carte apparaît en bas : « Travaux signalés — Toujours là ? »
avec deux gros boutons **« Oui »** / **« Plus là »**. Elle disparaît seule après 8 s sans réponse.

### 5.5 Arrivée
Écran d'arrivée : « Vous êtes arrivé », heure d'arrivée, bouton « Trouver un parking » (C),
proposition d'enregistrer la destination en favori.

---

## 6. Écrans (inventaire)

| # | Écran | Éléments clés | Action principale |
|---|---|---|---|
| E1 | Carte d'accueil | Carte, barre de recherche, raccourcis Maison/Travail, bouton « recentrer » | Rechercher |
| E2 | Recherche | Champ + micro, historique, catégories (essence, parking, recharge) | Choisir une destination |
| E3 | Aperçu d'itinéraire | 1 à 3 tracés, cartes de comparaison, bouton Options | Partir |
| E4 | Options d'itinéraire | Interrupteurs : éviter péages / autoroutes / ferries / routes non goudronnées | Appliquer |
| E5 | Guidage | Bandeau manœuvre, voies, vitesse limite + vitesse actuelle, ETA, boutons Signaler / Son / Menu | Conduire |
| E6 | Signalement | Grille de 6 catégories, sous-catégories facultatives | Envoyer |
| E7 | Alerte en route | Carte d'alerte avec Oui / Plus là | Confirmer |
| E8 | Arrivée | Résumé, favoris | Terminer |
| E9 | Paramètres | Véhicule, voix, affichage, alertes, confidentialité, cartes hors ligne | — |
| E10 | Profil | Points, signalements, statistiques de conduite | — |

### 6.1 Disposition de l'écran de guidage (E5)
```
┌───────────────────────────────────┐
│  ↱  300 m   Rue de la République   │  ← manœuvre (fond foncé, 32 sp)
│  [↑][↑][↱]  voies conseillées       │
├───────────────────────────────────┤
│                                   │
│              CARTE                │
│            (3D, orientée)         │
│                                   │
│ ┌────┐                            │
│ │ 50 │ ← limitation   ┌────────┐  │
│ └────┘   47 km/h      │Signaler│  │  ← bouton orange 64 dp
├───────────────────────────────────┤
│  14:32  ·  12 min  ·  8,4 km   [≡] │  ← ETA, tap = détails / arrêter
└───────────────────────────────────┘
```
- La vitesse actuelle passe en **rouge** et le panneau clignote si la limite est dépassée de plus de 5 km/h (seuil réglable).
- En mode paysage, le bandeau de manœuvre passe à gauche et la carte occupe les deux tiers droits.

---

## 7. Architecture technique

### 7.1 Choix technologiques

| Couche | Choix | Justification |
|---|---|---|
| Langage | **Kotlin** | Standard Android, coroutines |
| Interface | **Jetpack Compose** + Material 3 | Rapide à itérer, thèmes clair/sombre natifs |
| Carte | **MapLibre Native Android** (tuiles vectorielles OSM) | Open source, sans coût par chargement |
| Calcul d'itinéraire | **Valhalla** auto-hébergé (option : GraphHopper) | Coûts dynamiques, évitement péages/autoroutes, map-matching intégré |
| Recherche d'adresses | **Photon** ou **Pelias** (données OSM + BAN) | Géocodage open source, adresses françaises précises |
| Limitations de vitesse | OSM `maxspeed`, enrichi plus tard par HERE/TomTom | Démarrage gratuit |
| Coût des péages | API **TollGuru** (V1), puis tables tarifaires internes | Prix par classe de véhicule |
| Voix | Android **TextToSpeech** + reconnaissance vocale Android | Gratuit, hors ligne possible |
| Position | **Fused Location Provider** + capteurs (accéléromètre, gyroscope) | Base du mode tunnel |
| Injection de dépendances | **Hilt** | Standard |
| Base locale | **Room** | Favoris, historique, cache des signalements |
| Réseau | **Retrofit** + OkHttp, **WebSocket** pour le temps réel | — |
| Android Auto | **Car App Library** (modèle Navigation) | Obligatoire pour les applis de navigation |

### 7.2 Architecture de l'application (Clean Architecture + MVVM)
```
app/
 ├─ ui/            Écrans Compose, ViewModels (état unique par écran, StateFlow)
 ├─ domain/        Cas d'usage : CalculerItinéraire, Signaler, SuivreTrajet…
 ├─ data/          Dépôts : Routage, Recherche, Signalements, Préférences
 │   ├─ remote/    API Valhalla, API Morched, WebSocket
 │   └─ local/     Room, DataStore
 ├─ navigation/    Moteur de guidage : suivi sur l'itinéraire, recalcul, annonces
 ├─ positioning/   Fusion GPS + capteurs, filtre de Kalman, mode tunnel
 └─ auto/          Écrans Android Auto
```
Le guidage tourne dans un **service de premier plan** (`ForegroundService` de type `location`)
avec une notification persistante, pour continuer écran éteint ou application en arrière-plan.

### 7.3 Serveur : architecture minimale (application gratuite, France + Tunisie)
L'application étant gratuite, on limite au maximum les serveurs à gérer et les coûts.

| Brique | Serveur nécessaire ? | Solution retenue |
|---|---|---|
| Signalements, comptes, favoris synchronisés | **Oui** (données partagées entre utilisateurs) | **Supabase** : PostgreSQL + PostGIS, authentification et temps réel inclus, offre gratuite au départ |
| Calcul d'itinéraire | Oui, ou sur le téléphone | **Valhalla** sur un petit serveur loué (données OSM France + Tunisie, mise à jour hebdomadaire) |
| Tuiles de carte | Non (service externe) | **OpenFreeMap** (gratuit, sans clé), ou fichier PMTiles sur un stockage CDN |
| Recherche d'adresses | Oui, ou service externe | **Photon** sur le même serveur que Valhalla |
| Coût des péages | Non | Tables tarifaires intégrées à l'application (réseaux français et Tunisie Autoroutes), mises à jour par Supabase |
| Voix, position, mode tunnel | Non | Sur le téléphone |

**Phase actuelle : usage personnel, sans aucun serveur.**
- Itinéraires (évitement péages / autoroutes / ferries, alternatives, instructions vocales en français, limitations de vitesse) : serveur public **Valhalla** de l'association FOSSGIS (`valhalla1.openstreetmap.de`), **sans clé**, usage raisonnable. Remplaçable par un serveur Valhalla auto-hébergé en changeant une URL.
- Recherche : **Base Adresse Nationale** (Géoplateforme IGN), **API Recherche d'entreprises** (api.gouv.fr) et **Photon** (OpenStreetMap, France + Tunisie), interrogées en parallèle, **sans clé**.
- Carte : **OpenFreeMap**.
- Signalements, favoris, historique : stockés **sur le téléphone** (Room).
- Le code passe par des interfaces (`RoutingRepository`, `ReportRepository`…) pour pouvoir brancher plus tard Valhalla ou Supabase sans toucher à l'interface.

Évolution prévue : si le nombre d'utilisateurs augmente, passage de Supabase gratuit à l'offre payante,
puis éventuellement à une API maison (Ktor) avec Redis pour la diffusion par zone géographique.

### 7.4 Modèle de données principal (signalement)
| Champ | Type | Description |
|---|---|---|
| `id` | UUID | — |
| `type` | énum | ACCIDENT, TRAVAUX, DANGER, POLICE, BOUCHON, ROUTE_FERMÉE |
| `sous_type` | énum, facultatif | ex. DANGER → objet sur la route, véhicule arrêté, nid-de-poule |
| `position` | geography(Point) | Position au moment du premier tap |
| `cap` | degrés | Sens de circulation concerné |
| `créé_le` / `expire_le` | horodatage | Durée de vie selon le type (ex. police : 1 h, travaux : 7 j) |
| `confirmations` / `infirmations` | entier | Le signalement expire après 2 « Plus là » consécutifs |
| `auteur` | id anonyme | Jamais exposé aux autres utilisateurs |

### 7.5 Mode tunnel (détail)
1. Le module de positionnement détecte la perte de signal (précision > 50 m ou aucune position depuis 3 s) **et** la présence d'un tunnel sur l'itinéraire (attribut OSM `tunnel=yes`).
2. Il bascule en **navigation à l'estime** : dernière vitesse et dernier cap connus, mis à jour par l'accéléromètre et le gyroscope, combinés par un filtre de Kalman.
3. Le point est **contraint sur la route du tunnel** (map-matching) et avance à la vitesse estimée.
4. Les instructions de sortie de tunnel restent annoncées à l'heure prévue.
5. Au retour du GPS, la position se recale en douceur (pas de saut visuel).
6. Une icône discrète « Position estimée » s'affiche pendant toute la durée.

---

## 8. Exigences non fonctionnelles

| Domaine | Exigence |
|---|---|
| Performance | Démarrage à froid ≤ 1,5 s ; calcul d'itinéraire < 2 s pour 500 km ; carte à 60 i/s en guidage |
| Batterie | ≤ 8 % de batterie par heure de guidage écran allumé (téléphone de milieu de gamme) |
| Données mobiles | ≤ 5 Mo par heure de guidage (hors téléchargement de cartes) |
| Fiabilité | Le guidage continue si le réseau est coupé (itinéraire déjà calculé gardé en mémoire) |
| Compatibilité | Android 8.0+, écrans de 5" à 7", tablettes en paysage |
| Accessibilité | TalkBack, police système jusqu'à 200 %, contrastes WCAG AA |
| Internationalisation | Toutes les chaînes traduites ; arabe en écriture de droite à gauche (RTL) |
| Sécurité | HTTPS partout, jetons d'authentification chiffrés (EncryptedSharedPreferences / Keystore) |
| Légèreté, stabilité, mémoire | Téléchargement ≤ 20 Mo, ≥ 99,9 % de sessions sans crash, 0 ANR, 0 fuite mémoire, mémoire stable après 2 h de guidage. Règles et vérifications détaillées dans [QUALITE.md](QUALITE.md) |

---

## 9. Confidentialité et cadre légal

### 9.1 RGPD
- Les positions servent au guidage et sont **anonymisées** avant tout usage pour le trafic (identifiant de session tournant, suppression des 500 premiers et derniers mètres de chaque trajet).
- Historique de trajets stocké **uniquement sur le téléphone** par défaut.
- Écran « Mes données » : export et suppression du compte en un tap.
- Consentement explicite et séparé pour le partage des données de trafic.

### 9.2 Avertisseurs de radars (France)
Le décret n° 2012-3 interdit de signaler la position précise des radars. Morched applique donc :
- **aucune position exacte de radar** n'est affichée ni annoncée ;
- seules des **« zones de danger »** sont signalées (tronçon de 300 m en ville à 4 km sur autoroute, sans préciser l'emplacement à l'intérieur de la zone) ;
- les signalements « Police » sont **désactivés automatiquement** sur les routes et pendant les périodes faisant l'objet d'un arrêté préfectoral d'interdiction (loi d'orientation des mobilités, article L130-11 du Code de la route) ;
- ce comportement est géré **par pays** dans une configuration serveur, pour s'adapter à d'autres législations (ex. Tunisie, Maroc, Belgique).

> À faire valider par un juriste avant la publication.

### 9.3 Sécurité routière
- Avertissement au premier lancement : « Gardez les yeux sur la route. Ne manipulez pas votre téléphone en conduisant. »
- Saisie au clavier bloquée en mouvement (voir principe n° 6).

---

## 10. Feuille de route

| Phase | Durée indicative | Contenu | Critère de sortie |
|---|---|---|---|
| **0. Fondations** | 3 semaines | Projet Android, carte MapLibre, position, serveur Valhalla | La carte s'affiche et suit ma position |
| **1. MVP** | 8 semaines | Recherche, itinéraire, options péages/autoroutes, guidage vocal, limitation de vitesse, signalements de base | 20 testeurs font leurs trajets quotidiens pendant 2 semaines |
| **2. Version 1.0** | 8 semaines | Coût des péages, confirmations, zones de danger, mode tunnel, trafic, compte, Android Auto | Publication sur le Play Store |
| **3. Version 1.x** | continu | Cartes hors ligne, parkings, recharge électrique, points et classement, widgets | — |

---

## 11. Risques principaux

| Risque | Impact | Parade |
|---|---|---|
| Pas assez d'utilisateurs pour un trafic fiable | Élevé | Acheter des données trafic (TomTom/HERE) au début ; lancer ville par ville |
| Limitations de vitesse OSM incomplètes | Moyen | Masquer le panneau quand la donnée est absente plutôt qu'afficher une valeur fausse ; permettre aux utilisateurs de corriger |
| Faux signalements / abus | Moyen | Score de confiance par utilisateur, expiration automatique, modération |
| Coût d'hébergement de Valhalla | Moyen | Commencer par la France seule, une machine de 32 Go de RAM suffit |
| Évolution du cadre légal sur les radars | Élevé | Configuration par pays côté serveur, modifiable sans mise à jour de l'appli |

---

## 12. Décisions et questions ouvertes

### Décisions prises
- **Pays au lancement : France et Tunisie.**
- **Modèle économique : application entièrement gratuite.** D'où une architecture serveur minimale (§7.3).

### Points propres à la Tunisie
- Données OSM moins complètes (limitations de vitesse, noms de rues) : le panneau de vitesse sera souvent masqué au début ; les corrections des utilisateurs sont d'autant plus utiles.
- Péages : réseau Tunisie Autoroutes non couvert par les API classiques, tarifs à saisir dans une table interne (réseau petit, donc faisable).
- Cadre légal sur le signalement des radars et contrôles : à vérifier avec un juriste tunisien ; la configuration par pays (§9.2) permet d'adapter le comportement.
- Interface en arabe (RTL) et en français dès le lancement.

### Questions ouvertes
1. Carte et routage : auto-hébergés (gratuits mais à maintenir) ou Mapbox (payant mais rapide à intégrer) ? *Proposition : auto-hébergé (§7.3).*
2. Faut-il une version iOS à terme ? Si oui, envisager Kotlin Multiplatform pour partager la logique.
