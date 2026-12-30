---
title: Compatibilité
description: "Quels modèles AirPods et Beats CAPod reconnaît, et ce que chaque fonction exige de vos écouteurs et de votre téléphone."
permalink: /fr/compatibility
lang: fr
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# Compatibilité
{: #compatibility }

Le fonctionnement d’une fonction ne dépend pas que du modèle. CAPod obtient ses informations de trois façons, et chacune demande un peu plus que la précédente.

## Batterie et état
{: #battery-and-status }

Les AirPods et les Beats diffusent leur état à tous les téléphones à proximité. Selon le modèle, cela comprend les niveaux de batterie, l’état de charge, le couvercle de l’étui et la détection dans l’oreille. CAPod lit ces diffusions pour tous les modèles listés ci-dessous. Ils n’ont pas besoin d’être jumelés avec votre téléphone, mais CAPod ne se met à jour que lorsque l’appli est ouverte, sauf si votre profil a un [appareil jumelé](/fr/setup#background).

La diffusion publique donne la batterie par paliers de 10 %. Avec les [clés](/fr/airpod-keys) de vos AirPods, CAPod déchiffre la partie privée et affiche le pourcentage exact. Une [connexion directe](#airpods-settings) donne aussi le pourcentage exact.

## Fonctions en arrière-plan
{: #background-features }

La lecture et la pause automatiques, les fenêtres contextuelles, la connexion automatique, la notification de charge complète et le rappel de batterie de l’étui nécessitent des écouteurs jumelés avec votre téléphone et définis comme **Appareil jumelé** dans votre profil. Voir [Installation](/fr/setup#profile).

La détection dans l’oreille dépend des écouteurs. Certains AirPods ne signalent la détection dans l’oreille que pour l’écouteur utilisé comme microphone. **Mode à un seul AirPod** dans les paramètres de l’appareil fait réagir la lecture et la pause automatiques à un seul écouteur.

## Paramètres des AirPods
{: #airpods-settings }

Modifier le contrôle du bruit, les commandes de pression et d’autres réglages nécessite une connexion Bluetooth directe aux AirPods. Android ne prend en charge cette connexion que depuis un correctif publié par Google en mars 2026 :

- Android 17 et les ROM basées dessus devraient fonctionner.
- Sous Android 16, cela dépend de la mise à jour du fabricant. Les téléphones Pixel l’ont reçue avec la mise à jour d’avril 2026.
- Les versions plus anciennes ne l’ont pas.

Si votre téléphone ne l’a pas, **Paramètres de l’appareil** affiche **Paramètres avancés indisponibles**. La batterie, les fenêtres contextuelles, les widgets et la lecture et la pause automatiques fonctionnent quand même. Le [suivi de compatibilité](https://github.com/d4rken-org/capod/issues/538) recense les téléphones et ROM qui fonctionnent ; vous pouvez y ajouter le vôtre.

CAPod n’affiche que les réglages que votre modèle prend en charge. Les AirPods Pro 2 et 3 en ont le plus. L’égaliseur nécessite un firmware récent des AirPods. Les mises à jour du firmware ne sont pas disponibles sur Android, installez-les depuis un iPhone, un iPad ou un Mac.

Avec une connexion directe, CAPod lit aussi les clés des AirPods et les enregistre dans le profil, vous n’avez donc pas à les extraire vous-même.

## Modèles pris en charge
{: #models }

Choisissez le modèle sous **Modèle de l’appareil** dans votre profil.

**AirPods :** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro :** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max :** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats :** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

Votre modèle manque, ou CAPod l’affiche comme inconnu ? [Contactez le développeur](/fr/bugs#contact) en indiquant le nom du modèle. Les nouveaux modèles peuvent généralement être ajoutés dès qu’il existe quelques données les concernant.

## Clones
{: #clones }

Certains clones diffusent les mêmes données que de vrais AirPods. CAPod les liste comme des modèles se terminant par un point d’interrogation, par exemple **AirPods Pro?**. Impossible de savoir à l’avance si un clone fonctionnera ; beaucoup de clones bon marché ne diffusent rien que CAPod puisse lire.

CAPod ne peut pas savoir si des AirPods sont authentiques. Un clone qui envoie exactement les mêmes données a la même apparence.
