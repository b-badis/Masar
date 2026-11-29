# Signature des versions publiées

Android n'installe une mise à jour que si elle est signée avec **la même clé** que la version déjà installée.
Cette clé est donc précieuse : si elle est perdue, plus aucune mise à jour ne pourra s'installer ; si elle est
divulguée, quelqu'un pourrait publier une fausse version de Masar.

## Où est la clé
- **Jamais dans le dépôt.** La CI la lit dans 4 secrets GitHub (Settings → Secrets and variables → Actions) :

| Secret | Contenu |
|---|---|
| `MASAR_KEYSTORE_BASE64` | Le fichier `masar-release.keystore` encodé en base64 |
| `MASAR_KEYSTORE_PASSWORD` | Mot de passe du fichier |
| `MASAR_KEY_ALIAS` | `masar` |
| `MASAR_KEY_PASSWORD` | Mot de passe de la clé (le même) |

- Une copie de sauvegarde du fichier et du mot de passe est gardée hors ligne par le propriétaire du dépôt.

## Comportement de la CI
- Avec les secrets : les APK release sont signés avec la clé et publiés dans la release « dev ».
- Sans les secrets (par exemple sur une copie du dépôt) : l'appli est construite et testée, signée avec une clé de
  test locale, et **n'est pas publiée**.

## Créer une nouvelle clé (une seule fois, ou en cas de perte)
```bash
keytool -genkeypair -v -keystore masar-release.keystore -storetype PKCS12 -alias masar \
  -keyalg RSA -keysize 4096 -validity 10950
base64 -w0 masar-release.keystore   # valeur du secret MASAR_KEYSTORE_BASE64
```
Changer de clé oblige chaque utilisateur à désinstaller puis réinstaller l'appli (faire d'abord une sauvegarde :
Réglages → Données et confidentialité → Enregistrer une sauvegarde).

Empreinte SHA-256 du certificat actuel :
`0D:FD:50:37:37:9E:76:AB:88:12:9B:B7:E1:38:AC:4A:37:35:2C:3A:C2:47:79:A0:0A:2D:F7:67:11:2A:A6:3E`
