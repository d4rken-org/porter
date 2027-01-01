---
title: Instalar e iniciar Porter
lang: es
translation_key: setup
language_name: Español
description: Descarga Porter desde GitHub Releases y sigue estos pasos.
---
# Instalar e iniciar Porter
{: #install-and-start-porter }

Descarga Porter desde [GitHub Releases](https://github.com/d4rken-org/porter/releases) y sigue estos pasos.

## Instalación
{: #install }

1. Descarga el APK de Porter de la sección **Assets** de la versión. Los archivos ZIP y TAR de código fuente no son apps de Android.
2. Abre el APK en tu dispositivo. Si Android lo solicita, permite que tu navegador o gestor de archivos instale apps de esta fuente.
3. Abre Porter.

Para las apps que admiten Porter directamente, basta con Porter. Si una app solo admite Shizuku, abre **Compatibilidad con Shizuku** en la versión FOSS para instalar el complemento incluido y revisar el reemplazo y la importación antes de desinstalar Shizuku. El APK independiente de **Porter Compatibility** de la misma versión también está disponible. Para la instalación manual, desinstala Shizuku primero: el complemento no puede instalarse junto a él. Mantén el complemento instalado mientras uses esas apps con Porter. Consulta la [guía de compatibilidad](/compatibility).

## Elige cómo iniciarlo
{: #choose-how-to-start }

Los métodos de inicio aparecen directamente en la pantalla de inicio mientras el servicio está detenido.

| Tu dispositivo | Método de inicio |
| --- | --- |
| Android 11 o posterior con depuración inalámbrica | [Depuración inalámbrica](#wireless-debugging) |
| Android 7.0 o posterior y un ordenador | [Depuración por USB](#with-a-computer) |
| Ya tiene root | [Root](#root) |

## Depuración inalámbrica
{: #wireless-debugging }

Necesitas una conexión Wi-Fi y Android 11 o posterior. Algunos fabricantes restringen la depuración inalámbrica; si no está disponible, usa un ordenador.

1. Activa las **Opciones para desarrolladores** en los ajustes de Android. Normalmente debes abrir **Información del teléfono** y tocar **Número de compilación** siete veces. La ubicación varía según el dispositivo.
2. En Opciones para desarrolladores, activa **Depuración por USB** y **Depuración inalámbrica**. Acepta la autorización de red de Android si aparece.
3. En Porter, toca **Vinculación** en la sección de inicio mediante depuración inalámbrica. Permite las notificaciones y, si se solicita, el acceso a dispositivos cercanos o a la red local.
4. Abre los ajustes de **Depuración inalámbrica** de Android y toca **Emparejar dispositivo con código de sincronización**. Mantén el diálogo abierto.
5. Expande la notificación de vinculación de Porter e introduce el código que muestra Android. Espera a que la vinculación termine correctamente.
6. Vuelve a Porter y toca **Iniciar** en la sección de depuración inalámbrica.
7. Comprueba que Porter indique que está en ejecución.

Porter deja activados los ajustes de depuración de Android cuando se detiene. Puedes desactivarlos en Opciones para desarrolladores cuando ya no necesites acceso de depuración. Para que la depuración por USB se desactive cada vez que detengas Porter, activa la opción **Desactivar la depuración por USB al detener** en **Ajustes**, **Inicio**. Actúa en **Detener Porter**, en la [acción STOP](#start-and-stop-from-other-apps) y cuando Porter se detiene solo tras un inicio al arrancar, y solo cuando Porter se inició mediante ADB. Esto desconecta los ordenadores y apps que usan ADB, y todo lo que se haya iniciado mediante ADB se detiene. Porter deja la depuración por USB activada mientras se ejecuta el servicio original de Shizuku iniciado mediante ADB. **Iniciar al arrancar**, el watchdog y los [inicios por automatización](#start-and-stop-from-other-apps) pueden volver a activar la depuración cuando intentan iniciar Porter sin root. Para mantener la depuración desactivada, desactiva **Iniciar al arrancar** y **Watchdog** en **Ajustes**, **Inicio**, y desactiva las automatizaciones que inician Porter. Para que la depuración inalámbrica se desactive cada vez que Porter se inicie a través de ella, activa la opción **Desactivar la depuración inalámbrica** en **Ajustes**, **Inicio**. Esto desconecta los ordenadores y apps que usan la depuración inalámbrica, y Android puede volver a pedir que permitas la red en el siguiente inicio, incluidos los reinicios automáticos.
{: #keep-debugging-off }

**Mantener ADB por TCP hasta reiniciar** (Ajustes, Inicio) permite que Porter se reinicie sin Wi-Fi hasta el próximo reinicio del dispositivo. Tras un inicio mediante la depuración inalámbrica, Porter cambia ADB de forma predeterminada al puerto TCP 5555. Esto reinicia ADB: los ordenadores y apps conectados se desconectan y todo lo que hayan iniciado mediante ADB se detiene. Porter indica lo que detuvo el cambio, en la salida del inicio o, en un inicio en segundo plano, en una notificación. Porter omite el cambio mientras se ejecuta el servicio original de Shizuku y se inició mediante ADB; Shizuku iniciado con root sigue en ejecución. Hasta el reinicio, ADB sigue configurado en ese puerto y, mientras la depuración por USB está activada, escucha en él sin cifrar en todas las redes a las que se conecte el dispositivo; las conexiones siguen necesitando autorización. Con **Desactivar la depuración por USB al detener**, el puerto se cierra mientras Porter está detenido y se vuelve a abrir cuando el siguiente inicio vuelve a activar la depuración por USB. En **Puerto**, dentro de **Estado y detalles** de la opción, elige **Aleatorio** para que cada cambio use un puerto nuevo, que los escáneres de red tienen menos probabilidades de encontrar, o **Personalizado** para un puerto fijo propio (de 1024 a 65535). Al desactivar la opción, Porter ofrece cerrar el puerto de inmediato, lo que detiene Porter. Para cerrarlo, ADB tiene que estar accesible: si la depuración por USB está desactivada, actívala y vuelve a intentarlo, o reinicia el dispositivo. Si Android pregunta "¿Permitir depuración por USB?", permítela. Si vuelve a pedir que permitas la depuración inalámbrica en esta red, Porter sigue en ejecución con cualquiera de las dos respuestas. **Detener Porter tras el inicio después del arranque**, en **Estado y detalles**, requiere **Iniciar al arrancar**: Porter se vuelve a detener justo después de un inicio al arrancar que se hizo mediante ADB en TCP, para que las apps de automatización puedan iniciarlo más tarde sin Wi-Fi hasta el próximo reinicio. Porter sigue en ejecución si ese inicio se hizo mediante la depuración inalámbrica, por ejemplo porque se omitió el cambio, o si una app de automatización ya solicitó Porter.
{: #keep-adb-on-tcp-until-reboot }

Para combinar estos ajustes según un objetivo, como reinicios sin Wi-Fi o mantener la depuración desactivada, consulta [Ejemplos de configuración](/setup-examples).

Normalmente solo necesitas vincular el dispositivo una vez. Iniciar el servicio es un paso independiente que debes repetir tras reiniciar el dispositivo. Si Android olvida la vinculación, repite estos pasos. De forma predeterminada, Android revoca las autorizaciones de depuración que no se han usado durante 7 días. Si a veces pasas más tiempo sin iniciar Porter, activa **Disable adb authorization timeout** en Opciones para desarrolladores. Esto desactiva la caducidad automática de todas las autorizaciones de depuración guardadas, no solo las de Porter, así que los ordenadores y apps que autorizaste antes siguen autorizados aunque no se usen.
{: #authorization-timeout }

Si seleccionaste el diálogo dentro de la app en **Ajustes**, **Inicio**, **Método de vinculación**, espera a que el diálogo de Porter descubra el servicio e introduce allí el código. Si solicita un puerto, usa el puerto de vinculación del diálogo de código de Android, no el puerto de conexión de la pantalla principal de depuración inalámbrica.

### Android TV
{: #android-tv }

En un televisor con depuración inalámbrica, elige **Vinculación** en Porter y sigue las instrucciones para activar su servicio de accesibilidad de vinculación. Antes de un minuto, abre **Opciones para desarrolladores**, **Depuración inalámbrica** y luego **Emparejar dispositivo con código de sincronización**. Mantén ese diálogo abierto mientras Porter lee el código y completa la vinculación.

Porter muestra un panel de progreso sobre la pantalla del código de vinculación. Déjala abierta hasta que aparezca el resultado de la vinculación. Después Porter abre su pantalla de resultado y desactiva su servicio de accesibilidad de vinculación. Esa pantalla confirma cuándo el servicio está desactivado, con independencia de si la vinculación funcionó. Elige **Iniciar** tras un resultado correcto, o **Reintentar** tras un fallo o si se agota el tiempo. Si Porter no se abre automáticamente, ábrelo para ver el resultado. Para los controles de instalación que no se pueden seleccionar con el mando, consulta las [advertencias de instalación en el televisor](/troubleshooting#a-tv-installation-warning-cannot-be-selected-with-the-remote).

## Con un ordenador
{: #with-a-computer }

1. Instala las [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) de Google en tu ordenador.
2. Activa las Opciones para desarrolladores y la **Depuración por USB** en el dispositivo Android.
3. Conéctalo con un cable USB de datos. Desbloquéalo y aprueba la conexión de depuración. Autoriza solo ordenadores de confianza.
4. Abre un terminal en la carpeta Platform-Tools y ejecuta `adb devices`. En Windows PowerShell usa `./adb.exe devices`; en macOS o Linux, usa `./adb devices` si ADB no está en tu PATH.
5. En Porter, busca la sección de inicio mediante un ordenador y toca **Ver comando**. Ejecuta ese comando exacto en tu ordenador, ajustando el prefijo del ejecutable `adb` como se indica arriba si es necesario.
6. Comprueba que Porter esté en ejecución. Después puedes desconectar el cable.

Si hay varios dispositivos conectados, inserta `-s DEVICE_SERIAL` inmediatamente después de `adb` en el comando mostrado. Usa el número de serie que muestra `adb devices` para el dispositivo donde se ejecuta Porter.

Obtén un comando nuevo de Porter tras actualizarlo o reinstalarlo: la ruta puede cambiar. No uses un comando de inicio copiado de Shizuku o de otra instalación.

## Root
{: #root }

Este método es para dispositivos que ya tienen acceso root funcional. Instalar Porter no rootea el dispositivo.

1. Abre Porter y toca **Iniciar** en la sección de inicio con root.
2. Aprueba la solicitud de Porter en tu gestor de root.
3. Comprueba que Porter esté en ejecución y muestre root como modo de inicio.

Detén el servicio de Porter antes de cambiar entre root y acceso de depuración.

## Autorizar una app
{: #allow-an-app }

Abre la app que quieras usar, activa su integración con Porter o Shizuku y aprueba la solicitud de acceso de Porter. Autoriza solo apps de confianza: pueden realizar tareas con el acceso de depuración o root de Porter.

Para retirar el acceso, toca **Aplicaciones** en Porter y desactiva la autorización de esa app. Porter y Shizuku mantienen autorizaciones independientes.

Para pausar el acceso de todas las apps, desactiva **Permitir el acceso de las apps** en la parte superior de esa pantalla. Las autorizaciones individuales se conservan. Vuelve a activarlo para reanudar el acceso. Los comandos de shell ya iniciados pueden continuar durante la pausa.

Si la app tiene un selector de servicio, elige Porter. Sigue las instrucciones de la propia app. Si cambiar la selección requiere reiniciarla, usa **Forzar detención** en los ajustes de la app en Android y vuelve a abrirla.

## Detener Porter
{: #stop-porter }

Toca la tarjeta que indica que Porter está en ejecución y elige **Detener Porter**. Las apps conectadas pierden el acceso hasta que vuelvas a iniciar Porter.

## Iniciar y detener desde otras apps
{: #start-and-stop-from-other-apps }

Las apps de automatización pueden iniciar y detener Porter enviando un broadcast. Abre **Ajustes**, **Controla Porter con apps de automatización** en Porter para ver los valores que debes usar:

- Acción: `eu.darken.porter.START` o `eu.darken.porter.STOP`
- Paquete: `eu.darken.porter`
- Destino: Broadcast Receiver
- Extra: una cadena llamada `auth` que contiene el token que muestra Porter

Por ejemplo, desde un ordenador:

```sh
adb shell am broadcast -a eu.darken.porter.START -p eu.darken.porter --es auth YOUR_TOKEN
```

Porter ignora los broadcasts sin el token correcto. Un token incorrecto muestra una notificación; un broadcast sin el extra `auth`, o con uno vacío, se ignora sin notificación. Cualquier app que conozca el token puede iniciar o detener Porter, así que mantenlo en privado. **¿Regenerar el token?** lo sustituye; actualiza después tus automatizaciones.

Iniciar Porter de esta forma funciona como **Iniciar al arrancar** en **Ajustes**, **Inicio**: con root si la última vez iniciaste Porter con root y, si no, mediante acceso de depuración. Si el dispositivo ya acepta ADB a través de un puerto TCP, por ejemplo después de que [**Mantener ADB por TCP hasta reiniciar**](#wireless-debugging) lo cambiara, Porter usa ese puerto; esto no necesita Wi-Fi y también funciona en versiones anteriores a Android 11, incluidos televisores Android TV antiguos. En caso contrario, necesita Android 11 o posterior, Wi-Fi y que Porter esté vinculado mediante depuración inalámbrica, aunque normalmente inicies Porter desde un ordenador. Inicia Porter correctamente una vez por tu cuenta antes de depender de la automatización. Los inicios por automatización no hacen nada en un usuario secundario de Android.

## Actualizar Porter
{: #update-porter }

Instala el APK más reciente sobre la app existente e inicia Porter de nuevo. Si usas Porter Compatibility, actualízalo desde la misma versión. Android exige firmas coincidentes para las actualizaciones; consulta los [problemas de instalación](/troubleshooting#android-wont-install-an-apk) si no lo permite.
