# Plan d’intégration de Google Drive dans Voice

**Je recommande le téléchargement temporaire du livre en cours, avec un cache limité à un seul livre et une suppression à la demande.**

Cette solution offre la meilleure garantie de continuité en cas de coupure réseau. Elle permet aussi de conserver le lecteur audio actuel de Voice et de limiter les risques de régression.

J’ai analysé le dépôt `Voice-Drive`, notamment les modules de stockage, de synchronisation, de bibliothèque et de lecture audio.

**Aucun fichier n’a été modifié lors de l’analyse.** Je reste dans la phase de conception.

---

## 1. Analyse de l’architecture actuelle de Voice

### 1.1. Les livres locaux

Voice utilise le mécanisme Android **Storage Access Framework (SAF)** pour accéder aux fichiers et dossiers sélectionnés par l’utilisateur.

Le fonctionnement général est le suivant.

```text
Dossier sélectionné
        ↓
MediaScanner
        ↓
MediaAnalyzer
        ↓
Book + Chapter + métadonnées
        ↓
Base de données
        ↓
Bibliothèque
        ↓
Lecteur audio
```

Les principaux fichiers concernés sont les suivants.

| Fichier existant | Responsabilité |
|---|---|
| `core/scanner/.../MediaScanner.kt` | Découverte et actualisation des livres |
| `core/scanner/.../MediaAnalyzer.kt` | Analyse des fichiers audio et de leur durée |
| `core/scanner/.../BookFinder.kt` | Regroupement des fichiers en livres |
| `core/data/api/.../Book.kt` | Représentation d’un livre |
| `core/data/api/.../BookId.kt` | Identification du livre et de sa source |
| `core/data/api/.../Chapter.kt` | Représentation des pistes et chapitres |
| `core/data/impl/.../repo/BookRepositoryImpl.kt` | Gestion des livres enregistrés |
| `core/data/impl/.../repo/BookContentRepoImpl.kt` | Persistance et activation des livres |

Deux points sont particulièrement importants pour Google Drive.

- Un livre possède un identifiant persistant `BookId`.
- Chaque piste possède un `ChapterId` convertible en URI utilisable par le lecteur.

On peut donc ajouter une nouvelle source sans réécrire le lecteur.

Il faudra cependant protéger les livres Drive contre une désactivation accidentelle lors des analyses de dossiers locaux. Le scanner désactive les livres locaux qu’il ne retrouve plus.

### 1.2. Les sources distantes existantes

Voice prend déjà en charge plusieurs sources distantes.

| Source | Fonctionnement actuel |
|---|---|
| Audiobookshelf | Bibliothèque distante, streaming, téléchargements et synchronisation |
| Flux RSS | Résolution des URL des épisodes et lecture distante |
| Catalogue de séries audio | Gestion de contenus distants par identifiants spécifiques |

L’intégration **Audiobookshelf** constitue la meilleure référence pour notre projet.

Elle dispose déjà des composants suivants.

| Fichier existant | Responsabilité |
|---|---|
| `core/audiobookshelf/impl/.../sync/LibrarySync.kt` | Synchronisation de la bibliothèque |
| `core/audiobookshelf/impl/.../sync/BookMapping.kt` | Conversion des données distantes en livres Voice |
| `core/audiobookshelf/impl/.../download/AudiobookshelfMedia.kt` | Résolution des fichiers audio et cache Media3 |
| `core/audiobookshelf/impl/.../download/AudiobookshelfDownloads.kt` | Gestion des téléchargements |
| `core/audiobookshelf/impl/.../download/AudiobookshelfDownloadService.kt` | Téléchargements en arrière-plan |
| `core/audiobookshelf/impl/.../account/AccountStore.kt` | Gestion du compte |

Audiobookshelf utilise notamment les composants Media3 suivants.

- `SimpleCache`
- `CacheDataSource`
- `ProgressiveDownloader`
- `ResolvingDataSource`
- `OkHttpDataSource`

Son implémentation lit les données déjà téléchargées et utilise le réseau pour les données manquantes.

Le streaming seul ne remplit actuellement pas automatiquement ce cache.

**Je propose de reprendre les principes de cette architecture, en isolant complètement Google Drive d’Audiobookshelf.**

### 1.3. Le lecteur audio

Voice utilise **AndroidX Media3 et ExoPlayer**.

Les fichiers importants sont les suivants.

| Fichier existant | Responsabilité |
|---|---|
| `core/playback/impl/.../di/PlaybackModule.kt` | Configuration du lecteur et des sources audio |
| `core/playback/impl/.../player/VoicePlayer.kt` | Comportement du lecteur, navigation et reprise |
| `core/playback/impl/.../player/ChapterMarkPlayer.kt` | Gestion des chapitres internes |
| `core/playback/impl/.../session/MediaItemProvider.kt` | Création des éléments audio Media3 |
| `core/playback/impl/.../PlayerControllerImpl.kt` | Commandes de lecture |
| `core/playback/api/.../di/RemoteMediaDataSource.kt` | Point d’injection des sources distantes |

Dans `PlaybackModule.kt`, Voice configure déjà cette fabrique de sources audio.

```kotlin
DefaultDataSource.Factory(context, remoteDataSourceFactory)
```

Elle permet à Media3 de lire les fichiers locaux et de déléguer les sources distantes.

C’est un avantage décisif. Une fois le livre Drive téléchargé dans un répertoire privé de l’application, Voice peut le lire comme un fichier accessible localement.

