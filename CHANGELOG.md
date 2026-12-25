# Changelog

## 1.0.26 — Sélection qui reste en place, météo du jour, place libre (2026-12-25)

Code de version 126. Contrat NixTV inchangé (version 3.1).

- **La sélection reste en place** : dans Toutes les applis, fermer le menu d’une appli ne ramène plus à la première, et masquer ou désinstaller une appli passe à celle qui prend sa place. Sur l’accueil, la carte sélectionnée ne saute plus un instant quand la liste des applis se met à jour.
- **Grand fond** : plus d’image restée en dessous après un film, d’affiche qui n’apparaît pas quand elle arrive tard, ni de dernière image figée quand le flux d’un aperçu s’arrête.
- **Favoris** : une appli mise à jour ou désactivée un moment retrouve sa place au lieu de disparaître des favoris.
- **Accueil de Google mis en pause** : « Remettre l’accueil de la télé » reste disponible après une réinitialisation ou la restauration d’une sauvegarde.
- **Mise à jour coupée** (Wi-Fi perdu pendant le téléchargement) : nouvel essai après 15 minutes au lieu de 6 heures.
- **Télé débranchée pendant l’enregistrement d’une image** : plus de fichier coupé en deux gardé pour toujours.
- **Météo** : sous la date (à côté, une longue date la faisait passer sous les boutons), avec la plus basse et la plus haute température du jour ; « Ciel dégagé » la nuit au lieu de « Ensoleillé ».
- **Place libre** dans Paramètres → Système : ce qui reste sur la télé, avec un avertissement en dessous de 500 Mo ; OK ouvre le stockage de la télé.

## 1.0.25 — Un vrai fond, aperçu des matchs (2026-12-12)

Code de version 125. Contrat NixTV 3.1 (aperçu des matchs, avec NixTV 3.0.69) ; avec un NixTV plus ancien, tout marche comme avant, sans aperçu sur les matchs.

- **Nouveau fond : une photo légèrement floutée** (l’aurore), au lieu du fond sombre qui prenait la couleur de l’appli sélectionnée. Les cartes des applis ressortent dessus, et le fond ne change plus quand on se déplace. Huit photos au choix dans Paramètres → Apparence → Fond (lac de montagne, aube alpine, dunes, heure bleue, nébuleuse, forêt de brume, soie) ; « Uni » et « Lueur d’ambiance » restent possibles. Une image fixe, calculée une seule fois en petit : rien de plus lourd pour la télé qu’un fond uni.
- Le grand fond ne montre plus le logo d’une chaîne ni la bannière d’une appli, floutés en grand : seulement l’image d’un film ou d’un programme quand NixTV en donne une, et l’aperçu vidéo.
- **Aperçu vidéo des matchs en direct** (avec NixTV 3.0.69) : un match resté sélectionné 1,5 s montre sa chaîne, avec le son, comme une chaîne favorite.
- **Rangée « Utilisées récemment » retirée.**
- Rangée « Applications » : la carte **« Toutes les applis »** remplace le « + » au bout de la rangée. Pour épingler une appli : dans Toutes les applis, maintenez OK (ou appuyez sur ≡) puis « Ajouter aux favoris », ou Paramètres → Applis → Favoris.

## 1.0.24 — Écran d’accueil par le débogage : corrigé sur la Mi Box (2026-12-12)

Code de version 124. Contrat NixTV inchangé (version 3).

- **« Faire de NixTV Home l’écran d’accueil » marche sur la Mi Box 4** (Android 9). La 1.0.22 et la 1.0.23 s’arrêtaient avant même de joindre le débogage de la télé (« La connexion a été coupée », détail « ClassCastException … RSAPrivateKey ») : Android 9 rend la clé de NixTV Home sous une autre forme que les versions récentes, et NixTV Home la refusait, puis en refaisait une à chaque essai. La clé est maintenant gardée telle quelle, et celle déjà créée sur la télé est reprise.

## 1.0.23 — Écran d’accueil par le débogage : erreur expliquée (2026-12-12)

Code de version 123. Contrat NixTV inchangé (version 3).

- « La connexion a été coupée » dit maintenant où ça s’est arrêté (attente de la télé, signature, question de la télé, ou la commande en cours), ce que la télé a répondu, et le modèle de l’appareil avec sa version d’Android : une photo de l’écran suffit pour trouver la cause. Rien n’est envoyé nulle part.
- Connexion coupée avant que la télé ait répondu (débogage qui redémarre juste après avoir été activé) : NixTV Home réessaie seul deux fois, à 2 s d’intervalle, avant d’afficher l’erreur.
- L’accueil de Google mis en pause est noté tout de suite : si la connexion est coupée juste après, « Remettre l’accueil de la télé » sait encore le rallumer. La ligne apparaît aussi quand l’accueil de Google est trouvé en pause sans avoir été noté (coupure avec la 1.0.22) ; jamais pour un accueil désactivé par le fabricant de la télé.

## 1.0.22 — Écran d’accueil sans ordinateur (2026-12-12)

Code de version 122. Contrat NixTV inchangé (version 3).

- **NixTV Home devient l’écran d’accueil sans ordinateur**, même sur les télés où l’accueil de Google passe devant tout (Mi Box, Google TV, Android TV) : il suffit d’activer le « Débogage USB » de la télé, puis de choisir « Continuer ». NixTV Home se connecte au débogage de sa propre télé et fait ce que faisait la commande depuis un ordinateur. La télé demande une fois « Autoriser le débogage USB ? » : cochez « Toujours autoriser », puis OK. Les étapes pour activer le débogage s’affichent selon ce qui est déjà fait, avec un bouton qui ouvre les réglages de la télé.
- L’accueil de Google est **mis en pause, pas supprimé** : Paramètres → Système → « Remettre l’accueil de la télé » le rallume (débogage USB rallumé pour l’occasion). Les réglages de la télé et le Play Store ne sont jamais touchés. Si la télé refuse, rien n’est changé.
- Une fois fait, le débogage USB peut être coupé.
- Les télés qui n’avaient vu que les commandes pour ordinateur se voient reproposer une fois, au démarrage, la nouvelle façon de faire.
- Les télés qui n’acceptent que le « débogage sans fil » avec association (certaines en Android 11 et plus) gardent les commandes pour ordinateur.

## 1.0.21 — Plus de blocage par Google Play Protect (2026-12-12)

Code de version 121. Contrat NixTV inchangé (version 3).

- **NixTV Home s’installe de nouveau sur les télés avec Google Play** (Google TV, Android TV). Google Play Protect bloquait l’appli (« Appli bloquée pour protéger votre appareil ») parce qu’elle déclarait un service d’accessibilité, que Google refuse désormais dans les applis installées hors du Play Store. Ce service ne servait qu’au « Mode instantané » expérimental de la Fire TV (activable seulement depuis un ordinateur) : il est retiré.
- Fire TV : la touche Accueil ouvre toujours NixTV Home comme avant (redirection par les données d’utilisation, inchangée). Seule la ligne « Mode instantané (accessibilité) » disparaît de Paramètres → Système → Touche Accueil.

## 1.0.20 — Aperçu avec le son, dernières chaînes (2026-12-08)

Code de version 120. Contrat NixTV version 3 (rangée des dernières chaînes, NixTV 3.0.56) ; avec un NixTV plus ancien, tout marche comme avant, sans cette rangée.

