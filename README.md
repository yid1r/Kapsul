# Kapsul

Launcher Android pour consoles portables : pensé pour la manette, personnalisable de A à Z, compatible double écran.

- **[Concept et plan de construction](docs/CONCEPT.md)** : le modèle, les améliorations argumentées, l'architecture et la feuille de route.
- **[Cahier des charges](docs/CAHIER-DES-CHARGES.md)** : la liste des fonctionnalités voulues.
- **[Prototype interactif](prototype/index.html)** : ouvrir le fichier dans un navigateur. Flèches pour naviguer, Entrée pour valider (maintenir pour modifier), Échap pour revenir, Q / E pour changer de section, O pour les paramètres. Une manette branchée fonctionne aussi.

## Application Android (v0.1)

Le code est dans `android/` (Kotlin, Jetpack Compose). Pour compiler : installer le SDK Android, puis `cd android && ./gradlew assembleRelease`. L'APK se trouve dans `android/app/build/outputs/apk/release/`. GitHub Actions compile aussi l'APK à chaque modification de `android/` (onglet Actions, artefact `kapsul-apk`).

Ce que fait la v0.1 :
- Trois sections (Accueil, Émulateurs, Applis) avec L / R, à la manette ou au toucher.
- Peut être choisi comme écran d'accueil d'Android.
- Émulateurs : carrousel des consoles. On choisit un dossier de jeux par console (bouton Y), Kapsul trouve les ROMs et les ouvre avec l'émulateur installé, ou laisse Android proposer un choix.
- GBA, SNES et Mega Drive se lancent dans RetroArch avec le cœur choisi dans les paramètres (mGBA, Snes9x et Genesis Plus GX par défaut). Le cœur doit être téléchargé une fois dans RetroArch, et le dossier des jeux doit être sur la mémoire interne ou la carte SD.
- Jeux Android détectés automatiquement.
- Applis : toutes les applis, recherche, épinglage à l'accueil (X ou appui long).
- Paramètres (Start) : style des boutons Xbox / Nintendo / PlayStation, bouton qui valide, choix du launcher par défaut.