Nous pourrons conserver directement les fonctions existantes.

- Retour en arrière automatique.
- Vitesse de lecture.
- Suppression des silences.
- Marque-pages.
- Position de lecture.
- Minuterie.
- Navigation entre les chapitres.
- Commandes Bluetooth et Android Auto.

### 1.4. Un point délicat dans le modèle actuel

Dans `BookId.kt`, Voice définit actuellement les propriétés suivantes.

```kotlin
public val BookId.isRemote: Boolean
  get() = value.startsWith("$AUDIOBOOKSHELF_SCHEME:")
```

```kotlin
public val BookId.isStreamed: Boolean
  get() = isRemote || isAudioSeries
```

Le nom `isRemote` peut induire en erreur. Il désigne spécifiquement Audiobookshelf.

Plusieurs composants s’appuient sur cette distinction pour synchroniser la progression, les marque-pages et les couvertures.

Il faudra donc introduire une propriété indépendante `isGoogleDrive` et distinguer explicitement les livres gérés hors du scanner local.

Je déconseille de simplement étendre `isRemote` à Google Drive. Cela risquerait de déclencher des comportements propres à Audiobookshelf.

---

## 2. Streaming ou téléchargement temporaire ?

### Comparaison

| Critère | Streaming direct | Téléchargement temporaire |
|---|---|---|
| Démarrage de la première écoute | Immédiat | Attente du téléchargement |
| Coupure réseau prolongée | Risque d’interruption | ✅ Aucun effet après téléchargement |
| Mode avion | Limité au contenu tamponné | ✅ Livre complet disponible |
| Retour en arrière | Peut nécessiter le réseau | ✅ Immédiat |
| Changement de chapitre | Peut nécessiter le réseau | ✅ Immédiat |
| Espace de stockage | Très faible | Taille d’un livre |
| Consommation réseau répétée | Possible | Une fois par téléchargement |
| Extraction des métadonnées | Plus complexe | Réutilisation du traitement local |
| Intégration dans Voice | Adaptation de la source distante | ✅ Lecteur actuel réutilisable |
| Complexité de maintenance | Plus élevée | Plus faible |

### Ma recommandation

**Télécharger intégralement le livre sélectionné avant la première écoute.**

Google Drive reste le stockage permanent de la bibliothèque. Le téléphone conserve uniquement une copie temporaire du livre préparé pour l’écoute.

```text
Google Drive personnel
│
├── Livre A
├── Livre B
├── Livre C
└── Livre D
         │
         │ Sélection du livre C
         ▼
Stockage privé de Voice
│
└── google-drive/
    └── Livre C
        ├── 01.mp3
        ├── 02.mp3
        └── 03.mp3
             │
             ▼
      Lecteur Voice existant
```

Une coupure réseau après le téléchargement n’aura aucun effet sur la lecture.

La contrepartie est qu’un livre de 800 Mo nécessite environ 800 Mo disponibles sur le téléphone. Un livre dépassant la capacité autorisée ne pourra pas être préparé.

### Comportement proposé pour le cache

| Événement | Comportement |
|---|---|
| Consultation de la bibliothèque | Téléchargement des métadonnées uniquement |
| Première ouverture d’un livre | Proposition de téléchargement avec affichage de sa taille |
| Téléchargement interrompu | Conservation de la partie récupérée |
| Retour du réseau | Reprise du téléchargement si possible |
| Livre entièrement téléchargé | Lecture disponible |
| Fermeture de Voice | Conservation du livre |
| Redémarrage du téléphone | Conservation du livre |
| Changement de livre Drive | Remplacement contrôlé du cache précédent |
| Livre terminé | Conservation jusqu’au remplacement ou à la suppression |
| Bouton « Vider le cache » | Suppression des fichiers audio Drive |
| Déconnexion | Suppression du cache et des informations de connexion |

La progression, les marque-pages et les préférences de lecture restent indépendants des fichiers audio temporaires.

Je recommande également de vérifier l’espace disponible avant chaque téléchargement et de conserver une marge de sécurité.

---

## 3. Architecture proposée

### 3.1. Des modules indépendants

Je propose de suivre l’organisation modulaire déjà utilisée par Voice.

```text
Voice
├── core/
│   ├── data/
│   ├── scanner/
│   ├── playback/
│   ├── audiobookshelf/
│   │
│   └── googledrive/             NOUVEAU
│       ├── api/
│       └── impl/
│
├── features/
│   ├── bookOverview/
│   ├── settings/
│   ├── playbackScreen/
│   │
│   └── googledrive/             NOUVEAU
│
└── app/
```

| Module | Responsabilité |
|---|---|
| `:core:googledrive:api` | Interfaces, modèles et états publics |
| `:core:googledrive:impl` | Authentification, API Drive, catalogue et téléchargements |
| `:features:googledrive` | Interface utilisateur Google Drive |
| `:core:data` | Identification des livres Drive |
| `:features:bookOverview` | Intégration à la bibliothèque |
| `:features:settings` | Accès aux réglages Google Drive |

Le module de lecture conserverait son fonctionnement actuel.

### 3.2. Accès Google Drive

Je recommande l’utilisation de **Google Drive API v3**, avec une autorisation OAuth 2.0.

Le seul droit Drive demandé sera le suivant.

```text
https://www.googleapis.com/auth/drive.readonly
```

Ce droit permet de lister et télécharger les fichiers sans les modifier.

Les principales opérations utilisées seront :

- `files.list` pour parcourir les dossiers.
- `files.get` pour consulter les métadonnées.
- `files.get?alt=media` pour télécharger un fichier.

