# Morched — Catalogue des fonctionnalités

Chaque fonctionnalité a un identifiant, une priorité et des critères d'acceptation vérifiables.
Contexte et principes d'ergonomie : voir [SPECIFICATION.md](SPECIFICATION.md).

**Priorités (MoSCoW)** : **M** = MVP · **S** = version 1.0 · **C** = version 1.x · **W** = plus tard

---

## Périmètre actuel : usage personnel (sans serveur)

| Gardé | Retiré pour l'instant (nécessite un serveur ou une communauté) |
|---|---|
| A1–A6, B1–B5, C1–C6, D1–D2, E1–E2, G1, H1, J1, K1, L1, L3 | F4–F5 (confirmations, points), J2–J3 (compte, RGPD serveur), J4 (partage en direct), I1–I3 (trafic temps réel : pas de source gratuite fiable) |
| F1–F3 deviennent **mes notes de route** : stockées sur le téléphone, rappelées à chaque passage | |
| Nouveaux modules **M** (saisie simplifiée des destinations) et **N** (outils personnels) | |

---

## Vue d'ensemble

| ID | Fonctionnalité | Priorité |
|---|---|---|
| A1 | Carte centrée sur ma position | M |
| A2 | Recherche d'adresse et de lieu | M |
| A3 | Recherche vocale | M |
| A4 | Favoris Maison / Travail | M |
| A5 | Historique et suggestions de destination | S |
| A6 | Catégories rapides (essence, parking, recharge) | S |
| B1 | Calcul d'itinéraire voiture | M |
| B2 | Itinéraires alternatifs (jusqu'à 3) | M |
| B3 | Éviter péages / autoroutes / ferries | M |
| B4 | Étapes intermédiaires | C |
| B5 | Départ différé (« partir à… » / « arriver à… ») | C |
| C1 | Guidage tour par tour | M |
| C2 | Annonces vocales | M |
| C3 | Recalcul automatique en cas d'écart | M |
| C4 | Assistant de voies | S |
| C5 | Mode nuit automatique | M |
| C6 | Guidage en arrière-plan | M |
| D1 | Affichage de la limitation de vitesse | M |
| D2 | Alerte de dépassement | M |
| E1 | Coût des péages par itinéraire | S |
| E2 | Profil véhicule (classe de péage, carburant) | S |
| F1 | Signaler un incident (6 catégories) | M |
| F2 | Voir les incidents sur la carte | M |
| F3 | Alerte à l'approche d'un incident | M |
| F4 | Confirmer / infirmer un incident | S |
| F5 | Score de confiance et points | C |
| G1 | Zones de danger (conformes à la loi) | S |
| H1 | Navigation dans les tunnels | S |
| I1 | Trafic en couleur sur la carte | S |
| I2 | Heure d'arrivée dynamique | S |
| I3 | Proposition d'itinéraire plus rapide en route | S |
| J1 | Réglages essentiels | M |
| J2 | Compte utilisateur (facultatif) | S |
| J3 | Mes données (RGPD) | S |
| J4 | Partage de l'heure d'arrivée | C |
| K1 | Android Auto | S |
| L1 | Cartes hors ligne | C |
| L2 | Parkings et bornes de recharge | C |
| L3 | Widget d'écran d'accueil (« Maison : 18 min ») | C |
| M1 | Recherche multi-sources (adresses, commerces, entreprises) | M |
| M2 | « Partager vers Morched » depuis n'importe quelle appli | M |
| M3 | Ouvrir les liens d'adresse et de carte avec Morched | M |
| M4 | Rendez-vous de l'agenda (Doctolib, etc.) | S |
| M5 | Adresses des contacts | S |
| M6 | Adresse copiée détectée | S |
| M7 | Scanner une adresse (photo) | C |
| N1 | Où est garée ma voiture | S |
| N2 | Lieux enregistrés avec étiquettes | S |
| N3 | Carnet de trajets et frais kilométriques | C |
| N4 | Prix des carburants sur le trajet (France) | C |
| W1 | Mode moto, poids lourd, camping-car | W |
| W2 | Intégration OBD-II | W |

---

## A. Accueil et recherche

### A1 — Carte centrée sur ma position · **M**
**En tant que** conducteur, **je veux** voir immédiatement où je suis **afin de** m'orienter.
- [ ] À l'ouverture, la carte est centrée sur ma position en moins de 2 s (ou sur la dernière position connue en attendant le GPS).
- [ ] Un bouton « recentrer » apparaît dès que je déplace la carte, et la recentre en un tap.
- [ ] Zoom par pincement et double tap ; rotation à deux doigts ; tap sur la boussole = nord en haut.
- [ ] Sans permission de localisation, un bandeau explique pourquoi et propose « Autoriser ».

### A2 — Recherche d'adresse et de lieu · **M**
- [ ] Une seule barre « Où allez-vous ? », toujours visible en haut de l'accueil.
- [ ] Les résultats apparaissent dès 3 caractères, triés par proximité et pertinence.
- [ ] Tolère les fautes de frappe et les accents manquants (« republique » → « République »).
- [ ] Chaque résultat montre : nom, adresse courte, distance.
- [ ] Un tap sur un résultat ouvre directement l'aperçu d'itinéraire (pas d'écran intermédiaire).

### A3 — Recherche vocale · **M**
- [ ] Icône micro dans la barre de recherche.
- [ ] « Emmène-moi à la gare de Lyon » lance la recherche et affiche l'aperçu.
- [ ] En roulant, la recherche vocale est la seule méthode de saisie proposée.

### A4 — Favoris Maison / Travail · **M**
- [ ] Deux raccourcis sous la barre de recherche, avec la durée estimée affichée (« Maison · 18 min »).
- [ ] Si non définis, un tap ouvre la recherche pour les définir.
- [ ] Appui long = modifier ou supprimer.

### A5 — Historique et suggestions · **S**
- [ ] Les 5 dernières destinations sont proposées à l'ouverture de la recherche.
- [ ] Selon l'heure et le jour, la destination habituelle est suggérée en premier (ex. lundi 8 h → Travail).
- [ ] Glisser un élément vers la gauche le supprime de l'historique.

### A6 — Catégories rapides · **S**
- [ ] Puces « Essence », « Parking », « Recharge », « Restaurant » sous la barre de recherche.
- [ ] Pendant un guidage, les résultats sont triés par **détour minimal** et non par distance à vol d'oiseau.

---

## B. Itinéraire

### B1 — Calcul d'itinéraire voiture · **M**
- [ ] Calcul en moins de 2 s pour 500 km.
- [ ] L'aperçu montre le tracé, la durée, la distance et l'heure d'arrivée.
- [ ] Bouton « Partir » de 56 dp minimum ; départ automatique après 10 s avec compte à rebours visible (désactivable).
- [ ] En cas d'échec (pas de réseau, pas de route), un message clair et un bouton « Réessayer ».

### B2 — Itinéraires alternatifs · **M**
- [ ] Jusqu'à 3 itinéraires affichés, l'itinéraire choisi en couleur vive, les autres en gris.
- [ ] Chaque itinéraire porte une étiquette : « Le plus rapide », « Sans péage », « Le plus court », « + 4 min ».
- [ ] Un tap sur le tracé gris ou sur sa carte le sélectionne.

### B3 — Éviter péages / autoroutes / ferries · **M**
- [ ] Accessible en 1 tap depuis l'aperçu (bouton « Options »).
- [ ] Simples interrupteurs, mémorisés pour les trajets suivants.
- [ ] Une petite icône sur l'aperçu rappelle les options actives (ex. « Sans péage »).
- [ ] Si l'évitement est impossible, l'itinéraire le signale : « Ce trajet emprunte 1 péage inévitable ».

### B4 — Étapes intermédiaires · **C**
- [ ] Jusqu'à 5 étapes, réorganisables par glisser-déposer.
- [ ] Ajout d'une étape pendant le guidage depuis la recherche (« Ajouter comme étape »).

### B5 — Départ différé · **C**
- [ ] « Partir à… » ou « Arriver à… » avec estimation fondée sur le trafic habituel.
- [ ] Notification « Partez maintenant pour arriver à 9 h ».

---

## C. Guidage

### C1 — Guidage tour par tour · **M**
- [ ] Bandeau en haut : flèche de manœuvre, distance, nom de la rue suivante (≥ 32 sp).
- [ ] Aperçu de la manœuvre suivante si elle est à moins de 200 m de la première.
- [ ] Carte en 3D orientée dans le sens de la marche, zoom automatique selon la vitesse.
- [ ] Bas d'écran : heure d'arrivée, durée et distance restantes.
- [ ] Ronds-points : numéro de sortie affiché et annoncé (« Au rond-point, prenez la 2e sortie »).

### C2 — Annonces vocales · **M**
- [ ] Annonces à des distances adaptées à la vitesse (ex. ville : 300 m et 50 m ; autoroute : 2 km, 1 km, 500 m).
- [ ] La musique est baissée pendant l'annonce (audio ducking), puis remise au volume normal.
- [ ] Bouton son à 3 états : tout / alertes seulement / muet.
- [ ] Les annonces passent par le Bluetooth de la voiture si connecté.

### C3 — Recalcul automatique · **M**
- [ ] Si je quitte l'itinéraire de plus de 30 m pendant 3 s, un nouvel itinéraire est calculé sans action de ma part.
- [ ] Le recalcul est annoncé (« Nouvel itinéraire ») et prend moins de 3 s.
- [ ] Sans réseau, le recalcul se fait avec les données déjà chargées, ou indique « Recalcul impossible : rejoignez l'itinéraire ».

### C4 — Assistant de voies · **S**
- [ ] Flèches de voies sous le bandeau de manœuvre, voies conseillées en blanc, autres en gris.
- [ ] Sur autoroute, vue agrandie de l'échangeur 500 m avant la sortie.

### C5 — Mode nuit automatique · **M**
- [ ] Bascule selon l'heure de coucher du soleil locale et à l'entrée d'un tunnel.
- [ ] Réglable : automatique / toujours clair / toujours sombre.

### C6 — Guidage en arrière-plan · **M**
- [ ] Le guidage continue écran éteint ou dans une autre application (service de premier plan).
- [ ] Notification avec la manœuvre suivante et un bouton « Arrêter ».
- [ ] Bulle flottante facultative avec la prochaine manœuvre (permission « superposition »).

---

## D. Vitesse

### D1 — Affichage de la limitation · **M**
- [ ] Panneau rond style « panneau français » en bas à gauche, avec la vitesse actuelle juste à côté.
- [ ] **Si la limitation est inconnue, le panneau est masqué** (jamais de valeur inventée).
- [ ] Prise en compte des limitations par temps de pluie quand la donnée existe (`maxspeed:wet`).

### D2 — Alerte de dépassement · **M**
- [ ] Au-delà de la limite + tolérance (5 km/h par défaut, réglable 0–10), la vitesse passe en rouge.
- [ ] Bip discret, une seule fois par dépassement (pas de répétition agaçante).
- [ ] Désactivable dans les réglages.

---

## E. Péages

### E1 — Coût des péages · **S**
- [ ] Sur chaque itinéraire de l'aperçu : montant estimé en euros (« Péages : 23,40 € »).
- [ ] Comparaison directe : « Sans péage : + 38 min, économie 23,40 € ».
- [ ] Mention « estimation » et date de mise à jour des tarifs.

### E2 — Profil véhicule · **S**
- [ ] Choix de la classe de péage (1 à 5), avec illustration de chaque classe.
- [ ] Type de motorisation (essence, diesel, électrique, hybride) pour les futures fonctions carburant/recharge.
- [ ] Badge télépéage oui/non (information pour le choix de voie).

---

## F. Signalements communautaires

### F1 — Signaler un incident · **M**
- [ ] Bouton « Signaler » orange de 64 dp, en bas à droite de l'écran de guidage.
- [ ] Grille de **6 grandes icônes** : Accident · Travaux · Danger · Police · Bouchon · Route fermée.
- [ ] **Un tap sur l'icône = envoyé.** Sous-catégorie facultative proposée ensuite (ex. Danger → objet, véhicule arrêté, animal, nid-de-poule).
- [ ] Position et sens de circulation enregistrés au premier tap sur « Signaler ».
- [ ] Bandeau « Signalement envoyé — Annuler » pendant 5 s.
- [ ] Commande vocale : « Signaler un accident ».
- [ ] Hors réseau, le signalement est mis en file d'attente et envoyé dès le retour du réseau (s'il a moins de 15 min).

### F2 — Voir les incidents · **M**
- [ ] Icônes sur la carte, regroupées quand on dézoome.
- [ ] Tap sur une icône : type, ancienneté (« il y a 12 min »), nombre de confirmations.
- [ ] Seuls les incidents du **sens de circulation** concerné sont affichés en guidage.

### F3 — Alerte à l'approche · **M**
- [ ] Alerte visuelle et vocale à une distance adaptée à la vitesse (ville 300 m, autoroute 1,5 km).
- [ ] Une seule alerte par incident.

### F4 — Confirmer / infirmer · **S**
- [ ] Après le passage, carte « Toujours là ? » avec **Oui** / **Plus là** (gros boutons).
- [ ] Disparaît seule après 8 s.
- [ ] Un incident disparaît après 2 « Plus là » consécutifs ou à son expiration.

### F5 — Score de confiance et points · **C**
- [ ] Chaque signalement confirmé rapporte des points ; les faux signalements font baisser le score de confiance.
- [ ] Les signalements des utilisateurs à faible confiance demandent plus de confirmations avant d'être affichés.

---

## G. Zones de danger

### G1 — Zones de danger · **S**
- [ ] À l'approche d'une zone : « Zone de danger » + longueur de la zone, sans jamais indiquer la position précise d'un radar.
- [ ] Zone matérialisée sur la carte comme un tronçon coloré, pas comme un point.
- [ ] Comportement configurable par pays depuis le serveur (cf. SPECIFICATION §9.2).
- [ ] Respect automatique des arrêtés préfectoraux d'interdiction de signalement des contrôles.

---

## H. Tunnels et perte GPS

### H1 — Navigation dans les tunnels · **S**
- [ ] Dans un tunnel, le curseur continue d'avancer sur la route à la vitesse estimée (navigation à l'estime + map-matching).
- [ ] Icône « Position estimée » visible pendant la perte de GPS.
- [ ] Les manœuvres à l'intérieur ou à la sortie du tunnel sont annoncées à temps (écart toléré : ±100 m pour un tunnel de 2 km).
- [ ] Au retour du GPS, le recalage est progressif (pas de saut du curseur).
- [ ] Le mode nuit s'active à l'entrée du tunnel.

