---
title: 호환성
description: "CAPod이 인식하는 AirPods 및 Beats 모델과, 각 기능이 헤드폰과 휴대폰에 요구하는 사항."
permalink: /ko/compatibility
lang: ko
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# 호환성
{: #compatibility }

기능이 작동하는지는 모델만으로 정해지지 않습니다. CAPod은 세 가지 방법으로 정보를 얻으며, 뒤로 갈수록 조금씩 더 많은 조건이 필요합니다.

## 배터리 및 상태
{: #battery-and-status }

AirPods와 Beats는 근처의 모든 휴대폰에 상태를 브로드캐스트합니다. 모델에 따라 배터리 잔량, 충전 상태, 케이스 뚜껑, 착용 상태가 포함됩니다. CAPod은 아래 목록의 모든 모델에 대해 이 브로드캐스트를 읽습니다. 휴대폰과 페어링되어 있지 않아도 되지만, 프로필에 [페어링된 기기](/ko/setup#background)가 없으면 CAPod은 앱이 열려 있는 동안에만 업데이트됩니다.

공개 브로드캐스트의 배터리는 10% 단위입니다. AirPods의 [키](/ko/airpod-keys)가 있으면 CAPod이 비공개 부분을 복호화해 정확한 퍼센트를 표시합니다. [직접 연결](#airpods-settings)로도 정확한 퍼센트를 얻을 수 있습니다.

## 백그라운드 기능
{: #background-features }

자동 재생 및 일시 정지, 팝업, 자동 연결, 충전 완료 알림, 케이스 배터리 알림를 사용하려면 헤드폰이 휴대폰과 페어링되어 있고 프로필의 **페어링 된 기기**로 설정되어 있어야 합니다. [설정](/ko/setup#profile)을 참고하세요.

착용 감지는 헤드폰에 따라 다릅니다. 일부 AirPods는 마이크로 사용되는 유닛의 착용 상태만 보고합니다. 기기 설정의 **단일 유닛 모드**를 켜면 자동 재생 및 일시 정지가 한쪽 유닛에만 반응합니다.

## AirPods 설정
{: #airpods-settings }

소음 제어, 누르기 제어 및 기타 설정을 변경하려면 AirPods와 블루투스로 직접 연결되어야 합니다. Android는 Google이 2026년 3월에 배포한 수정 이후에만 이 연결을 지원합니다.

- Android 17과 이를 기반으로 한 ROM은 작동할 것으로 예상됩니다.
- Android 16에서는 제조사의 업데이트에 따라 다릅니다. Pixel 휴대폰은 2026년 4월 업데이트로 받았습니다.
- 그보다 오래된 버전에는 이 수정이 없습니다.

휴대폰에 이 수정이 없으면 **기기 설정**에 **고급 설정 사용 불가**가 표시됩니다. 배터리, 팝업, 위젯, 자동 재생 및 일시 정지는 계속 작동합니다. [호환성 트래커](https://github.com/d4rken-org/capod/issues/538)에 어떤 휴대폰과 ROM이 작동하는지 모으고 있으니, 내 휴대폰도 추가할 수 있습니다.

CAPod은 모델이 지원하는 설정만 표시합니다. AirPods Pro 2와 3이 가장 많은 설정을 지원합니다. 이퀄라이저를 사용하려면 최신 AirPods 펌웨어가 필요합니다. 펌웨어 업데이트는 Android에서 사용할 수 없으므로 iPhone, iPad 또는 Mac에서 설치하세요.

직접 연결되어 있으면 CAPod이 AirPods의 키도 읽어 프로필에 저장하므로, 수동으로 추출할 필요가 없습니다.

## 지원 모델
{: #models }

프로필의 **기기 모델**에서 모델을 선택하세요.

**AirPods:** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro:** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max:** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats:** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

모델이 목록에 없거나 CAPod이 알 수 없는 기기로 표시하나요? 모델 이름과 함께 [개발자에게 연락](/ko/bugs#contact)하세요. 새 모델은 보통 해당 모델의 데이터가 조금 확보되면 추가할 수 있습니다.

## 복제품
{: #clones }

일부 복제품은 정품 AirPods와 같은 데이터를 브로드캐스트합니다. CAPod은 이런 제품을 물음표로 끝나는 모델로 표시합니다(예: **AirPods Pro?**). 복제품이 작동할지는 미리 알 수 없으며, 저렴한 복제품 상당수는 CAPod이 읽을 수 있는 데이터를 전혀 브로드캐스트하지 않습니다.

CAPod은 AirPods가 정품인지 구별할 수 없습니다. 정확히 같은 데이터를 보내는 복제품은 똑같이 보입니다.
