---
title: FAQ & troubleshooting
description: "Answers about CAPod's detection, battery readings, background monitoring, popups, device settings and Pro."
permalink: /faq
translation_key: faq
lang: en
---
# FAQ & troubleshooting
{: #faq--troubleshooting }

## CAPod doesn't detect my AirPods
{: #not-detected }

1. Check that the **Device model** in your profile is either **Detect automatically** or exactly your model. With a specific model, CAPod ignores broadcasts from other models.
2. Look for **Unmatched devices** on the dashboard and tap **Show**. If your AirPods appear there, the profile doesn't match them. If you don't see the card, turn off **Hide unmatched devices** in the general settings.
3. Open the case near the phone with the AirPods inside.
4. Run the **Troubleshooter** from **Settings**, **Support**. It tries the compatibility options one by one, keeps the combination that works, and can create a profile for a device it finds.
5. Restart the phone. Bluetooth sometimes needs a fresh start.

If nothing shows up, not even as an unmatched device, the headphones may be a clone that doesn't broadcast compatible data, or the phone's Bluetooth may be unreliable. Custom ROMs are a common cause. [Contact the developer](/bugs#contact) with your phone and headphone models.

## My AirPods are detected for a while, then disappear
{: #detection-stops }

If it works right after a reboot and then stops, the phone's Bluetooth is usually at fault. Run the **Troubleshooter**, or try the **Compatibility options** in the general settings yourself.

If it only stops while CAPod is in the background, first check that your profile has a **Paired device**. Without one, CAPod only updates while the app is open. See [Background monitoring](/setup#background). If a paired device is set and CAPod still stops, Android or the manufacturer is stopping it. Exclude CAPod from battery optimization and check [dontkillmyapp.com](https://dontkillmyapp.com) for your phone.

## Why does battery only change in 10% steps?
{: #ten-percent-steps }

That's all the public broadcast contains. CAPod shows exact percentages while it has a [direct connection](/compatibility#airpods-settings) to the AirPods, or when your AirPods' [keys](/airpod-keys) are in the profile.

## The case battery doesn't update
{: #case-battery }

The case reports its battery through the AirPods inside it. Put at least one AirPod in the case and open the lid near the phone to get a fresh reading. Until then, CAPod shows the last value it received.

## CAPod shows someone else's AirPods
{: #wrong-device }

Without keys, CAPod matches devices by model and signal strength, so another pair of the same model nearby can be mistaken for yours. Add the [keys](/airpod-keys) to the profile so CAPod identifies your AirPods exactly, or raise **Minimum signal quality** in the profile.

## Why does CAPod need location access?
{: #location }

Only on Android 11 and older, where Android gives Bluetooth scan results only to apps with location access. CAPod doesn't use or store your location. On Android 12 and newer it uses the **Bluetooth scanning** permission instead and needs no location access. See [Permissions](/setup#permissions).

## Why is there a permanent notification?
{: #notification }

Android requires one while an app runs in the background. How long CAPod runs depends on your profile, and you can hide the notification with **Extra notification**. See [Background monitoring](/setup#background).

## Samsung says CAPod uses a lot of battery
{: #samsung-battery }

Samsung's device care flags every app with a background service, whatever it actually uses. Check the real usage under **Settings**, **Battery** in Android. If CAPod uses a lot, turn off **Auto connect** in the profile's device settings. CAPod then only runs while your AirPods are connected.

## Automatic pause is slow or only works for one AirPod
{: #autopause }

Without the [direct connection](/compatibility#airpods-settings), CAPod relies on broadcasts, and many phones collect broadcasts and deliver them in batches. Turning on **Disable hardware batching** in the compatibility options makes Android deliver them right away, at a small battery cost.

Some AirPods only report in-ear status for the pod used as the microphone. If pausing only works for one specific pod, that's the reason. **One pod mode** in the device settings makes automatic play and pause react to a single pod.

## The popup doesn't appear
{: #popup }

- Turn on **Show case popup** or **Show connection popup** in the device's **Device Settings**. Both are off by default and need Pro.
- Popups aren't shown while CAPod itself is open.
- CAPod needs the **System Alert Window** permission (*Display over other apps*).
- The profile needs a [paired device](/setup#background) so CAPod runs in the background.

Dismiss the popup with **Close**, by tapping outside it or by swiping it down.

## Device settings say "Advanced settings unavailable"
{: #advanced-settings-unavailable }

Your phone's Bluetooth doesn't support the direct connection these settings need. A system update from your manufacturer may add it. See [AirPods settings](/compatibility#airpods-settings).

If the settings are missing even though your phone supports them, check that the AirPods are connected in Android's Bluetooth settings and set as **Paired device** in the profile, then wait a few seconds after opening the case.

## Can CAPod connect my AirPods?
{: #connect }

Pairing happens in Android's Bluetooth settings. Once the AirPods are paired, **Auto connect** in the device settings asks Android to connect them when they are nearby. Android 12 and newer restrict this, so it may not work on every phone.

## What does Pro include?
{: #pro }

Free: battery, charging and in-ear status, auto connect, noise control mode switching, conversation awareness, the battery notification and status bar icon, and one device on the dashboard.

Pro unlocks:

- Case popup and connection popup
- Auto play, auto pause and start music on wear
- Charged notification and case battery reminder
- Battery widget, noise control widget and Quick Settings tile
- Press controls, chime volume, microphone selection, the long-press cycle and **Allow Off mode**
- Sleep detection and conversation awareness actions
- Themes and colors
- More than one device on the dashboard

On Google Play, Pro is a purchase or subscription. The FOSS build from GitHub, F-Droid and IzzyOnDroid unlocks Pro through **Sponsor development** instead, for example when Google Play payments aren't available in your country.

Pro can't make a feature work that your headphones or phone don't support. Check that detection works with the free version first. You can request a refund through Google Play; whether you get one depends on [Google Play's refund policy](https://support.google.com/googleplay/answer/2479637).

## Can CAPod tell whether AirPods are genuine?
{: #genuine }

No. A clone that sends the same data as real AirPods looks identical. See [Clones](/compatibility#clones).