---

## I. Trafic temps réel

### I1 — Trafic en couleur · **S**
- [ ] Itinéraire coloré par tronçon : vert (fluide), orange (ralenti), rouge (bouchon). Motif en hachures en plus de la couleur pour les daltoniens.

### I2 — Heure d'arrivée dynamique · **S**
- [ ] L'heure d'arrivée se met à jour au moins toutes les 2 minutes selon le trafic.
- [ ] Retard affiché en clair : « + 6 min de bouchon ».

### I3 — Itinéraire plus rapide en route · **S**
- [ ] Si un itinéraire fait gagner plus de 5 min, proposition : « Itinéraire plus rapide : − 7 min ».
- [ ] Acceptation automatique après 10 s sauf si « Garder mon itinéraire » est tapé.

---

## J. Compte et réglages

### J1 — Réglages essentiels · **M**
Un seul écran, sans sous-menus profonds :
- [ ] Voix (choix, volume, langue), unités (km / mi), mode nuit, tolérance de vitesse, alertes activées.
- [ ] Options d'itinéraire par défaut (péages, autoroutes, ferries).
- [ ] Chaque réglage a une valeur par défaut raisonnable ; bouton « Réinitialiser ».

### J2 — Compte utilisateur · **S**
- [ ] Facultatif. Connexion avec Google ou e-mail.
- [ ] Synchronise favoris, historique (si l'utilisateur l'accepte) et points.
- [ ] Pseudo affiché sur les signalements, jamais le nom réel.

