# Masar — Catalogue des fonctionnalités

Chaque fonctionnalité a un identifiant, une priorité et des critères d'acceptation vérifiables.
Contexte et principes d'ergonomie : voir [SPECIFICATION.md](SPECIFICATION.md).

**Priorités (MoSCoW)** : **M** = MVP · **S** = version 1.0 · **C** = version 1.x · **W** = plus tard

---

## Périmètre actuel : usage personnel (sans serveur)

**Toutes les fonctionnalités sont conservées.** Celles qui dépendaient d'un serveur ou d'une communauté
sont adaptées pour fonctionner seul, sur le téléphone, avec des services gratuits :

| Fonctionnalité | Adaptation en usage personnel |
|---|---|
| F1–F3 Signalements | **Mes notes de route** : stockées sur le téléphone, rappelées à chaque passage |
| F4 Confirmer / infirmer | « Toujours là ? » s'applique à mes propres notes ; expiration automatique |
| F5 Points | Statistiques personnelles (km parcourus, temps gagné, péages économisés) |
| I1–I3 Trafic temps réel | API **TomTom** (offre gratuite journalière) ; sans clé, la fonction est simplement masquée |
| J2 Compte | Sauvegarde / restauration locale ou sur Google Drive (fichier chiffré) |
| J3 Mes données | Export et effacement des données du téléphone |
| J4 Partage d'arrivée | Envoi de l'heure d'arrivée par SMS / WhatsApp, mise à jour en cas de retard important |
| Nouveaux modules | **M** saisie simplifiée · **N** outils personnels · **O** lieux sur la route et parkings |

---

## Vue d'ensemble

| ID | Fonctionnalité | Priorité |
|---|---|---|
| A1 | Carte centrée sur ma position | M |
| A2 | Recherche d'adresse et de lieu | M |
| A3 | Recherche vocale | M |
| A4 | Favoris Maison / Travail | M |
| A5 | Historique et suggestions de destination | S |
| A6 | Catégories rapides (voir module O) | S |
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
| G1 | Zones de vigilance (conformes à la loi) | S |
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
| L2 | Bornes de recharge (parkings : voir O1) | C |
| L3 | Widget d'écran d'accueil (« Maison : 18 min ») | C |
| M1 | Recherche multi-sources (adresses, commerces, entreprises) | M |
| M2 | « Partager vers Masar » depuis n'importe quelle appli | M |
| M3 | Ouvrir les liens d'adresse et de carte avec Masar | M |
| M4 | Rendez-vous de l'agenda (Doctolib, etc.) | S |
| M5 | Adresses des contacts | S |
| M6 | Adresse copiée détectée | S |
| M7 | Scanner une adresse (photo) | C |
| N1 | Où est garée ma voiture | S |
| N2 | Lieux enregistrés avec étiquettes | S |
| N3 | Carnet de trajets et frais kilométriques | C |
| N4 | Prix des carburants sur le trajet (France) | C |
| O1 | Trouver un parking (classement distance / prix) | S |
| O2 | Lieux sur la route (station, grande surface, boulangerie, pharmacie, hôpital…) | M |
| O3 | Lieux autour de la destination | S |
| O4 | Urgences : hôpital le plus proche | S |
| O5 | Mosquées proches et horaires de prière | S |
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
- [ ] Pendant un guidage, les résultats sont triés par **détour minimal** et non par distance à vol d'oiseau (détail : module O).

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

## G. Zones de vigilance

### G1 — Zones de vigilance · **S**
- [x] À l'approche d'une zone : « Zone de vigilance » (ex-« zone de danger ») dans X m, puis longueur restante, progression et limitation, halo jaune sous la route (ambre le jour, jaune vif la nuit) avec un œil au début, distinct du trafic (trait rouge/orange sur la route), sans jamais indiquer la position précise d'un radar.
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

## L. Hors ligne, recharge et widget

