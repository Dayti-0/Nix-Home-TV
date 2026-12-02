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