- **L’aperçu des chaînes a le son.** Muet jusqu’à la première image, puis le son monte en douceur (0,8 s). Une autre appli qui prend le son (Alexa, musique) le coupe ou le baisse, et il est rendu dès que l’aperçu s’arrête. Paramètres → NixTV → « Son de l’aperçu » pour le couper (l’image reste).
- **Nouvelle rangée « Dernières chaînes »** (avec NixTV 3.0.56) : les chaînes regardées dernièrement dans NixTV, hors favorites, la plus récente d’abord, avec le programme en cours et l’aperçu. Entre « En direct » et « Reprendre » ; Paramètres → NixTV → « Rangée Dernières chaînes » pour la masquer.
- **Une fenêtre par-dessus l’accueil arrête l’aperçu** (Alexa, écran de veille, panneau de la télé) : plus de son sous une autre fenêtre. Il reprend au retour sur l’accueil.
- Avec NixTV 3.0.56, « Retour » dans une chaîne ouverte depuis l’accueil reste dans NixTV (menu des chaînes, comme dans l’appli) ; la touche Accueil ramène ici.

## 1.0.19 — Filet de sécurité pour les mises à jour (2026-12-05)

Code de version 119. Contrat NixTV inchangé (version 2.1).

- **Une version qui planterait ne peut plus bloquer la télé.** Si NixTV Home plante, une recherche de mise à jour part aussitôt, hors de l’écran d’accueil (qui pourrait planter à chaque ouverture) : dès qu’une version corrigée est publiée, elle arrive quand même. Sur Android 9, la confirmation d’installation d’Android s’affiche tout de suite au lieu d’attendre l’accueil ; à partir d’Android 12, la version s’installe sans rien demander. Une recherche par demi-heure au plus.
- **Paramètres → À propos** affiche le dernier plantage de la version installée (quand, où dans le code), juste sous la version : une photo de cet écran suffit pour le corriger. Il disparaît dès qu’une nouvelle version est installée. Rien ne quitte la télé.
- **À propos : toutes les lignes se lisent à la télécommande.** Seule la première ligne pouvait être sélectionnée, et les dernières restaient sous le bas de l’écran ; ▼ les parcourt maintenant toutes.
- Question « Afficher le nom de votre Wi-Fi ? » : sur Android 9 à 11 (la télé TCL comprise), elle ne parle plus de choisir entre position exacte et approximative, un choix qu’Android n’y propose pas (il n’existe qu’à partir d’Android 12 ; avant, l’autorisation suffit).
- Paramètres → Système : sur Android 9 à 11, « Mises à jour automatiques » dit qu’Android demande de confirmer (le texte annonçait une installation sans rien demander, vrai seulement à partir d’Android 12).
- Les tests de l’accueil passent aussi dans la configuration de la télé TCL UnionTV : Android 9, écran 1280×720 à 213 dpi (avant : Android 14 en 1920×1080 seulement).

## 1.0.18 — Rangées NixTV même si NixTV démarre lentement (2026-12-04)

Code de version 118. Contrat NixTV inchangé (version 2.1).

- Si NixTV est installé mais ne répond pas à la première lecture (télé qui démarre, NixTV encore en train de s’ouvrir : Android abandonne au bout de 10 s), l’accueil le relit tout seul après 10 s, 30 s, 1 min puis 2 min. Avant, les rangées NixTV restaient absentes jusqu’au prochain retour sur l’accueil. Vu sur Android TV 14 (émulateur très chargé).

## 1.0.17 — Nom du Wi-Fi : la question ne se perd plus (2026-12-03)

Code de version 117. Contrat NixTV inchangé (version 2.1).

- La proposition d’afficher le nom du Wi-Fi revient tant qu’on n’y a pas répondu : fermée par Accueil ou Retour, elle ne revenait jamais et la puce restait sur « Wi-Fi ». Elle est reposée une fois à tous, même si elle avait déjà été vue sans réponse.
- Tant que le nom est caché, OK sur la puce « Wi-Fi » repropose l’explication, avec un accès aux réglages Wi-Fi.
- Vérifié sur Android TV 14 en Wi-Fi seul (émulateur) : explication, demande d’Android, puis le nom du réseau sur la puce.

## 1.0.16 — Nouveau nom du dépôt (2026-12-03)

Code de version 116. Contrat NixTV inchangé (version 2.1).

- Le dépôt GitHub s’appelle désormais **Nix-Home-TV**. La mise à jour automatique interroge directement ce nouveau nom ; les versions précédentes y arrivent par la redirection que GitHub garde pour l’ancien nom.
- L’aide « depuis un ordinateur » affichée sur la télé donne la nouvelle adresse.
- Lien Downloader : `https://github.com/Dayti-0/Nix-Home-TV/releases/latest/download/NixTVHome.apk` (l’ancien lien mène au même fichier).

## 1.0.15 — Prête pour les prochains Android (2026-12-03)

Code de version 115. Contrat NixTV inchangé (version 2.1).

- **Mises à jour silencieuses aussi sur les prochaines versions d’Android** : NixTV Home cible désormais Android 15 (API 35). La version d’Android qui suivra Android 16 n’installera sans confirmation que les applis qui ciblent au moins cette version. Rien ne change à l’écran : l’accueil s’affiche à l’identique avec Android 15, et tous les tests passent aussi sur Android 15.
- Vérifié sur un système Android TV 14 (émulateur) avec un faux NixTV : rangées affichées, programme suivant affiché tout seul à la fin du programme en cours, ouverture d’une chaîne dans NixTV, retour sur la même carte, paramètres parcourus à la télécommande.
- Développement : faux NixTV pour l’émulateur (`./gradlew :testfixture:assembleNixtvDebug`), Robolectric 4.18.1.

## 1.0.14 — Entretien (2026-12-03)

Code de version 114. Contrat NixTV inchangé (version 2.1).

- Vérifié sur un système Android TV 14 (émulateur) : la 1.0.12 publiée s’installe et s’affiche, la 1.0.13 s’installe par-dessus et annonce la mise à jour.
- Un ancien fond vidéo (restauré d’une sauvegarde GlowHome) qui ne se lit plus laisse place au fond uni, au lieu d’une image qu’aucun réglage ne permet de choisir.
- Le Wi-Fi est déclaré facultatif : rien n’exige une télé en Wi-Fi (Ethernet seul suffit).
- Entretien : avertissements de lint corrigés ou expliqués, Gradle 8.14.8, outils de l’ordinateur (`tools/`) vérifiés par la CI, documentation des tests d’interface à jour.

## 1.0.13 — Sélection stable, économiseur en français (2026-12-02)

Code de version 113. Contrat NixTV inchangé (version 2.1).

- **La sélection ne saute plus au démarrage** : quand les applis s’affichent avant les chaînes (télé lente, NixTV qui démarre), l’arrivée des chaînes ne déplace plus la sélection si vous avez déjà commencé à naviguer.
- Un match pas encore commencé n’affiche plus de barre d’avancement vide sous le grand titre (comme sur sa carte).
- **Économiseur d’écran en français** : les titres et légendes des photos du jour de Bing sont en français.
- **Météo** : Paramètres → NixTV → Météo indique le lieu trouvé (« Valence, Auvergne-Rhône-Alpes, France »), pour repérer une ville homonyme.
- Contrat NixTV (docs) : le lanceur relit NixTV lui-même à la fin d’un programme affiché.

