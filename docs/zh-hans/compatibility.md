---
title: 兼容性
description: "CAPod 能识别哪些 AirPods 和 Beats 型号，以及各项功能对耳机和手机有什么要求。"
permalink: /zh-hans/compatibility
lang: zh-Hans
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# 兼容性
{: #compatibility }

一项功能能否使用，不仅取决于型号。CAPod 通过三种方式获取信息，每一种都比前一种要求更多一些。

## 电量和状态
{: #battery-and-status }

AirPods 和 Beats 会向附近的所有手机广播自身状态。根据型号不同，其中包括电量、充电状态、充电仓盖状态和入耳状态。下面列出的所有型号，CAPod 都能读取这些广播。耳机无需与您的手机配对，但除非您的配置文件设置了 [已配对的设备](/zh-hans/setup#background)，否则 CAPod 只在应用打开时更新。

公开广播中的电量以 10% 为单位。有了 AirPods 的 [密钥](/zh-hans/airpod-keys)，CAPod 可以解密私有部分并显示精确的百分比。[直接连接](#airpods-settings) 同样能提供精确的百分比。

## 后台功能
{: #background-features }

自动播放和暂停、弹窗、自动连接、充电完成通知和充电仓电量提醒，要求耳机已与您的手机配对，并在配置文件中设为 **已配对的设备**。参见 [设置](/zh-hans/setup#profile)。

入耳检测取决于耳机本身。有些 AirPods 只报告用作麦克风的那只耳机的入耳状态。设备设置中的 **单耳模式** 可让自动播放和暂停响应单只耳机。

## AirPods 设置
{: #airpods-settings }

更改降噪控制、按键控制和其他设置需要与 AirPods 建立直接的蓝牙连接。Android 自 Google 于 2026 年 3 月发布的一项修复起才支持这种连接：

- Android 17 及基于它的 ROM 预计可以使用。
- 在 Android 16 上，取决于厂商的更新。Pixel 手机已随 2026 年 4 月的更新获得该修复。
- 更旧的版本不支持。

如果您的手机不支持，**设备设置** 会显示 **高级设置不可用**。电量、弹窗、小组件以及自动播放和暂停仍然可用。[兼容性跟踪帖](https://github.com/d4rken-org/capod/issues/538) 收集了哪些手机和 ROM 可以使用；您也可以在那里添加您的手机。

CAPod 只显示您的型号所支持的设置。AirPods Pro 2 和 3 的设置最多。均衡器需要较新的 AirPods 固件。固件更新在 Android 上不可用，请通过 iPhone、iPad 或 Mac 安装。

建立直接连接后，CAPod 还会读取 AirPods 的密钥并保存到配置文件中，因此您无需自己提取。

## 支持的型号
{: #models }

在配置文件的 **设备型号** 中选择型号。

**AirPods：** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro：** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max：** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats：** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

您的型号不在列表中，或者 CAPod 将其显示为未知？请附上型号名称 [联系开发者](/zh-hans/bugs#contact)。通常只要有了该型号的一些数据，就可以添加新型号。

## 仿冒品
{: #clones }

有些仿冒品广播的数据与正品 AirPods 相同。CAPod 将它们列为以问号结尾的型号，例如 **AirPods Pro?**。仿冒品能否使用无法事先得知；许多廉价仿冒品不会广播任何 CAPod 可以读取的数据。

CAPod 无法判断 AirPods 是否为正品。发送完全相同数据的仿冒品看起来与正品一样。
