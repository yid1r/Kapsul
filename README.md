# Kapsul

Launcher Android pour consoles portables : pensé pour la manette, personnalisable de A à Z, compatible double écran.

- **[Concept et plan de construction](docs/CONCEPT.md)** : le modèle, les améliorations argumentées, l'architecture et la feuille de route.
- **[Cahier des charges](docs/CAHIER-DES-CHARGES.md)** : la liste des fonctionnalités voulues.
- **[Prototype interactif](prototype/index.html)** : ouvrir le fichier dans un navigateur. Flèches pour naviguer, Entrée pour valider (maintenir pour modifier), Échap pour revenir, Q / E pour changer de section, O pour les paramètres. Une manette branchée fonctionne aussi.

## Application Android (v0.3)

Le code est dans `android/` (Kotlin, Jetpack Compose). Pour compiler : installer le SDK Android, puis `cd android && ./gradlew assembleRelease`. L'APK se trouve dans `android/app/build/outputs/apk/release/`. GitHub Actions compile aussi l'APK à chaque modification de `android/` (onglet Actions, artefact `kapsul-apk`).

Captures (générées par `./gradlew testDebugUnitTest`, sans appareil) : [docs/screens](docs/screens).

Nouveautés de la v0.3 (retours des issues #2 et #3) :
- **Disposition des boutons** Nintendo ou Xbox (Manette) : en Nintendo, A à droite valide et B en bas revient ; X et Y sont aussi inversés. Les icônes suivent.
- **Paramètres en plein écran**, rangés par catégories (Affichage, Thème, Accueil, Plateformes, Jaquettes, Sons, Manette, Double écran, Système). Couleurs en carrés, plus une **roue des couleurs** pour une teinte personnelle.
- **Animations fluides** : le cadre de sélection glisse d'un élément à l'autre et change de forme (rapide puis lent), la pastille des onglets glisse aussi, le carrousel et le mode PSP défilent en douceur. Désactivable dans Affichage.
- **Glisser au doigt** pour naviguer dans le carrousel et le mode PSP.
- **Appui long au doigt** partout (consoles, jeux, applis, accueil) : il ouvre le même menu d'options qu'à la manette.
- **Accueil** : plus de texte de description. Les raccourcis Wi-Fi, Bluetooth, etc. ne sont plus là par défaut (ajoutables dans Paramètres > Accueil). Tout élément peut être retiré ou déplacé. Les jeux émulés s'y ajoutent depuis leur menu.
- **Réordonner** consoles, dossiers, jeux et accueil : « Déplacer » dans le menu, puis la croix ou le doigt, A pour terminer.
- **Plateformes** : appuyer sur une plateforme non configurée demande d'abord l'émulateur (applis installées détectées, RetroArch avec ses cœurs, ou n'importe quelle appli), puis le dossier des ROMs. 24 plateformes en plus à ajouter (Atari, NES, N64, Saturn, Neo Geo, MSX, Amiga, DOS, Vita…), ou une plateforme personnalisée (nom et extensions). Les plateformes peuvent être masquées.
- **Image et forme des consoles** : image personnelle sur une console ou un dossier (menu d'options), cartes larges, carrées ou hautes.
- **Applis comme jeux** : « Marquer comme jeu » sur une appli la fait apparaître dans Android (et l'inverse). Menu d'appli : accueil, dossier, infos.
- Les indications L / R disparaissent avec les autres quand elles sont désactivées.

Ce que fait l'application :
- Trois sections (Accueil, Émulateurs, Applis) avec L / R, à la manette ou au toucher. Peut être choisie comme écran d'accueil d'Android.
- **Émulateurs** : trois présentations au choix, carrousel de grandes cartes, grille, ou **mode PSP** (consoles en ligne, jeux en colonne). Y bascule entre **Consoles** et **Dossiers**.
- **Jaquettes** : image personnelle (appui long sur un jeu), sinon image du même nom à côté de la ROM (`Jeu.png`, `.jpg`, `.webp`), sinon téléchargement depuis libretro-thumbnails (ROMs nommées comme No-Intro / Redump, par exemple `Golden Sun (USA, Europe).gba`). Liste ou mur de jaquettes (Y dans une console).
- **Dossiers** : Favoris (X sur un jeu), Récents, et dossiers personnels qui mélangent les consoles (« Tous les Sonic »). Appui long sur un jeu ou un dossier pour ajouter, renommer, changer la couleur, supprimer.
- **Thèmes** : style des cartes (couleur, sobre, contour), couleur de sélection, forme et taille des icônes, fond (teinte de la console, nuit, carreaux ou points animés, image personnelle).
- **Sons** : bruitages de navigation avec volume, musique de fond (fichier audio au choix) avec volume, mise en pause quand un jeu est lancé.
- **Double écran** : sur le second écran, la fiche du jeu sélectionné (jaquette, émulateur, fichier, dossiers) ou un pavé tactile qui reprend la liste de l'écran du haut. L'écran 2 est libéré quand un jeu se lance, pour les émulateurs DS / 3DS. Si rien ne s'affiche, changer « Méthode d'affichage » dans les paramètres.
- GBA, SNES et Mega Drive se lancent dans RetroArch avec le cœur choisi dans les paramètres (mGBA, Snes9x et Genesis Plus GX par défaut). Le cœur doit être téléchargé une fois dans RetroArch, et le dossier des jeux doit être sur la mémoire interne ou la carte SD. Les autres consoles s'ouvrent avec l'émulateur installé, ou Android propose un choix.
- Jeux Android détectés automatiquement. Applis : toutes les applis, recherche, épinglage à l'accueil (X ou appui long).
- Paramètres (Start) : tout ce qui précède, plus le style des boutons Xbox / Nintendo / PlayStation et la disposition Nintendo / Xbox.
