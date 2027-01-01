# Consignes pour les agents (AGENTS.md)

## Objectif du projet
Ce dépôt est un fork personnel de **Voice Audiobook Player** (Android, Kotlin).
L'objectif est d'ajouter la lecture de livres audio stockés dans un dossier **Google Drive** personnel, sans saturer le stockage du téléphone (via streaming ou mise en cache temporaire du livre/chapitre en cours d'écoute, avec possibilité de vider le cache facilement).

## Règles et limites strictes
- **Ne pas casser l'existant :** La lecture des fichiers locaux, les fonctionnalités natives (retour en arrière automatique à la reprise, vitesse de lecture, suppression des silences, marque-pages) et les sources distantes déjà présentes dans Voice doivent rester intactes.
- **Accès Google Drive en lecture seule :** Utiliser exclusivement des permissions en lecture seule (`drive.readonly`). L'application ne doit jamais modifier ni supprimer de fichiers sur Google Drive.
- **Aucun secret dans le code :** Ne jamais coder en dur de clés API, d'identifiants OAuth ou de jetons. Utiliser des variables de configuration locales ou des placeholders clairement documentés, et signaler toute configuration Google Cloud requise à l'utilisateur.
- **Changements ciblés et modulaires :** Respecter l'architecture, les conventions de nommage, l'injection de dépendances et le style de code (Kotlin, Compose, Media3/ExoPlayer) déjà utilisés dans le projet.

## Méthode de travail attendue
1. **Explorer avant d'agir :** Toujours vérifier comment les sources audio et la bibliothèque existantes sont structurées avant de créer de nouveaux fichiers.
2. **Avancer par étapes :** Pour les tâches importantes, découper le travail en petites étapes indépendantes et vérifiables (authentification, listage des fichiers, lecture/cache, UI).
3. **Signaler les incertitudes :** En cas de choix d'architecture important ou d'information manquante (ex. : configuration OAuth Android / SHA-1), poser la question ou signaler clairement ce qu'il faut configurer plutôt que de deviner.

## Vérifications obligatoires avant de terminer une tâche
Avant de conclure chaque modification :
- Vérifier que le projet compile correctement avec Gradle (ex. : `./gradlew assembleDebug` ou la tâche de build appropriée du projet).
- Exécuter les tests unitaires pertinents pour les modules touchés et ajouter des tests pour la nouvelle logique (parsing des fichiers Drive, gestion du cache, états d'authentification).
- Lancer le linter / vérificateur de formatage du projet si configuré.
- Indiquer dans le résumé final : les fichiers créés/modifiés, les commandes de vérification exécutées et leurs résultats, ainsi que les éventuelles actions manuelles à faire (ex. : console Google Cloud).