## 1.0.12 — Rangées toujours à jour, lien Downloader (2026-12-02)

Code de version 112. Contrat NixTV inchangé (version 2.1).

- **Lien permanent pour l’appli Downloader** : `https://github.com/Dayti-0/glowhome-tv-launcher/releases/latest/download/NixTVHome.apk` donne toujours la dernière version (chaque version publiée contient désormais aussi `NixTVHome.apk`).
- **Rangées NixTV à jour** : au retour sur l’accueil, une rangée vidée entre-temps (dernier favori retiré, NixTV désinstallé) disparaît au lieu de rester affichée. À la fin d’un programme ou d’un match affiché, NixTV est relu : la chaîne montre le programme suivant même si NixTV, gelé en arrière-plan, n’a pas prévenu. Au démarrage, les chaînes arrivent plus tôt (lues à côté des vignettes d’applis, plus après elles).
- **Météo** : elle se renouvelle même quand l’accueil reste affiché des heures (elle disparaissait au bout de 3 h) ; une ville inconnue est signalée.
- **Matchs** : plus de pastille vide sans horaire ; un match de demain affiche « DEMAIN 21:00 », un match fini « TERMINÉ ».
- ▼ depuis les boutons du haut revient sur la carte qu’on avait quittée (et non plus sur la première de la rangée).
- Après une mise à jour automatique, l’accueil l’annonce une fois : « NixTV Home a été mis à jour : version X ».
- Paramètres → Système indique quand la dernière recherche de mise à jour a eu lieu ; Paramètres → NixTV distingue « rien à afficher » d’un NixTV trop ancien.
- Économiseur d’écran : l’heure se tient à jour seule, comme sur l’accueil.
- Divers : un nom d’appli comme « Cambridge » n’est plus raccourci ; hors ligne, les images NixTV déjà vues restent affichées et le cache se nettoie seul ; restaurer une sauvegarde garde ce qui est propre à la télé (questions déjà posées, profil de la télé) ; sous pression mémoire, les images NixTV sont libérées.

## 1.0.11 — Typographie (2026-12-02)

Code de version 111. Contrat NixTV inchangé (version 2.1).

- Les « ? », « : » et guillemets ne se retrouvent plus seuls en début ou en fin de ligne (espaces insécables), notamment dans la demande du nom du Wi-Fi.
- « Applis masquées » donne le vrai nom de l’option du menu (« Masquer de l’accueil »).

## 1.0.10 — Sans mode enfants (2026-12-02)

Code de version 110. Contrat NixTV inchangé (version 2.1).

- **Mode enfants supprimé** : accueil enfants, applis choisies, décor, code parental, bouton « Mode enfants » et sa page de réglages. Le code pour les réglages, qui en faisait partie, disparaît avec lui. Au premier démarrage, ce que le mode enfants avait enregistré sur la télé est effacé ; une télé restée en mode enfants revient sur l’accueil normal.
- **Raccourcis de la télécommande supprimés** : page « Télécommande », boutons qui ouvrent une appli depuis l’accueil et redirection des boutons d’applis (Netflix…). La touche « Applis » de la télécommande ouvre toujours « Toutes les applis », et la touche Accueil des Fire TV reste redirigeable. Les raccourcis enregistrés sont effacés au premier démarrage.
- **Nom du Wi-Fi sur l’accueil** : la puce réseau affiche le nom du réseau au lieu de « Wi-Fi ». Android ne le donne qu’avec l’autorisation de localisation précise (Android 10 et plus) : NixTV Home l’explique puis la demande une fois, et propose d’activer la localisation de la télé si elle est coupée.
- **Barres de signal réelles** : les arcs du Wi-Fi s’allument selon la force du signal, sur la même échelle que l’indicateur d’Android, et suivent ses variations en direct.
- Sauvegarde vers un fichier choisi : le message dit « le fichier choisi » au lieu de « selected file ». La réinitialisation ne parle plus des images importées (fonction retirée en 1.0.9).

## 1.0.9 — Finitions et nettoyage (2026-12-01)

Code de version 109. Contrat NixTV inchangé (version 2.1).

- La bannière de l’appli (liste d’applis de la télé) affiche « NIXTV HOME » et non plus « GLOWHOME TV ».
- Vérifié sur un vrai système Android TV 14 (émulateur), qui a révélé :
  - NixTV Home se croyait l’écran d’accueil dès qu’il avait le rôle « Accueil », alors que la touche Accueil ouvrait encore le lanceur Google (filtre prioritaire) : il propose désormais la bonne solution (`tv-cleanup --replace-home`, vérifié), et `aura-setup --set-home` le signale aussi ;
  - la date s’affichait dans la langue de la télé (« WEDNESDAY ») : elle est toujours en français ;
  - au premier démarrage, fermer la proposition « écran d’accueil » pouvait laisser le focus sur « Ajouter » en bout de rangée ;
  - le grand fond flouté d’une bannière blanche éblouissait : sa luminosité est plafonnée ;
  - une bannière d’appli dessinée en XML (logo placé par des marges) donnait une carte vide : elle est dessinée à sa taille puis réduite ;
  - la puce réseau montrait l’icône Wi-Fi en Ethernet : icône filaire en Ethernet, Wi-Fi barré hors ligne ;
  - « Toutes les applis » et Paramètres : plus de bande claire sous les puces ; le contenu coupé en haut ou en bas se fond dans le panneau au lieu d’être tranché ;
  - menus et fenêtres opaques : le texte de l’écran derrière ne transparaît plus ;
  - « 12 h » / « 24 h » au lieu de « 12-hour » / « 24-hour » ; « Choisissez un code » tient sur une ligne ;
  - mode enfants : un long nom d’appli ne passe plus sous la lune ; « Lancer » sans appli choisie ouvre directement la liste.
- Mise à jour automatique vérifiée de bout en bout sur ce système : 1.0.9 → 1.0.10 installée sans confirmation, l’accueil revient seul.
- Les cartes NixTV ne sont plus recréées à chaque mise à jour de NixTV : la carte sélectionnée ne rejoue plus son zoom ni son halo.
- La barre d’avancement reste visible sur la chaîne sélectionnée (elle passait sous le contour).
- Menu d’une appli : la vignette de l’en-tête n’est plus déformée.
- Économiseur d’écran : une photo illisible est passée en 2 s au lieu d’une minute d’écran noir.
- Images NixTV limitées à 4 Mo en mémoire.
- Mise à jour automatique aussi en mode enfants (sans confirmation sur Android 12+ ; sinon la confirmation attend le mode normal).
- Outils (`aura-setup`, `tv-cleanup`, contrôles sur émulateur) : ils visent enfin `tv.nixtv.launcher` et `NixTVHome-*.apk` ; l’aide « depuis un ordinateur » pointe vers ce dépôt.
- Code hérité de GlowHome retiré (mode grille, pages de fonds d’écran et d’import) ; plus d’accès aux photos et vidéos demandé sur Android 13+.
- Publication : dépendances téléchargées via le miroir Google de Maven Central.

## 1.0.8 — Mise à jour automatique, halo entier (2026-12-01)

Code de version 108. Contrat NixTV inchangé (version 2.1).