Aucune opération de création, modification, déplacement ou suppression sur Drive ne sera implémentée.

**Attention :** `drive.readonly` donne techniquement accès en lecture à l’ensemble du Drive autorisé. L’application limitera son exploration au dossier sélectionné après sa configuration. Google ne fournit pas, avec ce droit, une restriction OAuth automatique à ce seul dossier.

Ce droit fait également partie des autorisations Google restreintes. Une publication publique pourra nécessiter une validation supplémentaire auprès de Google.

### 3.3. Configuration des identifiants

Aucun secret, jeton ou identifiant Google réel ne sera écrit directement dans les sources.

Je propose les règles suivantes.

- Projet Google Cloud personnel.
- Activation de Google Drive API.
- Enregistrement du client OAuth Android avec le nom du package et l’empreinte du certificat.
- Configuration des éventuels identifiants nécessaires via les propriétés Gradle locales ou les variables d’environnement.
- Aucun secret OAuth embarqué dans l’application.
- Aucun jeton dans les journaux.
- Gestion du renouvellement des autorisations par les mécanismes Android appropriés.

Voice possède déjà deux variantes principales, `foss` et `play`.

Pour préserver la compilation libre, je propose une implémentation Google Identity Services limitée à la variante `play`, avec une implémentation désactivée pour `foss`.

**Ce choix implique que la première version avec connexion Google nécessitera Google Play Services.** La variante FOSS restera compilable sans dépendance Google supplémentaire.

Si la disponibilité de Drive dans la variante FOSS est indispensable, il faudra choisir une authentification OAuth compatible dès la première étape.

### 3.4. Organisation des livres sur Drive

Pour une première version, je propose une convention simple.

```text
Mes livres audio/
│
├── Dune/
│   ├── 01.mp3
│   ├── 02.mp3
│   └── 03.mp3
│
├── Fondation/
│   └── Fondation.m4b
│
├── Le Petit Prince.mp3
│
└── Les Misérables.m4b
```

Règles proposées :

- Un sous-dossier représente un livre.
- Un fichier audio directement à la racine représente un livre.
- Les pistes sont triées naturellement, avec `2.mp3` avant `10.mp3`.
- Les fichiers incompatibles sont ignorés.
- Les formats MP3, M4A et M4B sont prioritaires.
- Le titre initial provient du nom du fichier ou du dossier.

Google Drive ne fournit pas systématiquement la durée audio, les chapitres intégrés et les métadonnées nécessaires au modèle `Book` de Voice.

Je propose donc une distinction entre **le catalogue Drive**, léger et consultable immédiatement, et **le livre préparé**, analysé après téléchargement.

Cela évite de télécharger toute la bibliothèque pour simplement afficher les titres.

### 3.5. Identifiants persistants

Chaque livre doit conserver la même identité après effacement et téléchargement de son cache.

Exemple de structure proposée :

```text
gdrive://<identifiant-compte>/<identifiant-livre>
```

L’identifiant du livre reposera sur celui du fichier ou du dossier Drive, avec isolation par compte.

L’identité des pistes et leurs emplacements locaux resteront déterministes.

Ainsi, le renommage d’un dossier ou le téléchargement suivant d’un même livre pourra conserver sa progression et ses marque-pages.

---

## 4. Plan de développement par étapes

Les étapes suivantes sont conçues pour produire chacune un résultat compilable et testable.

Le plan est validé. Après chaque étape, vérifier la compilation et les tests, pousser une branche et ouvrir une PR vers `main`. Activer la fusion automatique avec les contrôles GitHub requis. Sans contrôles obligatoires, attendre les résultats avant toute fusion.

### Convention pour les chemins

Pour garder les listes lisibles, j’utiliserai ces abréviations pour les chemins Kotlin.

| Abréviation | Répertoire |
|---|---|
| `D-API/` | `core/googledrive/api/src/main/kotlin/voice/core/googledrive/` |
| `D-IMPL/` | `core/googledrive/impl/src/main/kotlin/voice/core/googledrive/` |
| `D-UI/` | `features/googledrive/src/main/kotlin/voice/features/googledrive/` |
| `DATA/` | `core/data/api/src/main/kotlin/voice/core/data/` |
| `REPO/` | `core/data/impl/src/main/kotlin/voice/core/data/repo/` |
| `SCAN/` | `core/scanner/src/main/kotlin/voice/core/scanner/` |
| `BOOKS/` | `features/bookOverview/src/main/kotlin/voice/features/bookOverview/` |
| `SETTINGS/` | `features/settings/src/main/kotlin/voice/features/settings/` |

Pour les tests, le suffixe `-TEST` indique le même chemin avec `src/test/kotlin` à la place de `src/main/kotlin`.

Les noms des nouveaux fichiers constituent le découpage proposé. Les fichiers existants indiqués sont les points d’intégration identifiés dans le dépôt.

---

### Étape 0 — Établir une référence avant modification

**Objectif :** vérifier l’état actuel de Voice pour pouvoir détecter immédiatement une régression.

#### Fichiers à créer ou modifier

- `.github/workflows/drive-apk.yml` pour publier un APK téléchargeable après chaque push sur `main`.
- `app/build.gradle.kts` pour isoler l’application de test de Voice sur le téléphone.
- [docs/google-drive-setup.md](docs/google-drive-setup.md) pour préparer les secrets GitHub Actions depuis le téléphone et compléter les instructions OAuth à l’étape 2.
- `PLAN.md` pour consigner les décisions validées.

