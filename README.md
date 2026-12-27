# Kapsul

Launcher Android pour consoles portables : pensé pour la manette, personnalisable de A à Z, compatible double écran.

- **[Concept et plan de construction](docs/CONCEPT.md)** : le modèle, les améliorations argumentées, l'architecture et la feuille de route.
- **[Cahier des charges](docs/CAHIER-DES-CHARGES.md)** : la liste des fonctionnalités voulues.
- **[Prototype interactif](prototype/index.html)** : ouvrir le fichier dans un navigateur. Flèches pour naviguer, Entrée pour valider (maintenir pour modifier), Échap pour revenir, Q / E pour changer de section, O pour les paramètres. Une manette branchée fonctionne aussi.

## Application Android (v0.4)

Le code est dans `android/` (Kotlin, Jetpack Compose). Pour compiler : installer le SDK Android, puis `cd android && ./gradlew assembleRelease`. L'APK se trouve dans `android/app/build/outputs/apk/release/`. GitHub Actions compile aussi l'APK à chaque modification de `android/` (onglet Actions, artefact `kapsul-apk`).

Captures (générées par `./gradlew testDebugUnitTest`, sans appareil) : [docs/screens](docs/screens).

Nouveautés de la v0.4 (retour de l'issue #4) :
- **Images** : le changement d'image (jaquette, carte, fond) fonctionne de nouveau, avec un **recadrage** (glisser et pincer, ou croix et L / R) ou « Image entière ». Chaque console, dossier et jeu peut avoir sa **jaquette ou image de carte**, son **logo** (remplace le nom) et son **propre fond d'écran** (appui long > Fond d'écran…).
- **Bouton +** à la fin des consoles (ajouter ou créer une plateforme), dans les dossiers (ajouter des applis ou des jeux, plateforme par plateforme) et à l'accueil (appli, console, jeu, dossier, **widget**, **image ou GIF**, raccourcis Wi-Fi / Bluetooth / Reprendre…). Tout se retire par X ou appui long, y compris « Reprendre ». Widgets et images ont une taille réglable.
- **« Autre appli… »** pour l'émulateur ouvre un sélecteur d'applis avec recherche. Le lancement direct est géré pour melonDS (stable et nightly), DraStic, PPSSPP, Dolphin, DuckStation, AetherSX2, Citra / Azahar / Lime3DS, Flycast, Mupen64Plus et Yaba Sanshiro : appuyer sur un jeu ne propose plus d'autres applis.
- **Navigation au doigt** : carrousels (consoles et jeux) qui défilent librement avec élan, gestes rapides dans les listes, et le cadre de sélection suit l'élément pendant le défilement.
- **Jeux** : Liste, Grille ou **Carrousel** (Y pour changer). Format des jaquettes au choix : boîte, carré ou **CD**. Fiche du jeu à côté de la liste désactivable.
- **Moins d'infos** : plus de fabricant, de nombre de jeux ni d'émulateur sur les cartes ; elles restent sur l'écran 2.
- **Paramètres** : d'abord les grandes sections en grosses tuiles, puis leurs réglages en pleine largeur avec « Retour » en bas (adapté aux petits écrans 4:3). Icône d'engrenage à la place du mot, onglets en icônes, texte ou les deux (maison, manette, carré).
- **Thème** : couleur principale et **couleur du texte** clairement nommées, **taille du texte**, fond d'écran choisi dans une liste (teinte, nuit, carreaux, points, image, **vidéo**) avec **aperçu** sans quitter les paramètres. Les options « animations fluides » et « fond animé » sont retirées (toujours fluides, fonds animés directement dans la liste).
- **Icônes de boutons personnalisées** (Manette > Icônes personnalisées).
- **Téléphone à la verticale** : éléments plus grands, moins de colonnes.
- Horloge retirée. Paramètres Plateformes et Jaquettes regroupés dans « Jeux et plateformes ». « Ajouter aux favoris » revenu sur les applis.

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