- **Mise à jour automatique** : au démarrage de la télé (puis toutes les 6 h), NixTV Home installe la dernière version publiée sur GitHub, après vérification (SHA-256, même appli, numéro supérieur). Sans confirmation sur Android 12+ ; avant, Android demande « Installer ». Paramètres → Système (interrupteur et « Rechercher une mise à jour »).
- **Halo de focus entier** : il n’est plus coupé net (bords de son image, cadre de la rangée « Applications », plateau du mode enfants).
- Paramètres : les six thèmes tiennent à l’écran ; « Télécommande » et l’icône du mode enfants dans la colonne de gauche.
- Mode enfants : démarre sur la première appli (plus sur « Parents ») ; lune et soleil ne passent plus derrière les applis.
- Après un redémarrage du lanceur, l’accueil revient sur la chaîne qu’on regardait.
- Une ancienne sauvegarde GlowHome ne peut plus rebasculer l’accueil en grille sans moyen d’en sortir.
- La météo ne retarde plus l’affichage des vignettes.

## 1.0.7 — Aperçu vidéo sur Android 15 (2026-12-01)

Code de version 107. Contrat NixTV version 2.1 (compatible 2 et 1).

- **Aperçu vidéo réparé sur Android 15** : le lanceur se lie au service d’aperçu de NixTV (`tv.nextv.app.PREVIEW`) avant de lire l’aperçu, pour que le système ne gèle pas NixTV, et le délie dès que l’aperçu s’arrête.
- Rond de chargement discret pendant la mise en route ; sans image au bout de 8 s, l’aperçu est abandonné sans message.
- Sans ce service (NixTV plus ancien), lecture directe comme en 1.0.3.

## 1.0.6 — Touche Accueil : plus d’écran vide (2026-12-01)

Code de version 106. Contrat NixTV inchangé (version 2).

- Correction : un appui sur Accueil pouvait afficher un écran vide (l’accueil n’apparaissait qu’au second appui). Quand la touche arrivait alors que le lanceur était caché, le défilement vers « Applications » était calculé avant la mise en page des rangées et laissait la rangée hors de l’écran ; et une animation de fondu déjà lancée pouvait finir transparente. Le défilement attend désormais la mise en page, les valeurs sont posées tout de suite quand l’accueil n’est pas affiché, et chaque animation remplace la précédente.
- Test ajouté : touche Accueil reçue lanceur arrêté puis affiché, et en rafale ; la carte sélectionnée et tous ses parents restent opaques et dans l’écran.

## 1.0.5 — Plus de secousse en bout de rangée (2026-12-01)

Code de version 105. Contrat NixTV inchangé (version 2).

- ◀ sur la première carte d’une rangée (ou ▶ sur la dernière) ne fait plus « trembler » la vignette : la touche ne fait simplement rien. Valable partout : rangées, grille, mode enfants et déplacement d’une appli.

## 1.0.4 — Touche Accueil et haut d’écran épuré (2026-12-01)

Code de version 104. Contrat NixTV inchangé (version 2).

- **Touche Accueil** : quand le lanceur est déjà affiché, ou pour y revenir depuis une autre appli (Fire TV comprise), la sélection va sur la première appli de la rangée « Applications », rangée amenée à l’écran. Un retour par la touche Retour (depuis NixTV par exemple) garde la carte d’où on est parti.
- **Plus de « Bonjour / Bonsoir / Bonne nuit »** au-dessus de l’heure ; le haut de l’écran est resserré.
- Correction : au retour sur l’accueil, les rangées NixTV inchangées ne sont plus reconstruites, la carte sélectionnée garde donc le focus.

## 1.0.3 — Aperçu vidéo des chaînes (2026-12-01)

Code de version 103. Contrat NixTV version 2 (colonne `preview`), compatible avec la version 1.

- **Aperçu vidéo** : une chaîne favorite restée sélectionnée 1,5 s se met à jouer dans la grande zone du haut, sans le son, en fondu sous les dégradés. Lecteur natif d’Android, libéré dès qu’on change de carte, qu’on ouvre une carte (avant de lancer NixTV), qu’un menu s’ouvre ou que l’accueil n’est plus affiché. Activé d’office, à couper dans Paramètres → NixTV.
- Seules les adresses servies par NixTV sur la télé elle-même (`http://127.0.0.1:port/…`) sont lues ; le HTTP en clair n’est permis que vers `127.0.0.1` et `localhost`.
- Sans colonne `preview`, rien ne change.

## 1.0.2 — Première version signée (2026-12-01)

Code de version 102. Aucun changement d’interface.

- APK signé avec la clé stable de NixTV Home (format PKCS12) : les prochaines mises à jour s’installeront par-dessus sans désinstaller. Pour passer d’une version préliminaire (1.0.0 ou 1.0.1) à celle-ci, il faut désinstaller une dernière fois.

## 1.0.1 — Grande image et finitions (2026-12-01)

Code de version 101. Contrat NixTV inchangé (version 1).

- **Grande image nette** : quand NixTV fournit `backdrop` (image TMDB), elle s’affiche en grand en haut à droite, fondue vers la gauche et vers le bas, avec un fondu enchaîné doux d’une carte à l’autre. Elle est décodée à la taille de l’écran (la moitié sur une télé à peu de mémoire, comme la Fire TV Stick Lite). Sans `backdrop`, le fond flou reste.
- Le résumé (`description`) tient sur 3 lignes sous le titre.
- Une chaîne sans programme ne répète plus son nom sous le grand titre ni sous sa carte.
- Noms d’applis plus courts dans le grand titre : « ATV SmartTube Bridge » devient « SmartTube » (le nom de l’appli l’emporte quand le libellé de l’activité ne fait que l’entourer).

## 1.0.0 — NixTV Home (2026-11-30)

Code de version 100. Premier lanceur NixTV, dérivé de GlowHome TV 0.8.1.

- **Nouvel identifiant** `tv.nixtv.launcher`, nom « NixTV Home » : il s’installe à côté de GlowHome et de Projectivy.
- **Rangées NixTV** en haut de l’accueil : chaînes favorites (logo, programme en cours, barre d’avancement), matchs en direct, « Reprendre » (affiches et avancement). Lecture seule dans le fournisseur de NixTV (`tv.nextv.app.launcher`), mise à jour dès que NixTV signale un changement. Un clic ouvre la chaîne ou le film directement dans NixTV. Sans NixTV ou avec une version trop ancienne, rien ne s’affiche et rien ne plante. Contrat : `docs/CONTRAT-NIXTV.md`.
- **Nouvel accueil** : grand fond flouté tiré de l’élément sélectionné (flou pré-calculé sur 96×54 points), titre et programme en grand, résumé, barre d’avancement, rangées qui glissent sous le bandeau. Thème « NixTV » par défaut, heure sur 24 h.
- **Météo discrète** à côté de la date (Paramètres → NixTV → Météo ; Open-Meteo, désactivée tant qu’aucune ville n’est choisie).
- **Interface en français**, dates comprises.
- Retiré : la grille de toutes les applis sur l’accueil et le choix de position du dock. Bouton Mode enfants caché par défaut (réactivable dans Apparence).
- Tests : lecture réelle d’un faux fournisseur NixTV, refus des images avec identifiants, intent d’ouverture, captures d’écran de l’accueil (`docs/ecrans`).
- Publication : workflow `release/vX.Y.Z` → version GitHub avec `.apk` et `.sha256` (`docs/PUBLICATION.md`).

## 0.8.1 — Hide Amazon Home while switching (2026-11-27)

Version code 21.