#### Vérifications

Compiler la version actuelle.

```bash
./gradlew :app:assembleFossDebug
```

Exécuter les tests des modules existants.

```bash
./gradlew :core:data:api:testDebugUnitTest \
          :core:data:impl:testDebugUnitTest \
          :core:scanner:testDebugUnitTest \
          :core:playback:impl:testDebugUnitTest \
          :core:audiobookshelf:impl:testDebugUnitTest
```

Tester manuellement un livre local MP3 et un M4B.

- Lecture et pause.
- Reprise après fermeture.
- Retour automatique.
- Changement de vitesse.
- Suppression des silences.
- Ajout et suppression de marque-pages.
- Changement de chapitre.

**Critère de validation :** disposer d’un état de référence documenté avant d’ajouter Drive.

---

### Étape 1 — Créer les modules Google Drive

**Objectif :** introduire l’ossature technique sans modifier le comportement utilisateur.

#### Fichiers à créer

```text
core/googledrive/api/build.gradle.kts
core/googledrive/impl/build.gradle.kts
features/googledrive/build.gradle.kts

D-API/DriveAccount.kt
D-API/DriveFolder.kt
D-API/DriveFile.kt
D-API/DriveAuth.kt
D-API/DriveLibrary.kt
D-API/DriveDownloads.kt
D-API/DriveDownloadState.kt

D-IMPL/DriveConfiguration.kt
D-IMPL/DriveModule.kt
```

#### Fichiers à modifier

```text
settings.gradle.kts
app/build.gradle.kts
gradle/libs.versions.toml
```

#### Travail prévu

- Déclarer les trois nouveaux modules.
- Configurer leurs dépendances.
- Utiliser Metro pour l’injection de dépendances, comme le reste de Voice.
- Définir les interfaces publiques.
- Prévoir le fonctionnement sans configuration Google.

#### Vérifications

```bash
./gradlew :core:googledrive:api:assembleDebug \
          :core:googledrive:impl:assembleDebug \
          :features:googledrive:assembleDebug \
          :app:assembleFossDebug
```

**Critère de validation :** Voice compile et fonctionne exactement comme avant.

---

### Étape 2 — Connexion Google en lecture seule

**Objectif :** permettre la connexion à un compte personnel et vérifier l’accès Drive.

#### Fichiers à créer

```text
D-IMPL/account/DriveAccountStore.kt
D-IMPL/account/DriveSession.kt
D-IMPL/http/DriveApi.kt
D-IMPL/http/DriveHttpClient.kt
D-IMPL/http/DriveModels.kt

app/src/play/kotlin/voice/googledrive/GoogleDriveAuth.kt
app/src/foss/kotlin/voice/googledrive/DisabledDriveAuth.kt

D-UI/DriveSettingsScreen.kt
D-UI/DriveSettingsViewModel.kt
D-UI/DriveSettingsViewState.kt
D-UI/DriveAuthorization.kt

docs/google-drive-setup.md

D-IMPL-TEST/account/DriveSessionTest.kt
D-IMPL-TEST/http/DriveApiTest.kt
```

#### Fichiers à modifier

```text
app/build.gradle.kts
gradle/libs.versions.toml
features/settings/build.gradle.kts
SETTINGS/views/LibrarySection.kt
SETTINGS/views/Settings.kt
core/strings/src/main/res/values/strings.xml
.gitignore
```

#### Travail prévu

- Ajouter une entrée Google Drive dans les réglages.
- Permettre le choix du compte.
- Demander exclusivement `drive.readonly`.
- Gérer l’annulation de la connexion.
- Gérer une autorisation expirée ou révoquée.
- Vérifier l’accès avec une requête de lecture.
- Documenter la configuration Google Cloud.

#### Vérifications

```bash
./gradlew :core:googledrive:impl:testDebugUnitTest \
          :app:assembleFossDebug
```

Avec la configuration Google disponible :

```bash
./gradlew :app:assemblePlayDebug
```

Tests manuels :

- Connexion acceptée.
- Connexion refusée.
- Téléphone hors ligne.
- Autorisation révoquée.
- Redémarrage de l’application.
- Vérification des permissions demandées.
- Vérification de l’absence de jeton dans les journaux.

La variante `play` exige déjà un fichier `app/src/play/google-services.json` dans ce dépôt. Il faudra disposer de cette configuration pour la tester réellement.

**Critère de validation :** Voice peut lire la liste des dossiers sans posséder de droit d’écriture.

---

### Étape 3 — Choix du dossier Google Drive

**Objectif :** sélectionner le dossier qui contient les livres audio.

#### Fichiers à créer

```text
D-IMPL/library/DriveFolderRepository.kt
D-IMPL/library/DriveFolderStore.kt
D-IMPL/library/DriveFilePager.kt

D-UI/folder/DriveFolderPicker.kt
D-UI/folder/DriveFolderPickerViewModel.kt
D-UI/folder/DriveFolderPickerState.kt

D-IMPL-TEST/library/DriveFolderRepositoryTest.kt
D-IMPL-TEST/library/DriveFilePagerTest.kt
```

#### Fichiers à modifier

```text
D-IMPL/http/DriveApi.kt
D-IMPL/http/DriveModels.kt
D-UI/DriveSettingsScreen.kt
D-UI/DriveSettingsViewModel.kt
D-UI/DriveSettingsViewState.kt
core/strings/src/main/res/values/strings.xml
```

#### Travail prévu

