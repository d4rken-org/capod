---
title: 常见问题与故障排除
description: "关于 CAPod 的设备识别、电量读数、后台监控、弹窗、设备设置和 Pro 的解答。"
permalink: /zh-hans/faq
lang: zh-Hans
translation_key: faq
source_hash: 8148c24196277402
---
# 常见问题与故障排除
{: #faq--troubleshooting }

## CAPod 识别不到我的 AirPods
{: #not-detected }

1. 检查配置文件中的 **设备型号** 是否为 **自动检测** 或与您的型号完全一致。选择具体型号时，CAPod 会忽略其他型号的广播。
2. 在概览中找到 **不匹配的设备** 并点击 **显示**。如果您的 AirPods 出现在其中，说明配置文件与它们不匹配。如果看不到这张卡片，请在常规设置中关闭 **隐藏不匹配的设备**。
3. 在手机附近打开装有 AirPods 的充电仓。
4. 从 **设置**、**用户支持** 中运行 **故障排除**。它会逐一尝试各个兼容性选项，保留有效的组合，并可以为找到的设备创建配置文件。
5. 重启手机。蓝牙有时需要重新启动。

如果什么都没有出现，连不匹配的设备也没有，那么耳机可能是不广播兼容数据的仿冒品，或者手机的蓝牙不可靠。自定义 ROM 是常见原因。请附上您的手机和耳机型号 [联系开发者](/zh-hans/bugs#contact)。

## 我的 AirPods 能识别一段时间，然后就消失了
{: #detection-stops }

如果重启后可以使用，之后又停止了，通常是手机蓝牙的问题。请运行 **故障排除**，或者自己在常规设置中尝试 **兼容性选项**。

如果只在 CAPod 处于后台时停止，请先检查您的配置文件是否设置了 **已配对的设备**。如果没有，CAPod 只在应用打开时更新。参见 [后台监控](/zh-hans/setup#background)。如果已设置已配对的设备而 CAPod 仍然停止，说明是 Android 或厂商停止了它。请将 CAPod 排除在电池优化之外，并在 [dontkillmyapp.com](https://dontkillmyapp.com) 上查看您手机的说明。

## 为什么电量只以 10% 为单位变化？
{: #ten-percent-steps }

公开广播中只包含这些信息。当 CAPod 与 AirPods 建立了 [直接连接](/zh-hans/compatibility#airpods-settings)，或者配置文件中有 AirPods 的 [密钥](/zh-hans/airpod-keys) 时，它会显示精确的百分比。

## 充电仓电量不更新
{: #case-battery }

充电仓通过其中的 AirPods 报告电量。请将至少一只 AirPod 放入充电仓，并在手机附近打开仓盖，以获取新的读数。在此之前，CAPod 显示最后收到的值。

## CAPod 显示了别人的 AirPods
{: #wrong-device }

没有密钥时，CAPod 根据型号和信号强度匹配设备，因此附近另一副同型号的耳机可能会被误认为是您的。请将 [密钥](/zh-hans/airpod-keys) 添加到配置文件中，让 CAPod 准确识别您的 AirPods，或者调高配置文件中的 **最低信号质量**。

## CAPod 为什么需要位置权限？
{: #location }

仅在 Android 11 及更低版本上需要，因为在这些版本中，Android 只向拥有位置权限的应用提供蓝牙扫描结果。CAPod 不使用也不存储您的位置。在 Android 12 及更高版本上，它改用 **蓝牙扫描** 权限，不需要位置权限。参见 [权限](/zh-hans/setup#permissions)。

## 为什么会有一条常驻通知？
{: #notification }

应用在后台运行时，Android 要求显示一条通知。CAPod 运行多长时间取决于您的配置文件，您可以通过 **额外通知** 隐藏这条通知。参见 [后台监控](/zh-hans/setup#background)。

## 三星提示 CAPod 耗电很多
{: #samsung-battery }

三星的设备维护会标记所有带后台服务的应用，不管它实际耗电多少。请在 Android 的 **设置**、**电池** 中查看实际用电量。如果 CAPod 确实耗电很多，请在配置文件的设备设置中关闭 **自动连接**。之后，CAPod 只在 AirPods 连接期间运行。

## 自动暂停反应慢，或者只对一只 AirPod 有效
{: #autopause }

没有 [直接连接](/zh-hans/compatibility#airpods-settings) 时，CAPod 依靠广播，而许多手机会先收集广播再分批传递。在兼容性选项中开启 **禁用硬件批处理** 后，Android 会立即传递广播，代价是略微增加耗电。

有些 AirPods 只报告用作麦克风的那只耳机的入耳状态。如果暂停只对某一只特定耳机有效，原因就在这里。设备设置中的 **单耳模式** 可让自动播放和暂停响应单只耳机。

## 弹窗不出现
{: #popup }

- 在设备的 **设备设置** 中开启 **显示开盖弹窗** 或 **显示连接弹窗**。两者默认关闭，且需要 Pro。
- CAPod 本身处于打开状态时不显示弹窗。
- CAPod 需要 **系统警告窗口** 权限（*显示在其他应用的上层*）。
- 配置文件需要设置 [已配对的设备](/zh-hans/setup#background)，CAPod 才能在后台运行。

可以点击 **关闭**、点击弹窗外部或向下滑动来关闭弹窗。

## 设备设置显示“高级设置不可用”
{: #advanced-settings-unavailable }

您手机的蓝牙不支持这些设置所需的直接连接。厂商的系统更新可能会加入这项支持。参见 [AirPods 设置](/zh-hans/compatibility#airpods-settings)。

如果您的手机支持，但这些设置仍未出现，请检查 AirPods 是否已在 Android 的蓝牙设置中连接，并在配置文件中设为 **已配对的设备**，然后在打开充电仓后等待几秒钟。

## CAPod 能连接我的 AirPods 吗？
{: #connect }

配对在 Android 的蓝牙设置中进行。AirPods 配对后，设备设置中的 **自动连接** 会在 AirPods 位于附近时请求 Android 连接它们。Android 12 及更高版本对此有限制，因此不一定在所有手机上都有效。

## Pro 包含哪些功能？
{: #pro }

免费：电量、充电和入耳状态，自动连接，切换降噪模式，对话感知，电量通知和状态栏图标，以及在概览中显示一台设备。

Pro 解锁：

- 开盖弹窗和连接弹窗
- 自动播放、自动暂停和佩戴时开始播放音乐
- 充电完成通知和充电仓电量提醒
- 电量小组件、降噪控制小组件和快速设置图块
- 按键控制、提示音音量、麦克风选择、长按循环切换以及 **允许关闭模式**
- 睡眠检测和对话感知动作
- 主题和颜色
- 在概览中显示多台设备

在 Google Play 上，Pro 可以购买或订阅。来自 GitHub、F-Droid 和 IzzyOnDroid 的 FOSS 版本则通过 **赞助开发** 解锁 Pro，例如在您所在的国家无法使用 Google Play 付款时。

如果您的耳机或手机不支持某项功能，Pro 也无法让它生效。请先确认免费版能够识别您的设备。您可以通过 Google Play 申请退款；能否退款取决于 [Google Play 的退款政策](https://support.google.com/googleplay/answer/2479637)。

## CAPod 能判断 AirPods 是否为正品吗？
{: #genuine }

不能。发送与正品 AirPods 相同数据的仿冒品看起来完全一样。参见 [仿冒品](/zh-hans/compatibility#clones)。
