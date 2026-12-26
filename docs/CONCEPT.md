# Kapsul : concept, critiques et plan de construction

Kapsul est un launcher Android pour consoles portables (Retroid, AYN, Anbernic, AYANEO…), pensé pour la manette d'abord, le tactile ensuite, et compatible avec les machines à double écran.

Ce document reprend ton idée de départ, la restructure en modèle, puis propose des améliorations argumentées et une architecture pour la construire. La maquette jouable est dans [`prototype/index.html`](../prototype/index.html).

---

## 1. Le modèle

### 1.1 Arborescence

Trois sections principales, qu'on change avec L / R :

```
Accueil (page de garde)       ← raccourcis libres : jeux, applis, dossiers, réglages système
Émulateurs
├── onglet Émulateurs         ← carrousel / PSP / grille
│   ├── Jeux Android          ← toujours en 1re position
│   └── Switch, PS2, GameCube, PSP, 3DS, DS, GBA…
│       └── Liste des jeux → fiche du jeu (visuel, titre, description, année, genre…)
└── onglet Dossiers           ← Favoris, À finir, Tous les Sonic, Jeux de combat, RPG…
Applis                        ← toutes les applis du téléphone + barre de recherche

Partout : roue des paramètres en haut à droite (ou Start), bouton + d'import en bas à droite (ou L + R)
Paramètres
├── Affichage : mode du menu, taille, forme des icônes, contour, éléments masquables
├── Thème : style des consoles, affichage et visuel des jeux, police
├── Fond : préréglages, motifs animés (direction, vitesse), image ou vidéo importée
├── Sons : effets et musique (on/off, volume), sons perso
├── Manette : style des boutons, bouton qui valide, combo du menu d'import
├── Émulateurs : émulateur par console, icône perso
├── Double écran : rôle du second écran
├── Infos des jeux : champs affichés
└── Aide : revoir le guide de démarrage
```

### 1.2 Les trois modes du menu principal

| Mode | Ce qu'on voit | Pour qui |
|---|---|---|
| **Carrousel** | Gros rectangles, un par console, défilement gauche-droite, nom + infos sous la carte | Mode par défaut, le plus lisible sur 3,5" à 6" |
| **PSP (XMB)** | Rangée d'icônes horizontale, liste des jeux verticale sous l'icône | Nostalgiques, gros catalogues : on lance un jeu sans changer d'écran |
| **Grille** | Petits carrés, plusieurs lignes | Beaucoup de consoles, écrans 4:3 / 1:1 (RG Cube) |

### 1.3 Ce que la maquette montre déjà

- Les 3 sections (Accueil, Émulateurs, Applis) avec L / R, la roue des paramètres en haut à droite.
- **Accueil** : cases libres ; appuyer sur une case vide ouvre le choix jeu / appli / dossier / raccourci système.
- **Émulateurs** : 3 modes (carrousel, PSP, grille), 4 styles de thème, onglet **Dossiers** à côté (touche Y).
- **Applis** : grille de toutes les applis et recherche (touche Y), insensible aux accents.
- **Appui long** (Entrée maintenue, A maintenu ou doigt) sur un jeu, une console, un dossier ou une appli : modifier le nom, l'image, la description, l'année, le genre.
- Forme des icônes (carré, arrondi, rond, 16:9, 3:4), contour (aucun, verre liquide, couleur de la console), taille.
- Affichage des jeux en liste ou en grille de jaquettes, visuel en boîte ou en **CD / cartouche**.
- Police (moderne, simple, pixel), fonds animés en carrés ou en ronds avec direction et vitesse réglables, import d'image ou de vidéo.
- Masquer les indications des boutons et le bouton +.
- Bouton + d'import (ROMs, émulateurs à installer, dossiers, raccourcis, guides), aussi ouvert par le combo L + R ou Select + Start.
- Guide de premier lancement, optionnel, à revoir depuis les paramètres.
- Sons et musique réglables, import de ses propres sons.
- Icônes Xbox / Nintendo / PlayStation **et**, séparément, le choix du bouton qui valide.
- Double écran avec deux rôles pour l'écran du bas : fiche détaillée ou navigation tactile.

---

## 2. Les améliorations, avec les arguments

Classées par impact. Les 6 premières devraient être dans la v1.