### J3 — Mes données (RGPD) · **S**
- [ ] Export des données au format JSON.
- [ ] Suppression du compte et des données en un tap, avec bandeau « Annuler » de 5 s puis effacement définitif sous 30 jours.
- [ ] Interrupteur « Partager anonymement mes données de trafic ».

### J4 — Partage de l'heure d'arrivée · **C**
- [ ] « Partager mon trajet » envoie un lien de suivi en direct (SMS, WhatsApp), qui expire à l'arrivée.

---

## K. Android Auto

### K1 — Android Auto · **S**
- [ ] Carte, guidage, recherche vocale, favoris, signalement (3 catégories : Accident, Danger, Police).
- [ ] Respect des règles de distraction de Google (Car App Library, modèle « Navigation »).
- [ ] Le guidage reprend sur le téléphone à la déconnexion de la voiture.

---

## L. Plus tard

### L1 — Cartes hors ligne · **C**
- [ ] Téléchargement par région (ex. « Île-de-France · 420 Mo »), en Wi-Fi par défaut.
- [ ] Recherche et calcul d'itinéraire fonctionnent sans réseau.

### L2 — Parkings et bornes de recharge · **C**
- [ ] À l'approche de la destination : « Parkings à proximité » avec prix et disponibilité quand la donnée existe.
- [ ] Pour les véhicules électriques : bornes compatibles sur l'itinéraire.

