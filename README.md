# Kapsul

Launcher Android pour consoles portables : pensé pour la manette, personnalisable de A à Z, compatible double écran.

- **[Concept et plan de construction](docs/CONCEPT.md)** : le modèle, les améliorations argumentées, l'architecture et la feuille de route.
- **[Cahier des charges](docs/CAHIER-DES-CHARGES.md)** : la liste des fonctionnalités voulues.
- **[Prototype interactif](prototype/index.html)** : ouvrir le fichier dans un navigateur. Flèches pour naviguer, Entrée pour valider (maintenir pour modifier), Échap pour revenir, Q / E pour changer de section, O pour les paramètres. Une manette branchée fonctionne aussi.

## Application Android (v0.13)

Le code est dans `android/` (Kotlin, Jetpack Compose). Pour compiler : installer le SDK Android, puis `cd android && ./gradlew assembleRelease`. L'APK se trouve dans `android/app/build/outputs/apk/release/`. GitHub Actions compile aussi l'APK à chaque modification de `android/` (onglet Actions, artefact `kapsul-apk`).

Captures (générées par `./gradlew testDebugUnitTest`, sans appareil) : [docs/screens](docs/screens).

Nouveautés de la v0.13 (retour de l'issue #6) :
- **Lancement des jeux** : nouvelle option « Façon de lancer les jeux » dans le menu d'une plateforme (appui long) : automatique, envoi du fichier comme « Ouvrir avec », chemin du fichier, chemin passé à l'émulateur, ou choix de l'appli à chaque fois. Si l'émulateur s'ouvre sans le jeu, essayer une autre façon. « Accès aux fichiers de l'émulateur » ouvre directement le réglage Android qui l'autorise à lire les jeux.
- **Cadre de sélection** : il glisse de nouveau d'un élément à l'autre (onglets, listes, grilles). Sur les consoles, il apparaît dès l'appui, sans attendre la fin du défilement. Dans les paramètres, il est coupé au bord de la liste au lieu de dépasser ou de disparaître d'un coup.
- **Couleur principale blanche** sur un style clair (ou noire sur le style sombre) : le contour passe tout seul en noir (ou en blanc) pour rester visible.
- **Style « Clair »** (Thème > Style de l'interface) : l'apparence d'origine en clair, sans trait dessiné.
- **Dessiné** : la console sélectionnée est entourée d'un simple trait noir, comme le reste.
- **BD** : les tuiles de l'accueil ne se chevauchent plus, les lettres découpées sont plus espacées et l'éclair blanc du bas du fond est retiré.
- **Un seul réglage « Forme des consoles »** : rectangle, carré ou portrait, arrondi ou non, ou rond.
- **Supports 3D** : un seul format « Support (cartouche, CD, UMD) », en 3D quand le modèle existe. Le tour est deux fois plus lent et le balancement est retiré.

Nouveautés de la v0.12 :
- **Style « Aero »** (Thème > Style de l'interface), dans l'esprit Frutiger Aero : ciel lumineux, collines, bulles, panneaux de verre et boutons laqués. Les supports 3D y gardent leur rendu brillant, sans trait. Police Istok Web (licence SIL OFL).

Nouveautés de la v0.11 :
- **Trois styles** (Thème > Style de l'interface) : « Dessiné » (par défaut), clair avec un trait à l'encre un peu irrégulier ; « BD », plus nerveux, avec bandeaux taillés, lettres découpées et éclats ; « Sombre », l'apparence d'origine.
- **Supports 3D en cel shading** dans « Dessiné » et « BD » : ombres en aplats, trait noir et liseré blanc.
- Polices Balsamiq Sans, Barlow Semi Condensed, Anton, Alfa Slab One et Bungee (licence SIL OFL, voir `docs/licences`).

Nouveautés de la v0.8 :
- **Le support sur lequel on arrive tourne à 360°**, devant puis derrière (Affichage > Mouvement des supports 3D).
- **Insertion au lancement** : la cartouche, la carte ou l'UMD entre dans la fente, le disque se couche dans le lecteur et se met à tourner, puis le jeu démarre. Valider encore ou toucher l'écran passe l'animation, retour l'annule. Se coupe dans Affichage > Insertion dans la console au lancement.

Nouveautés de la v0.7 :
- **Supports en 3D** (Affichage > Format des jeux > Support en 3D) : chaque jeu est montré par le modèle 3D de sa cartouche, de son disque, de sa carte ou de son UMD, avec son image posée sur l'étiquette. Le jeu sélectionné bouge (Affichage > Mouvement des supports 3D : balancement, tour complet ou immobile).
- La région suit le nom du fichier (SNES américaine ou européenne, Famicom pour les jeux japonais). Une plateforme créée à la main reçoit son modèle si elle porte le nom d'une console de `formats.json` (Nintendo Switch, PlayStation 3, Xbox…).
- Les modèles sont dans `android/app/src/main/assets/supports/`. Pour en remplacer un, garder le même nom de fichier et un objet nommé `etiquette`.

Nouveautés de la v0.6 :
- **Vraies images des supports** : avec le format de jeux « Support », chaque jeu reçoit l'image de sa cartouche, de son CD ou de son UMD. Télécharger une fois la base (Paramètres > Jeux et plateformes > **Base des supports et jaquettes**), puis chaque jeu ajouté est reconnu à son titre, même si le fichier n'est pas nommé comme No-Intro. Sans image du support, la jaquette reste posée sur la cartouche ou l'UMD dessiné.
- **Jaquettes** : celles que libretro-thumbnails n'a pas sont cherchées dans cette même base.
- **Menu d'un jeu** : « Image du support » pour mettre la sienne, « Corriger le jeu reconnu » si le titre a été mal deviné.
- La base vient de la LaunchBox Games Database et reste sur l'appareil. Les images appartiennent à leurs éditeurs : ne pas les distribuer avec l'application.

Nouveautés de la v0.5 (retour de l'issue #5) :
- **Paramètres** : le bouton ← est à la place exacte de l'engrenage, plus de ligne « Retour » ni de bouton en haut à gauche. Le fond animé continue sans repartir de zéro. Premier toucher sur un réglage : il est sélectionné ; deuxième toucher : il change. Volumes avec flèches ‹ ›, en glissant le doigt sur la barre ou avec la croix gauche / droite. L'astuce s'affiche en texte normal.
- **Touches reconfigurables** (Manette > Reconfigurer les touches) : appuyer tour à tour sur la touche voulue pour Valider, Retour, X, Y, L, R et Start. Les icônes affichées suivent, sur les deux écrans.
- **Recadrage à la manette** : joystick gauche pour déplacer, joystick droit haut / bas pour dézoomer / zoomer, croix gauche / droite ou L / R pour **pivoter**. Boutons « Pivoter » au doigt.
- **Déplacement** : annulable avec B, en touchant un endroit vide ou avec le retour du téléphone ; l'ordre d'avant revient.
- **Créer une plateforme** : son nom, puis l'émulateur, puis le dossier des jeux (sélecteur de fichiers, comme les autres). Tous les fichiers du dossier sont pris, sauf si des types sont choisis ensuite. La liste des jeux s'ouvre directement.
- **Case +** à la fin des jeux de chaque plateforme : chercher les nouveaux jeux ou changer de dossier (jeux Android : choisir les applis). Les nouveaux jeux sont aussi cherchés à l'ouverture de la plateforme.
- **Couleurs** : les mêmes couleurs prédéfinies (avec le noir) pour la couleur principale, le texte, les plateformes et les dossiers, au-dessus de la roue des couleurs (X / Y à la manette).
- **Formes homogènes** : consoles en carré, carré arrondi ou **rond** (Affichage > Forme des consoles), y compris en mode PSP, sans clignotement. Jeux en **Jaquette** (format de boîte propre à chaque console : DS, SNES, PSP…, et cadre ajusté à l'image téléchargée), **Support** (cartouche, CD ou UMD selon la console), carré arrondi, carré ou rond.
- **Noms en texte ou en logo** (Affichage > Noms des plateformes et des jeux). Le logo se choisit par « Nom en image (logo) » dans le menu.
- **Fond d'écran** toujours cadré pour l'écran à l'horizontale, même choisi en portrait.
- **Applis** : toucher ailleurs que la barre de recherche ferme le clavier ; le cadre de sélection suit sans aucun retard et ne passe plus sur la barre.
- Plus de « … » à la fin des options.

Nouveautés de la v0.4 (retour de l'issue #4) :
- **Images** : le changement d'image (jaquette, carte, fond) fonctionne de nouveau, avec un **recadrage** (glisser et pincer, ou croix et L / R) ou « Image entière ». Chaque console, dossier et jeu peut avoir sa **jaquette ou image de carte**, son **logo** (remplace le nom) et son **propre fond d'écran** (appui long > Fond d'écran…).
- **Bouton +** à la fin des consoles (ajouter ou créer une plateforme), dans les dossiers (ajouter des applis ou des jeux, plateforme par plateforme) et à l'accueil (appli, console, jeu, dossier, **widget**, **image ou GIF**, raccourcis Wi-Fi / Bluetooth / Reprendre…). Tout se retire par X ou appui long, y compris « Reprendre ». Widgets et images ont une taille réglable.
- **« Autre appli… »** pour l'émulateur ouvre un sélecteur d'applis avec recherche. Le lancement direct est géré pour melonDS (stable et nightly), DraStic, PPSSPP, Dolphin, DuckStation, AetherSX2, Citra / Azahar / Lime3DS, Flycast, Mupen64Plus et Yaba Sanshiro : appuyer sur un jeu ne propose plus d'autres applis.
- **Navigation au doigt** : carrousels (consoles et jeux) qui défilent librement avec élan, gestes rapides dans les listes, et le cadre de sélection suit l'élément pendant le défilement.
- **Jeux** : Liste, Grille ou **Carrousel** (Y pour changer). Format des jaquettes au choix : boîte, carré ou **CD** (rond). Fiche du jeu à côté de la liste désactivable.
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
