# Sources de données et services

Masar n'a pas de serveur : chaque téléphone interroge directement ces services (avec un User-Agent qui
identifie l'appli) et garde les résultats en mémoire pour limiter les requêtes. Merci de respecter leurs règles
d'usage si vous réutilisez ce code ; pour un usage important, hébergez vos propres serveurs.

| Usage dans Masar | Service | Licence / conditions | Attribution |
|---|---|---|---|
| Fond de carte | [OpenFreeMap](https://openfreemap.org/) (schéma OpenMapTiles) | Gratuit ; données ODbL | © OpenFreeMap © OpenMapTiles © contributeurs OpenStreetMap |
| Carte hors ligne, lieux hors ligne | [masar-data](https://github.com/b-badis/masar-data) (OpenStreetMap, Protomaps) | ODbL ([détails](https://github.com/b-badis/masar-data/blob/main/DATA-LICENSE.md)) | © contributeurs OpenStreetMap |
| Itinéraires, limitations, voies, péages | [Valhalla de FOSSGIS](https://valhalla1.openstreetmap.de/) | Usage loyal, non intensif ; données ODbL | © contributeurs OpenStreetMap |
| Lieux autour de moi / sur le trajet | [Overpass API](https://overpass-api.de/) (et miroir kumi.systems) | Usage loyal ; données ODbL | © contributeurs OpenStreetMap |
| Recherche d'adresses (France) | [Base Adresse Nationale](https://adresse.data.gouv.fr/) (data.geopf.fr) | Licence Ouverte 2.0 | BAN |
| Recherche d'entreprises | [recherche-entreprises.api.gouv.fr](https://recherche-entreprises.api.gouv.fr/) | Licence Ouverte 2.0 | api.gouv.fr |
| Recherche d'adresses (ailleurs) | [Photon](https://photon.komoot.io/) (komoot) | Usage loyal ; données ODbL | © contributeurs OpenStreetMap |
| Adresse d'un point touché sur la carte | BAN (`/geocodage/reverse`), puis Photon (`/reverse`) | Comme la recherche | BAN, © contributeurs OpenStreetMap |
| Prix des carburants | [prix-carburants](https://data.economie.gouv.fr/) (Ministère de l'Économie) | Licence Ouverte 2.0 | data.economie.gouv.fr |
| Zones à faibles émissions | [Base nationale des ZFE](https://transport.data.gouv.fr/datasets/base-nationale-consolidee-des-zones-a-faibles-emissions) | Licence Ouverte 2.0 | transport.data.gouv.fr |
| Trafic (sans clé TomTom) | [Bison Futé](https://www.bison-fute.gouv.fr/) (DATEX II), [Open Data Paris](https://opendata.paris.fr/) (chantiers) | Licence Ouverte 2.0 / ODbL | Bison Futé, Ville de Paris |
| Parkings de Paris (tarifs en direct) | [Open Data Paris](https://opendata.paris.fr/) | ODbL | Ville de Paris |
| Trafic (avec clé TomTom) | [TomTom Traffic API](https://developer.tomtom.com/) | Clé personnelle de l'utilisateur, conditions TomTom | TomTom |
| Itinéraires, limitations et heure d'arrivée (avec clé TomTom, option) | [TomTom Routing API](https://docs.tomtom.com/routing-api/) | Clé personnelle de l'utilisateur, conditions TomTom | TomTom |
| Météo sur le trajet | [Open-Meteo](https://open-meteo.com/) | Gratuit pour un usage non commercial ; données CC BY 4.0 | Météo : Open-Meteo (affiché dans l'aperçu) |
| Signaler une erreur de carte | [Notes OpenStreetMap](https://wiki.openstreetmap.org/wiki/Notes) (API 0.6, anonyme) | Texte et position publics, à la demande de l'utilisateur | — |
| Horaires de prière | Calcul sur le téléphone (méthodes de calcul publiques) ; horaires des mosquées saisis à la main | — | — |
| Capteurs du téléphone et vitesse de la voiture (Android Auto) | Gyroscope du téléphone (`TYPE_GAME_ROTATION_VECTOR`) pendant le guidage ; vitesse du compteur via Android Auto (permission `CAR_SPEED`, demandée une fois) | Données qui restent sur le téléphone : ni enregistrées ni envoyées | — |

## Confidentialité : ce que voient ces services

Masar n'a ni serveur, ni compte, ni statistiques. Mais comme toute appli de cartes en ligne, les services
ci-dessus reçoivent l'adresse IP du téléphone et ce qui leur est demandé : la zone de carte affichée
(OpenFreeMap), le départ, les étapes et l'arrivée d'un itinéraire (Valhalla, ou TomTom avec une clé), le texte d'une recherche, le point touché d'un appui long,
quelques points du trajet (météo, trafic TomTom, lieux). Aucun identifiant n'est envoyé ; l'en-tête des
requêtes ne contient que le nom et la version de l'appli. Les cartes et les lieux hors ligne évitent la
plupart de ces requêtes.

Restent sur le téléphone, jamais envoyés : Maison, Travail, favoris, historique, carnet de trajets, parkings habituels, voiture
garée et sa photo, balises des tunnels, enregistrements GPS (partagés seulement à la main), journal des
plantages, rendez-vous de l'agenda. La clé TomTom est chiffrée avec le Keystore d'Android. La sauvegarde
manuelle (Réglages › Données) n'est pas chiffrée : c'est un fichier personnel.

## Zones de vigilance (« zones de danger » du décret)
Conformément au décret n° 2012-3, Masar n'affiche ni n'annonce jamais l'emplacement d'un radar : il annonce des
**zones de danger** de longueur fixe (300 m en ville, 2 km sur route, 4 km sur autoroute), le point étant placé à
une position aléatoire dans la zone, sans préciser ce que la zone contient.