### L3 — Widget d'écran d'accueil · **C**
- [ ] Widget « Maison · 18 min » / « Travail · 25 min » ; un tap lance le guidage directement.

## M. Saisie simplifiée des destinations

Objectif : ne presque jamais taper une adresse. La destination vient de là où elle se trouve déjà
(un message, un agenda, un contact, une fiche Doctolib…).

### M1 — Recherche multi-sources · **M**
Une seule barre de recherche, qui interroge en parallèle plusieurs sources gratuites et fusionne les résultats :

| Source | Ce qu'elle trouve | Pays | Clé ? |
|---|---|---|---|
| Base Adresse Nationale (Géoplateforme IGN) | Adresses françaises, très précise | France | Non |
| API Recherche d'entreprises (api.gouv.fr) | Entreprises et établissements par nom (« Boulangerie Dupont Lyon ») | France | Non |
| Photon / openrouteservice (OpenStreetMap) | Commerces, lieux publics, adresses | France + Tunisie | Clé ORS gratuite |
| Mes lieux (N2), favoris, contacts (M5), historique | Ce que je connais déjà | Partout | — |
| *Option* : Google Places | Le plus complet pour les commerces | Partout | Clé, quota gratuit mensuel |

- [ ] Les résultats personnels (favoris, contacts, historique) apparaissent en premier.
- [ ] Les doublons entre sources sont fusionnés (même lieu à moins de 50 m avec un nom proche).
- [ ] Chaque résultat indique son type par une icône (adresse, commerce, entreprise, contact, rendez-vous).
- [ ] Recherche « par catégorie près de… » : « pharmacie près de la gare ».

