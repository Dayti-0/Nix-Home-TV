# Publier une version de NixTV Home

1. Mettre à jour `versionName` (et augmenter `versionCode`) dans `app/build.gradle.kts`, et
   ajouter une section `## X.Y.Z` en haut de `CHANGELOG.md`.
2. `git fetch` puis vérifier que `vX.Y.Z` n’existe pas encore (sinon prendre le numéro suivant).
3. Pousser la branche `release/vX.Y.Z`. Le workflow « Publication » lance les tests, construit
   l’APK et crée la version GitHub `vX.Y.Z` avec `NixTVHome-X.Y.Z.apk` et son `.sha256`.

Attention : depuis la 1.0.8, les télés installent d’elles-mêmes la dernière version publiée (au
démarrage, puis toutes les 6 h ; GitHub `releases/latest`, donc jamais une version préliminaire).
Ne publier qu’une version testée. Les noms `NixTVHome-X.Y.Z.apk` et `.sha256` sont attendus tels
quels par la mise à jour automatique. Chaque version contient aussi `NixTVHome.apk` (même fichier,
nom fixe) pour le lien permanent
`https://github.com/Dayti-0/Nix-Home-TV/releases/latest/download/NixTVHome.apk` (appli
Downloader).

## Clé de signature (à faire une fois)

Android n’installe une mise à jour que si elle est signée avec **la même clé**. Tant que les
secrets ci-dessous manquent, le workflow publie l’APK de debug en **version préliminaire** : cet
APK change de clé à chaque version, donc il faut désinstaller avant chaque mise à jour.

Sur un ordinateur (Java installé) :

```sh
keytool -genkeypair -v -keystore nixtv-home.jks -alias nixtv -keyalg RSA -keysize 2048 \
  -validity 10000 -dname "CN=NixTV Home"
base64 -w0 nixtv-home.jks > nixtv-home.jks.b64     # macOS : base64 -i nixtv-home.jks
```

Puis, sur GitHub : dépôt `Nix-Home-TV` (anciennement `glowhome-tv-launcher`) → **Settings › Secrets and variables › Actions
› New repository secret**, et ajouter :

| Nom | Valeur |
|---|---|
| `NIXTV_KEYSTORE_BASE64` | le contenu de `nixtv-home.jks.b64` |
| `NIXTV_KEYSTORE_PASSWORD` | le mot de passe choisi pour le fichier |
| `NIXTV_KEY_ALIAS` | `nixtv` |
| `NIXTV_KEY_PASSWORD` | le mot de passe de la clé (le même si `keytool` n’en a pas demandé d’autre) |

Le fichier peut être au format JKS ou PKCS12 (par exemple créé avec openssl) : le build le lit en
PKCS12 par défaut ; pour un vrai fichier JKS, ajoutez la variable `NIXTV_KEYSTORE_TYPE=jks` au
workflow.

Gardez `nixtv-home.jks` et ses mots de passe en lieu sûr (gestionnaire de mots de passe) : sans
eux, plus aucune mise à jour possible sans désinstaller. Ne les mettez jamais dans le dépôt.

Le workflow vérifie que l’APK publié n’est pas signé avec une clé de debug.
