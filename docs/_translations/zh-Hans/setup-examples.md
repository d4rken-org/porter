---
title: 配置示例
lang: zh-Hans
translation_key: setup-examples
language_name: 简体中文
description: 按常见目标组合 Porter 启动设置的分步示例。
---
# 配置示例
{: #setup-examples }

以下每种配置都以 Porter 能正常工作为前提：已安装并成功启动过一次。如果尚未完成，请先按照[安装并启动](/setup)操作。自动启动仅在设备的主用户中有效。如果你上次使用 root 启动 Porter，自动启动会使用 root。其他情况下，除非设备已配置为通过 TCP 端口使用 ADB，否则即使你通常使用电脑启动 Porter，也需要[通过无线调试配对](/setup#wireless-debugging) Porter。

| 我希望 Porter… | 配置 |
| --- | --- |
| 始终运行，重启后也是如此 | [始终运行](#always-running) |
| 离开 Wi-Fi 后也能恢复运行 | [无需 Wi-Fi 的重新启动](#restarts-without-wi-fi) |
| 仅在应用或自动化需要时运行 | [按需启动](#started-on-demand) |
| 尽可能少地开放调试访问 | [不需要时关闭调试](#debugging-off-when-not-needed) |
| 重启后在完全没有 Wi-Fi 的情况下启动 | [重启后没有 Wi-Fi](#no-wi-fi-after-a-restart) |

## 始终运行
{: #always-running }

设备重启后 Porter 会启动，意外停止时也会再次启动。

适用于：root，或在重启后有 Wi-Fi 的情况下，在 Android 11 或更高版本（Android TV：13 或更高版本）上使用无线调试。较旧的 Android TV 如果已经可以通过 TCP 接受 ADB 连接，也可以使用此配置。

1. 在**设置**、**启动**中开启**开机启动**和**看门狗**。如果你使用**在重启前保持 ADB TCP 模式**，请打开其**状态和详情**，确认**开机启动后停止 Porter**已关闭。
2. 如果 Porter 在**设置**、**启动**中显示**后台操作**或**后台提醒**，请点击它并按步骤操作。若不完成这些步骤，Android 可能会在后台停止 Porter，Porter 也无法在启动失败时通知你。
3. 不使用 root 时，如果 Porter 可能超过 7 天没有启动，请在开发者选项中开启**停用 adb 授权超时功能**，否则 Android 会忘记配对信息。这也会让你之前授权的所有电脑和应用即使未使用也保持授权状态。[详细了解授权过期](/setup#authorization-timeout)。

不使用 root 时，除非 ADB 已配置为使用 TCP 端口，否则自动启动需要 Wi-Fi。使用无线调试时，Porter 会等待 Android 视为不按流量计费的网络。在 Android 11 和 12 上，每次重启后 Android 都会再次要求你允许该 Wi-Fi 网络；出现提示时请点击**允许**。如需在白天没有 Wi-Fi 时也能重新启动 Porter，请再配置[无需 Wi-Fi 的重新启动](#restarts-without-wi-fi)。

## 无需 Wi-Fi 的重新启动
{: #restarts-without-wi-fi }

每次重启后，在连接 Wi-Fi 的情况下通过无线调试启动一次 Porter。Porter 随后会尝试将 ADB 切换到 TCP。切换成功后，在下次重启前，看门狗和自动化应用无需任何网络即可再次启动 Porter。

适用于：Android 11 或更高版本；Android TV 需要 Android 13 或更高版本。

1. 在**设置**、**启动**中开启**在重启前保持 ADB TCP 模式**并确认。
2. 可选：启动 Porter 前，打开**状态和详情**，在**端口**下选择**随机**。之后每次切换都会选择新端口，更不易被网络扫描器发现。更改此选项不会移动已经打开的端口。
3. 开启此设置后，通过无线调试启动 Porter。如果 Porter 已在运行且 ADB 尚未使用 TCP，请停止 Porter 后再次启动。每次设备重启后，你可以自己执行此操作，也可以交给**开机启动**。通过电脑或 root 启动不会将 ADB 切换到 TCP。
4. 打开**状态和详情**，确认 ADB 已配置为使用 TCP 端口。原版 Shizuku 服务通过 ADB 启动且正在运行时，Porter 会跳过此切换。

在下次重启前，ADB 会保持配置为使用该端口。USB 调试开启期间，ADB 会以未加密方式在该端口上接受来自设备所加入的每个网络的连接，即使 Porter 已停止也是如此。开启**停止时关闭 USB 调试**后，你停止 Porter 时 Porter 会尝试关闭 USB 调试。USB 调试关闭时端口会关闭，USB 调试重新开启时端口会再次打开。之前未获你允许的电脑仍需你在设备上批准。每次切换都会重启 ADB，这会断开电脑，并停止通过 ADB 启动的其他所有内容。仅在你信任所加入的网络时使用此功能。如需在下次重启前移除 TCP 配置，请关闭**在重启前保持 ADB TCP 模式**并选择**立即关闭**。这会重启 ADB，从而停止 Porter 以及通过 ADB 启动的其他所有内容。请确认 Porter 显示端口已关闭。如果因 USB 调试已关闭而 Porter 无法连接到 ADB，请开启 USB 调试后重试，或重启设备。重新开启 USB 调试会暂时重新打开该端口。[详细了解如何保持 ADB 使用 TCP](/setup#keep-adb-on-tcp-until-reboot)。

## 按需启动
{: #started-on-demand }

自动化应用或支持此功能的应用会在需要 ADB 访问时启动 Porter 服务，并在之后将其停止。ADB 使用 TCP 后，无需 Wi-Fi 也能这样使用。

适用于：设备启动时有 Wi-Fi 的 Android 11 或更高版本；Android TV 需要 Android 13 或更高版本。

1. 配置[无需 Wi-Fi 的重新启动](#restarts-without-wi-fi)，并开启**开机启动**。可以保持**看门狗**关闭。
2. 打开**在重启前保持 ADB TCP 模式**的**状态和详情**，开启**开机启动后停止 Porter**。
3. 打开**设置**、**使用自动化应用控制 Porter**，将令牌输入到你的自动化应用或启动 Porter 的应用中。[广播详情](/setup#start-and-stop-from-other-apps)。
4. 可选：在**设置**、**启动**中开启**停止时关闭 USB 调试**。当应用停止 Porter 或 Porter 在开机启动后自行停止时，Porter 会尝试关闭 USB 调试。这会关闭 TCP 端口，直到 USB 调试重新开启。这还会断开使用 ADB 的电脑和应用，并停止通过 ADB 启动的其他所有内容。

重启后，Porter 会自动启动；如果该次启动通过使用 TCP 的 ADB 完成，Porter 会再次停止。如果它改为通过无线调试启动，或者自动化应用已经请求启动它，Porter 会继续运行。如果没有执行第 4 步，停止 Porter 不会关闭 TCP 端口；除非你提前关闭，否则它会保持打开，直到下次重启。执行第 4 步后，如果 Porter 仍能更改该设置，不使用 root 的启动会重新开启 USB 调试。否则，请在开发者选项中开启 USB 调试，并自己启动一次 Porter。任何知道令牌的应用都能启动和停止 Porter，因此请只在你信任的应用中输入令牌。

## 不需要时关闭调试
{: #debugging-off-when-not-needed }

Porter 通过无线调试启动后会关闭无线调试，并会在你停止 Porter 时尝试关闭 USB 调试。开启这些设置不会改变正在运行的 Porter；它们从下次启动或停止时开始生效。

适用于：Android 11 或更高版本；Android TV 需要 Android 13 或更高版本。第 2 步也适用于较旧的手机。

1. 在**设置**、**启动**中开启**关闭无线调试**。
2. 开启**停止时关闭 USB 调试**。它会在你停止 Porter、自动化应用停止 Porter 以及 Porter 在开机启动后自行停止时生效，但仅在 Porter 通过 ADB 启动时生效。通过 root 启动后，它不会更改 USB 调试。在以下情况下，它也会保持 USB 调试开启：通过 ADB 启动的原版 Shizuku 服务正在运行、Porter 无法检查通过 ADB 运行的内容，或者另一次启动已在等待。
3. 可选：同时配置[无需 Wi-Fi 的重新启动](#restarts-without-wi-fi)。Porter 将 ADB 切换到 TCP 后，之后的启动无需重新开启无线调试即可使用该端口。在下次重启前，USB 调试开启期间，ADB 会在设备加入的每个网络上以未加密方式监听该端口。第 2 步关闭 USB 调试时，该端口会关闭，直到 USB 调试重新开启。如果 Porter 已通过 TCP 运行后，Android 再次询问是否允许在此网络上使用无线调试，请点击**取消**；Porter 会继续运行。

关闭无线调试会断开使用它的电脑和应用。关闭 USB 调试会断开使用 ADB 的电脑和应用，并停止通过 ADB 启动的所有内容。不使用 root 时，**开机启动**、看门狗和自动化启动可能会重新开启 USB 调试。如果 ADB 尚未配置为使用 TCP 端口，它们还可能重新开启无线调试。Android 随后可能会再次要求你允许该网络。Porter 通过调试访问运行期间，USB 调试会保持开启，因为 Porter 需要它。

如需完全保持调试关闭，请关闭**开机启动**和**看门狗**，停用会启动 Porter 的自动化，并停止 Porter。如果之后调试仍处于开启状态（例如未执行第 2 步，或通过 root 启动后），请在开发者选项中将其关闭。[详细了解调试设置](/setup#keep-debugging-off)。

## 重启后没有 Wi-Fi
{: #no-wi-fi-after-a-restart }

使用 root 时，Porter 会在重启后启动，无需等待 Wi-Fi：先使用 root 启动一次 Porter，然后开启**开机启动**。

不使用 root 时，除非设备已经可以通过 TCP 端口接受 ADB 连接，否则重启后的自动启动需要 Wi-Fi。设备重启时，Android 会关闭由**在重启前保持 ADB TCP 模式**打开的临时端口。你仍可以在没有 Wi-Fi 的情况下通过 USB 从电脑手动启动 Porter；请参阅[使用电脑](/setup#with-a-computer)。
