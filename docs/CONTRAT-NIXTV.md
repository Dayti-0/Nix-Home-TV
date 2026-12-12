# Contrat NixTV ↔ NixTV Home (version 3)

NixTV Home (`tv.nixtv.launcher`) affiche en haut de l’accueil des rangées fournies par NixTV
(`tv.nextv.app`) :

- **Chaînes favorites** : logo, programme en cours, horaires, barre d’avancement ;
- **En direct** : matchs en cours ou à venir ;
- **Dernières chaînes** (version 3) : chaînes regardées dernièrement, hors favorites ;
- **Reprendre** : films et épisodes commencés, avec l’affiche et l’avancement.

Le lanceur lit ces rangées dans un **ContentProvider exporté en lecture seule** que NixTV doit
ajouter. Côté lanceur, tout est déjà en place et testé (`NixTvSource`, `FakeNixProvider` dans les
tests). Sans ce fournisseur, que NixTV soit absent ou trop ancien, les rangées ne s’affichent pas
et rien ne plante.

## Règle de sécurité (dépôt public)

Le fournisseur ne donne **jamais** d’adresse de flux, d’identifiant, de mot de passe ni d’adresse
de playlist. Il donne seulement des noms, des titres, des horaires, l’avancement, des images et
un **identifiant opaque** (`target`) que seul NixTV sait transformer en flux.

Le lanceur refuse aussi toute image `http://`, toute adresse avec `user:mdp@` et toute adresse
contenant `username=`, `password=`, `pass=` ou `token=`.

## Autorité et adresses

| Adresse | Contenu |
|---|---|
| `content://tv.nextv.app.launcher/info` | 1 ligne : `version` (= 3 avec les dernières chaînes, 2 avec l’aperçu vidéo, 1 sinon). Facultative. |
| `content://tv.nextv.app.launcher/channels` | chaînes favorites (20 au plus) |
| `content://tv.nextv.app.launcher/live` | matchs en direct ou à venir (20 au plus) |
| `content://tv.nextv.app.launcher/recent` | v3 : chaînes regardées dernièrement, la plus récente d’abord, sans les favorites (10 au plus) |
| `content://tv.nextv.app.launcher/resume` | films / épisodes commencés (20 au plus) |
| `content://tv.nextv.app.launcher/image/…` | images servies par `openFile` (logos, affiches) |

## Colonnes

Les colonnes `title` et `target` sont obligatoires ; une ligne sans l’une d’elles est ignorée.
Les autres sont facultatives.

| Colonne | Type | Chaîne | Match | Film / épisode |
|---|---|---|---|---|
| `_id` | long | oui | oui | oui |
| `kind` | texte | `chaine` | `match` | `film` ou `episode` |
| `title` | texte | nom de la chaîne | « Lyon – Marseille » | titre |
| `subtitle` | texte | programme en cours | compétition | « S02 E05 · Titre » |
| `description` | texte | résumé du programme | — | résumé |
| `next` | texte | programme suivant | chaîne qui diffuse | — |
| `image` | texte | logo | logo compétition / chaîne | affiche (2:3) |
| `backdrop` | texte | — | image large facultative | image large facultative |
| `start_ms` / `end_ms` | long | horaires du programme | horaires du match | — |
| `position_ms` / `duration_ms` | long | — | — | avancement |
| `target` | texte | `chaine:1234` | `chaine:1234` | `film:987`, `episode:55` |
| `preview` (v2) | texte | aperçu local `http://127.0.0.1:port/…?jeton` | v3.1 : aperçu de la chaîne du match | — |

`image` et `backdrop` contiennent de préférence une adresse
`content://tv.nextv.app.launcher/image/…` servie par `openFile` à partir du cache d’images de
NixTV. Depuis NixTV Home 1.0.1, `backdrop` est affichée **nette**, en grand en haut à droite (image
16:9, idéalement 1280×720 ou plus) ; sans elle, l’affiche d’un film est floutée (depuis 1.0.25,
le logo d’une chaîne ou d’un match ne l’est plus : le fond de l’accueil reste). Une adresse `https://` publique est aussi acceptée : le lanceur la télécharge et la garde
7 jours en cache.

## Changements

Après chaque changement (favori ajouté, nouveau programme, position de lecture enregistrée),
NixTV appelle :

```kotlin
context.contentResolver.notifyChange(Uri.parse("content://tv.nextv.app.launcher"), null)
```