- **Hide Amazon Home While Switching** (Fire TV, off by default, in Home Button settings). When the redirect sees Amazon Home, GlowHome covers it with its own "Opening GlowHome…" screen until GlowHome has drawn, instead of showing Amazon Home during Fire OS's switch delay. Needs overlay access granted once over ADB (`appops set com.auratv.launcher SYSTEM_ALERT_WINDOW allow`; `tools/aura-setup` grants it with usage access). Key presses during the cover are swallowed so nothing on the hidden Amazon screen opens; Back on the cover means "stay on Amazon Home" (GlowHome steps aside when the already-requested start arrives; disabled in kids mode), and the cover always drops after 7 s. Turning the option on opens the TV's "Display over other apps" screen where one exists, otherwise explains the ADB command; without the permission nothing changes. Idea borrowed from Launcher Manager Mini's overlay approach. Verified on a Fire TV Stick 2nd gen (Fire OS 5.2.9.5): Amazon Home was covered on every Home press.
- The double-press window for Amazon Home now allows for Amazon Home's own start time (about 1 s on a Fire TV Stick 2nd gen), so the user still gets about 3 s to press Home again.

## 0.8.0 — Kids mode and button remapping (2026-11-27)

- Remote Buttons has separate setup paths for a button pressed on GlowHome and a button that opens a branded app. You can test a direct shortcut before saving it and restore the original action later. Settings sections also open when clicked with a pointer.
- TV Settings and TV Inputs have dedicated tile icons. Kids Home draws its scenery at screen resolution. The PIN field uses a muted coral outline and keeps “Wrong PIN. Try again.” visible until the next digit.
- Settings can be exported and restored using the system file picker or a connected removable drive. SMB shares are available through document providers.
- **Kids Mode button on Home.** The top row reads All Apps · Wi-Fi · Kids Mode · Settings. Once kids apps are chosen, one press starts kids mode; before that it opens the Kids Mode settings page. Settings → Appearance → *Kids Mode button* hides it.
- **Wrong PINs slow down.** After five wrong PINs GlowHome waits 30 seconds, doubling after each further wrong try up to 15 minutes. The wait survives closing the keypad; the correct PIN clears it.
- Starting kids mode with no apps chosen says “Choose apps kids can see first” instead of opening an empty Kids Home.
- With settings PIN-locked, button setup stays open while you go to another app to press the button. If nobody returns within 2 minutes, settings close and ask for the PIN again.
- GlowHome’s background notification names what is on: “Home button opens GlowHome”, “App redirects are on” or “Home button and app redirects”.
- **The clock keeps time on every TV.** Home and Kids Home now tick on their own each minute. A TCL TV on Android 9 stopped sending Android’s minute broadcast after standby, which froze the clock.
- After the TV is switched on (standby or restart), Home starts on the first card. Before, it highlighted the last app used, so the TV looked about to open it.
- Keep the TV Light releases GlowHome’s artwork caches. Firmware can override its enabled default through `bool/def_keep_tv_light`.


Version code 20.

- **Kids mode** shows only the apps a parent selects. A four-digit PIN protects exit, and an optional setting also locks normal-mode settings. Kids Home survives a restart. The PIN and family settings stay on the TV.
- Kids Home follows regular Home’s clock, date and layout settings. The tray fits its contents. In grid mode four apps share one row of 16:9 banners, and six use two rows of three. A gold ring marks the focused app. Static day and night illustrations follow local time, with a parent override in Kids Mode settings. Select Grown-ups to exit with the PIN. App discovery checks only approved packages. The PIN keypad accepts remote number keys and preserves entered digits when Fire OS repeats a Home redirect. On supported Android 6+ TVs, an existing PIN switches to faster device-backed verification after the first successful entry. Android 5.1 retains the original PIN verifier.
- GlowHome filters TCL remote maintenance, setup, and agreement screens from its app catalog, including entries cached by earlier versions.
- **Button remapping** opens a chosen replacement when a source app comes to the foreground. Mappings default to off and use the existing usage-access watcher independently of Home redirect. A source may flash. Verified with the Netflix branded key on a Fire TV Stick (Fire OS 5.2.9.5), on an API 25 emulator, and on API 31 with GlowHome as default Home. API 31 with stock Home blocked the replacement. Fire OS 8 hardware verification is pending.
- Both features use the existing platform APIs. The minimum Android version remains 5.1 (API 22).
- Fire TV users can enable **Open GlowHome After Restart** in Home Button settings. On a Stick running Fire OS 5.2.9.5, requesting boot priority 999 moved GlowHome from 98th to 14th in the startup notification queue.
- The debug and release builds each passed 84 unit tests. On a TCL Android TV 9 and a Fire TV Stick (Fire OS 5.2.9.5): the PIN slowdown, the empty-kids-apps guard, the settings-lock return, the kids and Home clocks, and the Kids Mode button were checked. The signed public 0.7.0 APK upgraded in place with all eight upgrade checks passing, including preservation of settings and app identity. On the API 25 emulator, the simulated Fire Home redirect landed on kids Home after a Home press and a reboot.

## 0.7.0 — Aura TV is now GlowHome TV (2026-11-24)

versionCode 19.

- **New name: GlowHome TV.** Another Android TV launcher is called "Aura", so the app shows a new name everywhere you see it: the app list, the TV banner, Settings, the prompts, the screensaver and the README.
- **Nothing else changes for you.** The package stays `com.auratv.launcher`, so 0.6.x updates in place and keeps your settings, favourites and backups. The download name `AuraTV.apk` and Downloader code 1212393 still work, and so do the backup file `/sdcard/AuraTV/aura-backup.json`, the `tools/aura-setup` and `tools/tv-cleanup` scripts, and log tags.
- The TV banner is redrawn with the new name (`tools/AuraArt.java`, `NAME`).
- After the release: the GitHub repo is now `sahil4512/glowhome-tv-launcher` (old links redirect), the download is also published as `GlowHomeTV.apk` / `GlowHomeTV-x.y.z.apk` (`AuraTV.apk` keeps working), `tools/aura-setup` accepts both names in `dist/`, and the promo video and GIF show the new name. The new Downloader code is **8015828**; the old code 1212393 still works.

## 0.6.7 — Aura asks to become your home screen (2026-11-23)

versionCode 18.

