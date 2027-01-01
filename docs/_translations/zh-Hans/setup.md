---
title: 安装并启动 Porter
lang: zh-Hans
translation_key: setup
language_name: 简体中文
description: 从 GitHub Releases 下载 Porter，然后按照以下步骤操作。
---
# 安装并启动 Porter
{: #install-and-start-porter }

从 [GitHub Releases](https://github.com/d4rken-org/porter/releases) 下载 Porter，然后按照以下步骤操作。

## 安装
{: #install }

1. 从发布版本的 **Assets** 区域下载 Porter APK。包含源代码的 ZIP 和 TAR 文件不是 Android 应用。
2. 在设备上打开 APK。如果 Android 提示，请允许浏览器或文件管理器安装来自此来源的应用。
3. 打开 Porter。

直接支持 Porter 的应用只需安装 Porter。若某个应用仅支持 Shizuku，请在 FOSS 版本中打开 **Shizuku 兼容性**，安装内置的兼容应用，并在卸载 Shizuku 前查看替换与导入的内容。同一发布版本中独立的 **Porter Compatibility** APK 同样可用。手动安装时请先卸载 Shizuku，因为兼容应用无法与它同时安装。使用这些应用期间，请保留兼容应用。详情见[兼容性指南](/compatibility)。

## 选择启动方式
{: #choose-how-to-start }

服务停止时，启动方式会直接显示在主屏幕上。

| 你的设备 | 启动方式 |
| --- | --- |
| 支持无线调试的 Android 11 或更高版本 | [无线调试](#wireless-debugging) |
| Android 7.0 或更高版本，且有电脑 | [USB 调试](#with-a-computer) |
| 已取得 root 权限 | [Root](#root) |

## 无线调试
{: #wireless-debugging }

需要 Wi-Fi 连接以及 Android 11 或更高版本。部分厂商限制无线调试；若此功能不可用，请使用电脑。

1. 在 Android 设置中启用**开发者选项**。通常需要打开**关于手机**，连续点击**版本号**七次。具体位置因设备而异。
2. 在开发者选项中启用 **USB 调试**和**无线调试**。如果出现网络授权提示，请确认。
3. 在 Porter 的无线调试启动区域点击**配对**。允许通知，以及系统要求的附近设备或本地网络访问权限。
4. 打开 Android 的**无线调试**设置，点击**使用配对码配对设备**，并保持该对话框打开。
5. 展开 Porter 的配对通知，输入 Android 显示的配对码。等待配对成功。
6. 返回 Porter，在无线调试区域点击**启动**。
7. 确认 Porter 显示服务正在运行。

Porter 停止时不会关闭 Android 的调试设置。不再需要调试访问时，可在开发者选项中关闭。如需在每次停止 Porter 时关闭 USB 调试，请在**设置**、**启动**中开启**停止时关闭 USB 调试**。此设置对**停止 Porter**、[STOP 操作](#start-and-stop-from-other-apps)以及 Porter 在开机启动后自行停止的情况生效，且仅在 Porter 通过 ADB 启动时生效。这会断开使用 ADB 的电脑和应用，通过 ADB 启动的所有内容都会停止。原版 Shizuku 服务通过 ADB 启动且正在运行时，Porter 会保持 USB 调试开启。**开机启动**、看门狗和[自动化启动](#start-and-stop-from-other-apps)在尝试不使用 root 启动 Porter 时，可能会重新开启调试。如需保持调试关闭，请在**设置**、**启动**中关闭**开机启动**和**看门狗**，并停用会启动 Porter 的自动化。如需在 Porter 每次通过无线调试启动后关闭无线调试，请在**设置**、**启动**中开启**关闭无线调试**。这会断开正在使用无线调试的电脑和应用，且 Android 可能会在下次启动时（包括自动重启）再次询问是否允许该网络。
{: #keep-debugging-off }

**在重启前保持 ADB TCP 模式**（设置、启动）可让 Porter 在设备下次重启前无需 Wi-Fi 即可重新启动。通过无线调试启动后，Porter 默认会将 ADB 切换到 TCP 端口 5555。这会重启 ADB：已连接的电脑和应用会断开，它们通过 ADB 启动的所有内容都会停止。Porter 会说明此切换停止了哪些内容：显示在启动输出中，后台启动时则通过通知显示。原版 Shizuku 服务通过 ADB 启动且正在运行时，Porter 会跳过此切换；通过 root 启动的 Shizuku 会继续运行。在重启之前，ADB 会保持设置为该端口，并在 USB 调试开启期间，在设备加入的每个网络上以未加密方式监听该端口；连接仍需授权。开启**停止时关闭 USB 调试**后，该端口会在 Porter 停止期间关闭，并在下次启动重新开启 USB 调试时再次打开。在此设置的**状态和详情**中的**端口**下，选择**随机**可让每次切换都使用新端口，更不易被网络扫描器发现；选择**自定义**则可使用你自己指定的固定端口（1024 到 65535）。关闭此设置时，Porter 会提供立即关闭该端口的选项，关闭后 Porter 会停止。关闭端口需要能连接到 ADB：如果 USB 调试已关闭，请将其开启后重试，或重启设备。如果 Android 询问“是否允许 USB 调试？”，请允许。如果它再次询问是否允许在此网络上使用无线调试，无论如何选择，Porter 都会继续运行。**状态和详情**中的**开机启动后停止 Porter**需要开启**开机启动**：如果开机时的启动通过使用 TCP 的 ADB 完成，Porter 会在启动后立即再次停止，这样自动化应用在下次重启前无需 Wi-Fi 即可稍后启动它。如果该次启动通过无线调试完成（例如因为跳过了切换），或者自动化应用已经请求了 Porter，Porter 会继续运行。
{: #keep-adb-on-tcp-until-reboot }

如需针对某个目标组合使用这些设置，例如无需 Wi-Fi 的重新启动或保持调试关闭，请参阅[配置示例](/setup-examples)。

通常只需配对一次。启动服务是独立的步骤，设备重启后需要重新启动服务。如果 Android 忘记了配对信息，请再次执行上述步骤。默认情况下，Android 会撤销 7 天内未使用的调试授权。如果你有时会更长时间不启动 Porter，请在开发者选项中开启**停用 adb 授权超时功能**。这会关闭所有已保存调试授权的自动过期，而不仅是 Porter 的授权，因此你之前授权的电脑和应用即使未使用也会保持授权状态。
{: #authorization-timeout }

如果你在**设置**、**启动**、**配对方式**中选择了应用内对话框，请等待 Porter 对话框发现配对服务，然后在其中输入配对码。如果要求输入端口，请使用 Android 配对码对话框中的配对端口，不要使用无线调试主界面上的连接端口。

### Android TV
{: #android-tv }

在支持无线调试的电视上，请在 Porter 中选择**配对**，并按提示启用其配对无障碍服务。请在一分钟内依次打开**开发者选项**、**无线调试**和**使用配对码配对设备**，并在 Porter 读取配对码并完成配对期间保持该对话框打开。

Porter 会在配对码界面上方显示进度面板。请保持该界面打开，直至出现配对结果。随后 Porter 会打开结果界面，并关闭其配对无障碍服务。结果界面会单独确认该服务已关闭，这与配对是否成功无关。成功后请选择**启动**；失败或超时后请选择**重试**。如果 Porter 没有自动打开，请手动打开以查看结果。若安装界面的按钮无法用遥控器选中，请参阅[电视安装警告](/troubleshooting#a-tv-installation-warning-cannot-be-selected-with-the-remote)。

## 使用电脑
{: #with-a-computer }

1. 在电脑上安装 Google 的 [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools)。
2. 在 Android 设备上启用开发者选项和 **USB 调试**。
3. 使用支持数据传输的 USB 线连接设备。解锁设备并批准调试连接。仅授权你信任的电脑。
4. 在 Platform-Tools 文件夹中打开终端，运行 `adb devices`。Windows PowerShell 请使用 `./adb.exe devices`；macOS 或 Linux 中，如果 ADB 不在 PATH 中，请使用 `./adb devices`。
5. 在 Porter 中找到通过电脑启动的区域，点击**查看命令**。在电脑上原样运行该命令；如有需要，按上一步说明调整 `adb` 可执行程序的前缀。
6. 确认 Porter 正在运行。之后可以拔掉 USB 线。

如果连接了多个设备，请在显示的命令中紧接 `adb` 后插入 `-s DEVICE_SERIAL`。序列号应使用 `adb devices` 列出的、运行 Porter 的那台设备的序列号。

更新或重新安装 Porter 后，请重新获取启动命令，因为路径可能改变。不要使用从 Shizuku 或其他安装中复制的启动命令。

## Root
{: #root }

此方式适用于已经具备可用 root 权限的设备。安装 Porter 不会为设备获取 root。

1. 打开 Porter，在 root 启动区域点击**启动**。
2. 在 root 管理器中批准 Porter 的请求。
3. 确认 Porter 正在运行，且启动模式显示为 root。

在 root 与调试访问之间切换前，请先停止当前 Porter 服务。

## 授权应用
{: #allow-an-app }

打开你想使用的应用，启用其中的 Porter 或 Shizuku 集成，然后批准 Porter 的访问请求。仅批准你信任的应用：它们可以利用 Porter 的调试或 root 权限执行操作。

要撤销访问权限，请打开 Porter 的**应用**页面，关闭对应应用的授权。Porter 与 Shizuku 分别保存授权。

要暂停所有应用的访问，请关闭此页面顶部的**允许应用访问**。各应用的授权设置会保留。重新打开该开关即可恢复访问。已经启动的 shell 命令可能在暂停期间继续运行。

如果应用提供服务选择器，请选择 Porter，并遵循该应用自己的设置说明。如果切换后需要重启应用，请在 Android 应用设置中**强行停止**它，然后重新打开。

## 停止 Porter
{: #stop-porter }

点击主页上显示 Porter 正在运行的卡片，再选择**停止 Porter**。已连接的应用将失去访问权限，直到你再次启动 Porter。

## 从其他应用启动和停止
{: #start-and-stop-from-other-apps }

自动化应用可以通过发送广播来启动和停止 Porter。在 Porter 中打开**设置**、**使用自动化应用控制 Porter**，查看需要使用的值：

- 操作：`eu.darken.porter.START` 或 `eu.darken.porter.STOP`
- 包名：`eu.darken.porter`
- 目标：Broadcast Receiver
- 附加数据：名为 `auth` 的字符串，内容为 Porter 中显示的令牌

例如，在电脑上运行：

```sh
adb shell am broadcast -a eu.darken.porter.START -p eu.darken.porter --es auth YOUR_TOKEN
```

Porter 会忽略不带正确令牌的广播。令牌错误时会显示通知；不带 `auth` 附加数据或其值为空的广播会被直接忽略，不显示通知。任何知道令牌的应用都能启动或停止 Porter，因此请妥善保管令牌。**重新生成令牌？**会替换当前令牌，之后请更新你的自动化配置。

以这种方式启动与**设置**、**启动**中的**开机启动**相同：如果你上次使用 root 启动 Porter，则使用 root，否则通过调试访问启动。如果设备已经可以通过 TCP 端口接受 ADB 连接（例如已由[**在重启前保持 ADB TCP 模式**](#wireless-debugging)切换），Porter 会使用该端口；这不需要 Wi-Fi，也适用于 Android 11 之前的版本，包括较旧的 Android TV。否则需要 Android 11 或更高版本、Wi-Fi，以及已通过无线调试配对的 Porter，即使你通常使用电脑启动 Porter 也是如此。依赖自动化之前，请先自己成功启动一次 Porter。在 Android 次要用户中，自动化启动不会执行任何操作。

## 更新 Porter
{: #update-porter }

将新版 APK 覆盖安装到现有应用上，然后重新启动 Porter。如果使用 Porter Compatibility，也请更新到同一发布版本。Android 要求更新包的签名匹配；若无法安装，请查看[安装问题](/troubleshooting#android-wont-install-an-apk)。