Le lanceur regroupe les notifications rapprochées (400 ms) et relit les rangées. Il n’écoute
que quand l’accueil est affiché, et relit tout à chaque retour sur l’accueil. L’avancement des
programmes est recalculé chaque minute sans relire NixTV ; à la fin d’un programme ou d’un match
affiché (`end_ms` passé), le lanceur relit lui-même NixTV (depuis NixTV Home 1.0.12). NixTV n’a
donc pas besoin de prévenir à chaque changement de programme, ce qu’Android l’empêche souvent de
faire quand il est gelé en arrière-plan.

## Ouverture dans NixTV

Un clic sur une carte lance l’activité de lancement TV de `tv.nextv.app`, avec les flags
`NEW_TASK | CLEAR_TOP | SINGLE_TOP` et ces extras :

| Extra | Valeur |
|---|---|
| `nixtv_ouvrir_type` | `chaine`, `match`, `film` ou `episode` (= `kind`) |
| `nixtv_ouvrir_id` | la valeur de `target` |
| `nixtv_depuis` | `tv.nixtv.launcher` |

NixTV doit lire ces extras dans `onCreate` **et** dans `onNewIntent` (`LauncherOpen`,
`AppContainer.launcherOpen` / `NexTvNavHost`). Il ouvre alors directement le lecteur sur la
chaîne, ou reprend le film à sa position.

Depuis NixTV 3.0.56 (version 3), le lecteur ouvert ainsi se comporte comme s’il avait été ouvert
dans NixTV : sur un direct, **Retour** ouvre le menu des chaînes (puis le referme), un appui long
sur Retour mène à l’accueil de NixTV ; un film revient à l’accueil de NixTV. On reste dans
NixTV : seule la touche Accueil ramène au lanceur. Un lecteur resté ouvert derrière (touche
Accueil pendant un direct) ne bloque ni les aperçus ni les rangées : NixTV rend la connexion d’un
direct dès qu’il passe en arrière-plan.

## Exemple de fournisseur côté NexTV

Manifeste :

```xml
<provider
    android:name="tv.nextv.launcher.LauncherRowsProvider"
    android:authorities="tv.nextv.app.launcher"
    android:exported="true"
    android:grantUriPermissions="false" />
```

Code (à adapter aux dépôts de NexTV ; commentaires en français) :

```kotlin
/** Rangées de l'accueil NixTV Home : lecture seule, jamais d'adresse de flux ni d'identifiant. */
class LauncherRowsProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? {
        val c = MatrixCursor(COLONNES)
        when (uri.lastPathSegment) {
            "info" -> return MatrixCursor(arrayOf("version")).apply { addRow(arrayOf<Any>(1)) }
            "channels" -> favoris().take(20).forEach { ch ->
                val prog = guide.enCours(ch.id)
                c.addRow(arrayOf(ch.id, "chaine", ch.nom, prog?.titre, prog?.resume, guide.suivant(ch.id)?.titre,
                    imageUri("logo", ch.id), null, prog?.debut, prog?.fin, null, null, "chaine:${ch.id}"))
            }
            "resume" -> lectures.commencees().take(20).forEach { v ->
                c.addRow(arrayOf(v.id, v.type, v.titre, v.sousTitre, v.resume, null,
                    imageUri("affiche", v.id), null, null, null, v.position, v.duree, "${v.type}:${v.id}"))
            }
            "live" -> sport.enDirect().take(20).forEach { m ->
                c.addRow(arrayOf(m.id, "match", m.affiche, m.competition, null, m.chaine,
                    imageUri("logo", m.chaineId), null, m.debut, m.fin, null, null, "chaine:${m.chaineId}"))
            }
            else -> return null
        }
        return c
    }

    /** Images depuis le cache de NixTV (jamais l'adresse d'origine). */
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        require(mode == "r")
        val f = cacheImages.fichierPour(uri.pathSegments) ?: return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    // Lecture seule.
    override fun insert(uri: Uri, v: ContentValues?) = throw UnsupportedOperationException()
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = throw UnsupportedOperationException()
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = throw UnsupportedOperationException()
    override fun getType(uri: Uri): String? = null

    companion object {
        val COLONNES = arrayOf("_id", "kind", "title", "subtitle", "description", "next", "image", "backdrop",
            "start_ms", "end_ms", "position_ms", "duration_ms", "target")
        fun imageUri(type: String, id: Any) = "content://tv.nextv.app.launcher/image/$type/$id"
    }
}
```

Test à prévoir côté NexTV : un test Robolectric qui enregistre le fournisseur
(`Robolectric.setupContentProvider`), l’interroge **vraiment** (`contentResolver.query`) et vérifie
les colonnes. Il vérifie aussi qu’aucune valeur ne contient `http://`, `username=`, `password=` ni
l’hôte de la playlist.