- **First start: "Make Aura your home screen".** Android never lets an app make itself the Home app, so Aura asks once and does the most each TV allows:
  - **Android 10+:** Android's own dialog (`RoleManager`, `ROLE_HOME`): select Aura TV, then Set as default.
  - **Older Android TV:** the TV's Home app settings (`ACTION_HOME_SETTINGS`), or Android's "which app?" chooser.
  - **TVs where nothing on the TV works** (Google's stock TV launcher has a priority-2 Home filter that always wins): Aura says so plainly and shows the computer command, `tools/aura-setup <tv-ip>:5555 --set-home` or `tools/tv-cleanup … --replace-home`.
  - **Fire TV:** no Home app can be chosen. Aura explains this and opens its own Settings → System → Home Button.
  - Shown only when Aura isn't already Home. *Not now* (or Back) is remembered. If an Android dialog is in front (such as the Wi-Fi permission), the prompt waits for it.
- **Aura checks the result itself** when the viewer comes back, and says "Aura is now your home screen". It reads the Home role on Android 10+ and declares a HOME `<queries>` entry, so Android 11+ package visibility can't hide the other launcher.
- **Settings → System → Make Aura Your Home Screen** offers it again at any time (Android TV; Fire TV keeps Home Button).
- **Wi-Fi name permission explained first.** Before Android's "location" dialog, Aura says it needs the permission only to show the Wi-Fi network's name, never uses the location, and that Skip / Don't allow is fine (the chip then says "Wi-Fi").
- **`tools/aura-setup`:** "Make Aura the Home app?" now defaults to yes (press Enter). Without a terminal it still changes nothing.
- **Tests:** `DefaultHomePolicyTest` (route choice, show-once rule, prompt texts); unit tests 75/75. Emulators (`aura_androidtv` API 31, `aura_api25` API 25): the prompt shows on first start, waits behind the Wi-Fi dialog, remembers *Not now*, stays away when Aura is Home, and is offered again from Settings → System. On API 31, Android's "Set Aura TV as your default home app?" dialog made Aura hold the Home role, and the Home key opened Aura. On API 25, Aura opened the Home app settings. Home and Settings UI checks: 54/54 on both. Not yet tried on a real TV.

## 0.6.6 — simpler settings, TV settings one press away, tuned per TV (2026-11-08)

versionCode 17.

- **The Settings chip on Home opens the TV's own settings** (network, picture, sound, apps). Aura's options: hold Select on the chip, or press ≡ (menu) on Home. A hint line says so when the chip is focused.
- **Aura's settings slimmed down:**
  - the Wallpapers section is gone (picture grid, import, video wallpaper, change timer, dim);
  - the screensaver section is gone;
  - row-only layout options show only when the grid is off;
  - Home Button shows only on Fire OS.
  - Background (Solid / Ambient glow) moved into Appearance.
- **Screensaver photos** are downloaded only if Aura is actually the TV's chosen screensaver (no background network use otherwise).
- **Tuned per TV:** on first start, `DeviceProfile` reads low-RAM mode, total memory and CPU speed. Slow or small TVs get the solid background, Quick animations and Keep the TV Light. About shows "Tuned for this TV". `tools/install-androidtv.sh` also precompiles.
- **Tests:** unit tests 68/68; UI checks on the API 25 emulator 70/72 in the full run, plus a Settings re-run at 40/40 after a script fix. The 2 full-run failures were the script's extra Back, not Aura. Updated checks: S30, S35/S36 (new sidebar), S43 (Settings chip opens the TV's own settings). Installed on the TCL TV while YouTube kept playing; precompile still to do when the TV is idle.

## 0.6.5 — Keep the TV Light (2026-11-08)

versionCode 16.

- **Keep the TV Light** (Settings → System, on by default): 4 s after Home is left for an app, Aura ends the background processes of every other launchable app. This includes service-kept ones like Netflix's `NetflixService` (`stopIfKilled=true`, so it stays closed). The app on screen is never touched.
- **Left alone:** TCL, Android, Amazon, Realtek and MediaTek system parts, Google Play Services, keyboards and Aura itself. Coming back to Home within those 4 s cancels it.
- **Why:** on the TCL TV, Netflix's idle service held 141 MB and about 11 % of a 900 MHz core while YouTube dropped frames.
- **Uses `KILL_BACKGROUND_PROCESSES`** (an ordinary permission). Android 14+ restricts it to an app's own processes, so the setting has no effect there.
- **Verified:** on the API 25 emulator, the background app was closed and the app being opened kept running. Unit test `KeepLightTest`; unit tests 68/68; Settings and Home UI checks 56/56. Not yet verified on the TV (it was unreachable).

## 0.6.4 — Wi-Fi chip shows the network name on Android 9+ (2026-11-08)

versionCode 15.

- On Android 8.1 and later (e.g. the TCL TV, Android 9), the Wi-Fi chip said just "Wi-Fi": Android shows the network's name only to apps with location permission.
- Aura now declares `ACCESS_COARSE_LOCATION`, used only to read the network name; it never reads or requests a location. It asks once with Android's prompt; declining keeps "Wi-Fi".
- Falls back to `NetworkInfo.extraInfo`, which still carries the name on some TVs.
- `android.hardware.location` is marked not required.
- Not yet installed on a TV at release time.

## 0.6.3 — tuned on the TCL TV (2026-11-08)

versionCode 14. Measured on the real TCL TV; full table in [docs/perf-tcl-tv.md](docs/perf-tcl-tv.md).

- **Start-up log covers the first frame:** checkpoints now run through the first layout and draw, so slow-TV profiling sees everything up to the frame on screen.
- **New `tools/install-androidtv.sh`:** installs the latest `dist/` APK (refusing while something is playing), then precompiles all of Aura's code with `cmd package compile -m speed`. Android resets that on every update.
- **Results on the TCL TV (0.5.1 → 0.6.3):**
  - Aura's own cold launch: 587–802 → 271–286 ms;
  - warm Home: 350 → 179 ms;
  - idle CPU: 26 % → 0 %;
  - memory: 38.2 → 26.5 MB;
  - GPU textures: 8.9 → 1.8 MB;
  - janky navigation frames: 9.6 → 1.8 %.

## 0.6.2 — solid background, no motion (2026-11-08)

versionCode 13. Tuned after measuring 0.5.1 on the TCL Android TV (Realtek RTD284x, 4 × 900 MHz, GLES 2.0, low-RAM mode, 720p). On that TV, Home with a moving wallpaper redrew 31 times a second while idle (about 26 % of a core), and a cold start took 2.9–3.4 s.

- **Solid background** (new default): one flat colour; nothing is decoded, animated or redrawn. Settings → Wallpapers → Background offers Solid, Ambient glow, or Wallpaper (a still picture).
- **Wallpaper motion removed:** no Ken Burns pan, transition zoom or focus parallax on Home, and the Motion settings are gone. The screensaver keeps its own slow pan.
- **One-time switch:** existing installs move to Solid once (`bg_solid_062`); another background can be chosen again afterwards.
- **Idle guard:** if anything ever animates the wallpaper, it pauses after 45 s without a remote press.
- **Start-up checkpoints:** a single log line ("startup: app … · views … · rows … · frame … · ready …", ms since the process started) for profiling slow TVs with `adb logcat`.
- **Verified on the API 36 emulator:** idle frames 132 → 0 per 5 s; upgrade from a moving wallpaper switches to solid; UI checks 74/74, unit tests 67/67. Not yet measured on the TV.

## 0.6.1 — Home returns to the app you were using (2026-11-03)

versionCode 12.

- **Found on the TCL TV:** Hotstar was closed in the middle of playback, by background app updates ("installPackageLI", "pkg removed") and by TCL's memory manager (`com.tcl.framework.custom` force-stops apps, Aura included, every few minutes). The TV dropped back to Aura with focus on the first card, Netflix, so the next OK press opened Netflix.
- **Fix:** Aura remembers the last app opened from it (`last_launched`, so it survives Aura being killed), and Home focuses that app's card. Back on Home still goes to the first card.
- **Verified on the API 36 emulator:**
  - app force-stopped → focus on that app;
  - Home from another app → focus on that app;
  - Aura killed and restarted → focus on that app;
  - Back → first card.

  UI checks 74/74, unit tests 67/67.

## 0.6.0 — screensaver with a photo of the day (2026-11-03)

versionCode 11. Same signing key as every earlier release.