- Afficher les dossiers accessibles.
- Naviguer entre les sous-dossiers.
- Gérer la pagination Google Drive.
- Enregistrer l’identifiant du dossier sélectionné.
- Permettre son remplacement.
- Exclure les éléments placés dans la corbeille.

#### Vérifications

```bash
./gradlew :core:googledrive:impl:testDebugUnitTest \
          :features:googledrive:testDebugUnitTest \
          :app:assembleFossDebug
```

Tester les situations suivantes.

- Dossier vide.
- Dossier contenant plusieurs centaines d’éléments.
- Dossiers avec des noms identiques.
- Dossier renommé.
- Dossier supprimé depuis Google Drive.
- Coupure réseau pendant la navigation.
- Conservation du choix après redémarrage.

**Critère de validation :** le dossier est sélectionné et mémorisé sans téléchargement de fichiers audio.

---

### Étape 4 — Affichage du catalogue dans la bibliothèque

**Objectif :** rendre les livres Drive visibles sans remplir le stockage du téléphone.

#### Fichiers à créer

```text
D-API/DriveBook.kt
D-API/DriveTrack.kt

D-IMPL/library/DriveLibraryImpl.kt
D-IMPL/library/DriveCatalogStore.kt
D-IMPL/library/DriveBookDiscovery.kt
D-IMPL/library/DriveBookMapper.kt
D-IMPL/library/DriveTrackComparator.kt

D-UI/library/DriveLibrarySection.kt
D-UI/library/DriveBookRow.kt
D-UI/library/DriveLibraryViewModel.kt
D-UI/library/DriveLibraryViewState.kt

D-IMPL-TEST/library/DriveBookDiscoveryTest.kt
D-IMPL-TEST/library/DriveBookMapperTest.kt
D-IMPL-TEST/library/DriveTrackComparatorTest.kt
```

#### Fichiers à modifier

```text
features/bookOverview/build.gradle.kts
BOOKS/views/BookOverview.kt
BOOKS/overview/BookOverviewViewModel.kt
BOOKS/overview/BookOverviewViewState.kt
BOOKS/overview/LibrarySource.kt
BOOKS/views/LibraryFilterSheet.kt
core/strings/src/main/res/values/strings.xml
```

#### Travail prévu

- Analyser les noms, formats, tailles et identifiants Drive.
- Regrouper les fichiers en livres.
- Enregistrer localement ce catalogue léger.
- Ajouter une section Google Drive à la bibliothèque.
- Afficher les livres disponibles.
- Afficher leur taille.
- Permettre une actualisation manuelle.
- Conserver le dernier catalogue disponible hors connexion.

Exemple d’affichage envisagé :

```text
Bibliothèque

Livres sur cet appareil
─────────────────────────────
  Mon livre local
  Mon autre livre local

Google Drive
─────────────────────────────
  Dune                    ↓
  12 fichiers · 684 Mo

  Fondation               ↓
  1 fichier · 320 Mo

  Le Petit Prince         ↓
  1 fichier · 54 Mo
```

Les livres non téléchargés apparaîtront initialement dans une section dédiée, intégrée à la bibliothèque existante.

Cela évite d’insérer dans la base principale des livres dont la durée et les chapitres sont encore inconnus.

#### Vérifications

```bash
./gradlew :core:googledrive:impl:testDebugUnitTest \
          :features:googledrive:testDebugUnitTest \
          :features:bookOverview:testDebugUnitTest \
          :app:assembleFossDebug
```

Tests fonctionnels :

- Livre composé de plusieurs MP3.
- Livre M4B unique.
- Tri des pistes `1`, `2`, `10`.
- Noms contenant des accents.
- Fichiers non audio.
- Dossiers vides.
- Livres portant le même nom.
- Actualisation hors connexion.
- Vérification de l’absence de téléchargement audio pendant l’indexation.

**Critère de validation :** une bibliothèque Drive contenant plusieurs dizaines de gigaoctets reste consultable avec une consommation locale limitée aux métadonnées.

---

### Étape 5 — Téléchargement temporaire et cache

**Objectif :** préparer un livre complet pour une écoute hors connexion.

C’est le cœur technique de la fonctionnalité.

#### Fichiers à créer

```text
D-IMPL/download/DriveDownloadsImpl.kt
D-IMPL/download/DriveDownloadService.kt
D-IMPL/download/DriveFileDownloader.kt
D-IMPL/download/DriveDownloadNotifications.kt
D-IMPL/download/DriveDownloadStore.kt
D-IMPL/download/DriveCache.kt
D-IMPL/download/DriveCachePolicy.kt
D-IMPL/download/DriveStorageChecker.kt

D-UI/download/DriveDownloadDialog.kt
D-UI/download/DriveDownloadProgress.kt

core/googledrive/impl/src/main/AndroidManifest.xml

D-IMPL-TEST/download/DriveFileDownloaderTest.kt
D-IMPL-TEST/download/DriveCacheTest.kt
D-IMPL-TEST/download/DriveCachePolicyTest.kt
D-IMPL-TEST/download/DriveStorageCheckerTest.kt
```

#### Fichiers à modifier

```text
core/googledrive/impl/build.gradle.kts
D-IMPL/http/DriveApi.kt
D-API/DriveDownloads.kt
D-API/DriveDownloadState.kt
D-UI/library/DriveBookRow.kt
D-UI/library/DriveLibraryViewModel.kt
core/strings/src/main/res/values/strings.xml
```

#### Emplacement du cache

