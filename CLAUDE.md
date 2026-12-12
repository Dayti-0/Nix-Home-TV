# Consignes pour Claude

## Publier sans demander

Quand une modification est terminée et vérifiée, publier la nouvelle version **sans attendre l’accord de l’utilisateur** :

1. Tests unitaires et Lint sans erreur, APK de release construit :
   `MAVEN_MIRROR=https://maven-central.storage-download.googleapis.com/maven2 ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease`
2. Incrémenter `versionCode` et `versionName` dans `app/build.gradle.kts`, ajouter l’entrée de `CHANGELOG.md`.
3. Pousser la branche `release/vX.Y.Z` (GitHub construit et publie tout seul), puis avancer `main` sur le même commit.
4. Suivre la construction GitHub jusqu’au bout et vérifier l’APK publié : empreinte SHA-256 identique au `.sha256`, signature `CN=NixTV Home`.

Toute version publiée s’installe d’elle-même sur les télés au démarrage suivant : ne jamais publier si un test échoue.

## Fonctions retirées à la demande de l’utilisateur

Ne pas les remettre ni les proposer : mode enfants, raccourcis et redirections de boutons de la télécommande.

## Google Play Protect

Depuis la 1.0.21 : ne jamais déclarer de service d’accessibilité (`BIND_ACCESSIBILITY_SERVICE`), d’écoute des notifications (`BIND_NOTIFICATION_LISTENER_SERVICE`) ni de lecture des SMS. Sur les télés avec Google Play, Play Protect bloque alors l’installation hors du Play Store (« Appli bloquée pour protéger votre appareil… données sensibles »). Le « Mode instantané » de la Fire TV a été retiré pour cette raison.
