---
title: 报告问题
description: "报告 CAPod 的错误、录制调试日志并联系开发者，而无需公开发布私人信息。"
permalink: /zh-hans/bugs
lang: zh-Hans
translation_key: bugs
source_hash: 09e3078d51c6312e
---
# 报告问题
{: #reporting-problems }

请先检查新版本是否已修复该问题，并浏览 [常见问题](/zh-hans/faq) 和 [现有 issue](https://github.com/d4rken-org/capod/issues)。

## 需要提供的信息
{: #what-to-include }

- 您预期的结果，以及实际发生的情况。
- 导致问题的操作步骤。
- CAPod 的版本及其来源：Google Play、GitHub 或 F-Droid。
- 您的手机型号和 Android 版本。
- 您的耳机型号，以包装盒上或 Android 蓝牙设置中显示的为准。
- **设备设置** 显示的是 AirPods 设置，还是 **高级设置不可用**。

## 联系开发者
{: #contact }

- **在应用中**：打开 **设置**、**用户支持**，然后点击 **联系开发者**。该表单会向 [support@darken.eu](mailto:support@darken.eu) 发送邮件，附上您的手机和应用信息，并可以附加调试日志。
- **GitHub**：[提交 issue](https://github.com/d4rken-org/capod/issues/new)。issue 是公开的。
- **Discord**：[在 CAPod 频道中提问](https://discord.gg/rrxxng35jq)。

## 录制调试日志
{: #debug-log }

调试日志会记录您重现问题期间 CAPod 的运行情况。

1. 打开 **设置**，然后打开 **用户支持**。
2. 点击 **录制调试日志** 并确认。
3. 重现问题，例如打开充电仓或取下一只 AirPod。
4. 返回 **用户支持** 并点击 **停止录制**。如果录制时长不足几秒，应用会询问您是否继续录制。
5. 在 **调试日志** 界面中，点击 **分享** 发送 zip 文件，或者在 **联系开发者** 中附加它。

> 调试日志包含您的设备以及附近其他设备的蓝牙详细信息，还可能包含您 AirPods 的密钥。请不要将其附加到公开的 GitHub issue 中。请通过 **联系开发者** 以邮件发送，并注明 issue 链接。
