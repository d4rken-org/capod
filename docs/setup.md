---
title: Setup & permissions
description: "Install CAPod, grant its Bluetooth permissions, set up a device profile and choose how much it runs in the background."
permalink: /setup
translation_key: setup
lang: en
---
# Setup & permissions
{: #setup--permissions }

Pair your AirPods with your phone in Android's Bluetooth settings first. CAPod doesn't pair devices, it works with the pairing Android already has.

Install CAPod from [Google Play, GitHub or F-Droid](/#download), open it and tap **Continue**. The dashboard then shows a card for each permission CAPod still needs.

## Permissions
{: #permissions }

Tap **Grant permission** on each card. Which permissions you see depends on your Android version and on the features you turn on.

| Permission | Android version | Why |
|---|---|---|
| **Bluetooth scanning** and **Bluetooth connect** (Android calls them *Nearby devices*) | 12 and newer | Receive your AirPods' broadcasts and talk to connected AirPods. |
| **Show notifications** | 13 and newer | Battery notification and reminders. |
| **Bluetooth** and **Access fine location** | 11 and older | Android only hands out Bluetooth scan results to apps with location access. CAPod doesn't use your location. |
| **Background location access** | 10 and 11 | Only when **Auto connect** is on, so scanning continues in the background. |
| **Disable battery optimizations** | all | Only when **Auto connect** is on, so Android doesn't stop CAPod. |
| **System Alert Window** (*Display over other apps*) | all | Only for popups, or when a press is set to open the voice assistant. |

On Android 12 and newer, CAPod tells Android it never derives your location from Bluetooth scans, so it needs no location permission at all.

## Set up your device profile
{: #profile }

A profile tells CAPod which headphones are yours. CAPod creates an empty one called **My Headphones** on first start. Tap **Are these your AirPods?** on the dashboard, or open **Settings**, then **Devices**, or tap **Manage devices** on the dashboard, and edit it:

1. **Paired device**: pick your AirPods from the list of devices paired with this phone. AirPods and Beats are listed first. If yours are missing, pair them in Android's Bluetooth settings first; the list has a shortcut. Without a paired device, CAPod can only show battery while the app is open. See [Background monitoring](#background).
2. **Profile name**: any name you like. While it still reads **My Headphones**, CAPod takes the name of the paired device.
3. **Device model**: **Detect automatically** lets CAPod fill it in once it connects to your AirPods. If that doesn't happen on your phone, pick your exact model. See [Compatibility](/compatibility#models).
4. **Minimum signal quality**: tap it to change it. CAPod ignores devices with a weaker signal than this. Raise it if CAPod picks up other people's AirPods. Lower it if yours are only seen when right next to the phone.
5. **Advanced**: the **Identity key** and **Encryption key**, optional. They give exact battery percentages and make sure CAPod never shows someone else's AirPods. On many phones CAPod fills them in by itself. See [AirPods keys](/airpod-keys).
6. Tap **Save profile**. On Android 13 and newer, Android then asks whether CAPod may link to your AirPods, which lets it start in the background. Your headphones appear on the dashboard when they are nearby.

You can add a profile for each pair of headphones. Drag profiles in the list to change their order; higher profiles take precedence. The free version shows one profile on the dashboard, more need Pro.

## Background monitoring
{: #background }

CAPod has no monitoring switch. It decides how much to run from your first profile with a paired device:

- **No paired device**: CAPod only updates while the app is open. The dashboard asks you to select your AirPods, or says **Background monitoring is off** when none are nearby. Popups, automatic play and pause and notifications don't work.
- **Paired device set**: CAPod runs in the background while those AirPods are connected and stops shortly after they disconnect.
- **Auto connect turned on** in that profile's device settings: CAPod runs all the time, so it can ask Android to connect the AirPods when they are nearby.

While CAPod runs in the background, Android requires a notification. It's called **Device status** and shows your battery levels. To keep monitoring without seeing it, open **Settings**, then the **Settings** entry for general tweaks, and turn on **Extra notification** under **Other**. CAPod then shows a second notification only while a device is connected, and you can silence the **Device status** channel in Android's notification settings.

Some manufacturers stop background apps even when they show a notification. If CAPod stops updating after a while, allow it to run in the background and exclude it from battery optimization. [dontkillmyapp.com](https://dontkillmyapp.com) has instructions for most phones.

## Device settings
{: #device-settings }

Tap the settings button on a device's dashboard card to open **Device Settings**. What you see there depends on the connection:

- **Reactions** (automatic play and pause, popups, auto connect, notifications) need a paired device in the profile that is connected to the phone.
- **Noise Control**, **Sound** and **Controls** also need a direct connection to the AirPods. If the phone's Bluetooth doesn't support it, CAPod shows **Advanced settings unavailable**. See [Compatibility](/compatibility#airpods-settings).
- **Device not nearby** means CAPod currently receives nothing from the device.
