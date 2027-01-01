---
title: Installation et autorisations
description: "Installer CAPod, accorder ses autorisations Bluetooth, configurer un profil d’appareil et choisir à quel point il fonctionne en arrière-plan."
permalink: /fr/setup
lang: fr
translation_key: setup
source_hash: 05078be09210db30
---
# Installation et autorisations
{: #setup--permissions }

Commencez par jumeler vos AirPods avec votre téléphone dans les paramètres Bluetooth d’Android. CAPod ne jumelle pas les appareils, il utilise le jumelage qu’Android a déjà.

Installez CAPod depuis [Google Play, GitHub ou F-Droid](/fr/#download), ouvrez-le et touchez **Poursuivre**. Le tableau de bord affiche ensuite une carte pour chaque autorisation dont CAPod a encore besoin.

## Autorisations
{: #permissions }

Touchez **Accorder l’autorisation** sur chaque carte. Les autorisations affichées dépendent de votre version d’Android et des fonctions que vous activez.

| Autorisation | Version d’Android | Pourquoi |
|---|---|---|
| **Analyse Bluetooth** et **Connexion Bluetooth** (Android les appelle *Appareils à proximité*) | 12 et plus récentes | Recevoir les diffusions de vos AirPods et communiquer avec les AirPods connectés. |
| **Afficher les notifications** | 13 et plus récentes | Notification de batterie et rappels. |
| **Bluetooth** et **Accéder à la position précise** | 11 et plus anciennes | Android ne fournit les résultats d’analyse Bluetooth qu’aux applis ayant accès à la position. CAPod n’utilise pas votre position. |
| **Accès à la position en arrière-plan** | 10 et 11 | Uniquement si **Connexion automatique** est activée, pour que l’analyse continue en arrière-plan. |
| **Désactiver les optimisations de la batterie** | toutes | Uniquement si **Connexion automatique** est activée, pour qu’Android n’arrête pas CAPod. |
| **Fenêtre d’alerte système** (*Afficher par-dessus d’autres applications*) | toutes | Uniquement pour les fenêtres contextuelles, ou si une pression est réglée pour ouvrir l’assistant vocal. |

Sous Android 12 et plus récent, CAPod indique à Android qu’il ne déduit jamais votre position des analyses Bluetooth, il n’a donc besoin d’aucune autorisation de localisation.

## Configurer votre profil d’appareil
{: #profile }

Un profil indique à CAPod quels écouteurs sont les vôtres. Au premier démarrage, CAPod crée un profil vide appelé **Mon casque d’écoute**. Touchez **Ce sont vos AirPods ?** sur le tableau de bord, ou ouvrez **Paramètres**, puis **Appareils**, ou touchez **Gérer les appareils** sur le tableau de bord, et modifiez-le :

1. **Appareil jumelé** : choisissez vos AirPods dans la liste des appareils jumelés avec ce téléphone. Les AirPods et les Beats apparaissent en premier. S’ils n’y figurent pas, jumelez-les d’abord dans les paramètres Bluetooth d’Android ; la liste propose un raccourci. Sans appareil jumelé, CAPod ne peut afficher la batterie que lorsque l’appli est ouverte. Voir [Surveillance en arrière-plan](#background).
2. **Nom du profil** : le nom de votre choix. Tant qu’il reste **Mon casque d’écoute**, CAPod reprend le nom de l’appareil jumelé.
3. **Modèle de l’appareil** : avec **Détecter automatiquement**, CAPod le renseigne dès qu’il se connecte à vos AirPods. Si cela ne se produit pas sur votre téléphone, choisissez votre modèle exact. Voir [Compatibilité](/fr/compatibility#models).
4. **Qualité minimale du signal** : touchez-la pour la modifier. CAPod ignore les appareils dont le signal est plus faible. Augmentez-la si CAPod détecte les AirPods d’autres personnes. Baissez-la si les vôtres ne sont détectés que tout près du téléphone.
5. **Avancé** : la **Clé d’identité** et la **Clé de chiffrement**, facultatives. Elles donnent le pourcentage exact de batterie et garantissent que CAPod n’affiche jamais les AirPods de quelqu’un d’autre. Sur de nombreux téléphones, CAPod les remplit tout seul. Voir [Clés des AirPods](/fr/airpod-keys).
6. Touchez **Enregistrer le profil**. Sous Android 13 et plus récent, Android demande ensuite si CAPod peut s’associer à vos AirPods, ce qui lui permet de démarrer en arrière-plan. Vos écouteurs apparaissent sur le tableau de bord quand ils sont à proximité.

Vous pouvez ajouter un profil pour chaque paire d’écouteurs. Faites glisser les profils dans la liste pour changer leur ordre ; les profils placés plus haut sont prioritaires. La version gratuite affiche un seul profil sur le tableau de bord, il faut Pro pour en afficher davantage.

## Surveillance en arrière-plan
{: #background }

CAPod n’a pas d’interrupteur de surveillance. Il décide de son niveau d’activité en fonction de votre premier profil doté d’un appareil jumelé :

- **Aucun appareil jumelé** : CAPod ne se met à jour que lorsque l’appli est ouverte. Le tableau de bord vous invite à sélectionner vos AirPods, ou indique **La surveillance en arrière-plan est désactivée** quand aucun n’est à proximité. Les fenêtres contextuelles, la lecture et la pause automatiques et les notifications ne fonctionnent pas.
- **Appareil jumelé défini** : CAPod fonctionne en arrière-plan tant que ces AirPods sont connectés et s’arrête peu après leur déconnexion.
- **Connexion automatique activée** dans les paramètres de l’appareil de ce profil : CAPod fonctionne en permanence, pour pouvoir demander à Android de connecter les AirPods quand ils sont à proximité.

Tant que CAPod fonctionne en arrière-plan, Android exige une notification. Elle s’appelle **État de l’appareil** et affiche vos niveaux de batterie. Pour garder la surveillance sans la voir, ouvrez **Paramètres**, puis l’entrée **Paramètres** des réglages généraux, et activez **Notification supplémentaire** sous **Autre**. CAPod n’affiche alors une deuxième notification que lorsqu’un appareil est connecté, et vous pouvez rendre silencieux le canal **État de l’appareil** dans les paramètres de notification d’Android.

Certains fabricants arrêtent les applis en arrière-plan même lorsqu’elles affichent une notification. Si CAPod cesse de se mettre à jour au bout d’un moment, autorisez-le à fonctionner en arrière-plan et excluez-le de l’optimisation de la batterie. [dontkillmyapp.com](https://dontkillmyapp.com) donne des instructions pour la plupart des téléphones.

## Paramètres de l’appareil
{: #device-settings }

Touchez le bouton des paramètres sur la carte d’un appareil dans le tableau de bord pour ouvrir **Paramètres de l’appareil**. Ce que vous y voyez dépend de la connexion :

- **Réactions** (lecture et pause automatiques, fenêtres contextuelles, connexion automatique, notifications) nécessitent dans le profil un appareil jumelé connecté au téléphone.
- **Contrôle du bruit**, **Son** et **Contrôles** nécessitent en plus une connexion directe aux AirPods. Si le Bluetooth du téléphone ne la permet pas, CAPod affiche **Paramètres avancés indisponibles**. Voir [Compatibilité](/fr/compatibility#airpods-settings).
- **Appareil non à proximité** signifie que CAPod ne reçoit actuellement rien de l’appareil.
