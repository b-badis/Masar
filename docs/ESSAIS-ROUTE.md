# Essais en conduite

Ce que les tests automatiques ne reproduisent pas fidèlement. À cocher au fil des trajets, avec la
version de test du moment. Après chaque trajet, **Réglages › Outils de test › Bilan des derniers trajets**
résume la précision, les coupures, les recalculs et la fluidité : ces chiffres restent sur le téléphone.

Ne jamais ajouter ici de trace GPS, d'adresse ou de capture d'écran personnelle.

## Avant de partir (sans conduire)

- [ ] Réglages › Outils de test › « Trajet normal », puis un itinéraire court : voix, flèche, heure d'arrivée.
- [ ] Même chose avec « Tunnel » : « Position estimée », puis retour normal à la sortie.
- [ ] « Sortie manquée » : recalcul en quelques secondes, nouvel itinéraire annoncé.
- [ ] « Bouchon » : l'heure d'arrivée recule, puis se rattrape.
- [ ] Avec Android Auto branché : les mêmes scénarios s'affichent sur l'écran de la voiture.

## Sur la route

- [ ] Long tunnel : flèche qui continue, pas de recalcul, bonne sortie annoncée.
- [ ] Tunnel avec une sortie à l'intérieur : « Position incertaine » si l'on prend l'autre branche.
- [ ] Sortie d'autoroute manquée volontairement (en sécurité) : recalcul rapide.
- [ ] Route parallèle (contre-allée) : pas de recalcul inutile.
- [ ] Rond-point à plusieurs sorties : bonne sortie, flèche stable.
- [ ] Parking souterrain : pas de saut de position à la sortie.
- [ ] Démarrage depuis un parking : flèche dans le bon sens dès les premiers mètres (gyroscope).
- [ ] Téléphone déplacé dans le support en roulant : la flèche ne part pas de travers.

## Téléphone et voiture

- [ ] Écran éteint 20 minutes (Samsung) : voix et suivi continuent.
- [ ] Batterie sous 20 % : guidage normal, GPS plus économe.
- [ ] Android Auto branché puis débranché en plein guidage : le guidage continue sur le téléphone.
- [ ] Android Auto : vitesse de la voiture acceptée ; le bilan montre « vitesse voiture » au-dessus de 0 %.
- [ ] Réseau coupé en plein trajet (zone blanche) : itinéraire gardé, recalcul au retour du réseau.