- **Aura screensaver** (`AuraDreamService`): a new photo every minute with a slow Ken Burns pan, the clock and date in Aura's style, and the photo's title and credit. Android starts it after the idle time chosen in Settings → Device Preferences → Screen saver; video apps keep the screen awake, so it doesn't interrupt playback.
- **Photo sources** (Settings → System → Screensaver Photos):
  - Bing photo of the day (default, the last 8 days);
  - Wikipedia picture of the day (CC-licensed, portrait pictures skipped);
  - NASA picture of the day (its API wasn't reachable on 2026-11-03);
  - Aura's built-in wallpapers (offline, no network).
- **Caching:** photos are cached in app storage (about 3 MB) and refreshed at most every 6 hours in the background. With no internet and nothing cached, the screensaver falls back to the built-in wallpapers.
- **Network:** Aura now has the INTERNET permission, used only by the screensaver's photo download. Choosing "Aura wallpapers (offline)" stops it.
- **Tests:** photo-feed parsers have unit tests (67/67 in total). On the API 36 emulator, the screensaver started after the idle time, changed photo after a minute, exited on a key press, and worked with Bing, Wikipedia and offline. UI checks 74/74 (G5 now counts grid positions, so two apps with the same name both count).

## 0.5.1 — app grid on Home (2026-10-22)

versionCode 10. Same signing key as every earlier release.

- **Every app on Home in a 4-column grid** (`HomeGrid`): favourites first, in your order, then all other apps. ◀▶ move across a row and stop at its ends, ▼ goes to the card below and scrolls the grid with part of the next row in view, ▲ from the top row reaches the chips. Settings → Layout → "All Apps Grid on Home" switches back to the single favourites row.
- Grid checks G1–G6 in `tools/ui_check.py` (every app reachable with the remote, focused card always fully on screen). UI checks 74/74 on API 25 and API 36; unit tests 63/63. Emulators only.

## 0.5.0 — new Home design (2026-10-19)

versionCode 9.

- Top left: greeting, large clock and date. Top right: All Apps, Wi-Fi (network name or "Offline"; opens network settings) and Settings chips.
- The focused app's full name is the title above the cards; cards sit in a rounded dock.
- **Ambient glow** background (new default): a soft glow in the focused app's own colour. It decodes no wallpaper and runs no motion loop. Settings → Wallpapers → Background switches back to wallpapers.
- New read-only permissions ACCESS_NETWORK_STATE and ACCESS_WIFI_STATE for the Wi-Fi chip. Aura still has no INTERNET permission.
- Removed the Signature Line and Branding options (not part of this design).
- Installed on the Fire TV on 2026-10-22 and confirmed to render correctly there.

## 0.4.0 — Home-redirect fixes (2026-10-14)

versionCode 7.

- A Home press during Fire OS's 5 s hold made Android show Aura and then Amazon Home 5 ms later, which was taken as a deliberate double press and left you on Amazon Home. Reproduced on the emulator 2/2 and on the Fire TV; fixed (`RedirectPolicy.MIN_REACTION_MS`).
- Fire TV Settings sub-screens (`com.amazon.tv.settings*`) no longer end an explicit Amazon Home visit. Known gap: the Live TV settings page (`com.amazon.tv.livetv`) still bounces Back to Aura.
- On the Fire TV (Launcher Hijack stopped): Home from Aura, YouTube and the Appstore, rapid presses, a press during the hold and the double-press escape all passed; Aura appears 5.0–5.1 s after Home. Reboot, navigation and performance weren't tested before the TV was reset.

## 0.3.3 — resource and lifecycle release (2026-10-14)

versionCode 6. Signed with the same key as 0.3.0–0.3.2. The manifest, permissions and components are unchanged. The Home-button redirect behaviour and Launcher Hijack handling are unchanged, and there are no new features. Verified on emulators only; 0.3.3 has not been installed on the Fire TV. Full report: docs/fixes-0.3.3 (in git history).

From the REA analysis of 0.3.2:
- **Tiles shown at two sizes were re-rendered on every cold start.** Favourites and Recently used asked for different sizes, and each disk write deleted the other size. Measured on API 25: 4 re-renders per cold start before, 0 after.
- **"Open Amazon Home" started the Home-button process even with the redirect off.**
- **A recreated Home screen leaked the previous one** through the hourly greeting timer. The new check L2 counts 11 live activities after 10 recreations without the fix, and 1 with it.
- **The redirect poll asked AppOps for usage access on every tick.** It now asks once a minute while access is granted.
- **The Home-button process started at every boot even with the redirect off.** BootReceiver is now disabled while the redirect is off. Measured on API 25: before, the process started at boot and held 5.2 MB; after, it doesn't start.

From the final reliability review:
- **The tile disk cache is pruned after every app scan.** This removes tiles of apps uninstalled while Aura wasn't running and tiles from older app versions or styles. A 24 MB cap is a hard bound.
- **BootReceiver always reconciles with the saved preference**, including the first update from 0.3.2. Restore From Backup and Reset now re-apply the redirect settings too, so the service and receiver can't drift from them.
- **An accessibility window event could start a second redirect poll loop.** This doubled polling in instant mode. Fixed.
- **A denied usage-access check is cached for 9 s**, so bursts of polls don't call AppOps repeatedly. A restored grant is still noticed on the next 10 s retry.

Tooling:
- `ui_check.py` has a `lifecycle` group (recreation leak).
- New scripts: `redirect_check.py` (redirect and BootReceiver), `resource_check.py` (tile cache and boot) and `upgrade_check.py`. All are emulator-only.
- The project is now a local git repository. Signing passwords moved from `app/build.gradle.kts` to the git-ignored `keystore/signing.properties`.

Verification:
- Unit tests: 56/56.
- UI checks: 69/69 on API 25 and on API 36.
- Redirect and BootReceiver: 15/15 on API 25, including two reboots.
- Upgrade from 0.3.2: 8/8. Same app user ID and install date, settings file byte-identical, custom settings kept, BootReceiver reconciled on update.
- Performance (API 36, both orders): no measurable difference in the launcher UI process. Cold start medians were 472→438 ms and 444→412 ms, within run-to-run noise.

## 0.3.2 — stability release (2026-10-14)

versionCode 5. Signed with the same key as 0.3.0 and 0.3.1. Still minSdk 22 with no native code, so the APK is ABI-neutral and runs on the Fire TV Stick 4K's 32-bit ARM. The Home-button redirect and Launcher Hijack handling are unchanged. Android's default directional focus handling is unchanged.

Found while checking 0.3.1 on the Fire TV, then reproduced and fixed on emulators only. 0.3.2 has not been installed on the Fire TV.

- **The full name was missing when All Apps opened.** All Apps focuses its first card before the grid has been laid out. The card's name had no width yet, so it never counted as cut off, and the header showed the usual hint until focus moved. The check now waits for the card's first layout (`TileCell.whenLaidOut`). Home's rows get the same guard. Check A7 fails on 0.3.1 and passes with the fix.
- **Not reproduced: ▶ jumping rows in All Apps.** On the TV, one ▶ from the first card once landed on row 2's last card. It didn't happen in any emulator run: 38 apps and the TV's 17-app layout, with animations off and with wallpaper motion on. Aura doesn't handle ◀/▶ in All Apps itself; Android's own focus search does. Check A8 now covers that path.

Verification (docs/fixes-0.3.2/results (in git history)):

- **UI checks:** 66/66 on API 25 and on API 36 (1080p, debug build of the same source). The All Apps group scores 7/8 without the fix (A7 fails).
- **Unit tests:** 44/44.
- **Performance:** release builds of 0.3.1 and 0.3.2 on a freshly booted API 36 emulator, run in both orders (run A (in git history), run B (in git history)). There is no consistent difference.
  - Run B, cold start (median): 460 ms vs 452 ms.
  - Run A, cold start (median): 0.3.1 came out at 131 ms against 397 ms. 0.3.1 measured 480–540 ms earlier the same day, and run B doesn't repeat the gap, so this is treated as noise.
  - Memory (1080p PSS) and 4K memory change direction between the runs (about ±10 MB).
  - Idle CPU, idle frame timing and navigation frame timing match.
  - Two earlier pairs of runs were discarded. The Mac was under heavy load (load average 11–13), which slowed both builds about three-fold.
- **Upgrade:** the 0.3.1 release was installed on an API 25 emulator with custom settings (Warm Ambient theme, accent, 24-hour clock, a custom favourites order, animation speed). Installing the 0.3.2 release over it with `adb install -r` kept the same app user ID and install date. The settings file is byte-identical (same MD5), the cached files are kept, and Home looks the same.

## 0.3.1 — UI/UX bug-fix release (2026-10-14)

A focused fix pass for the issues in AURA_UI_UX_AUDIT.md (in git history). No redesign, no new
features, no network access. The Home-button integration (redirect service, accessibility mode,
Launcher Hijack compatibility) is unchanged.

Every fix below was verified on emulators only (`tools/ui_check.py`, API 25 and API 36 at 1080p, and
API 36 at 4K). Nothing was installed on, or measured from, the Fire TV. Results are in
docs/fixes-0.3.1/ (in git history).

### Phase 1: remote navigation (critical)

| Audit | Fix | Verified by |
|---|---|---|
| A4 | **◀/▶ worked nowhere in Settings.** Settings swallowed every ◀/▶ in `Activity.onKeyDown`, which runs *before* Android's focus search. Theme cards, accent swatches and wallpaper columns couldn't be navigated, and ◀ never returned to the sidebar. Only ◀ on the sidebar itself is consumed now (`SettingsKeys`). | S2–S9, S13, S36–S37; `UiFixesTest.settingsOnlyConsumesLeftOnTheSidebar` |
| A5 | **Switches flipped while navigating.** ◀ turned a switch off, and ▶ turned it on. Now ◀ ▶ only move focus and **Select** toggles. Choice rows (Clock Format, Dim Level, …) still change their value with ◀ ▶, as before. | S18, S20–S25 |
| — | **▲ from the first Settings row jumped into the sidebar** (and switched section). **Rapid ▼ in the sidebar escaped** into the page. Focus now stays inside its pane at both ends. | S40, S41 |
| A1 | **Settings content drew over the page heading.** The page scroller now clips at its top and bottom (a RenderNode clip, so no extra layer). Its sides stay open, so focus rings are never cut. | S26 |
| A2 | **All Apps drew over its title, the brand and the clock** when scrolled. Same scroller. | A2, A3 |
| A3 | **Focused theme and wallpaper cards lost their border** on the first and last items. Three clippers were involved: the card rows' padding, the scroller, and the Settings pane's right padding. All three now let the scaled card draw. | S3, S6, S38 (1080p and 4K) |
| A6 | **Back from a sub-page focused the first row.** Each page remembers its focused row and scroll offset. Back restores both, and ▶ from the sidebar returns to the row you left. | S29, S33, S34 |
| A6 | **Empty sub-pages (e.g. "No hidden apps") left focus on the sidebar,** where ▲▼ would silently switch section. The message row now takes focus. | S32 |
| A8 | **▶ into a page could leave its first section label hidden** under the heading. A first visit now starts at the top. | S2 (screenshot) |
| — | **Clock showed "10:39 A".** The time line was sized to the date line's width, so "AM" was clipped whenever the hour had two digits. This wasn't in the audit: it was found in the baseline emulator screenshots. | screenshots (`home_*`) |

### Phase 2: one focus style

`FocusSpec` now defines focus for every control:

- **Focused** = ring in the theme colour. The width comes from the theme, never thinner than 2 dp (themes previously had widths that were never used).
- **Scale:** app cards use the theme's own scale; Settings cards, swatches and the gear use 1.08 (previously 1.06, 1.12 and 1.15).
- **Timing:** 180 ms in, 140 ms out, always ease-out and always scaled by the Interface Animation setting.
- **Highlight:** one accent fill and stroke for focused rows, sidebar entries and buttons (previously three different strengths).
- **Selected** = a ✓ badge (themes, wallpapers, accent swatches) instead of a second ring, so "focused and selected" shows both cues. The tick colour contrasts with the accent.
- **Glow:** the mask is softer (alpha 150 → 110), and on light cards (white banners) the glow is drawn at 60 %, so white banners no longer bloom.
- **No end-of-row bump** when Interface Animation is Off (it used a fixed 70 ms before).
- **Switch knob contrast:** on light accents (e.g. Minimal Dark's white) the switch's "on" state was white on white. The knob now contrasts with the track.

Verified by S1–S42 and `UiFixesTest`, including a source scan that fails the build if any focus animation hard-codes a duration.

### Phase 3: small UX improvements

- **Bright cards:** near-white banner backgrounds get a light, uniform shade (at most 12 %, logos untouched) and no glare sheen. Generated icon cards are a little lighter (HSV value 0.42 → 0.50). This happens once at render time and is cached, so it has no runtime cost. The tile cache style is now v4, so cards re-render once.
- **Long names:** names stay on one line with "…". When the focused card's name is cut, the complete name appears in the row header ("Favourites   Aurora Streaming Service…"). In All Apps it appears in the header's right-hand slot. Checks H12 and A5.
- **No lone "Apps" row:** when Recently Used is empty, All Apps ends the favourites row instead of taking a whole row (H8, H9). With recently used apps, the layout is unchanged: All Apps ends that row (H13, H14). Favourites keeps its two-row position, clear of the signature line (H15).
- Horizontal row scrolling is unchanged (H2–H7).
- App cards expose their name as a content description (accessibility).

### Phase 4: performance

- **Wallpaper decode capped at 1920×1080** (keeping the aspect ratio, `DecodeSize`). On a 4K display the decode was 3840×2160 ARGB (≈33 MB, doubled during a crossfade). The art is 1080p and the GPU scales it anyway. 1080p screens, including the Fire TV Stick 4K's UI, are unaffected. Imported wallpapers are stored at the same cap.
- **Display changes:** if the screen density or size changes while Aura is open, the UI is rebuilt with the new metrics instead of keeping stale pixel sizes (audit D2).
- No new background work, layers or animations.

### Testing added

- `app/src/test/.../UiFixesTest.kt`: 11 JVM tests (44 in total, all passing).
- `tools/ui_check.py`: 64 remote-navigation and layout checks driven by key events. Focus is read from `uiautomator`, and pixel checks prove that nothing draws over fixed elements. It refuses any non-emulator serial.
- `tools/perf_compare.py`: before/after start-up, memory, CPU and frame timing on an emulator.
- `testfixture/`: 20 tiny emulator-only packages (long names, white and dark banners) for 20+ app, long-name and bright-card tests.

### Not changed

- Home-button redirect, the accessibility service, boot behaviour and Launcher Hijack handling.
- Layout and visual design, apart from the fixes above.
- The audit's optional D3 (UI scale on 1280 dp-wide displays) was left out as a new feature.
