# Galemera — caméra et galerie

<img width="967" height="967" alt="Duck-ai-image-2026-12-01-09-26" src="https://github.com/user-attachments/assets/00eb31c8-086a-43ca-8b0b-682c873f5c49" />


Application Android native en Kotlin qui réunit un aperçu caméra, la prise de photos et une galerie locale.

## Fonctionnalités de cette première version

- Aperçu caméra arrière avec CameraX.
- Prise de photos enregistrées dans `Pictures/Galemera` et visibles dans la galerie Android.
- Bandeau des photos récentes et grille de galerie intégrée.
- Affichage d'une photo sélectionnée.
- Demande des autorisations caméra et médias adaptée aux versions récentes d'Android.

## Ouvrir et lancer

Ouvrir le dépôt dans Android Studio (Koala ou plus récent), laisser Gradle synchroniser les dépendances, puis lancer la configuration `app` sur un appareil Android ou un émulateur avec caméra. Le projet utilise `minSdk 26` et `compileSdk 35`.

Les tests caméra doivent être effectués sur un appareil ou un émulateur disposant d'une caméra. Les photos sont sauvegardées dans la collection Images de MediaStore.