Je recommande d’utiliser le stockage privé suivant.

```text
context.noBackupFilesDir/google-drive/
```

Audiobookshelf utilise déjà `noBackupFilesDir` pour ses téléchargements internes.

Ce choix évite la sauvegarde Android des fichiers audio et limite le risque de suppression automatique par le système applicable au répertoire `cacheDir`.

Voice devra gérer explicitement la suppression de ces fichiers.

#### Comportement du téléchargement

```text
Sélection du livre
        ↓
Vérification de la taille
        ↓
Vérification de l’espace disponible
        ↓
Confirmation du remplacement éventuel
        ↓
Téléchargement dans des fichiers .part
        ↓
Vérification de la taille et de l’intégrité
        ↓
Validation des fichiers
        ↓
Livre prêt pour l’analyse
```

Le téléchargement devra également gérer :

- La progression en pourcentage.
- Une notification en arrière-plan.
- L’annulation.
- Les erreurs réseau.
- La reprise HTTP avec `Range`, lorsque possible.
- Le renouvellement des autorisations.
- Le changement de version d’un fichier distant pendant la reprise.
- La limitation du stockage à un livre.

Lors du remplacement, Voice devra empêcher la suppression d’un fichier encore utilisé par le lecteur.

#### Vérifications

```bash
./gradlew :core:googledrive:impl:testDebugUnitTest \
          :features:googledrive:testDebugUnitTest \
          :app:assembleFossDebug
```

| Test | Résultat attendu |
|---|---|
| Téléchargement normal | Fichiers complets et vérifiés |
| Coupure à 50 % | État récupérable et reprise possible |
| Fermeture de Voice | Téléchargement récupérable |
| Stockage insuffisant | Message explicite avant téléchargement |
| Annulation | Nettoyage des fichiers partiels sur demande |
| Téléchargement du livre B après A | Aucun cumul permanent des deux livres |
| Suppression du cache | Aucun fichier local utilisateur supprimé |
| Réponse Google 401 | Renouvellement ou nouvelle autorisation |
| Réponse Google 429 | Attente et nouvelle tentative limitée |

**Critère de validation :** Voice peut télécharger un livre complet, reprendre un téléchargement interrompu et libérer l’espace occupé.

---

### Étape 6 — Intégration au lecteur existant

**Objectif :** lire un livre Drive avec toutes les fonctions habituelles de Voice.

#### Fichiers à créer

```text
D-IMPL/library/DriveBookImporter.kt
D-IMPL/library/DriveBookIdentity.kt
D-IMPL/library/DriveBookLifecycle.kt

SCAN/DownloadedBookAnalyzer.kt

D-IMPL-TEST/library/DriveBookImporterTest.kt
D-IMPL-TEST/library/DriveBookIdentityTest.kt
D-IMPL-TEST/library/DriveBookLifecycleTest.kt

SCAN-TEST/DownloadedBookAnalyzerTest.kt
```

#### Fichiers à modifier

```text
core/googledrive/impl/build.gradle.kts
core/scanner/build.gradle.kts

DATA/BookId.kt
DATA-TEST/BookIdTest.kt

SCAN/MediaScanner.kt
REPO/BookContentRepoImpl.kt
REPO/BookRepositoryImpl.kt

BOOKS/overview/LibrarySource.kt
BOOKS/bottomSheet/BottomSheetViewModel.kt
BOOKS/bottomSheet/EditBookBottomSheetState.kt
BOOKS/bottomSheet/BookActionsContent.kt
BOOKS/select/SelectedBooksEditor.kt
BOOKS/editBook/EditBookState.kt

D-UI/library/DriveLibraryViewModel.kt
core/strings/src/main/res/values/strings.xml
```

#### Travail prévu

1. Analyser les fichiers téléchargés.
2. Extraire leur durée réelle.
3. Extraire les chapitres intégrés des M4B.
4. Construire les objets `Book` et `Chapter`.
5. Enregistrer le livre avec son identifiant Drive stable.
6. Fournir au lecteur les URI des fichiers privés téléchargés.
7. Utiliser les commandes de lecture existantes.
8. Protéger les livres Drive des analyses de dossiers locaux.

Pour l’analyse des fichiers, il faudra exposer un point d’entrée dédié dans `core/scanner`. L’analyseur actuel travaille avec `CachedDocumentFile`. Il faudra vérifier sa compatibilité avec les fichiers privés et adapter uniquement cette couche si nécessaire.

#### Fichiers du lecteur à conserver inchangés

L’objectif explicite est de ne pas modifier les fichiers suivants.

```text
core/playback/impl/.../player/VoicePlayer.kt
core/playback/impl/.../player/ChapterMarkPlayer.kt
core/playback/impl/.../di/PlaybackModule.kt
core/playback/impl/.../session/MediaItemProvider.kt
core/playback/impl/.../PlayerControllerImpl.kt
```

Les URI locales des copies téléchargées permettent en principe cette intégration. Les tests devront le confirmer.

#### Préservation de la progression

En cas de suppression du cache :

- Les fichiers audio disparaissent.
- Le livre préparé devient indisponible pour la lecture.
- Sa position reste enregistrée.
- Ses marque-pages restent enregistrés.
- Le catalogue Drive conserve son entrée.

Lors d’un nouveau téléchargement, Voice réassocie les fichiers au même livre.

#### Vérifications