### 2.1 Séparer « icônes des boutons » et « bouton qui valide »

Ton idée « changer A/B Nintendo, Xbox, PlayStation » mélange deux réglages différents :

1. **Le style des icônes** affichées (A vert Xbox, ✕ bleu PlayStation, A/B Nintendo).
2. **La position physique** du bouton qui valide (bas ou droite).

**Argument :** selon les machines, les boutons sont marqués à la Nintendo (A à droite) ou à la Xbox (A en bas), et certaines permettent même d'inverser la disposition dans leurs réglages. Un joueur peut vouloir les icônes PlayStation tout en validant avec le bouton du bas. Si les deux sont liés, une des combinaisons est impossible et l'utilisateur affiche des icônes fausses. La maquette fait déjà la différence : le bouton du bas est toujours « A » côté Xbox, « B » côté Nintendo, « ✕ » côté PlayStation.

**Bonus :** détecter la manette au premier lancement (`InputDevice.getName()`, vendor/product ID) et proposer le bon préréglage. L'utilisateur n'a rien à configurer dans 90 % des cas.

### 2.2 Collections intelligentes plutôt que manuelles

Tu proposes « tous les Sonic, tous les jeux de combat ». À la main, c'est intenable sur 3 000 jeux.

**Proposition :** deux types de collections.
- **Manuelle** : on ajoute un jeu avec un appui long (favoris, « à finir »…).
- **Intelligente** : une règle. `titre contient "Sonic"`, `genre = Combat`, `joueurs ≥ 2`, `année entre 1990 et 1999`, `console ∈ {PS1, PS2}`, combinables en ET/OU.

**Argument :** une collection intelligente se remplit toute seule quand on ajoute des ROMs. Le genre et le nombre de joueurs viennent du scraping (voir 2.4), donc ça ne coûte rien à l'utilisateur. Collections auto à livrer d'office : *Récemment joués*, *Favoris*, *Multijoueur*, *Jamais lancés*, *Les plus joués*.

### 2.3 Une rangée « Reprendre » sur l'accueil

**Proposition :** au-dessus ou en dessous du carrousel, les 5 derniers jeux lancés, toutes consoles confondues, avec la capture du dernier état de sauvegarde si elle existe (RetroArch écrit une `.png` à côté de chaque save state).

**Argument :** c'est l'action la plus fréquente sur une console portable : reprendre ce qu'on faisait. Aujourd'hui il faut 3 à 4 appuis (console → défiler → jeu). Avec la rangée, c'est 1. C'est ce que font la Switch et le Steam Deck, et ce qui manque le plus à ES-DE.

### 2.4 Ne pas réinventer le scraping : lire ce qui existe déjà

Pour « infos du jeu, titre, description, boîtes » :

- **Importer les données ES-DE** (`gamelist.xml` + dossier `downloaded_media`). La plupart des utilisateurs de handheld ont déjà passé des heures à scraper avec ES-DE ou Skraper. Les relire, c'est récupérer leur bibliothèque en 10 secondes.
- **Scraper intégré** via ScreenScraper (gratuit avec compte, le plus complet pour le rétro), IGDB ou TheGamesDB en secours. Identifier par hash CRC/MD5 pour les cartouches, par nom pour les ISO lourds.
- **Édition manuelle** de chaque fiche (titre, description, boîte, genre, année) qui n'est **jamais écrasée** par un nouveau scraping.

**Argument :** le scraping est la partie la plus longue et la plus fragile d'un frontend. En la rendant compatible avec l'existant, tu supprimes la plus grosse barrière à l'adoption : « je ne vais pas tout refaire ».

### 2.5 Choisir son émulateur par console, et par jeu

