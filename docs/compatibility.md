---
title: Compatibility
description: "Which AirPods and Beats models CAPod recognizes, and what each feature needs from your headphones and phone."
permalink: /compatibility
translation_key: compatibility
lang: en
---
# Compatibility
{: #compatibility }

Whether a feature works depends on more than the model. CAPod gets its information in three ways, and each one needs a little more than the last.

## Battery and status
{: #battery-and-status }

AirPods and Beats broadcast their status to every phone nearby. Depending on the model, that includes battery levels, charging state, the case lid and in-ear status. CAPod reads these broadcasts for every model listed below. They don't need to be paired with your phone, but CAPod only updates while the app is open unless your profile has a [paired device](/setup#background).

The public broadcast has battery in 10% steps. With your AirPods' [keys](/airpod-keys), CAPod decrypts the private part and shows exact percentages. A [direct connection](#airpods-settings) also gives exact percentages.

## Background features
{: #background-features }

Automatic play and pause, popups, auto connect, the charged notification and the case battery reminder need headphones that are paired with your phone and set as the **Paired device** in your profile. See [Setup](/setup#profile).

Ear detection depends on the headphones. Some AirPods only report in-ear status for the pod that is used as the microphone. **One pod mode** in the device settings makes automatic play and pause react to a single pod.

## AirPods settings
{: #airpods-settings }

Changing noise control, press controls and other settings needs a direct Bluetooth connection to the AirPods. Android only supports that connection since a fix Google shipped in March 2026:

- Android 17 and ROMs based on it are expected to work.
- On Android 16 it depends on the manufacturer's update. Pixel phones received it with the April 2026 update.
- Older versions don't have it.

If your phone lacks it, **Device Settings** shows **Advanced settings unavailable**. Battery, popups, widgets and automatic play and pause still work. The [compatibility tracker](https://github.com/d4rken-org/capod/issues/538) collects which phones and ROMs work; you can add yours there.

CAPod only shows the settings your model supports. AirPods Pro 2 and 3 have the most. The equalizer needs recent AirPods firmware. Firmware updates aren't available on Android, so install them from an iPhone, iPad or Mac.

With a direct connection, CAPod also reads the AirPods' keys and saves them in the profile, so you don't have to extract them yourself.

## Supported models
{: #models }

Pick the model under **Device model** in your profile.

**AirPods:** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro:** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max:** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats:** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

Is your model missing, or does CAPod show it as unknown? [Contact the developer](/bugs#contact) with the model name. New models can usually be added once there is some data from them.

## Clones
{: #clones }

Some clones broadcast the same data as real AirPods. CAPod lists them as models ending in a question mark, for example **AirPods Pro?**. Whether a clone works can't be known in advance; many cheap ones don't broadcast anything CAPod can read.

CAPod can't tell whether AirPods are genuine. A clone that sends exactly the same data looks the same.
