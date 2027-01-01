# Tester Voice Drive depuis un téléphone

Les étapes 0 et 1 préparent la compilation et les modules. La connexion à Drive arrive à l’étape 2.
Utilise GitHub dans le navigateur mobile. Active la version pour ordinateur si un menu manque.

## Télécharger l’APK

1. Dans le fork, ouvre **Actions**. Active les workflows si GitHub le demande.
2. Choisis **Voice Drive APK**. Chaque push sur `main` lance une compilation.
   Pour relancer après avoir changé un secret, choisis **Run workflow** sur `main`.
3. Ouvre l’exécution réussie et télécharge **Voice-Drive-Foss** ou **Voice-Drive-Play** sous **Artifacts**.
   Le nom se termine par le numéro de l’exécution. Le fichier reste disponible 14 jours.
4. Extrais le ZIP puis ouvre l’APK. Autorise si nécessaire l’installation depuis ton gestionnaire de fichiers.

Ces APK de test utilisent `de.ph1b.audiobook.drive` pour laisser intacte ta bibliothèque Voice habituelle.
Les variantes de test FOSS et Play partagent cet identifiant. Android exige la même signature pour les mises à jour.
Sans clé stable, chaque exécution peut avoir une signature différente. Configure la clé avant la première installation durable.
En cas de conflit, garde l’installation et vérifie la clé. Une désinstallation effacerait les données.

## Conserver une signature de test

Utilise une clé réservée aux tests. Ne fournis jamais une clé de production.
Depuis le navigateur du téléphone, ouvre **Code → Codespaces → Create codespace on main**.
Dans son terminal privé avec un JDK et GitHub CLI, exécute une seule fois les commandes suivantes.
Le mot de passe standard de débogage ne protège pas la clé. Conserve le fichier dans un emplacement privé.

```bash
umask 077
keytool -genkeypair -keystore "$HOME/voice-drive-debug.jks" -storetype JKS \
  -alias androiddebugkey -storepass android -keypass android -keyalg RSA \
  -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
keytool -list -v -keystore "$HOME/voice-drive-debug.jks" -storepass android -alias androiddebugkey
base64 -w0 "$HOME/voice-drive-debug.jks" | gh secret set DRIVE_DEBUG_KEYSTORE_BASE64
```

Note l’empreinte SHA-1 du certificat. Si Codespaces ne permet pas de définir le secret,
ouvre **Settings → Secrets and variables → Actions → New repository secret** dans le fork.
Nomme le secret `DRIVE_DEBUG_KEYSTORE_BASE64` et colle la sortie de
`base64 -w0 "$HOME/voice-drive-debug.jks"` depuis ton terminal privé.
Ne publie jamais cette valeur. Sauvegarde la clé hors du dépôt avant de supprimer le Codespace.

## Préparer Google pour l’étape 2

1. Crée un projet dans la console Firebase et ajoute une application Android avec le package
   `de.ph1b.audiobook.drive` et l’empreinte SHA-1 précédente.
2. Dans le même projet Google Cloud, active **Google Drive API**. Configure l’écran de consentement
   et ajoute ton compte comme utilisateur de test. Vérifie le client OAuth Android associé au package
   et au SHA-1. Demande uniquement `https://www.googleapis.com/auth/drive.readonly` pour Drive.
3. Télécharge le fichier actualisé `google-services.json` depuis Firebase. Ouvre-le comme texte.
4. Dans **Settings → Secrets and variables → Actions → New repository secret**, crée
   `DRIVE_GOOGLE_SERVICES_JSON`. Colle le texte JSON complet sans encodage Base64.
   N’utilise ni clé de compte de service, ni secret OAuth serveur, ni jeton personnel.
5. Relance le workflow sur `main`. Avec ce secret, il compile Play Debug. Sans ce secret, il compile FOSS Debug.
   Une configuration Play invalide doit faire échouer la compilation.

Les secrets restent dans GitHub Actions. Le fichier JSON est recréé dans `app/src/play/` sur le runner.
Les valeurs publiques intégrées à l’APK peuvent être extraites. Restreins les clés Google aux API et applications nécessaires.
L’accès en lecture seule couvre le Drive autorisé. Voice limitera ensuite la consultation au dossier sélectionné.
