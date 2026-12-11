---
title: Troubleshooting
lang: en
translation_key: troubleshooting
language_name: English
---
# Troubleshooting

## Porter is not running

Starting Porter again after a device restart is normal when using debugging access. Open Porter and use your [startup method](/setup). Pairing with wireless debugging does not itself start the service.

## Automatic start does not work

Start Porter manually once after installation before relying on **Start on boot**. A successful debugging start grants the Android setting permission needed for later automatic starts. If a notification mentions `WRITE_SECURE_SETTINGS`, start Porter again using the computer method, then retry.

Automatic start still depends on Android making debugging access available and allowing Porter to run in the background. Check the [manufacturer settings](#manufacturer-settings) for your device. If it still fails, use a manual startup method.

## Wireless pairing does not finish

- Keep the device connected to Wi-Fi and check that Wireless debugging is enabled.
- Allow Porter notifications so you can enter the pairing code. Also allow nearby-device or local-network access when Android requests it.
- Keep Android's pairing-code dialog open while entering the code in Porter's notification. If the code expires, open a new pairing dialog.
- If entering the pairing code in Porter's in-app dialog, copy the pairing port from the pairing-code dialog, not the connection port on the main Wireless debugging screen.
- If a VPN or local-network restriction blocks discovery, try a network where device communication is allowed.
- On Xiaomi/POCO devices with MIUI, the pairing notification may not accept input. In Android's settings, set the notification style under **Notifications**, **Notification shade** to **Android**, or select **In-app dialog** under **Settings**, **Startup**, **Pairing method** in Porter.

If a code was rejected, choose **Retry** in the notification. If the notification is missing or still shows an old code, return to **Pairing** in Porter and choose **Restart pairing**. Close Android's old pairing-code dialog and open a new one, then enter the new code. You do not need to clear Porter's cache or app data.

On Android TV, Porter shows a result when pairing succeeds, fails or times out. Choose **Retry** after a failure; enable the pairing accessibility service again if asked. If Porter does not open automatically, open it to see the saved result. Pairing success is followed by a separate **Start** step.

New pairings appear as **Porter** in Android's paired-device list. An existing entry may still say **shizuku** until you forget that entry and pair again. Renaming the display label does not require replacing the saved key, and an existing pairing can keep working. This label is separate from the Shizuku API badges in Porter's app list.

When wireless debugging is unavailable or unreliable on your device, [start from a computer](/setup#with-a-computer).

## The computer cannot find the device

Run `adb devices`. If it says `unauthorized`, unlock the device and approve the debugging prompt. If nothing appears, check USB debugging, try a USB data cable and another USB port, and check whether your computer needs the manufacturer's USB driver.

If the startup command says a file is missing, copy a fresh command from **View command** in the installed Porter app.

## Porter keeps stopping

First check whether the device restarted or Android disabled debugging. If Porter was started through debugging access, turning off USB debugging or Developer options stops it. Start Porter again if necessary.

If it stops while the device stays on, check the manufacturer's battery and background-app settings for Porter. Allow background operation if those settings are restricting it. Network changes and manufacturer modifications to Android can affect debugging access. See [manufacturer settings](#manufacturer-settings) for known device-specific causes.

To have Porter restart the service after it stops unexpectedly, enable **Watchdog** under **Settings**, **Startup**. The watchdog uses the same startup method and requirements as an [automation start](/setup#start-and-stop-from-other-apps), including wireless pairing when it uses wireless debugging. For restarts without Wi-Fi until the next reboot, see **Keep ADB on TCP until reboot** in the [wireless debugging setup](/setup#wireless-debugging). A restart attempt without root can turn debugging back on, so turn the watchdog off before turning debugging off. The watchdog runs in the Porter app, so Android's battery restrictions can stop it too. Allow background operation when Porter asks.

Report recurring stops with the device model, Android version, startup method and what happened just before Porter stopped.

## Manufacturer settings

These settings come from community Shizuku troubleshooting guides and have not yet been verified with Porter on physical devices. Their names and locations vary by system version.

- Changing the USB mode can stop Porter when it was started through debugging access, including when a USB cable connects the device to Android Auto. The [watchdog](#porter-keeps-stopping) can restart it afterward.
- Samsung: dial `*#0808#` in the Phone app, select **MTP + ADB** and confirm with **OK**, even if it was already selected.
- Sony: do not select an option in the dialog that appears after connecting a USB cable. It changes the USB mode.
- Other devices: in Developer options, set **Default USB configuration** to **Charging only** or **No data transfer**.
- Huawei with EMUI: enable **Allow ADB debugging in "Charge only" mode** in Developer options.
- Xiaomi/POCO with MIUI: turn off the scan in the **Security** app. It can turn off Developer options.
- ZTE: open **Settings**, **Battery**, **Optimize by Scenes**, **Sleep Mode** and turn it on and off again. It can be active while showing as off, and then prevents starts at night.
- Many systems, especially from Chinese manufacturers, have a per-app **Auto-start** setting. Enable it for Porter.
- Firewall, ad-blocking and VPN apps can block the network connection a wireless debugging start needs. Exclude Porter from them.

If the device's own settings do not keep Porter running in the background, you can allow background operation from a computer:

```sh
adb shell cmd appops set eu.darken.porter RUN_IN_BACKGROUND allow
adb shell cmd appops set eu.darken.porter RUN_ANY_IN_BACKGROUND allow
```

These commands apply to the Porter app, which runs the watchdog and automatic start.

## An app cannot connect

1. Confirm that Porter says **Porter is running**.
2. Check [whether the app needs Porter Compatibility](/compatibility).
3. If the app has a service selector, choose Porter, force-stop the app in Android Settings and reopen it.
4. Enable the integration inside the app and approve the Porter prompt.
5. Check the app under Porter's **Applications** and make sure **Allow app access** is on.

If you use the companion, both Porter APKs must come from the same release source and have matching signing certificates. Removing the companion prevents older clients from using Porter.

## Android won't install an APK

If you are installing the separate **Porter Compatibility** APK by hand, remove Shizuku first. The companion cannot update a differently signed Shizuku installation, even though Android sees the same app identity. A Shizuku fork under its own package name blocks the companion the same way because it defines Shizuku's permission, so remove it first too. Porter's integrated replacement removes Shizuku or such a fork for you.

For Porter itself, an older development build may have a different signature from a public release. Android will not install one over the other. Removing the old installation also removes its app data; record your setup before doing so. Reinstall from the intended source and approve your apps again.

## A TV installation warning cannot be selected with the remote

The Play Protect warning and its **More details** or **Install anyway** controls belong to Android's installer. Porter cannot change their remote-control focus behavior, and the warning alone does not tell us why Google flagged an APK.

Check that the APK came from the [Porter release page](https://github.com/d4rken-org/porter/releases). If you decide to continue after reading the warning, a USB or Bluetooth mouse may let you select its controls. If you already have an authorized ADB connection to the TV, you can also try installing the downloaded APK from that computer:

```sh
adb -s TV_SERIAL install -r /path/to/porter-compat.apk
```

Replace `TV_SERIAL` with the TV's entry from `adb devices` and use the actual downloaded APK path. Android may still block installation or require confirmation. This does not fix Play Protect's controls or guarantee that installation is allowed.

If installation remains blocked, report the exact warning text, TV model, Android version and Porter Compatibility version. Apps with direct Porter support do not need the compatibility APK.

## Access is allowed, but an operation still fails

Debugging access is more limited than root. Android versions and manufacturers impose additional restrictions, and Porter cannot make every app operation available. Check the client app's own requirements too.

On Xiaomi/POCO devices with MIUI, Developer options may have a separate **USB debugging (Security settings)** switch. Enabling ordinary USB debugging alone may leave app-management operations restricted. Enable the additional setting if you want those operations, then restart Porter. The setting's name and availability vary by system version.

Some OPPO/OnePlus systems have a **Permission monitoring** switch in Developer options that restricts debugging access. Turning it off may allow the operation, but changes the manufacturer's protection setting. Some Meizu systems with Flyme have a **Flyme payment protection** switch in Developer options with the same effect. These manufacturer-specific workarounds come from the [upstream Shizuku guide](https://shizuku.rikka.app/guide/setup/) and community Shizuku guides; they have not yet been verified with Porter on physical devices.

## The version shown while running is different

The **Version** entry in **Settings** shows the Porter app version. Tap the service card to open **Service**. It shows the installed app and running service with their version names, version codes and build IDs, plus the compatible Shizuku API version. To share diagnostic details, [record a debug log](#report-a-problem) under **Settings**, **Help & support**. The API version describes compatibility, not Porter's release number. A different build shows **Service update available**. Compatible features remain usable; opening Porter does not restart the service. Tap **Update service** on the Service screen in the primary Android user and confirm to apply the installed build using the running service’s privileges, without a computer or a new wireless debugging connection. Connected apps are briefly disconnected, and permissions are kept. If replacement fails, use **Retry update** while the old service is still running, or start it again using your usual startup method.

In **Settings**, **Update service automatically** optionally checks for a running service with a different build after a Porter app update. It is off by default. Android may delay background work; the manual update button remains available. A stopped service stays stopped. Failed or interrupted updates are shown on the home screen, including when the watchdog is enabled.

## Report a problem

Tap the settings icon in Porter, then open **Help & support**. You can contact support by email, visit the [Discord community](https://discord.gg/5hXXgwKNgm), or [open an issue](https://github.com/d4rken-org/porter/issues).

To include a debug log, choose **Record debug log**, reproduce the problem, then **Stop recording**. Select the saved recording in the contact form or share it from **Saved debug logs**. Logs stay on your device until you share them. They may contain app names, device details and actions performed through Porter.

Include:

- Porter version and whether Porter Compatibility is installed.
- Device model and Android version.
- How you started Porter: wireless debugging, computer or root.
- The affected app and its version.
- What you did, what you expected and what happened.

Check screenshots and logs for personal information before attaching them. Do not include wireless pairing codes or private keys.
