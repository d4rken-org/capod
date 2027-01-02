---
title: Preguntas frecuentes y solución de problemas
description: "Respuestas sobre la detección de CAPod, las lecturas de batería, el monitoreo en segundo plano, las ventanas emergentes, la configuración del dispositivo y Pro."
permalink: /es/faq
lang: es
translation_key: faq
source_hash: 8148c24196277402
---
# Preguntas frecuentes y solución de problemas
{: #faq--troubleshooting }

## CAPod no detecta mis AirPods
{: #not-detected }

1. Comprueba que el **Modelo del dispositivo** de tu perfil sea **Detectar automáticamente** o exactamente tu modelo. Con un modelo concreto, CAPod ignora las emisiones de otros modelos.
2. Busca **Dispositivos no emparejados** en el panel principal y toca **Mostrar**. Si tus AirPods aparecen ahí, el perfil no coincide con ellos. Si no ves la tarjeta, desactiva **Ocultar dispositivos no reconocidos** en los ajustes generales.
3. Abre el estuche cerca del teléfono con los AirPods dentro.
4. Ejecuta el **Solucionador de problemas** desde **Ajustes**, **Soporte**. Prueba las opciones de compatibilidad una a una, conserva la combinación que funciona y puede crear un perfil para un dispositivo que encuentre.
5. Reinicia el teléfono. A veces el Bluetooth necesita empezar de cero.

Si no aparece nada, ni siquiera como dispositivo no reconocido, puede que los auriculares sean un clon que no emite datos compatibles o que el Bluetooth del teléfono no sea fiable. Las ROM personalizadas son una causa habitual. [Contacta con el desarrollador](/es/bugs#contact) indicando los modelos de tu teléfono y de tus auriculares.

## Mis AirPods se detectan durante un rato y luego desaparecen
{: #detection-stops }

Si funciona justo después de reiniciar y luego deja de hacerlo, normalmente el culpable es el Bluetooth del teléfono. Ejecuta el **Solucionador de problemas** o prueba tú mismo las **Opciones de compatibilidad** en los ajustes generales.

Si solo deja de funcionar mientras CAPod está en segundo plano, comprueba primero que tu perfil tenga un **Dispositivo emparejado**. Sin él, CAPod solo se actualiza mientras la app está abierta. Consulta [Monitoreo en segundo plano](/es/setup#background). Si hay un dispositivo emparejado y CAPod sigue deteniéndose, es Android o el fabricante quien lo detiene. Excluye CAPod de la optimización de batería y consulta [dontkillmyapp.com](https://dontkillmyapp.com) para tu teléfono.

## ¿Por qué la batería solo cambia en pasos del 10 %?
{: #ten-percent-steps }

Es todo lo que contiene la emisión pública. CAPod muestra porcentajes exactos mientras tiene una [conexión directa](/es/compatibility#airpods-settings) con los AirPods, o cuando las [claves](/es/airpod-keys) de tus AirPods están en el perfil.

## La batería del estuche no se actualiza
{: #case-battery }

El estuche informa de su batería a través de los AirPods que tiene dentro. Pon al menos un AirPod en el estuche y abre la tapa cerca del teléfono para obtener una lectura nueva. Hasta entonces, CAPod muestra el último valor que recibió.

## CAPod muestra los AirPods de otra persona
{: #wrong-device }

Sin claves, CAPod identifica los dispositivos por modelo e intensidad de señal, así que otro par del mismo modelo que esté cerca puede confundirse con el tuyo. Añade las [claves](/es/airpod-keys) al perfil para que CAPod identifique tus AirPods con exactitud, o sube la **Calidad mínima de la señal** en el perfil.

## ¿Por qué CAPod necesita acceso a la ubicación?
{: #location }

Solo en Android 11 y anteriores, donde Android solo entrega los resultados del escaneo Bluetooth a las apps con acceso a la ubicación. CAPod no usa ni guarda tu ubicación. En Android 12 y posteriores usa en su lugar el permiso **El Bluetooth está escaneando** y no necesita acceso a la ubicación. Consulta [Permisos](/es/setup#permissions).

## ¿Por qué hay una notificación permanente?
{: #notification }

Android la exige mientras una app funciona en segundo plano. Cuánto tiempo funciona CAPod depende de tu perfil, y puedes ocultar la notificación con **Notificación adicional**. Consulta [Monitoreo en segundo plano](/es/setup#background).

## Samsung dice que CAPod gasta mucha batería
{: #samsung-battery }

El Cuidado del dispositivo de Samsung marca todas las apps que tienen un servicio en segundo plano, consuman lo que consuman en realidad. Comprueba el consumo real en **Ajustes**, **Batería** de Android. Si CAPod gasta mucho, desactiva **Conexión automática** en la configuración del dispositivo del perfil. CAPod solo funcionará entonces mientras tus AirPods estén conectados.

## La pausa automática es lenta o solo funciona con un AirPod
{: #autopause }

Sin la [conexión directa](/es/compatibility#airpods-settings), CAPod depende de las emisiones, y muchos teléfonos acumulan las emisiones y las entregan por lotes. Activar **Desactivar procesamiento por lotes por hardware** en las opciones de compatibilidad hace que Android las entregue de inmediato, con un pequeño coste de batería.

Algunos AirPods solo informan de si están en el oído para el auricular que se usa como micrófono. Si la pausa solo funciona con un auricular concreto, ese es el motivo. **Modo un solo auricular**, en la configuración del dispositivo, hace que la reproducción y pausa automáticas reaccionen a un solo auricular.

## La ventana emergente no aparece
{: #popup }

- Activa **Mostrar ventana emergente de la funda** o **Mostrar ventana emergente de conexión** en la **Configuración del dispositivo**. Ambas están desactivadas por defecto y necesitan Pro.
- Las ventanas emergentes no se muestran mientras CAPod está abierto.
- CAPod necesita el permiso **Ventana emergente** (*Mostrar sobre otras aplicaciones*).
- El perfil necesita un [dispositivo emparejado](/es/setup#background) para que CAPod funcione en segundo plano.

Cierra la ventana emergente con **Cerrar**, tocando fuera de ella o deslizándola hacia abajo.

## La configuración del dispositivo dice "Ajustes avanzados no disponibles"
{: #advanced-settings-unavailable }

El Bluetooth de tu teléfono no admite la conexión directa que necesitan estos ajustes. Una actualización del sistema de tu fabricante puede añadirla. Consulta [Ajustes de los AirPods](/es/compatibility#airpods-settings).

Si faltan los ajustes aunque tu teléfono los admita, comprueba que los AirPods estén conectados en los ajustes de Bluetooth de Android y configurados como **Dispositivo emparejado** en el perfil, y espera unos segundos después de abrir el estuche.

## ¿Puede CAPod conectar mis AirPods?
{: #connect }

El emparejamiento se hace en los ajustes de Bluetooth de Android. Una vez emparejados los AirPods, **Conexión automática** en la configuración del dispositivo pide a Android que los conecte cuando estén cerca. Android 12 y posteriores lo restringen, así que puede que no funcione en todos los teléfonos.

## ¿Qué incluye Pro?
{: #pro }

Gratis: batería, estado de carga y detección en el oído, conexión automática, cambio de modo de control de ruido, conciencia de conversación, la notificación de batería y el icono de la barra de estado, y un dispositivo en el panel principal.

Pro desbloquea:

- Ventana emergente del estuche y ventana emergente de conexión
- Reproducción automática, pausa automática e iniciar música al ponérselos
- Notificación de carga completa y recordatorio de batería del estuche
- Widget de batería, widget de control de ruido y botón de Ajustes rápidos
- Controles de pulsación, volumen de tono, selección de micrófono, el ciclo de pulsación prolongada y **Permitir modo Desactivado**
- Detección de sueño y acciones de conciencia de conversación
- Temas y colores
- Más de un dispositivo en el panel principal

En Google Play, Pro es una compra o una suscripción. La versión FOSS de GitHub, F-Droid e IzzyOnDroid desbloquea Pro mediante **Patrocinadores**, por ejemplo cuando los pagos de Google Play no están disponibles en tu país.

Pro no puede hacer que funcione algo que tus auriculares o tu teléfono no admiten. Comprueba primero que la detección funciona con la versión gratuita. Puedes solicitar un reembolso a través de Google Play; que lo obtengas depende de la [política de reembolsos de Google Play](https://support.google.com/googleplay/answer/2479637).

## ¿Puede CAPod saber si unos AirPods son auténticos?
{: #genuine }

No. Un clon que envía los mismos datos que unos AirPods auténticos se ve idéntico. Consulta [Clones](/es/compatibility#clones).