### L1 — Cartes hors ligne · **C**
- [x] Packs de données par région (Île-de-France, Tunisie), quelques Mo, fabriqués chaque semaine par la CI depuis OpenStreetMap et publiés dans la release `data` : parkings, stations, grandes surfaces, boulangeries, pharmacies, hôpitaux, mosquées, bornes, radars, zones de stationnement payant.
- [x] Réglages → Données hors ligne : télécharger, mettre à jour, supprimer. Les recherches de lieux (autour de moi, de la destination, sur la route) et les zones radar utilisent le pack sans réseau ; Overpass reste la solution de repli hors des régions téléchargées.
- [x] Calques de la carte (accueil → « Calques ») : lieux par catégorie et zones de stationnement colorées selon le tarif. Les radars ne sont jamais affichés.
- [x] Stationnement en rue à destination (aperçu de l'itinéraire) : zone, tarif visiteur indicatif, zone voisine moins chère à moins de 1,5 km.
- [ ] Fond de carte hors ligne (ex. « Île-de-France · 420 Mo »), en Wi-Fi par défaut.
- [ ] Calcul d'itinéraire sans réseau.

### L2 — Bornes de recharge · **C**
- [ ] Pour les véhicules électriques : bornes compatibles sur l'itinéraire (fichier national IRVE de data.gouv.fr + OSM), avec puissance et prise.
- [ ] Parkings : voir O1.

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
| Lieux nommés IGN (Géoplateforme, index « poi ») | Gymnases, piscines, hôpitaux, centres médicaux, stades, écoles, mairies… | France | Non |
| Packs hors ligne installés (OpenStreetMap, L1) | Lieux nommés : gymnases, piscines, centres médicaux, écoles, mairies, gares, pharmacies… sans réseau | France + Tunisie | Non |
| TomTom Search (avec la clé TomTom de l'utilisateur) | Lieux, commerces, cliniques, adresses | France + Tunisie | Clé gratuite (quota) |
| API Recherche d'entreprises (api.gouv.fr) | Entreprises et établissements par nom (« Boulangerie Dupont Lyon ») | France | Non |
| Photon / openrouteservice (OpenStreetMap) | Commerces, lieux publics, adresses | France + Tunisie | Clé ORS gratuite |
| Mes lieux (N2), favoris, contacts (M5), historique | Ce que je connais déjà | Partout | — |
| *Option* : Google Places | Le plus complet pour les commerces | Partout | Clé, quota gratuit mensuel |

- [ ] Les résultats personnels (favoris, contacts, historique) apparaissent en premier.
- [ ] Les doublons entre sources sont fusionnés (même lieu à moins de 50 m avec un nom proche).
- [x] Classement commun à toutes les sources : d'abord les noms qui contiennent tous les mots tapés, puis les
  plus proches de moi ; un homonyme à plus de 1 000 km est écarté s'il y a un résultat proche. Une source
  qui ne répond pas en 5 s est ignorée, et les résultats s'affichent dès la première source qui répond.
- [ ] Chaque résultat indique son type par une icône (adresse, commerce, entreprise, contact, rendez-vous).
- [ ] Recherche « par catégorie près de… » : « pharmacie près de la gare ».

### M2 — « Partager vers Masar » · **M**
- [ ] Masar apparaît dans le menu « Partager » d'Android.
- [ ] Le texte partagé (fiche Doctolib, SMS, e-mail, page web, fiche Google Maps) est analysé pour en extraire l'adresse ou les coordonnées, puis l'aperçu d'itinéraire s'ouvre directement.
- [ ] Si plusieurs adresses sont trouvées, on propose de choisir.

### M3 — Ouvrir les liens d'adresse avec Masar · **M**
- [ ] Masar se déclare comme application de navigation pour les liens `geo:`, `google.navigation:` et les liens Google Maps / OpenStreetMap.
- [ ] Ainsi, toucher l'adresse d'un rendez-vous dans Doctolib, d'un contact ou d'un site web propose « Ouvrir avec Masar ».

### M4 — Rendez-vous de l'agenda · **S**
Doctolib (comme beaucoup d'applis) peut ajouter les rendez-vous à l'agenda du téléphone, avec l'adresse
dans le champ « lieu ». Masar lit l'agenda (permission demandée à l'activation de la fonction) :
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

## O. Lieux sur la route et parkings

Sources gratuites : **OpenStreetMap** (via l'API Overpass ou openrouteservice POI), **Base nationale des
lieux de stationnement** et données ouvertes des villes (data.gouv.fr), **Prix des carburants** (France).
En Tunisie, OpenStreetMap uniquement.

### O1 — Trouver un parking · **S**
**En tant que** conducteur, **je veux** savoir où me garer près de ma destination, **afin de** choisir le meilleur compromis entre marche et prix.
- [ ] Accès : bouton « Parking » sur l'aperçu d'itinéraire, proposition automatique à 2 km de l'arrivée, ou commande vocale « Trouve un parking ».
- [ ] **Durée de stationnement** estimée automatiquement (durée du rendez-vous de l'agenda, sinon 2 h), modifiable en un tap (1 h / 2 h / 4 h / journée).
- [ ] Liste de 5 suggestions maximum, chacune avec :
  - type (souterrain, en surface, rue, parking relais) ;
  - **distance à pied** jusqu'à la destination (« 4 min à pied ») ;
  - **prix estimé pour la durée choisie** (« 6,40 € pour 2 h ») ou « Gratuit » / « Prix inconnu » ;
  - horaires, hauteur maximale, places PMR, bornes de recharge quand l'information existe ;
  - disponibilité en temps réel pour les villes qui la publient (ex. Lyon, Bordeaux, Strasbourg, Montpellier).
- [ ] **Trois classements** au choix par des puces : **Recommandé** (par défaut), **Le plus proche**, **Le moins cher**.
- [ ] Le classement « Recommandé » combine : temps de marche (poids 50 %), prix pour la durée (35 %), disponibilité / fermeture (15 %). Un parking fermé à l'heure d'arrivée est exclu.
- [ ] Les suggestions sont aussi affichées sur la carte, avec le prix dans la bulle.
- [ ] Un tap = le parking devient la destination ; à l'arrivée, l'itinéraire à pied vers la vraie destination est proposé et la position de la voiture est enregistrée (N1).
- [x] Parking habituel : un parking choisi au moins deux fois pour la même destination est proposé en premier (aperçu et à 800 m de l'arrivée), même sans réseau ; appris sur le téléphone, jamais envoyé.

### O2 — Lieux sur la route · **M**
**En tant que** conducteur en route, **je veux** trouver un arrêt sans faire un grand détour.
- [ ] Bouton « Sur la route » dans le menu de guidage ; commande vocale « Trouve une boulangerie sur la route ».
- [ ] Grille de grandes icônes (2 taps maximum) :

| Catégorie | Données OSM | Informations affichées |
|---|---|---|
| Station-service | `amenity=fuel` | Marque, **prix du carburant de mon véhicule** (France), lavage, gonflage |
| Grande surface | `shop=supermarket` | Enseigne, horaires, station intégrée |
| Boulangerie | `shop=bakery` | Horaires |
| Pharmacie | `amenity=pharmacy` | Horaires, lien vers le 3237 pour les pharmacies de garde (France) |
| Hôpital | `amenity=hospital` | Service d'urgences oui/non |
| Mosquée | `amenity=place_of_worship` + `religion=muslim` | Nom, prochaine prière, parking, accès PMR |
| Aire de repos / toilettes | `highway=rest_area`, `amenity=toilets` | Services disponibles |
| Café / restauration | `amenity=cafe`, `fast_food`, `restaurant` | Horaires |
| Distributeur de billets | `amenity=atm` | Banque |
| Borne de recharge | `amenity=charging_station` | Puissance, prise |

- [ ] Recherche dans un couloir autour de l'itinéraire **devant moi** (jamais derrière) : 1 km en ville, 5 km hors agglomération, sorties d'autoroute comprises.
- [ ] Résultats triés par **détour réel en minutes** (« + 3 min »), puis par distance sur l'itinéraire (« dans 12 km »).
- [ ] Filtre **« Ouvert à mon passage »** activé par défaut (calculé avec l'heure d'arrivée estimée au lieu, pas l'heure actuelle).
- [ ] Pour les stations-service : tri alternatif **« Le moins cher »** et rappel quand le réservoir est estimé bas (si autonomie renseignée).
- [ ] Un tap = **ajout comme étape** ; le guidage reprend vers la destination finale après l'arrêt, sans autre action.
- [ ] Les lieux sont aussi affichés en icônes le long du tracé, sans masquer les instructions de guidage.

### O3 — Lieux autour de la destination · **S**
- [ ] Mêmes catégories que O2, autour de la destination ou d'un point de la carte (appui long).
- [ ] Classement par distance à pied ou en voiture.

### O4 — Urgences · **S**
- [ ] Bouton « Urgences » accessible depuis le menu (et en commande vocale « Hôpital le plus proche »).
- [ ] Lance immédiatement le guidage vers l'hôpital avec service d'urgences le plus rapide à rejoindre, sans écran de choix.
- [ ] Affiche en un tap les numéros d'urgence du pays (France : 15, 17, 18, 112 ; Tunisie : 190, 197, 198).

### O5 — Mosquées proches et horaires de prière · **S**
**En tant que** conducteur musulman, **je veux** trouver une mosquée proche ou sur ma route, et savoir si j'y arriverai avant la prochaine prière.
- [ ] Mosquées disponibles dans les trois recherches : **autour de moi**, **sur la route** (O2, tri par détour) et **autour de la destination** (O3). Données OpenStreetMap, France et Tunisie.
- [ ] Fiche : nom, adresse, distance / détour, parking à proximité (O1), accès PMR quand l'information existe.
- [ ] **Horaires de prière calculés sur le téléphone**, hors ligne, sans serveur (bibliothèque Adhan), selon la position :
  - méthode par défaut selon le pays : France → UOIF (12°) ; Tunisie → méthode du ministère tunisien des Affaires religieuses (18° / 18°) ;
  - méthode, madhab (calcul de l'Asr) et ajustements en minutes réglables dans les paramètres.
- [ ] **Suggestion « Prochaine prière »** pendant un trajet : « Asr à 15:42 — Mosquée Al-Fath, + 4 min de détour, arrivée 15:30 ». Seules les mosquées atteignables avant l'heure de la prière sont proposées ; un tap = ajout comme étape.
- [ ] **Vendredi** : rappel facultatif pour la prière du vendredi (Jumu'a), avec la mosquée la plus proche du lieu où je serai.
- [ ] **Direction de la qibla** : boussole accessible depuis la fiche d'une mosquée et depuis le menu (utile en aire de repos).
- [ ] Notification facultative avant chaque prière pendant un trajet (désactivée par défaut, aucune notification hors trajet sauf choix contraire).
- [ ] Commande vocale : « Trouve une mosquée sur la route », « Quelle est la prochaine prière ? ».
- [ ] Fonction entièrement facultative, activable à l'onboarding ou dans les paramètres ; aucune donnée ne quitte le téléphone.

---

## W. Plus tard

### W1 — Autres véhicules · **W**
Profils moto, poids lourd (hauteur, poids), camping-car.

### W2 — Intégration OBD-II · **W**
Lecture de la vitesse réelle via un boîtier Bluetooth OBD-II, pour un mode tunnel plus précis.

## Lot I — confort en route

- [x] Retour automatique sur ma position 10 s après avoir déplacé la carte pendant le guidage.
- [x] Volume du téléphone trop bas au départ (< 30 %) : bandeau « Monter le son » (60 %).
- [x] « Ajoute une station / une mosquée / une boulangerie… » à la voix : le meilleur lieu devant moi
  (≥ 500 m, ouvert, détour ≤ 5 min ; le moins cher pour « la moins chère ») devient une étape.
- [x] Mode bouchon : au pas dans un bouchon signalé, longueur restante et retard ; si un autre itinéraire
  (trafic en direct, chemin vraiment différent) fait gagner au moins 3 min, bouton pour le voir.
- [x] Bilan de fin de trajet : temps passé dans les bouchons, zones de vigilance traversées et respectées.
- [x] Pause : la traversée en ferry compte comme une pause ; la nuit (0 h – 6 h), rappel toutes les 1 h 30.
- [x] Voix prioritaire sur la musique : la musique baisse pendant l'annonce et ne revient qu'après la
  dernière phrase (plus de remontée entre deux phrases) ; option « Mettre la musique en pause pendant les
  annonces » ; pendant un appel (téléphone ou appli d'appel), Masar se tait.

## Lot J — stabilité et finitions

- [x] Rejouer un trajet enregistré (Réglages › Outils de test) : vrai guidage avec les positions
  enregistrées, ×1 ou ×4, sans bouger ; rien n'est envoyé, aucun nouveau trajet n'est enregistré.
- [x] Journal de diagnostic (Réglages) : plantages, fermetures par le système, et événements du guidage
  (départ, recalculs, recalculs impossibles, GPS retrouvé, sauts du GPS ignorés, micro, batterie faible).
  Jamais de position ni d'adresse ; partagé seulement à la demande.
- [x] GPS en ville : un saut impossible (plus rapide que la voiture) ne compte pas comme une sortie
  d'itinéraire ; un décalage modéré, imprécis, au pas et dans le sens de la route demande 6 positions
  au lieu de 3 avant de recalculer.
- [x] « OK Masar » : en pause quand la batterie est à 20 % ou moins ; mode normal (« OK / Hey / Dis Masar »,
  reconnaissance sûre d'elle) ou sensible (« Masar » seul, prononciations approchantes).
- [x] Annonces aux feux : « Au feu, tournez à droite », « Dans 300 mètres, au deuxième feu, … »
  (feux d'OpenStreetMap, jusqu'au troisième).
- [x] Android Auto : halo jaune des zones de vigilance sur la carte de la voiture, message à l'entrée
  d'une zone, bouton « Temps restant » (dit à voix haute).
- [x] ZFE : horaires de la zone respectés (départ ou arrivée), contour rouge sur la carte de l'aperçu,
  rappel d'indiquer la vignette Crit'Air si elle manque ; en guidage, annonce 3 km avant d'entrer dans une
  zone interdite à ma vignette (une fois par zone, aussi après un recalcul) et pastille « ZFE interdite
  dans … ».
- [x] Tunisie : couverture vérifiée (limitations connues sur 53 à 83 % des trajets d'essai, sinon valeurs
  habituelles 110 / 90 / 50 affichées « ≈ » ; noms de rues présents à plus de 95 %).