### M2 — « Partager vers Morched » · **M**
- [ ] Morched apparaît dans le menu « Partager » d'Android.
- [ ] Le texte partagé (fiche Doctolib, SMS, e-mail, page web, fiche Google Maps) est analysé pour en extraire l'adresse ou les coordonnées, puis l'aperçu d'itinéraire s'ouvre directement.
- [ ] Si plusieurs adresses sont trouvées, on propose de choisir.

### M3 — Ouvrir les liens d'adresse avec Morched · **M**
- [ ] Morched se déclare comme application de navigation pour les liens `geo:`, `google.navigation:` et les liens Google Maps / OpenStreetMap.
- [ ] Ainsi, toucher l'adresse d'un rendez-vous dans Doctolib, d'un contact ou d'un site web propose « Ouvrir avec Morched ».

### M4 — Rendez-vous de l'agenda · **S**
Doctolib (comme beaucoup d'applis) peut ajouter les rendez-vous à l'agenda du téléphone, avec l'adresse
dans le champ « lieu ». Morched lit l'agenda (permission demandée à l'activation de la fonction) :
- [ ] L'accueil affiche « Prochain rendez-vous : Dr Martin, 14:30 — Partir à 14:05 » ; un tap lance le guidage.
- [ ] Notification « Il est temps de partir » selon le temps de trajet estimé (marge réglable).
- [ ] Seuls les événements avec un lieu sont pris en compte ; aucune donnée ne quitte le téléphone.

### M5 — Adresses des contacts · **S**
- [ ] Taper « Maman » ou « Karim » dans la recherche propose l'adresse du contact.
- [ ] Permission contacts demandée seulement à la première utilisation.

### M6 — Adresse copiée détectée · **S**
- [ ] À l'ouverture de l'appli, si le presse-papiers contient une adresse, un bandeau propose « Aller à : 12 rue … ? ».
- [ ] Respecte les règles Android 12+ (lecture uniquement quand l'appli est au premier plan).

### M7 — Scanner une adresse · **C**
- [ ] Photographier une carte de visite, un courrier ou une affiche : l'adresse est reconnue sur le téléphone (ML Kit, hors ligne) et l'itinéraire proposé.

---

## N. Outils personnels

### N1 — Où est garée ma voiture · **S**
- [ ] À la fin d'un guidage (ou à la déconnexion du Bluetooth de la voiture), la position est enregistrée.
- [ ] Bouton « Retrouver ma voiture » avec guidage à pied.

### N2 — Lieux enregistrés avec étiquettes · **S**
- [ ] Enregistrer n'importe quel lieu avec un nom personnel (« Garage », « Kiné », « Chez Sonia ») et une étiquette.
- [ ] Ces noms sont trouvés en priorité par la recherche (M1).

### N3 — Carnet de trajets et frais kilométriques · **C**
- [ ] Liste des trajets (date, départ, arrivée, km), étiquetables « Pro » / « Perso ».
- [ ] Export CSV et calcul des indemnités selon le barème kilométrique fiscal français.

### N4 — Prix des carburants · **C**
- [ ] Stations sur le trajet avec prix du jour (données ouvertes « Prix des carburants » du gouvernement français) et détour estimé.
- [ ] En Tunisie, prix réglementés : simple affichage des stations.

---

### W1 — Autres véhicules · **W**
Profils moto, poids lourd (hauteur, poids), camping-car.

### W2 — Intégration OBD-II · **W**
Lecture de la vitesse réelle via un boîtier Bluetooth OBD-II, pour un mode tunnel plus précis.
