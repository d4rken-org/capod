---
title: Configuración y permisos
description: "Instala CAPod, concede sus permisos de Bluetooth, configura un perfil de dispositivo y elige cuánto funciona en segundo plano."
permalink: /es/setup
lang: es
translation_key: setup
source_hash: 05078be09210db30
---
# Configuración y permisos
{: #setup--permissions }

Primero empareja tus AirPods con el teléfono en los ajustes de Bluetooth de Android. CAPod no empareja dispositivos, trabaja con el emparejamiento que Android ya tiene.

Instala CAPod desde [Google Play, GitHub o F-Droid](/es/#download), ábrelo y toca **Continuar**. A continuación, el panel principal muestra una tarjeta por cada permiso que CAPod todavía necesita.

## Permisos
{: #permissions }

Toca **Conceder el permiso** en cada tarjeta. Los permisos que veas dependen de tu versión de Android y de las funciones que actives.

| Permiso | Versión de Android | Motivo |
|---|---|---|
| **El Bluetooth está escaneando** y **Conexión Bluetooth** (Android los llama *Dispositivos cercanos*) | 12 y posteriores | Recibir las emisiones de tus AirPods y comunicarse con los AirPods conectados. |
| **Mostrar las notificaciones** | 13 y posteriores | Notificación de batería y recordatorios. |
| **Bluetooth** y **Acceso preciso a tu ubicación** | 11 y anteriores | Android solo entrega los resultados del escaneo Bluetooth a las apps con acceso a la ubicación. CAPod no usa tu ubicación. |
| **Acceso a la ubicación en segundo plano** | 10 y 11 | Solo con **Conexión automática** activada, para que el escaneo continúe en segundo plano. |
| **Desactivar las optimizaciones de la batería** | todas | Solo con **Conexión automática** activada, para que Android no detenga CAPod. |
| **Ventana emergente** (*Mostrar sobre otras aplicaciones*) | todas | Solo para las ventanas emergentes, o cuando una pulsación está configurada para abrir el asistente de voz. |

En Android 12 y posteriores, CAPod indica a Android que nunca deduce tu ubicación a partir de los escaneos Bluetooth, así que no necesita ningún permiso de ubicación.

## Configura tu perfil de dispositivo
{: #profile }

Un perfil le indica a CAPod cuáles son tus auriculares. CAPod crea uno vacío llamado **Mis auriculares** la primera vez que se inicia. Abre **Ajustes** y luego **Dispositivos**, o toca **Gestionar dispositivos** en el panel principal, y edítalo:

1. **Nombre del perfil**: el nombre que quieras.
2. **Modelo del dispositivo**: tu modelo exacto. CAPod solo reconoce las emisiones que coinciden con él. Consulta [Compatibilidad](/es/compatibility#models).
3. **Dispositivo emparejado**: elige tus AirPods en la lista de dispositivos emparejados con este teléfono. Sin él, CAPod solo puede mostrar la batería mientras la app está abierta. Consulta [Monitoreo en segundo plano](#background).
4. **Clave de Identidad** y **Clave de cifrado**: opcionales. Dan porcentajes de batería exactos y garantizan que CAPod nunca muestre los AirPods de otra persona. En muchos teléfonos CAPod las rellena por sí solo. Consulta [Claves de los AirPods](/es/airpod-keys).
5. **Calidad mínima de la señal**: ignora los dispositivos con una señal más débil que esta. Súbela si CAPod detecta los AirPods de otras personas. Bájala si los tuyos solo se detectan cuando están justo al lado del teléfono.
6. Toca **Guarda el perfil**. Tus auriculares aparecerán entonces en el panel principal cuando estén cerca.

Puedes añadir un perfil para cada par de auriculares. Arrastra los perfiles en la lista para cambiar su orden; los perfiles situados más arriba tienen prioridad. La versión gratuita muestra un perfil en el panel principal; para mostrar más se necesita Pro.

## Monitoreo en segundo plano
{: #background }

CAPod no tiene un interruptor de monitoreo. Decide cuánto funciona según tu primer perfil con un dispositivo emparejado:

- **Sin dispositivo emparejado**: CAPod solo se actualiza mientras la app está abierta. El panel principal indica **Monitoreo en segundo plano desactivado**. Las ventanas emergentes, la reproducción y pausa automáticas y las notificaciones no funcionan.
- **Con dispositivo emparejado**: CAPod funciona en segundo plano mientras esos AirPods están conectados y se detiene poco después de que se desconecten.
- **Conexión automática activada** en los ajustes del dispositivo de ese perfil: CAPod funciona todo el tiempo, para poder pedir a Android que conecte los AirPods cuando estén cerca.

Mientras CAPod funciona en segundo plano, Android exige una notificación. Se llama **Estado del dispositivo** y muestra tus niveles de batería. Para seguir monitoreando sin verla, abre **Ajustes**, luego la entrada **Ajustes** de los ajustes generales, y activa **Notificación adicional** en **Otros**. CAPod mostrará entonces una segunda notificación solo mientras haya un dispositivo conectado, y podrás silenciar el canal **Estado del dispositivo** en los ajustes de notificaciones de Android.

Algunos fabricantes detienen las apps en segundo plano aunque muestren una notificación. Si CAPod deja de actualizarse al cabo de un rato, permite que funcione en segundo plano y exclúyelo de la optimización de batería. [dontkillmyapp.com](https://dontkillmyapp.com) tiene instrucciones para la mayoría de los teléfonos.

## Configuración del dispositivo
{: #device-settings }

Toca el botón de ajustes en la tarjeta de un dispositivo del panel principal para abrir **Configuración del dispositivo**. Lo que ves ahí depende de la conexión:

- **Reacciones** (reproducción y pausa automáticas, ventanas emergentes, conexión automática, notificaciones) necesitan que el perfil tenga un dispositivo emparejado y que esté conectado al teléfono.
- **Control de ruido**, **Sonido** y **Controles** necesitan además una conexión directa con los AirPods. Si el Bluetooth del teléfono no la admite, CAPod muestra **Ajustes avanzados no disponibles**. Consulta [Compatibilidad](/es/compatibility#airpods-settings).
- **Dispositivo no cercano** significa que CAPod no recibe nada del dispositivo en este momento.
