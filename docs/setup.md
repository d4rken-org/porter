---
title: Install and start
lang: en
translation_key: setup
language_name: English
---
# Install and start Porter

Download Porter from [GitHub Releases](https://github.com/d4rken-org/porter/releases), then follow the steps below.

## Install

1. Download the Porter APK from the release's **Assets** section. Source-code ZIP and TAR files are not Android apps.
2. Open the APK on your device. If Android asks, allow your browser or file manager to install apps from this source.
3. Open Porter.

For apps that support Porter directly, Porter alone is enough. If an app only supports Shizuku, open **Shizuku compatibility** in the FOSS build to install the included companion and review a replacement/import before removing Shizuku. The separate **Porter Compatibility** APK from the same release is also available. For manual installation, uninstall Shizuku first: the companion cannot be installed alongside it. Keep the companion installed while using those apps with Porter. See the [compatibility guide](/compatibility) for more details.

## Choose how to start

Startup methods appear directly on the home screen while the service is stopped.

| Your device | Startup method |
| --- | --- |
| Android 11 or newer with wireless debugging | [Wireless debugging](#wireless-debugging) |
| Android 7.0 or newer and a computer | [USB debugging](#with-a-computer) |
| Already rooted | [Root](#root) |

## Wireless debugging

You need a Wi-Fi connection and Android 11 or newer. Some device manufacturers restrict wireless debugging; if it is unavailable, use a computer.

1. Enable **Developer options** in Android Settings. Usually this means opening **About phone** and tapping **Build number** seven times. The location varies by device.
2. In Developer options, enable **USB debugging** and **Wireless debugging**. Accept Android's network authorization prompt if it appears.
3. In Porter, tap **Pairing** under **Start via Wireless debugging**. Allow notifications and, if requested, nearby-device or local-network access.
4. Open Android's **Wireless debugging** settings and tap **Pair device with pairing code**. Keep that dialog open.
5. Expand Porter's pairing notification and enter the code shown by Android. Wait for pairing to succeed.
6. Return to Porter and tap **Start** under **Start via Wireless debugging**.
7. Check that Porter says **Porter is running**.

Porter leaves Android's debugging settings enabled when it stops. You can turn them off in Developer options when you no longer need debugging access. To have USB debugging turned off whenever you stop Porter, enable **Turn off USB debugging when stopping** under **Settings**, **Startup**. It acts on **Stop Porter**, on the [STOP action](#start-and-stop-from-other-apps) and when Porter stops itself after a boot start, and only when Porter was started over ADB. This disconnects computers and apps that use ADB, and anything started over ADB stops. Porter leaves USB debugging on while the original Shizuku service started over ADB runs. **Start on boot**, the watchdog and [automation starts](#start-and-stop-from-other-apps) can turn debugging back on when they try to start Porter without root. To keep debugging off, turn off **Start on boot** and **Watchdog** under **Settings**, **Startup**, and disable automations that start Porter. To have wireless debugging turned off whenever Porter starts through it, enable **Turn off wireless debugging** under **Settings**, **Startup**. This disconnects computers and apps that use wireless debugging, and Android may ask to allow the network again at the next start, including automatic restarts.
{: #keep-debugging-off }

**Keep ADB on TCP until reboot** (Settings, Startup) lets Porter restart without Wi-Fi until the next reboot. After a start through wireless debugging, Porter switches ADB to TCP port 5555 by default. This restarts ADB: connected computers and apps are disconnected and anything they started over ADB stops. Porter names what the switch stopped, in the start output or, for a start in the background, in a notification. Porter skips the switch while the original Shizuku service runs and was started over ADB; Shizuku started with root keeps running. Until reboot, ADB stays set to that port and, while USB debugging is on, listens on it unencrypted on every network the device joins; connections still need authorization. With **Turn off USB debugging when stopping**, the port is closed while Porter is stopped and opens again when the next start turns USB debugging back on. Under **Port** in the setting's **Status and details**, choose **Random** to have each switch pick a new port, which network scanners are less likely to find, or **Custom** for a fixed port of your own (1024 to 65535). Turning the setting off offers to close the port right away, which stops Porter. Closing needs ADB to be reachable: if USB debugging is off, turn it on and try again, or restart the device. If Android asks "Allow USB debugging?", allow it. If it asks again to allow wireless debugging on this network, either answer keeps Porter running. **Stop Porter after a boot start**, under **Status and details**, needs **Start on boot**: Porter stops again right after a start at boot that went over ADB on TCP, so automation apps can start it later without Wi-Fi until the next reboot. Porter keeps running if that start went through wireless debugging instead, for example because the switch was skipped, or if an automation app already asked for Porter.
{: #keep-adb-on-tcp-until-reboot }

To combine these settings for a goal, such as restarts without Wi-Fi or keeping debugging off, see [Setup examples](/setup-examples).

Pairing normally only needs to be done once. Starting the service is a separate step and is needed again after a device restart. If Android forgets the pairing, repeat these steps. Android revokes debugging authorizations that have not been used for 7 days by default. If you sometimes go longer without starting Porter, enable **Disable adb authorization timeout** in Developer options. This turns off automatic expiry for all saved debugging authorizations, not only Porter's, so computers and apps you authorized earlier stay authorized while unused.
{: #authorization-timeout }

If you selected **In-app dialog** under **Settings**, **Startup**, **Pairing method**, wait for Porter's dialog to discover the pairing service, then enter the code there. If it asks for a port, use the pairing port from Android's pairing-code dialog, not the connection port on the main Wireless debugging screen.

### Android TV

On a TV with wireless debugging, choose **Pairing** in Porter and follow the instructions to enable its pairing accessibility service. Within one minute, open **Developer options**, **Wireless debugging**, then **Pair device with pairing code**. Keep that dialog open while Porter reads the code and completes pairing.

Porter displays a progress panel over the pairing-code screen. Leave that screen open until the pairing result appears. Porter then opens its result screen and turns off its pairing accessibility service. The result screen confirms when the service is off, separately from whether pairing worked. Choose **Start** after success, or **Retry** after a failure or timeout. If Porter does not open automatically, open it to see the result. For installation controls that cannot be selected with a remote, see [TV installation warnings](/troubleshooting#a-tv-installation-warning-cannot-be-selected-with-the-remote).

## With a computer

1. Install Google's [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) on your computer.
2. Enable Developer options and **USB debugging** on the Android device.
3. Connect the device with a USB data cable. Unlock it and approve the debugging connection. Only authorize a computer you trust.
4. Open a terminal in the Platform-Tools folder and run `adb devices`. On Windows PowerShell, use `./adb.exe devices`; on macOS or Linux, use `./adb devices` if ADB is not on your PATH.
5. In Porter, find **Start by connecting to a computer** and tap **View command**. Run that exact command on your computer, adjusting the `adb` executable prefix as above if needed.
6. Check that Porter says **Porter is running**. You can disconnect the cable afterward.

If more than one device is connected, insert `-s DEVICE_SERIAL` immediately after `adb` in the displayed command. Use the serial shown by `adb devices` for the device running Porter.

Get a new command from Porter after updating or reinstalling it. The path can change. Do not use a startup command copied from Shizuku or another installation.

## Root

This method is for devices that already have working root access. Installing Porter does not root your device.

1. Open Porter and tap **Start** in its root startup section.
2. Approve Porter's request in your root manager.
3. Check that Porter says **Porter is running** and shows root as the startup mode.

Stop the current Porter service before switching between root and debugging access.

## Allow an app

Open the app you want to use, enable its Porter or Shizuku integration, then approve Porter's access prompt. Only approve apps you trust: they can perform tasks with Porter's debugging or root access.

To remove access, tap **Applications** in Porter and turn off the app's authorization. Porter and Shizuku keep separate approvals.

To pause access for all apps, turn off **Allow app access** at the top of that screen. Individual approvals are preserved. Turn it back on to resume access. Already-started shell commands may continue while access is paused.

If the app has a service selector, choose Porter there. Follow the app's own setup instructions. If changing the selection requires restarting the app, use **Force stop** in Android's app settings and reopen it.

## Stop Porter

Tap **Porter is running** on the dashboard, then choose **Stop Porter**. Connected apps lose access until you start Porter again.

## Start and stop from other apps

Automation apps can start and stop Porter by sending a broadcast. Open **Settings**, **Control Porter with automation apps** in Porter to see the values to use:

- Action: `eu.darken.porter.START` or `eu.darken.porter.STOP`
- Package: `eu.darken.porter`
- Target: Broadcast Receiver
- Extra: a string named `auth` that contains the token shown in Porter

For example, from a computer:

```sh
adb shell am broadcast -a eu.darken.porter.START -p eu.darken.porter --es auth YOUR_TOKEN
```

Porter ignores broadcasts without the correct token. A wrong token shows a notification; a broadcast without the `auth` extra, or with an empty one, is ignored without one. Any app that knows the token can start or stop Porter, so keep it private. **Regenerate token?** replaces it; update your automations afterward.

Starting this way works like **Start on boot** under **Settings**, **Startup**: with root if you last started Porter with root, otherwise through debugging access. If the device already accepts ADB over a TCP port, for example after [**Keep ADB on TCP until reboot**](#wireless-debugging) switched it, Porter uses that port; this needs no Wi-Fi and also works before Android 11, including on older Android TVs. Otherwise it needs Android 11 or newer, Wi-Fi and Porter paired with wireless debugging, even if you usually start Porter from a computer. Start Porter successfully once yourself before relying on automation. Automation starts do nothing in a secondary Android user.

## Update Porter

Install the newer APK over the existing app and start Porter again. If you use Porter Compatibility, update it from the same release. Android requires matching signatures for updates; see [installation problems](/troubleshooting#android-wont-install-an-apk) if it refuses.