## Version 2 : aperçu vidéo des chaînes (NixTV Home 1.0.3)

Chaque télé a son propre abonnement : l’aperçu est donc utile et **activé d’office**
(Paramètres → NixTV → « Aperçu vidéo des chaînes » pour le couper).

- NixTV remplit la colonne `preview` des **chaînes** avec une adresse servie par NixTV sur la télé
  elle-même : `http://127.0.0.1:<port>/…` (ou `localhost`), avec un jeton court. **Jamais**
  l’adresse du fournisseur. Le lanceur refuse toute autre adresse (autre hôte, https, `user:mdp@`,
  port absent) et n’autorise le HTTP en clair que vers `127.0.0.1` et `localhost`.
- Quand une chaîne favorite reste sélectionnée **1,5 s**, le lanceur lit cette adresse avec le
  lecteur natif d’Android (MediaPlayer dans une TextureView) dans la grande zone du haut. L’image
  apparaît en fondu, sous les mêmes dégradés que la grande image.
- **Son** (NixTV Home 1.0.20) : muet jusqu’à la première image, puis le son monte en douceur
  (0,8 s). Le lanceur demande le son à Android (focus audio passager) : une autre appli qui le
  reprend le coupe ou le baisse, et il est rendu à l’arrêt de l’aperçu. Paramètres → NixTV →
  « Son de l’aperçu » pour le couper. Une fenêtre par-dessus l’accueil (Alexa, écran de veille,
  panneau de la télé) arrête l’aperçu ; il reprend au retour.
- **Arrêt immédiat et libération du lecteur** quand la sélection change de carte, quand une carte est
  ouverte (avant de lancer NixTV : la connexion est libre), quand un menu s’ouvre ou quand l’accueil
  n’est plus affiché. Une même chaîne redonnée par NixTV avec un nouveau jeton ne relance pas la
  lecture.
- En cas d’erreur de lecture, le bandeau garde simplement son image.
- Sans colonne `preview` (NixTV en contrat v1) : rien ne change.

### Version 2.1 : service d'aperçu (NixTV Home 1.0.7)

Sur Android 15, le système gèle NixTV dès qu'il passe en arrière-plan : son relais local ne
répond plus et l'aperçu reste noir. Avant de lire `preview`, le lanceur **se lie donc au service
d'aperçu de NixTV** :

- intent : action `tv.nextv.app.PREVIEW`, paquet `tv.nextv.app` (service
  `tv.nextv.launcher.PreviewService`, exporté) ;
- liaison `BIND_AUTO_CREATE | BIND_IMPORTANT` juste avant l'aperçu ; la lecture ne commence
  qu'une fois le service connecté ;
- **déliaison** dès que l'aperçu s'arrête (changement de carte, ouverture d'une carte, menu,
  accueil masqué), ou si le service se déconnecte ;
- un rond de chargement discret s'affiche pendant la mise en route ; si aucune image n'arrive en
  **8 s**, l'aperçu est abandonné sans message ;
- si le service n'existe pas (NixTV en contrat v2), le lanceur tente la lecture directe comme
  avant.

## Version 3 : dernières chaînes (NixTV 3.0.56, NixTV Home 1.0.20)

- `content://tv.nextv.app.launcher/recent` : chaînes regardées dernièrement dans NixTV, la plus
  récente d’abord, **sans les favorites** (déjà dans leur rangée), 10 au plus. Mêmes colonnes que
  `channels` (programme en cours, suivant, logo, horaires, `preview`).
- `info` donne `version` = 3. Le lanceur ne demande `recent` qu’à un NixTV en version 3 ; une
  chaîne qui serait aussi dans `channels` n’est montrée qu’une fois (dans les favorites).
- La rangée « Dernières chaînes » se place entre « En direct » et « Reprendre » ; Paramètres →
  NixTV → « Rangée Dernières chaînes » pour la masquer.

### Version 3.1 : aperçu des matchs en direct (NixTV 3.0.69, NixTV Home 1.0.25)

- NixTV remplit aussi la colonne `preview` des lignes de `live` : l’aperçu de la chaîne que la carte
  du match ouvre (sa `target`), même adresse locale et mêmes règles que pour une chaîne favorite.
- Le lanceur lit l’aperçu d’un **match** resté sélectionné 1,5 s, exactement comme pour une chaîne
  (son, service d’aperçu, arrêt immédiat). Sans `preview` sur `live` (NixTV avant 3.0.69) : pas
  d’aperçu sur les matchs, rien d’autre ne change. `info` reste à `version` = 3.
