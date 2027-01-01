---
title: Setup examples
lang: en
translation_key: setup-examples
language_name: English
---
# Setup examples

Each setup below starts from a working Porter: installed and started successfully once. If you haven't done that yet, follow [Install and start](/setup) first. Automatic starts only work in the device's main user. They use root if you last started Porter with root. Otherwise, unless the device is already configured to use ADB over a TCP port, Porter needs to be [paired with wireless debugging](/setup#wireless-debugging), even if you usually start it from a computer.

| I want Porter to… | Setup |
| --- | --- |
| run all the time, also after a restart | [Always running](#always-running) |
| come back when I'm away from Wi-Fi | [Restarts without Wi-Fi](#restarts-without-wi-fi) |
| run only while an app or automation needs it | [Started on demand](#started-on-demand) |
| leave as little debugging access open as possible | [Debugging off when not needed](#debugging-off-when-not-needed) |
| start after a restart with no Wi-Fi at all | [No Wi-Fi after a restart](#no-wi-fi-after-a-restart) |

## Always running

Porter starts after the device restarts and starts again if it stops unexpectedly.

Works with: root, or wireless debugging on Android 11 or newer (Android TV: 13 or newer) with Wi-Fi after a restart. Older Android TVs can also use this setup if they already accept ADB over TCP.

1. Under **Settings**, **Startup**, turn on **Start on boot** and **Watchdog**. If you use **Keep ADB on TCP until reboot**, open its **Status and details** and make sure **Stop Porter after a boot start** is off.
2. If Porter shows **Background operation** or **Background alerts** under **Settings**, **Startup**, tap it and follow the steps. Without them Android can stop Porter in the background, and Porter can't tell you when a start fails.
3. Without root, if Porter may go more than 7 days without a start, turn on **Disable adb authorization timeout** in Developer options; otherwise Android forgets the pairing. This also keeps every computer and app you authorized earlier authorized while unused. [More about authorization expiry](/setup#authorization-timeout).

Without root, automatic starts need Wi-Fi unless ADB is already configured to use a TCP port. For wireless debugging, Porter waits for a network Android considers unmetered. On Android 11 and 12, Android asks you to allow the Wi-Fi network again after every restart; tap **Allow** when the prompt appears. To restart Porter during the day without Wi-Fi as well, add [Restarts without Wi-Fi](#restarts-without-wi-fi).

## Restarts without Wi-Fi

After each restart, start Porter once through wireless debugging with Wi-Fi. Porter then tries to switch ADB to TCP. Once the switch succeeds, the watchdog and automation apps can start Porter again without any network until the next restart.

Works with: Android 11 or newer; on Android TV, Android 13 or newer.

1. Under **Settings**, **Startup**, turn on **Keep ADB on TCP until reboot** and confirm.
2. Optional: before starting Porter, open **Status and details** and choose **Random** under **Port**. Each switch then picks a new port, which network scanners are less likely to find. Changing this choice doesn't move an already open port.
3. After enabling the setting, start Porter through wireless debugging. If Porter is already running and ADB isn't on TCP yet, stop Porter and start it again. After each device restart, do this yourself or let **Start on boot** do it. Starting from a computer or with root doesn't switch ADB to TCP.
4. Open **Status and details** and check that ADB is configured to use a TCP port. Porter skips the switch while the original Shizuku service runs and was started over ADB.

Until the next restart, ADB stays configured to use that port. While USB debugging is on, ADB accepts connections on it from every network the device joins, without encryption, even while Porter is stopped. With **Turn off USB debugging when stopping**, Porter tries to turn USB debugging off when you stop it. The port closes when USB debugging turns off and opens again when USB debugging turns back on. Computers you haven't allowed before still need your approval on the device. Each switch restarts ADB, which disconnects computers and stops anything else started over ADB. Only use this if you trust the networks you join. To remove the TCP configuration before the next restart, turn off **Keep ADB on TCP until reboot** and choose **Close now**. This restarts ADB, which stops Porter and anything else started over ADB. Check that Porter reports the port closed. If Porter can't reach ADB because USB debugging is off, turn USB debugging on and try again, or restart the device. Turning USB debugging back on temporarily reopens the port. [More about keeping ADB on TCP](/setup#keep-adb-on-tcp-until-reboot).

## Started on demand

An automation app or an app that supports it starts the Porter service when it needs ADB access and stops it afterwards. Once ADB is on TCP, this also works without Wi-Fi.

Works with: Android 11 or newer with Wi-Fi when the device starts; on Android TV, Android 13 or newer.

1. Set up [Restarts without Wi-Fi](#restarts-without-wi-fi) with **Start on boot** on. You can leave **Watchdog** off.
2. In **Keep ADB on TCP until reboot**, **Status and details**, turn on **Stop Porter after a boot start**.
3. Open **Settings**, **Control Porter with automation apps** and enter the token in your automation app or the app that starts Porter. [Broadcast details](/setup#start-and-stop-from-other-apps).
4. Optional: under **Settings**, **Startup**, turn on **Turn off USB debugging when stopping**. When an app stops Porter or Porter stops itself after a boot start, Porter tries to turn USB debugging off. This closes the TCP port until USB debugging turns back on. It also disconnects computers and apps using ADB and stops anything else started over ADB.

After a restart, Porter starts automatically and stops again if that start went over ADB on TCP. It keeps running if it started through wireless debugging instead, or if an automation app already asked it to start. Without step 4, stopping Porter doesn't close the TCP port; it stays open until the next restart unless you close it earlier. With step 4, a start without root turns USB debugging back on if Porter can still change that setting. Otherwise, turn it on in Developer options and start Porter once yourself. Any app that knows the token can start and stop Porter, so only enter it in apps you trust.

## Debugging off when not needed

Porter turns wireless debugging off after starting through it and tries to turn USB debugging off when you stop Porter. Turning the settings on doesn't change a running Porter; they apply from the next start or stop.

Works with: Android 11 or newer; on Android TV, Android 13 or newer. Step 2 also works on older phones.

1. Under **Settings**, **Startup**, turn on **Turn off wireless debugging**.
2. Turn on **Turn off USB debugging when stopping**. It acts when you stop Porter, when an automation app stops it and when Porter stops itself after a boot start, but only if Porter was started over ADB. It leaves USB debugging unchanged after a start with root. It also leaves USB debugging on while the original Shizuku service started over ADB runs, if Porter can't check what is running over ADB, or if another start is already waiting.
3. Optional: also set up [Restarts without Wi-Fi](#restarts-without-wi-fi). Once Porter has switched ADB to TCP, later starts can use that port without turning wireless debugging back on. Until the next restart, ADB listens on that port, unencrypted, on every network the device joins while USB debugging is on. When step 2 turns USB debugging off, the port closes until USB debugging turns back on. If Android asks again to allow wireless debugging on this network after Porter is running on TCP, tap **Cancel**; Porter keeps running.

Turning wireless debugging off disconnects computers and apps using it. Turning USB debugging off disconnects computers and apps using ADB and stops anything started over ADB. Without root, **Start on boot**, the watchdog and automation starts can turn USB debugging back on. If ADB isn't already configured to use a TCP port, they can also turn wireless debugging back on. Android may then ask you to allow the network again. USB debugging stays on while Porter runs through debugging access, because Porter needs it.

To keep debugging off completely, turn off **Start on boot** and **Watchdog**, disable automations that start Porter, and stop Porter. If debugging is still on afterwards, for example without step 2 or after a start with root, turn it off in Developer options. [More about debugging settings](/setup#keep-debugging-off).

## No Wi-Fi after a restart

With root, Porter starts after a restart without waiting for Wi-Fi: start Porter with root once, then turn on **Start on boot**.

Without root, automatic startup needs Wi-Fi after a restart unless the device already accepts ADB over a TCP port. Android closes the temporary port opened by **Keep ADB on TCP until reboot** when the device restarts. You can still start Porter manually from a computer over USB without Wi-Fi; see [With a computer](/setup#with-a-computer).
