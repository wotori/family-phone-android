# 在身边

[English](README.md) · [Русский](README.ru.md) · [简体中文](README.zh-CN.md)

一款方便孩子与父母联系的 Android 手机桌面原型。孩子可以选择妈妈或爸爸，录制最长 20 秒的语音或视频，回放后再决定是否保存或发送。默认只保存在本机，打电话也只会模拟拨号。

<img src="docs/home-en.png" alt="Ryadom in English" width="210"> <img src="docs/home-ru.png" alt="Рядом на русском" width="210"> <img src="docs/home-zh.png" alt="在身边简体中文版" width="210">

## 在模拟器上试用

使用 JDK 17 和 Android SDK 36，运行 `./gradlew assembleDebug`。生成的调试版 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`，支持 Android 10 及以上版本，无需第三方运行库。

用 `adb devices` 查看测试模拟器的编号。请将所有命令中的 `emulator-5582` 换成该编号。

```sh
adb -s emulator-5582 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5582 shell am start -n io.wotori.family/.MainActivity
```

建议家长先设置 PIN 码，授予录制权限并试录，再陪孩子试用演示模式。演示时无需 SIM 卡或 Telegram 账号。设备未受管理时，PIN 码只保护家长设置，孩子仍可退出应用。

## 语言和家长设置

初次使用时，点按锁图标，两次输入相同的 6 位家长 PIN 码。请妥善保管，当前版本没有找回功能。输错五次后需等待 30 秒。

点按锁图标，输入 PIN 码，在**语言**中选择 **简体中文、Русский 或 English**，然后点按**保存**。默认跟随系统语言。若系统语言不受支持，则使用英语。三种语言均可离线使用。

## 通话和联系人

点按底部的圆形头像。绿色圆环表示当前选中的家长。两种通话、语音、视频留言和消息列表都对应这位家长。重启应用后仍会保留选择。

1. 解锁并进入**电话号码与通话**。输入两个以 + 和国家代码开头的完整号码。语音和视频通话需分别启用，默认均为模拟通话。
2. **打电话**默认使用 SIM 卡，也可改为 Telegram。**视频通话**使用 Telegram。点按保存。通话失败时不会自动切换到其他服务。
3. 请先登录 Android 版 Telegram，将两位家长添加为联系人，并确保 VPN 覆盖 Telegram。请由家长核实两个联系人。应用不会过滤来电，请另备紧急联系方式。

**在专用模式外**，应用会将呼叫请求交给 [Telegram 客户端](https://github.com/DrKLO/Telegram/blob/master/TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java)，此时可以访问完整的聊天界面。请在确认前核对联系人。Telegram 可能按电话号码的最后七位匹配，或提示添加联系人。具体行为取决于客户端版本。“在身边”会检查 VPN 是否已连接，但无法控制其他应用的流量。[Telegram 通话](https://core.telegram.org/method/phone.requestCall)需要用户账号。机器人只负责收发录制的消息。

在专用模式下，两种通话均为模拟通话，但仍可使用消息中继。

## 专用模式

仅在没有账号和个人数据的一次性模拟器上测试。只安装 APK 仍然可以访问 Android 桌面。安装后，在专用测试模拟器上授予设备所有者（Device Owner）权限。

```sh
adb -s emulator-5582 shell dpm set-device-owner io.wotori.family/.FamilyAdmin
```

解锁家长设置，点按**设置专用模式**并确认。此时只能使用“在身边”，无法打开系统拨号器，因此通话仅为模拟。要恢复系统桌面，请输入 PIN 码并点按**退出专用模式**。退出后仍保留设备所有者权限。如需彻底还原，请弃用该测试模拟器。请勿在日常使用的手机上执行这些操作。

## 语音和视频消息

首次使用时，按提示授予麦克风和相机权限，再点一次录制按钮。点按**停止**即可结束录制，满 20 秒会自动停止。在演示模式下，回放后点按**保存到手机**。直接关闭预览会丢弃草稿。**消息**只显示与当前所选家长有关的录制内容。已保存的文件会保留在应用的私有目录中，直到手动删除。

要实际收发消息，请配置[家庭中继服务器](relay/README.zh-CN.md)和系统 VPN。建议开启始终连接 VPN，并在 VPN 断开时阻止其他网络连接。在**家长设置 → Telegram 消息 · VPN** 中输入不含路径的 HTTPS 地址和由 64 个小写十六进制字符组成的设备密钥。地址不变时，留空密钥栏即可保留原密钥。清空两项即可断开连接。设备密钥由 Android Keystore 保护，机器人令牌只保存在服务器上。

重新打开 **Telegram 消息 · VPN**，点按**检查机器人和聊天**。应用会检查已保存的密钥、机器人和两个私人聊天，不会发送消息。请用不含个人信息的测试录音核实收件人。

应用通过当前 VPN 发送 HTTPS 请求，仅在前台运行时约每 30 秒检查一次新消息，不支持后台接收。看到新消息提示后，请重新打开**消息**。断网后手机会保留本地副本。通过预览页重发前，请先检查聊天记录，避免重复发送。

## 测试 0.3 版

已在 480 × 854 的 Android 16 模拟器（API 36）上验证语言切换。可按以下步骤在其他设备上复测。

1. 切换语言并重启应用。给妈妈录一段视频，给爸爸录一条语音，分别保存并核对两人的消息列表。
2. 在全新的测试模拟器上启用专用模式，尝试返回、主页和最近任务键。在 `adb -s emulator-5582 shell dumpsys activity activities` 的输出中确认 `mLockTaskModeState=LOCKED`。
3. 重启模拟器，确认自动打开“在身边”。测试录制，先输入错误的 PIN 码，再输入正确的 PIN 码。退出专用模式后，确认状态变为 `NONE`，主页键能返回系统桌面。
4. 配置测试中继地址，保持 VPN 断开。应显示“需要 VPN”，尝试发送后应能在消息中找到本地副本。在 `relay` 目录运行 `python3 -B -m unittest -v`，使用模拟的 Telegram 服务测试中继。
5. 运行 `./gradlew :app:assembleDebug :app:lintDebug` 进行构建和静态检查。

实际使用前仍需在目标手机上验证系统固件、VoLTE、VPN 和真实的 Telegram 机器人。系统弹窗、恢复模式和硬件重置都可能影响专用模式的限制。PIN 码无法防止他人直接操作设备硬件。
