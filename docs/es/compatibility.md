---
title: Compatibilidad
description: "Qué modelos de AirPods y Beats reconoce CAPod y qué necesita cada función de tus auriculares y tu teléfono."
permalink: /es/compatibility
lang: es
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# Compatibilidad
{: #compatibility }

Que una función esté disponible depende de algo más que el modelo. CAPod obtiene su información de tres formas, y cada una necesita un poco más que la anterior.

## Batería y estado
{: #battery-and-status }

Los AirPods y los Beats emiten su estado a todos los teléfonos cercanos. Según el modelo, eso incluye los niveles de batería, el estado de carga, la tapa del estuche y la detección en el oído. CAPod lee estas emisiones para todos los modelos de la lista de abajo. No hace falta que estén emparejados con tu teléfono, pero CAPod solo se actualiza mientras la app está abierta, salvo que tu perfil tenga un [dispositivo emparejado](/es/setup#background).

La emisión pública indica la batería en pasos del 10 %. Con las [claves](/es/airpod-keys) de tus AirPods, CAPod descifra la parte privada y muestra porcentajes exactos. Una [conexión directa](#airpods-settings) también da porcentajes exactos.

## Funciones en segundo plano
{: #background-features }

La reproducción y pausa automáticas, las ventanas emergentes, la conexión automática, la notificación de carga completa y el recordatorio de batería del estuche necesitan unos auriculares emparejados con tu teléfono y configurados como **Dispositivo emparejado** en tu perfil. Consulta [Configuración](/es/setup#profile).

La detección en el oído depende de los auriculares. Algunos AirPods solo informan de si están en el oído para el auricular que se usa como micrófono. **Modo un solo auricular**, en la configuración del dispositivo, hace que la reproducción y pausa automáticas reaccionen a un solo auricular.

## Ajustes de los AirPods
{: #airpods-settings }

Cambiar el control de ruido, los controles de pulsación y otros ajustes requiere una conexión Bluetooth directa con los AirPods. Android solo admite esa conexión desde una corrección que Google publicó en marzo de 2026:

- Se espera que Android 17 y las ROM basadas en él funcionen.
- En Android 16 depende de la actualización del fabricante. Los teléfonos Pixel la recibieron con la actualización de abril de 2026.
- Las versiones anteriores no la tienen.

Si tu teléfono no la tiene, **Configuración del dispositivo** muestra **Ajustes avanzados no disponibles**. La batería, las ventanas emergentes, los widgets y la reproducción y pausa automáticas siguen funcionando. El [registro de compatibilidad](https://github.com/d4rken-org/capod/issues/538) recoge qué teléfonos y ROM funcionan; puedes añadir el tuyo allí.

CAPod solo muestra los ajustes que admite tu modelo. Los AirPods Pro 2 y 3 son los que más ajustes ofrecen. El ecualizador necesita un firmware reciente de los AirPods. Las actualizaciones de firmware no están disponibles en Android, así que instálalas desde un iPhone, iPad o Mac.

Con una conexión directa, CAPod también lee las claves de los AirPods y las guarda en el perfil, así que no tienes que extraerlas tú.

## Modelos compatibles
{: #models }

Elige el modelo en **Modelo del dispositivo** dentro de tu perfil.

**AirPods:** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro:** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max:** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats:** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

¿Falta tu modelo o CAPod lo muestra como desconocido? [Contacta con el desarrollador](/es/bugs#contact) indicando el nombre del modelo. Normalmente se pueden añadir modelos nuevos en cuanto hay algunos datos de ellos.

## Clones
{: #clones }

Algunos clones emiten los mismos datos que unos AirPods auténticos. CAPod los muestra como modelos que terminan en signo de interrogación, por ejemplo **AirPods Pro?**. No se puede saber de antemano si un clon funcionará; muchos clones baratos no emiten nada que CAPod pueda leer.

CAPod no puede saber si unos AirPods son auténticos. Un clon que envía exactamente los mismos datos se ve igual.
