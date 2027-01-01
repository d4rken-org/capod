---
title: FAQ et dépannage
description: "Réponses sur la détection, les relevés de batterie, la surveillance en arrière-plan, les fenêtres contextuelles, les paramètres de l’appareil et Pro dans CAPod."
permalink: /fr/faq
lang: fr
translation_key: faq
source_hash: 8148c24196277402
---
# FAQ et dépannage
{: #faq--troubleshooting }

## CAPod ne détecte pas mes AirPods
{: #not-detected }

1. Vérifiez que le **Modèle de l’appareil** de votre profil est sur **Détecter automatiquement** ou correspond exactement à votre modèle. Avec un modèle précis, CAPod ignore les diffusions des autres modèles.
2. Cherchez **Appareils sans correspondance** sur le tableau de bord et touchez **Afficher**. Si vos AirPods y apparaissent, le profil ne leur correspond pas. Si vous ne voyez pas la carte, désactivez **Masquer les appareils sans correspondance** dans les paramètres généraux.
3. Ouvrez l’étui près du téléphone, avec les AirPods à l’intérieur.
4. Lancez le **Dépannage** depuis **Paramètres**, **Assistance**. Il essaie les options de compatibilité une par une, garde la combinaison qui fonctionne et peut créer un profil pour un appareil qu’il trouve.
5. Redémarrez le téléphone. Le Bluetooth a parfois besoin d’un nouveau départ.

Si rien n’apparaît, même pas comme appareil sans correspondance, les écouteurs sont peut-être un clone qui ne diffuse pas de données compatibles, ou le Bluetooth du téléphone n’est peut-être pas fiable. Les ROM personnalisées en sont une cause fréquente. [Contactez le développeur](/fr/bugs#contact) en indiquant les modèles de votre téléphone et de vos écouteurs.

## Mes AirPods sont détectés un moment, puis disparaissent
{: #detection-stops }

Si cela fonctionne juste après un redémarrage puis s’arrête, c’est généralement le Bluetooth du téléphone qui est en cause. Lancez le **Dépannage**, ou essayez vous-même les **Options de compatibilité** dans les paramètres généraux.

Si cela ne s’arrête que lorsque CAPod est en arrière-plan, vérifiez d’abord que votre profil a un **Appareil jumelé**. Sans cela, CAPod ne se met à jour que lorsque l’appli est ouverte. Voir [Surveillance en arrière-plan](/fr/setup#background). Si un appareil jumelé est défini et que CAPod s’arrête quand même, c’est Android ou le fabricant qui l’arrête. Excluez CAPod de l’optimisation de la batterie et consultez [dontkillmyapp.com](https://dontkillmyapp.com) pour votre téléphone.

## Pourquoi la batterie ne change-t-elle que par paliers de 10 % ?
{: #ten-percent-steps }

C’est tout ce que contient la diffusion publique. CAPod affiche le pourcentage exact tant qu’il a une [connexion directe](/fr/compatibility#airpods-settings) aux AirPods, ou lorsque les [clés](/fr/airpod-keys) de vos AirPods sont dans le profil.

## La batterie de l’étui ne se met pas à jour
{: #case-battery }

L’étui signale sa batterie par l’intermédiaire des AirPods qu’il contient. Mettez au moins un AirPod dans l’étui et ouvrez le couvercle près du téléphone pour obtenir une nouvelle valeur. D’ici là, CAPod affiche la dernière valeur reçue.

## CAPod affiche les AirPods de quelqu’un d’autre
{: #wrong-device }

Sans clés, CAPod associe les appareils selon le modèle et la force du signal, si bien qu’une autre paire du même modèle à proximité peut être confondue avec la vôtre. Ajoutez les [clés](/fr/airpod-keys) au profil pour que CAPod identifie précisément vos AirPods, ou augmentez la **Qualité minimale du signal** dans le profil.

## Pourquoi CAPod a-t-il besoin d’accéder à la position ?
{: #location }

Uniquement sous Android 11 et plus ancien, où Android ne fournit les résultats d’analyse Bluetooth qu’aux applis ayant accès à la position. CAPod n’utilise ni n’enregistre votre position. Sous Android 12 et plus récent, il utilise à la place l’autorisation **Analyse Bluetooth** et n’a besoin d’aucun accès à la position. Voir [Autorisations](/fr/setup#permissions).

## Pourquoi y a-t-il une notification permanente ?
{: #notification }

Android en exige une tant qu’une appli fonctionne en arrière-plan. La durée pendant laquelle CAPod fonctionne dépend de votre profil, et vous pouvez masquer la notification avec **Notification supplémentaire**. Voir [Surveillance en arrière-plan](/fr/setup#background).

## Samsung indique que CAPod consomme beaucoup de batterie
{: #samsung-battery }

La maintenance de l’appareil de Samsung signale toutes les applis qui ont un service en arrière-plan, quelle que soit leur consommation réelle. Vérifiez la consommation réelle dans **Paramètres**, **Batterie** d’Android. Si CAPod consomme beaucoup, désactivez **Connexion automatique** dans les paramètres de l’appareil du profil. CAPod ne fonctionne alors que lorsque vos AirPods sont connectés.

## La pause automatique est lente ou ne fonctionne que pour un AirPod
{: #autopause }

Sans la [connexion directe](/fr/compatibility#airpods-settings), CAPod dépend des diffusions, et de nombreux téléphones regroupent les diffusions et les livrent par lots. Activer **Désactiver le groupage du matériel** dans les options de compatibilité fait qu’Android les livre immédiatement, au prix d’une légère consommation de batterie.

Certains AirPods ne signalent la détection dans l’oreille que pour l’écouteur utilisé comme microphone. Si la pause ne fonctionne que pour un écouteur précis, c’est la raison. **Mode à un seul AirPod** dans les paramètres de l’appareil fait réagir la lecture et la pause automatiques à un seul écouteur.

## La fenêtre contextuelle n’apparaît pas
{: #popup }

- Activez **Afficher une fenêtre pour l’étui** ou **Afficher une fenêtre de connection** dans les **Paramètres de l’appareil**. Les deux sont désactivées par défaut et nécessitent Pro.
- Les fenêtres contextuelles ne s’affichent pas tant que CAPod lui-même est ouvert.
- CAPod a besoin de l’autorisation **Fenêtre d’alerte système** (*Afficher par-dessus d’autres applications*).
- Le profil a besoin d’un [appareil jumelé](/fr/setup#background) pour que CAPod fonctionne en arrière-plan.

Fermez la fenêtre contextuelle avec **Fermer**, en touchant à l’extérieur ou en la faisant glisser vers le bas.

## Les paramètres de l’appareil indiquent « Paramètres avancés indisponibles »
{: #advanced-settings-unavailable }

Le Bluetooth de votre téléphone ne prend pas en charge la connexion directe dont ces réglages ont besoin. Une mise à jour système de votre fabricant peut l’ajouter. Voir [Paramètres des AirPods](/fr/compatibility#airpods-settings).

Si les réglages manquent alors que votre téléphone les prend en charge, vérifiez que les AirPods sont connectés dans les paramètres Bluetooth d’Android et définis comme **Appareil jumelé** dans le profil, puis attendez quelques secondes après avoir ouvert l’étui.

## CAPod peut-il connecter mes AirPods ?
{: #connect }

Le jumelage se fait dans les paramètres Bluetooth d’Android. Une fois les AirPods jumelés, **Connexion automatique** dans les paramètres de l’appareil demande à Android de les connecter quand ils sont à proximité. Android 12 et plus récent limitent cela, cela peut donc ne pas fonctionner sur tous les téléphones.

## Que comprend Pro ?
{: #pro }

Gratuit : batterie, état de charge et détection dans l’oreille, connexion automatique, changement de mode de contrôle du bruit, sensibilisation aux conversations, notification de batterie et icône dans la barre d’état, et un appareil sur le tableau de bord.

Pro débloque :

- La fenêtre contextuelle de l’étui et celle de connexion
- La lecture automatique, la pause automatique et le lancement de la musique au port
- La notification de charge complète et le rappel de batterie de l’étui
- Le widget de batterie, le widget de contrôle du bruit et la tuile des Réglages rapides
- Les commandes de pression, le volume de la sonnerie, le choix du microphone, le cycle de pression longue et **Autoriser le mode Désactivé**
- La détection du sommeil et les actions de sensibilisation aux conversations
- Les thèmes et les couleurs
- Plus d’un appareil sur le tableau de bord

Sur Google Play, Pro est un achat ou un abonnement. La version FOSS de GitHub, F-Droid et IzzyOnDroid débloque Pro via **Soutenir le développement** à la place, par exemple quand les paiements Google Play ne sont pas disponibles dans votre pays.

Pro ne peut pas faire fonctionner une fonction que vos écouteurs ou votre téléphone ne prennent pas en charge. Vérifiez d’abord que la détection fonctionne avec la version gratuite. Vous pouvez demander un remboursement via Google Play ; son obtention dépend de la [politique de remboursement de Google Play](https://support.google.com/googleplay/answer/2479637).

## CAPod peut-il savoir si des AirPods sont authentiques ?
{: #genuine }

Non. Un clone qui envoie les mêmes données que de vrais AirPods est identique. Voir [Clones](/fr/compatibility#clones).