```bash
./gradlew :core:data:api:testDebugUnitTest \
          :core:data:impl:testDebugUnitTest \
          :core:scanner:testDebugUnitTest \
          :core:googledrive:impl:testDebugUnitTest \
          :core:playback:impl:testDebugUnitTest \
          :features:bookOverview:testDebugUnitTest \
          :app:assembleFossDebug
```

Tests sur un téléphone ou un émulateur :

| Fonction | Test attendu |
|---|---|
| Lecture | Démarrage du fichier téléchargé |
| Mode avion | Lecture complète sans réseau |
| Retour automatique | Même comportement qu’un livre local |
| Vitesse | Lecture à 1×, 1,5× et 2× |
| Suppression des silences | Fonctionnement identique au lecteur existant |
| Marque-pages | Création, modification et navigation |
| Chapitres M4B | Navigation correcte |
| Livre multi-MP3 | Passage automatique au fichier suivant |
| Redémarrage | Reprise à la position précédente |
| Suppression puis téléchargement | Progression et marque-pages conservés |
| Analyse des dossiers locaux | Livre Drive toujours présent |
| Livre local | Aucun changement de comportement |

**Critère de validation :** un livre Drive entièrement préparé se comporte comme un livre local, y compris en mode avion.

---

### Étape 7 — Réglages, suppression du cache et déconnexion

**Objectif :** donner un contrôle complet sur le stockage et le compte.

#### Fichiers à créer

```text
D-IMPL/account/DriveSignOut.kt
D-IMPL/download/DriveCacheCleaner.kt

D-UI/settings/DriveStorageSection.kt
D-UI/settings/DriveClearCacheDialog.kt
D-UI/settings/DriveDisconnectDialog.kt

D-IMPL-TEST/account/DriveSignOutTest.kt
D-IMPL-TEST/download/DriveCacheCleanerTest.kt
```

#### Fichiers à modifier

```text
D-UI/DriveSettingsScreen.kt
D-UI/DriveSettingsViewModel.kt
D-UI/DriveSettingsViewState.kt

D-IMPL/account/DriveAccountStore.kt
D-IMPL/library/DriveFolderStore.kt
D-IMPL/library/DriveCatalogStore.kt
D-IMPL/library/DriveBookLifecycle.kt

SETTINGS/views/LibrarySection.kt
core/strings/src/main/res/values/strings.xml
```

#### Interface proposée

```text
Google Drive
──────────────────────────────────

Compte
Connecté

Dossier
Mes livres audio              >

Bibliothèque
42 livres

[ Actualiser la bibliothèque ]

──────────────────────────────────
Stockage

Livre téléchargé
Dune

Espace utilisé
684 Mo

[ Vider le cache ]

──────────────────────────────────

[ Changer de dossier ]

[ Se déconnecter ]
```

#### Règles de suppression

| Donnée | Vider le cache | Déconnexion |
|---|---|---|
| Fichiers audio Drive temporaires | Supprimés | Supprimés |
| Fichiers partiels Drive | Supprimés | Supprimés |
| Catalogue Drive | Conservé | Supprimé |
| Autorisation Google | Conservée | Révoquée ou retirée |
| Dossier sélectionné | Conservé | Supprimé |
| Progression et marque-pages Drive | Conservés | Conservés localement, isolés par compte |
| Livres locaux | Inchangés | Inchangés |
| Téléchargements Audiobookshelf | Inchangés | Inchangés |
| Fichiers sur Google Drive | Inchangés | Inchangés |

La conservation des marque-pages après déconnexion est une décision proposée. Elle évite une perte de données lors d’une reconnexion ultérieure.

#### Vérifications

```bash
./gradlew :core:googledrive:impl:testDebugUnitTest \
          :features:googledrive:testDebugUnitTest \
          :features:settings:testDebugUnitTest \
          :app:assembleFossDebug
```

Tester notamment :

- Suppression du cache pendant une lecture Drive.
- Suppression pendant une lecture locale.
- Déconnexion pendant un téléchargement.
- Déconnexion sans accès réseau.
- Reconnexion au même compte.
- Connexion à un autre compte.
- Vérification de l’isolation des bibliothèques.
- Vérification des fichiers restants sur le téléphone.

**Critère de validation :** l’utilisateur peut récupérer tout l’espace occupé par Drive sans perdre ses livres locaux ni leurs données.

---

### Étape 8 — Tests de non-régression et validation finale

**Objectif :** garantir que l’intégration n’altère aucune fonction existante.

#### Fichiers de tests à créer

```text
D-IMPL-TEST/DriveIntegrationTest.kt
D-IMPL-TEST/DriveOfflinePlaybackTest.kt
D-IMPL-TEST/DriveCacheIsolationTest.kt

app/src/androidTest/kotlin/voice/googledrive/
    DriveLibraryIntegrationTest.kt
    DrivePlaybackIntegrationTest.kt
    DriveCacheIntegrationTest.kt
```

#### Tests existants à compléter si nécessaire

```text
core/data/api/src/test/kotlin/voice/core/data/
    BookIdTest.kt

core/data/impl/src/test/kotlin/voice/core/data/repo/
    BookRepositoryImplTest.kt

core/playback/impl/src/test/kotlin/voice/core/playback/player/
    VoicePlayerPauseTest.kt
    VoicePlayerNavigationTest.kt
    VoicePlayerHistoryTest.kt

core/playback/impl/src/test/kotlin/voice/core/playback/session/
    MediaItemProviderTest.kt
```

#### Compilation et tests complets

