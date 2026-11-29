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
| Prix des carburants | [prix-carburants](https://data.economie.gouv.fr/) (Ministère de l'Économie) | Licence Ouverte 2.0 | data.economie.gouv.fr |
| Zones à faibles émissions | [Base nationale des ZFE](https://transport.data.gouv.fr/datasets/base-nationale-consolidee-des-zones-a-faibles-emissions) | Licence Ouverte 2.0 | transport.data.gouv.fr |
| Trafic (sans clé TomTom) | [Bison Futé](https://www.bison-fute.gouv.fr/) (DATEX II), [Open Data Paris](https://opendata.paris.fr/) (chantiers) | Licence Ouverte 2.0 / ODbL | Bison Futé, Ville de Paris |
| Parkings de Paris (tarifs en direct) | [Open Data Paris](https://opendata.paris.fr/) | ODbL | Ville de Paris |
| Trafic (avec clé TomTom) | [TomTom Traffic API](https://developer.tomtom.com/) | Clé personnelle de l'utilisateur, conditions TomTom | TomTom |
| Météo sur le trajet | [Open-Meteo](https://open-meteo.com/) | Gratuit pour un usage non commercial ; données CC BY 4.0 | Météo : Open-Meteo (affiché dans l'aperçu) |
| Signaler une erreur de carte | [Notes OpenStreetMap](https://wiki.openstreetmap.org/wiki/Notes) (API 0.6, anonyme) | Texte et position publics, à la demande de l'utilisateur | — |
| Horaires de prière | Calcul sur le téléphone (méthodes de calcul publiques) ; horaires des mosquées saisis à la main | — | — |

## Zones de danger
Conformément au décret n° 2012-3, Masar n'affiche ni n'annonce jamais l'emplacement d'un radar : il annonce des
**zones de danger** de longueur fixe (300 m en ville, 2 km sur route, 4 km sur autoroute), le point étant placé à
une position aléatoire dans la zone, sans préciser ce que la zone contient.