**Proposition :** chaque console a un émulateur par défaut (avec son icône, remplaçable par ta propre image, comme tu l'as demandé), et chaque jeu peut avoir une exception. Exemple : la PS2 sur NetherSX2, sauf un jeu qui tourne mieux ailleurs ; la GBA sur RetroArch avec le cœur mGBA.

**Argument :** sur Android, aucun émulateur n'est le meilleur pour tous les jeux. ES-DE le permet et c'est une des raisons pour lesquelles les gens y restent. Sans ça, Kapsul serait limité aux joueurs occasionnels.

**Technique :** un fichier de règles de lancement (package, activité, extras de l'Intent) livré avec l'app et mis à jour à part, parce que les émulateurs changent de nom de package (Citra → Lime3DS → Azahar, Yuzu → forks…).

### 2.6 Second écran : des rôles, et savoir s'effacer

Sur une console double écran (AYN Thor, AYANEO Pocket DS…), l'écran du bas doit avoir un **rôle choisi** :

| Rôle | Contenu de l'écran du bas |
|---|---|
| Fiche détaillée | Boîte, description, temps de jeu du jeu sélectionné (dans la maquette) |
| Navigation tactile | Liste ou grille cliquable des éléments affichés en haut (dans la maquette) |
| Vitrine | Vidéo de gameplay ou capture du jeu sélectionné |
| Éteint | Économie de batterie |

**Règle essentielle :** quand on lance un émulateur DS/3DS qui gère lui-même les deux écrans, Kapsul doit **libérer l'écran du bas** immédiatement. Sinon le jeu ne s'affiche que sur un écran.

**Argument :** sans rôle clair, un second écran est soit vide, soit un doublon. Les machines double écran sont précisément celles qu'on achète pour la DS et la 3DS : rater ce cas tue l'intérêt.

### 2.7 Thèmes sous forme de packs partageables

Tes styles « logo sobre, console, personnage, logo de la console » ne devraient pas être codés en dur. **Proposition :** un thème est un dossier zip :

```
mon-theme.kapsul/
├── theme.json           ← couleurs, polices, mode par défaut, sons
├── systems/ps2/
│   ├── logo.svg
│   ├── console.png
│   ├── personnage.png   ← le style "personnage" utilise cette image
│   └── fond.mp4
├── sounds/move.ogg, confirm.ogg, back.ogg
└── music/menu.ogg
```

**Arguments :**
- **Juridique** : les logos et personnages Nintendo, Sony ou Sega sont des marques déposées. Kapsul ne doit pas les livrer. Le pack par défaut utilise des silhouettes génériques (comme la maquette), et la communauté crée les packs « officiels ».
- **Communauté** : c'est ce qui a fait vivre ES-DE, Pegasus et Daijishō. Un format simple et documenté = des dizaines de thèmes gratuits sans que tu les dessines.
- **Ta demande de personnalisation** (fond, sons, icônes) devient un cas particulier : modifier un réglage crée un thème « Perso » qui surcharge le thème actif.

### 2.8 La couleur de la console comme fil conducteur

Dans la maquette, le fond se teinte de la couleur de la console sélectionnée (bleu PS2, rouge Switch, orange Dreamcast) et la boîte de chaque jeu reprend le bandeau de sa console.

**Argument :** c'est un repère qui ne coûte presque rien à l'écran (pas d'image à charger) et qui aide à savoir où on est sans lire. Utile en mode PSP où les icônes sont petites.

### 2.9 Fond vidéo : oui, mais avec des garde-fous

**Proposition :** autoriser la vidéo, mais la mettre en pause pendant le défilement rapide, la couper à 20 % de batterie et la limiter à 720p / 30 i/s.

**Argument :** une vidéo en boucle consomme de la batterie et du processeur. Sur une puce d'entrée de gamme (Unisoc T618, Dimensity 900), elle peut faire saccader le carrousel. Un launcher qui rame, on le désinstalle. Les fonds animés légers (dégradés, vagues comme le mode PSP) donnent 80 % de l'effet pour 5 % du coût.

### 2.10 Sons : par défaut discrets, et un volume séparé du système

**Proposition :** trois curseurs indépendants du volume Android : effets, musique, prévisualisations vidéo. Musique de fond coupée par défaut, pause automatique quand un casque Bluetooth se déconnecte, ou quand une autre app joue de l'audio (gestion du focus audio).

**Argument :** le premier réflexe de beaucoup d'utilisateurs est de couper la musique d'un launcher. Il vaut mieux qu'ils l'activent par choix. Le focus audio évite de jouer par-dessus Spotify ou une vidéo.

### 2.11 Autres idées utiles, en vrac

- **Bouton « jeu au hasard »** (Select sur l'accueil) : très apprécié sur les gros catalogues.
- **Recherche à la manette** avec un clavier en grille et l'autocomplétion. Taper au stick est pénible, il faut 3 lettres max pour trouver un jeu.
- **Masquer les consoles vides** automatiquement, et permettre de réordonner les consoles (par date de sortie, constructeur, ou manuellement).
- **Temps de jeu** suivi par Kapsul pour les ROMs, et via `UsageStatsManager` pour les jeux Android.
- **Mode enfant** : une seule collection visible, Options verrouillées par un code.
- **Sauvegarde/restauration** de toute la config (thème, collections, fiches éditées) dans un fichier, pour changer de console sans tout refaire.
- **RetroAchievements** : afficher les succès d'un jeu sur la fiche (API publique).
- **Jeux Android en grand format** : utiliser la *bannière Android TV* (320×180, déjà au bon format pour les gros rectangles) quand l'app en fournit une, sinon une jaquette scrapée sur IGDB. Les icônes carrées étirées sont la première chose qui fait « cheap ».

### 2.12 Ce que je déconseille ou repousserais

- **Un « Quick Settings » maison** (luminosité, Wi‑Fi, mode performance) : sans root ni droits système, Android limite fortement ce qu'une app peut changer. Mieux vaut un raccourci vers les réglages du constructeur.
- **Inclure des ROMs, BIOS ou liens de téléchargement** : risque juridique et retrait du Play Store immédiat.
- **Trop de modes au lancement** : trois modes bien finis valent mieux que six moyens. Le mode « Grille » peut attendre la v1.1 si le temps manque.

---

## 3. Architecture technique proposée

### 3.1 Choix de la stack

| Besoin | Choix | Pourquoi |
|---|---|---|
| Langage | Kotlin | Standard Android, accès direct aux API système |
| Interface | Jetpack Compose + `androidx.tv` (foundation) | Gestion du focus à la manette déjà faite, animations fluides |
| Base de données | Room (SQLite) | Requêtes rapides sur des milliers de jeux, collections intelligentes = requêtes SQL |
| Réglages | DataStore | Asynchrone, typé |
| Images | Coil | Cache disque et mémoire, redimensionnement |
| Vidéo et audio | Media3 / ExoPlayer, SoundPool pour les effets | Faible latence pour les sons de menu |
| Tâches longues | WorkManager | Scan des ROMs et scraping en arrière-plan |

### 3.2 Modèle de données

```
System      (id, nom, fabricant, année, couleur, dossiers_roms, extensions, emulateur_defaut,
             image_perso, fond_perso)
Game        (id, system_id, chemin, hash, titre, description, année, genre, joueurs,
             developpeur, boite, support, capture, video, fond_perso, temps_de_jeu,
             dernier_lancement, champs_modifies_a_la_main)
Emulator    (id, nom, package, activite, modele_intent, icone_perso, source_maj)
Folder      (id, parent_id, nom, type[manuel|regle], regle_json, image, couleur, media_anime, ordre)
FolderGame  (folder_id, game_id)
Genre       (id, nom, predefini)
HomeSlot    (position, type[jeu|appli|dossier|raccourci], ref, image_perso)
Theme       (id, chemin, partie[consoles|jeux|complet], actif)
```

`champs_modifies_a_la_main` sert à ne jamais écraser une fiche éditée lors d'un nouveau scraping.

### 3.3 Points délicats côté Android

1. **Être le launcher par défaut** : `intent-filter` avec `CATEGORY_HOME` et `CATEGORY_DEFAULT`. Gérer le bouton Home quand on est déjà sur l'accueil (retour au premier élément).
2. **Accès aux ROMs** : depuis Android 11, le stockage est cloisonné. Utiliser le Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) et passer les fichiers aux émulateurs en `content://` avec `FLAG_GRANT_READ_URI_PERMISSION`. Certains émulateurs exigent un chemin de fichier : le fichier de règles de lancement indique lequel utiliser pour chacun.
3. **Lancer RetroArch** : Intent explicite vers son activité avec les extras `ROM`, `LIBRETRO` (chemin du cœur) et `CONFIGFILE`. Les émulateurs autonomes ont chacun leur format, d'où le fichier de règles (2.5).
4. **Double écran** : `DisplayManager.getDisplays()` pour détecter le second écran, puis soit une `Presentation` (simple, pour la fiche détaillée), soit une seconde activité lancée avec `ActivityOptions.setLaunchDisplayId()` (pour la navigation tactile). Écouter `DisplayListener` pour gérer le branchement/la fermeture du clapet.
5. **Lister les jeux Android** : `PackageManager` + `ApplicationInfo.CATEGORY_GAME`, complété par une liste maintenue (beaucoup de jeux ne déclarent pas la catégorie) et un tri manuel « c'est un jeu / ce n'est pas un jeu ». Depuis Android 11, déclarer les `<queries>` nécessaires.
6. **Performances** : précalculer des miniatures à la taille d'affichage, ne jamais décoder une boîte en pleine résolution dans une liste, viser 60 i/s sur une puce d'entrée de gamme. Tester tôt sur la machine la plus faible visée.

### 3.4 Format des écrans à prévoir

Les handhelds Android vont du 4:3 (Retroid Pocket Flip de 1re génération), au 1:1 (Anbernic RG Cube), au 16:9 (Odin 2, Thor). **Mettre en page en fonction du ratio, pas de la taille en pixels** : le carrousel à 16:9, la grille en 1:1, le mode PSP partout. La maquette utilise déjà des unités relatives à la largeur de l'écran pour cette raison.

---

## 4. Feuille de route

| Version | Contenu | Objectif |
|---|---|---|
| **v0.1** | Launcher HOME, 3 sections (Accueil, Émulateurs, Applis), carrousel, scan d'un dossier de ROMs par console, lancement RetroArch + 4 émulateurs autonomes, jeux Android, recherche d'applis | Utilisable au quotidien par toi |
| **v0.2** | Import ES-DE, fiches de jeu et appui long pour les modifier (avec recadrage), icônes manette + bouton de validation séparé, sons et musique réglables, guide de démarrage | Tester avec 5 à 10 personnes |
| **v0.3** | Page de garde à cases libres, dossiers (manuels + règles) et genres, mode PSP, formes d'icônes, émulateur par jeu, bouton + | Premiers retours publics (Reddit r/SBCGaming, Discord Retro Handhelds) |
| **v0.4** | Double écran (fiche + navigation), fonds animés, image/vidéo, fond par console, polices importées, contour verre | Machines double écran |
| **v1.0** | Packs de thèmes (consoles / jeux séparés), scraper intégré, mode Grille, CD / cartouche, installation d'émulateurs, sauvegarde de config, recherche globale | Publication Play Store / GitHub |
| **Plus tard** | Modèles 3D par jeu, consoles réalistes en 3D | Seulement si la demande est forte (voir 6.4) |

**Conseil de méthode :** publie tôt une APK sur GitHub et récolte les retours sur une ou deux machines populaires (Retroid Pocket 5, AYN Odin 2) avant d'élargir. Les bugs de manette et d'écran sont propres à chaque appareil : ils ne se découvrent qu'entre les mains des gens.

---

## 5. Comment se démarquer de l'existant

| Launcher | Force | Faiblesse dont Kapsul peut profiter |
|---|---|---|
| ES-DE | Très complet, thèmes, scraping | Interface dense, réglages techniques, payant sur Android |
| Daijishō | Joli, gratuit | Mises à jour irrégulières, configuration des émulateurs pénible |
| Beacon | Simple, moderne | Personnalisation limitée |
| Pegasus | Thèmes très libres | Développement lent, peu accessible |

**Positionnement proposé pour Kapsul :** *aussi simple que Beacon au premier lancement, aussi personnalisable qu'ES-DE quand on creuse, et le seul pensé dès le départ pour le double écran.* Les trois arguments clés à mettre en avant : import ES-DE en un clic, collections intelligentes, double écran.

---

## 6. Ton cahier des charges « Frontend customization features » : avis point par point

Chaque point de ton document, son état dans la maquette, et mon conseil quand j'en ai un. Ce qui n'est pas commenté me paraît bon tel quel.

### 6.1 Structure de l'application

| Ta demande | Maquette | Avis |
|---|---|---|
| Trois sections : page de garde, émulateurs, applications | Fait | Très bon choix : c'est la structure de la Switch et du Steam Deck, donc déjà familière. Je conseille d'ouvrir sur **Accueil** quand Kapsul est le launcher par défaut, et de laisser choisir la section de départ. |
| Paramètres via une icône en haut à droite | Fait, plus Start | Garde les deux : l'icône pour le tactile, Start pour la manette. Une icône seule oblige à lâcher la manette. |
| Navigation L/R pour changer de catégorie | Fait | Afficher les lettres L / R (ou LB / RB, L1 / R1) de chaque côté des onglets, comme dans la maquette : on comprend sans tutoriel. |
| Launcher par défaut, accès facile aux apps système | Fait (raccourcis système sur l'accueil) | Prévoir une sortie de secours : un appui long sur Home ou une case « Réglages Android » qu'on ne peut pas supprimer. Si l'utilisateur casse sa config, il doit pouvoir revenir au launcher d'origine. |

### 6.2 Customisation de l'interface

| Ta demande | Maquette | Avis |
|---|---|---|
| Infos du jeu optionnelles (toggles) | Fait | — |
| Appui long pour modifier nom, image, description, année | Fait (+ genre, favori) | **Ajoute un bouton dédié** en plus de l'appui long (Y ou Select = « options de l'élément »). À la manette, maintenir A est lent et peu découvrable. Le Steam Deck et la Switch utilisent un bouton de menu contextuel. |
| Forme des icônes : carré, arrondi, rond, 16:9, 3:4, dimensions en pixels | Fait, sauf pixels | **Remplace les pixels par une taille relative** (nombre de colonnes, ou % de l'écran). Une même valeur en pixels donne une icône énorme sur un écran 720p et minuscule sur un 1080p. Un thème réglé en pixels ne se partage pas d'une console à l'autre. |
| Contour « verre liquide », import d'image de contour | Verre fait (effet statique) | Un vrai flou en temps réel derrière chaque icône coûte cher au GPU des puces d'entrée de gamme. L'effet de la maquette (reflet et bordure dessinés) donne le même rendu pour presque rien. Réserve le vrai flou aux machines récentes (`RenderEffect`, Android 12+). Pour le contour importé, utilise une image **9-patch** : elle s'étire proprement sur toutes les formes d'icônes. |
| Tailles et nombre d'icônes par ligne | Fait (3 tailles) | — |
| Masquer des éléments (indications des boutons…) | Fait (indications, bouton +) | Regroupe-les dans un **mode épuré** qui masque tout d'un coup, en plus des réglages un par un. |
| Mode manette Xbox ou Nintendo (A/B) | Fait | Voir 2.1 : sépare le style des icônes et le bouton qui valide. |

### 6.3 Thèmes et fonds

| Ta demande | Maquette | Avis |
|---|---|---|
| Polices : taille, couleur, import | 3 polices au choix | À l'import, vérifie que la police contient les accents et les caractères japonais (Ōkami, Pokémon). Sinon, prévois une police de secours automatique, pour ne pas afficher des carrés vides à la place des lettres. |
| Fonds : couleurs, motifs (carrés, ronds), direction et vitesse, vidéo | Fait | Mets l'animation en pause quand un jeu est lancé et quand l'écran est éteint : elle n'a pas à consommer de batterie en arrière-plan. |
| Fond par console ou par jeu (inspiré de Yisoo) | Teinte par console faite | Pour les jeux, réutilise les *fanarts* du scraping : ScreenScraper en fournit pour beaucoup de jeux, donc l'utilisateur n'a rien à chercher. |
| Thèmes complets créés par l'utilisateur, choix séparé pour les consoles et les ROMs | Fait (« Style des consoles » et « Affichage / Visuel des jeux ») | Le format de pack (2.7) peut avoir deux parties indépendantes, `consoles/` et `jeux/`, pour mélanger deux thèmes. |
| Modèles 3D par jeu, consoles réalistes en 3D, CD ou cartouche | CD / cartouche fait | Voir 6.4. |
| Import d'image avec recadrage | Import fait, pas de recadrage | Indispensable : les images trouvées sur Internet n'ont jamais le bon format. Une bibliothèque comme uCrop le fait très bien, inutile de la recoder. |
| Musique et bruitages en MP3, WAV… | Fait | Pour les bruitages, privilégie OGG ou WAV : un MP3 joué par SoundPool peut avoir un léger retard, très visible sur un son de déplacement. |

### 6.4 Le cas des modèles 3D

C'est la seule idée du document que je repousserais, pour trois raisons :

1. **Il n'existe pas de base de modèles 3D par jeu.** Il faudrait que chaque utilisateur fabrique ou trouve ses modèles.
2. **Le coût** : un moteur 3D (Filament, SceneView) alourdit l'app et vide la batterie, alors qu'un launcher doit être léger.
3. **Une alternative donne 80 % de l'effet** : ScreenScraper fournit des boîtes en 3D déjà rendues (`box-3D`) et des images de support (CD, cartouche). Une boîte qui pivote légèrement au survol, avec la tranche et le dos, se fait en 2D.

Le style 3DS (petite scène animée par jeu) peut revenir plus tard sous forme de **vidéo courte** dans un pack de thème : même résultat visuel, coût bien plus faible.

### 6.5 Organisation des jeux et dossiers

| Ta demande | Maquette | Avis |
|---|---|---|
| Dossiers et sous-dossiers | Dossiers faits | **Limite la profondeur à 2 niveaux** et affiche le chemin (Dossiers › Rétro › 16-bit). Au-delà, naviguer à la manette devient pénible et on se perd. |
| Onglet « Dossier » à côté d'« Émulateur » | Fait (touche Y) | — |
| Genres prédéfinis + personnalisés | Fait (genre modifiable, dossiers par genre) | Les genres prédéfinis doivent venir du scraping. Les genres perso s'ajoutent dans la fiche du jeu, comme dans la maquette (liste de suggestions). |
| Page de garde : appui sur une case vide → pop-up (jeu, app, dossier, raccourci) | Fait | — |
| Dossiers personnalisables : nom, image, couleur, GIF / vidéo | Nom et image faits | Pour les GIF, préfère une courte vidéo MP4 ou WebP animé : c'est 5 à 10 fois plus léger qu'un GIF pour la même animation. |
| Recherche d'applis et de jeux | Applis faite | Fais **une seule recherche globale** (applis + jeux + dossiers) plutôt qu'une par section : on ne sait pas toujours si ce qu'on cherche est une appli ou un jeu (Stardew Valley existe dans les deux). |

### 6.6 Onboarding et accessibilité

| Ta demande | Maquette | Avis |
|---|---|---|
| Pop-up au premier lancement, guide optionnel | Fait | — |
| Guide interactif (émulateurs, ROMs, customisation) | Fait en 3 étapes | Reste à 3 ou 4 étapes maximum : un guide long est passé sans être lu. Les détails vont dans les guides par émulateur. |
| Bouton « + » en bas à droite, masquable | Fait | — |
| Base d'émulateurs téléchargeables (inspiré d'Obtainium) | Fait (liste) | **Attention au Play Store** : la permission d'installer des APK (`REQUEST_INSTALL_PACKAGES`) est réservée par Google aux applis dont c'est la fonction principale, et une appli qui l'utilise peut être refusée. Solution : dans la version Play Store, ouvrir la page officielle de l'émulateur (Play Store ou GitHub) ; dans la version GitHub, proposer l'installation complète. Ne jamais héberger les APK toi-même. |
| Guides / vidéos par émulateur | Fait (liste) | Renvoie vers les wikis officiels et garde un résumé texte hors ligne. Les vidéos YouTube deviennent vite obsolètes quand les émulateurs changent. |
| Combos de touches (ex. L+R pour le menu d'import) | Fait (L+R ou Select+Start) | Ces combos ne marchent que quand Kapsul est à l'écran. Pendant une partie, l'émulateur reçoit les touches : les intercepter demanderait un service d'accessibilité, très surveillé par Google. Évite aussi les combos déjà pris par RetroArch (Select + Start ouvre souvent son menu en jeu). |

### 6.7 Tes mots-clés : simplicité, clarté, sobriété, modernité, créativité

Ton document contient beaucoup d'options. C'est une force, à condition que **le launcher reste simple tant qu'on ne touche à rien**. Deux règles pour tenir ces mots-clés :

- **Des réglages par défaut qui suffisent** : carrousel, forme arrondie, pas de contour, pas de musique, fond teinté. Quelqu'un qui ne va jamais dans les paramètres doit trouver Kapsul beau et clair.
- **Un niveau « Avancé »** dans les paramètres : les options de base visibles (mode, thème, fond, sons, manette), le reste (dimensions, direction des motifs, combos, police importée) caché derrière « Plus d'options ». Sinon la page des paramètres devient le contraire de « sobre ».