```bash
./gradlew :app:assembleFossDebug \
          :core:data:api:testDebugUnitTest \
          :core:data:impl:testDebugUnitTest \
          :core:scanner:testDebugUnitTest \
          :core:playback:impl:testDebugUnitTest \
          :core:audiobookshelf:impl:testDebugUnitTest \
          :core:googledrive:impl:testDebugUnitTest \
          :features:googledrive:testDebugUnitTest \
          :features:bookOverview:testDebugUnitTest
```

Puis, avec la configuration Google et un appareil compatibles :

```bash
./gradlew :app:assemblePlayDebug
```

```bash
./gradlew :app:connectedPlayDebugAndroidTest
```

#### Matrice de non-régression

| Fonction | Local | Audiobookshelf | Drive |
|---|:---:|:---:|:---:|
| Lecture | À vérifier | À vérifier | À vérifier |
| Pause et reprise | À vérifier | À vérifier | À vérifier |
| Retour automatique | À vérifier | À vérifier | À vérifier |
| Vitesse | À vérifier | À vérifier | À vérifier |
| Suppression des silences | À vérifier | À vérifier | À vérifier |
| Marque-pages | À vérifier | À vérifier | À vérifier |
| Chapitres | À vérifier | À vérifier | À vérifier |
| Redémarrage | À vérifier | À vérifier | À vérifier |
| Lecture hors connexion | À vérifier | Si téléchargé | Si téléchargé |
| Gestion du stockage | Inchangée | Inchangée | Cache limité |
| Synchronisation distante | Inchangée | Inchangée | Aucune écriture |

Les flux RSS devront également être testés pour vérifier que leur résolution et leur lecture restent intactes.

---

## 5. Risques techniques identifiés

| Risque | Importance | Mesure proposée |
|---|---|---|
| Désactivation des livres Drive par le scanner local | Élevée | Classification indépendante des sources |
| Perte de progression après vidage du cache | Élevée | Identifiants persistants |
| Confusion avec Audiobookshelf | Élevée | Propriété `isGoogleDrive` séparée |
| Suppression d’un fichier en cours de lecture | Élevée | Coordination avec le lecteur avant nettoyage |
| Saturation du stockage | Élevée | Un seul livre et contrôle de l’espace disponible |
| Métadonnées audio absentes de Drive | Moyenne | Catalogue léger puis analyse locale |
| Interruption du téléchargement | Moyenne | Fichiers partiels et reprise contrôlée |
| Expiration de l’autorisation Google | Moyenne | Renouvellement ou nouvelle autorisation |
| Dépendance aux services Google | Moyenne | Isolation de la variante Play |
| Validation OAuth pour une distribution publique | Moyenne | Documentation et configuration Google Cloud |

---

## 6. Périmètre recommandé pour la première version

Pour limiter la complexité, je propose de commencer avec ce périmètre.

### Inclus

- [x] Un compte Google personnel.
- [x] Un dossier Google Drive sélectionnable.
- [x] Accès exclusivement en lecture seule.
- [x] Bibliothèque Drive intégrée à Voice.
- [x] Livres composés d’un ou plusieurs fichiers.
- [x] MP3, M4A et M4B.
- [x] Téléchargement temporaire d’un seul livre.
- [x] Reprise des téléchargements interrompus.
- [x] Lecture hors connexion.
- [x] Conservation de la progression et des marque-pages.
- [x] Suppression manuelle du cache.
- [x] Déconnexion du compte.

### Évolutions possibles ultérieurement

- Streaming avec téléchargement en parallèle.
- Plusieurs dossiers Google Drive.
- Plusieurs comptes Google.
- Préchargement automatique du livre suivant.
- Choix d’une taille maximale de cache.
- Stockage temporaire sur carte SD.
- Téléchargement limité au Wi-Fi.
- Actualisation automatique périodique du catalogue.

Aucune synchronisation de la progression vers Google Drive n’est prévue, afin de respecter strictement la lecture seule.

---

## 7. Ordre de réalisation et points de validation

| Étape | Résultat observable | Complexité |
|---|---|---|
| 0 | Référence de fonctionnement actuelle | Faible |
| 1 | Modules compilables | Faible |
| 2 | Connexion Google fonctionnelle | Moyenne |
| 3 | Dossier Drive sélectionnable | Faible |
| 4 | Livres visibles dans Voice | Moyenne |
| 5 | Téléchargement et cache fonctionnels | Élevée |
| 6 | Lecture complète hors connexion | Élevée |
| 7 | Réglages et déconnexion | Moyenne |
| 8 | Validation de non-régression | Moyenne |

Je recommande un changement isolé et vérifiable par étape, avec compilation et tests avant de passer à la suivante.

---

## Conclusion

L’architecture actuelle de Voice est bien adaptée à cette évolution.

**Le téléchargement temporaire d’un seul livre est le meilleur compromis pour ton besoin.** Il limite le stockage utilisé, garantit une écoute hors connexion une fois le téléchargement terminé et permet de conserver le moteur de lecture existant.

Les trois décisions principales validées sont les suivantes.

1. **Téléchargement complet avant lecture**, avec un seul livre Drive en cache.
2. **Catalogue Drive intégré dans une section de la bibliothèque**, avec analyse audio après téléchargement.
3. **Authentification Google dans la variante Play**, en préservant la compilation FOSS.

L’analyse a été réalisée en lecture seule. Les commandes de compilation et de test indiquées sont celles prévues pour l’implémentation. Les résultats des vérifications seront indiqués pour chaque étape.

**Les étapes 0 et 1 sont autorisées. La connexion Google est prévue à l’étape 2.**
