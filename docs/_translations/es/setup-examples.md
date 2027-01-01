---
title: Ejemplos de configuración
lang: es
translation_key: setup-examples
language_name: Español
description: Ejemplos paso a paso que combinan los ajustes de inicio de Porter para objetivos habituales.
---
# Ejemplos de configuración
{: #setup-examples }

Cada configuración de abajo parte de un Porter que funciona: instalado e iniciado correctamente una vez. Si aún no lo has hecho, sigue primero [Instalar e iniciar Porter](/setup). Los inicios automáticos solo funcionan en el usuario principal del dispositivo. Usan root si la última vez iniciaste Porter con root. Si no, a menos que el dispositivo ya esté configurado para usar ADB a través de un puerto TCP, Porter tiene que estar [vinculado mediante depuración inalámbrica](/setup#wireless-debugging), aunque normalmente lo inicies desde un ordenador.

| Quiero que Porter… | Configuración |
| --- | --- |
| se ejecute siempre, también tras un reinicio | [Siempre en ejecución](#always-running) |
| vuelva a funcionar cuando estoy lejos de una red Wi-Fi | [Reinicios sin Wi-Fi](#restarts-without-wi-fi) |
| solo se ejecute mientras una app o una automatización lo necesite | [Inicio bajo demanda](#started-on-demand) |
| deje abierto el menor acceso de depuración posible | [Depuración desactivada cuando no se necesita](#debugging-off-when-not-needed) |
| se inicie tras un reinicio sin ninguna red Wi-Fi | [Sin Wi-Fi tras un reinicio](#no-wi-fi-after-a-restart) |

## Siempre en ejecución
{: #always-running }

Porter se inicia cuando el dispositivo se reinicia y vuelve a iniciarse si se detiene de forma inesperada.

Funciona con: root, o depuración inalámbrica en Android 11 o posterior (Android TV: 13 o posterior) con Wi-Fi tras un reinicio. Los Android TV más antiguos también pueden usar esta configuración si ya aceptan ADB por TCP.

1. En **Ajustes**, **Inicio**, activa **Iniciar al arrancar** y **Watchdog**. Si usas **Mantener ADB por TCP hasta reiniciar**, abre **Estado y detalles** de esa opción y asegúrate de que **Detener Porter tras el inicio después del arranque** esté desactivado.
2. Si Porter muestra **Operación en segundo plano** o **Alertas en segundo plano** en **Ajustes**, **Inicio**, tócalo y sigue los pasos. Sin ellos, Android puede detener Porter en segundo plano y Porter no puede avisarte cuando falla un inicio.
3. Sin root, si Porter puede pasar más de 7 días sin iniciarse, activa **Disable adb authorization timeout** en Opciones para desarrolladores; si no, Android olvida la vinculación. Esto también mantiene autorizados, aunque no se usen, todos los ordenadores y apps que autorizaste antes. [Más sobre la caducidad de las autorizaciones](/setup#authorization-timeout).

Sin root, los inicios automáticos necesitan Wi-Fi, a menos que ADB ya esté configurado para usar un puerto TCP. Para la depuración inalámbrica, Porter espera a una red que Android no considere de uso medido. En Android 11 y 12, Android te pide que vuelvas a permitir la red Wi-Fi tras cada reinicio; toca **Permitir** cuando aparezca el aviso. Para poder reiniciar Porter también durante el día sin Wi-Fi, añade [Reinicios sin Wi-Fi](#restarts-without-wi-fi).

## Reinicios sin Wi-Fi
{: #restarts-without-wi-fi }

Tras cada reinicio, inicia Porter una vez mediante la depuración inalámbrica con Wi-Fi. Después Porter intenta cambiar ADB a TCP. Cuando el cambio se completa, el watchdog y las apps de automatización pueden volver a iniciar Porter sin ninguna red hasta el próximo reinicio.

Funciona con: Android 11 o posterior; en Android TV, Android 13 o posterior.

1. En **Ajustes**, **Inicio**, activa **Mantener ADB por TCP hasta reiniciar** y confirma.
2. Opcional: antes de iniciar Porter, abre **Estado y detalles** y elige **Aleatorio** en **Puerto**. Así cada cambio elige un puerto nuevo, que los escáneres de red tienen menos probabilidades de encontrar. Cambiar esta opción no mueve un puerto que ya esté abierto.
3. Después de activar el ajuste, inicia Porter mediante la depuración inalámbrica. Si Porter ya está en ejecución y ADB todavía no está en TCP, detén Porter y vuelve a iniciarlo. Tras cada reinicio del dispositivo, hazlo tú o deja que lo haga **Iniciar al arrancar**. Iniciar desde un ordenador o con root no cambia ADB a TCP.
4. Abre **Estado y detalles** y comprueba que ADB está configurado para usar un puerto TCP. Porter omite el cambio mientras se ejecuta el servicio original de Shizuku y se inició mediante ADB.

Hasta el próximo reinicio, ADB sigue configurado para usar ese puerto. Mientras la depuración por USB está activada, ADB acepta conexiones en él desde todas las redes a las que se conecte el dispositivo, sin cifrar, incluso con Porter detenido. Con **Desactivar la depuración por USB al detener**, Porter intenta desactivar la depuración por USB cuando lo detienes. El puerto se cierra cuando se desactiva la depuración por USB y se vuelve a abrir cuando la depuración por USB se vuelve a activar. Los ordenadores que no hayas permitido antes siguen necesitando tu aprobación en el dispositivo. Cada cambio reinicia ADB, lo que desconecta los ordenadores y detiene todo lo demás que se haya iniciado mediante ADB. Úsalo solo si confías en las redes a las que te conectas. Para quitar la configuración TCP antes del próximo reinicio, desactiva **Mantener ADB por TCP hasta reiniciar** y elige **Cerrar ahora**. Esto reinicia ADB, lo que detiene Porter y todo lo demás que se haya iniciado mediante ADB. Comprueba que Porter indique que el puerto está cerrado. Si Porter no puede acceder a ADB porque la depuración por USB está desactivada, actívala y vuelve a intentarlo, o reinicia el dispositivo. Volver a activar la depuración por USB reabre temporalmente el puerto. [Más sobre mantener ADB en TCP](/setup#keep-adb-on-tcp-until-reboot).

## Inicio bajo demanda
{: #started-on-demand }

Una app de automatización o una app que lo admita inicia el servicio de Porter cuando necesita acceso ADB y lo detiene después. Cuando ADB está en TCP, esto también funciona sin Wi-Fi.

Funciona con: Android 11 o posterior con Wi-Fi al arrancar el dispositivo; en Android TV, Android 13 o posterior.

1. Configura [Reinicios sin Wi-Fi](#restarts-without-wi-fi) con **Iniciar al arrancar** activado. Puedes dejar **Watchdog** desactivado.
2. En **Mantener ADB por TCP hasta reiniciar**, **Estado y detalles**, activa **Detener Porter tras el inicio después del arranque**.
3. Abre **Ajustes**, **Controla Porter con apps de automatización** e introduce el token en tu app de automatización o en la app que inicia Porter. [Detalles del broadcast](/setup#start-and-stop-from-other-apps).
4. Opcional: en **Ajustes**, **Inicio**, activa **Desactivar la depuración por USB al detener**. Cuando una app detiene Porter o Porter se detiene solo tras un inicio al arrancar, Porter intenta desactivar la depuración por USB. Esto cierra el puerto TCP hasta que la depuración por USB se vuelva a activar. También desconecta los ordenadores y apps que usan ADB y detiene todo lo demás que se haya iniciado mediante ADB.

Tras un reinicio, Porter se inicia automáticamente y se vuelve a detener si ese inicio se hizo mediante ADB en TCP. Sigue en ejecución si, en cambio, se inició mediante la depuración inalámbrica o si una app de automatización ya le pidió que se iniciara. Sin el paso 4, detener Porter no cierra el puerto TCP; sigue abierto hasta el próximo reinicio, salvo que lo cierres antes. Con el paso 4, un inicio sin root vuelve a activar la depuración por USB si Porter todavía puede cambiar ese ajuste. Si no, actívala en Opciones para desarrolladores e inicia Porter una vez por tu cuenta. Cualquier app que conozca el token puede iniciar y detener Porter, así que introdúcelo solo en apps de confianza.

## Depuración desactivada cuando no se necesita
{: #debugging-off-when-not-needed }

Porter desactiva la depuración inalámbrica después de iniciarse a través de ella e intenta desactivar la depuración por USB cuando detienes Porter. Activar estas opciones no cambia un Porter en ejecución; se aplican a partir del siguiente inicio o detención.

Funciona con: Android 11 o posterior; en Android TV, Android 13 o posterior. El paso 2 también funciona en teléfonos más antiguos.

1. En **Ajustes**, **Inicio**, activa **Desactivar la depuración inalámbrica**.
2. Activa **Desactivar la depuración por USB al detener**. Actúa cuando detienes Porter, cuando una app de automatización lo detiene y cuando Porter se detiene solo tras un inicio al arrancar, pero solo si Porter se inició mediante ADB. Deja la depuración por USB sin cambios tras un inicio con root. También deja la depuración por USB activada mientras se ejecuta el servicio original de Shizuku iniciado mediante ADB, si Porter no puede comprobar qué se está ejecutando mediante ADB o si ya hay otro inicio en espera.
3. Opcional: configura también [Reinicios sin Wi-Fi](#restarts-without-wi-fi). Cuando Porter haya cambiado ADB a TCP, los inicios posteriores pueden usar ese puerto sin volver a activar la depuración inalámbrica. Hasta el próximo reinicio, ADB escucha en ese puerto, sin cifrar, en todas las redes a las que se conecte el dispositivo mientras la depuración por USB está activada. Cuando el paso 2 desactiva la depuración por USB, el puerto se cierra hasta que la depuración por USB se vuelva a activar. Si Android vuelve a pedir que permitas la depuración inalámbrica en esta red cuando Porter ya se ejecuta en TCP, toca **Cancelar**; Porter sigue en ejecución.

Desactivar la depuración inalámbrica desconecta los ordenadores y apps que la usan. Desactivar la depuración por USB desconecta los ordenadores y apps que usan ADB y detiene todo lo que se haya iniciado mediante ADB. Sin root, **Iniciar al arrancar**, el watchdog y los inicios por automatización pueden volver a activar la depuración por USB. Si ADB no está ya configurado para usar un puerto TCP, también pueden volver a activar la depuración inalámbrica. Android puede entonces volver a pedirte que permitas la red. La depuración por USB sigue activada mientras Porter se ejecuta mediante acceso de depuración, porque Porter la necesita.

Para mantener la depuración completamente desactivada, desactiva **Iniciar al arrancar** y **Watchdog**, desactiva las automatizaciones que inician Porter y detén Porter. Si después la depuración sigue activada, por ejemplo sin el paso 2 o tras un inicio con root, desactívala en Opciones para desarrolladores. [Más sobre los ajustes de depuración](/setup#keep-debugging-off).

## Sin Wi-Fi tras un reinicio
{: #no-wi-fi-after-a-restart }

Con root, Porter se inicia tras un reinicio sin esperar a la Wi-Fi: inicia Porter una vez con root y después activa **Iniciar al arrancar**.

Sin root, el inicio automático necesita Wi-Fi tras un reinicio, a menos que el dispositivo ya acepte ADB a través de un puerto TCP. Android cierra el puerto temporal abierto por **Mantener ADB por TCP hasta reiniciar** cuando el dispositivo se reinicia. Aun así, puedes iniciar Porter manualmente desde un ordenador por USB sin Wi-Fi; consulta [Con un ordenador](/setup#with-a-computer).
