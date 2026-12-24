# NixTV Home

**Un écran d’accueil (lanceur) pour Android TV et Fire TV, pensé pour NixTV.**

Au démarrage, la première chose à l’écran, ce sont vos chaînes : le programme en cours, la
barre d’avancement, les matchs en direct et les films à reprendre. Un clic, et NixTV s’ouvre
directement dessus. En dessous, vos applis favorites.

![Accueil de NixTV Home](docs/ecrans/accueil-chaine-sport.png)

| Reprendre un film | Matchs en direct |
|---|---|
| ![Reprendre](docs/ecrans/accueil-reprendre.png) | ![En direct](docs/ecrans/accueil-direct.png) |

*Captures générées par les tests (Robolectric, 1920×1080) avec un faux NixTV : chaînes et films
fictifs.*

## Ce qu’il fait

- **Rangées NixTV** : chaînes favorites (logo, programme, avancement), matchs en direct,
  dernières chaînes regardées, « Reprendre » (affiches et avancement). Les données viennent de NixTV, en lecture seule :
  jamais d’adresse de flux ni d’identifiant ([contrat](docs/CONTRAT-NIXTV.md)). Sans NixTV, les
  rangées ne s’affichent pas.
- **Aperçu vidéo** d’une chaîne ou d’un match en direct resté sélectionné 1,5 s, avec le son qui monte en douceur une fois
  l’image là (lecteur libéré dès qu’on bouge ; image et son à couper séparément dans
  Paramètres → NixTV).
- **Fond photo légèrement flouté** (huit images au choix, l’aurore par défaut), calculé une fois en
  petit : une image fixe, rien de lourd pour une Fire TV Stick Lite. Le titre et le programme de
  l’élément sélectionné en grand ; l’image d’un film ou d’un programme s’affiche nette par-dessus.
- **Applis favorites** (rangée terminée par « Toutes les applis »), applis masquées, thèmes (dont
  « NixTV » par défaut), fond photo, uni ou lueur d’ambiance, économiseur d’écran, sauvegarde.
- **Touche Accueil sur Fire TV** (Paramètres → Système → Touche Accueil).
- **Mise à jour automatique** au démarrage de la télé depuis les versions publiées ici (sans
  confirmation sur Android 12+ ; Android demande une fois d’autoriser NixTV Home à installer des applis).
  Si NixTV Home plante, une recherche part aussitôt hors de l’accueil : une version corrigée arrive
  même si l’accueil plantait à chaque ouverture. Le dernier plantage de la version installée est affiché dans Paramètres → À propos.
- **Météo discrète** sous la date, avec les températures du jour (Paramètres → NixTV → Météo ; Open-Meteo, sans compte).
- **Place libre** de la télé dans Paramètres → Système : une télé pleine refuse les mises à jour des applis.
- **En français**, heure sur 24 h.
- **Léger** : vues Android de base, sans AndroidX ni Compose ; APK d’environ 1,4 Mo.

NixTV Home a son propre identifiant (`tv.nixtv.launcher`) : il s’installe à côté de GlowHome ou
de Projectivy sans les remplacer.

## Installer

Prenez `NixTVHome-X.Y.Z.apk` dans les
[versions publiées](https://github.com/Dayti-0/Nix-Home-TV/releases) et vérifiez-le avec
le fichier `.sha256`.

**Avec l’appli Downloader** (Android TV, Fire TV) : saisissez ce lien, qui donne toujours la
dernière version (ou un code court créé à partir de lui sur go.aftvnews.com) :
`https://github.com/Dayti-0/Nix-Home-TV/releases/latest/download/NixTVHome.apk`

(L’ancien lien, avec `glowhome-tv-launcher` à la place de `Nix-Home-TV`, mène au même fichier : un
code Downloader déjà créé reste valable.)

Ensuite :

- **Android TV / Google TV / LineageOS** : Paramètres → NixTV Home → Système → « Faire de NixTV Home l’écran
  d’accueil ». Quand l’accueil de Google passe devant (Mi Box, Google TV), activez le « Débogage USB » de la télé
  et choisissez « Continuer » : NixTV Home s’en sert lui-même, sans ordinateur (l’accueil de Google est mis en
  pause, « Remettre l’accueil de la télé » le rallume). Depuis un ordinateur :
  `adb shell cmd package set-home-activity tv.nixtv.launcher/com.auratv.launcher.ui.MainActivity`.
- **Fire TV** : Paramètres → Système → Touche Accueil, puis une commande depuis un ordinateur :
  `adb shell appops set tv.nixtv.launcher GET_USAGE_STATS allow`.

Réglages de NixTV Home : maintenez OK sur « Paramètres », ou appuyez sur ≡ depuis l’accueil.

## Développer

```sh
./gradlew testDebugUnitTest     # tests, dont les captures d’écran (docs/ecrans)
./gradlew assembleDebug
```

Si Maven Central refuse les gros fichiers de Robolectric (erreur 429), utilisez le miroir de Google :
`MAVEN_MIRROR=https://maven-central.storage-download.googleapis.com/maven2 ./gradlew …`.

Publication : [docs/PUBLICATION.md](docs/PUBLICATION.md).

## Origine et licence

NixTV Home est un dérivé de **GlowHome TV** (anciennement Aura TV), par les contributeurs
d’Aura TV / GlowHome TV ([dépôt d’origine](https://github.com/sahil4512/glowhome-tv-launcher)),
sous licence MIT. La licence et la mention de copyright d’origine sont conservées dans
[LICENSE](LICENSE). Le README d’origine est dans
[docs/README-GlowHome-origine.md](docs/README-GlowHome-origine.md).
