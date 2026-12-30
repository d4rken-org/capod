---
title: Uyumluluk
description: "CAPod'un hangi AirPods ve Beats modellerini tanıdığı ve her özelliğin kulaklığınızdan ve telefonunuzdan neye ihtiyaç duyduğu."
permalink: /tr/compatibility
lang: tr
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# Uyumluluk
{: #compatibility }

Bir özelliğin çalışıp çalışmadığı yalnızca modele bağlı değildir. CAPod bilgilerini üç yoldan alır ve her biri bir öncekinden biraz daha fazlasını gerektirir.

## Pil ve durum
{: #battery-and-status }

AirPods ve Beats durumlarını yakındaki her telefona yayınlar. Modele bağlı olarak bu; pil seviyelerini, şarj durumunu, kutu kapağını ve kulakta olma durumunu içerir. CAPod bu yayınları aşağıda listelenen her model için okur. Telefonunuzla eşleştirilmiş olmaları gerekmez, ancak profilinizde bir [eşleştirilmiş cihaz](/tr/setup#background) yoksa CAPod yalnızca uygulama açıkken güncellenir.

Herkese açık yayında pil %10'luk adımlarla bulunur. AirPods'unuzun [anahtarlarıyla](/tr/airpod-keys) CAPod gizli kısmın şifresini çözer ve tam yüzdeleri gösterir. [Doğrudan bağlantı](#airpods-settings) da tam yüzdeleri verir.

## Arka plan özellikleri
{: #background-features }

Otomatik oynatma ve duraklatma, açılır pencereler, otomatik bağlanma, şarj tamamlandı bildirimi ve şarj kutusu pil hatırlatması; telefonunuzla eşleştirilmiş ve profilinizde **Eşleştirilmiş cihaz** olarak ayarlanmış bir kulaklık gerektirir. Bkz. [Kurulum](/tr/setup#profile).

Kulak algılama kulaklığa bağlıdır. Bazı AirPods, kulakta olma durumunu yalnızca mikrofon olarak kullanılan kulaklık için bildirir. Cihaz ayarlarındaki **Tek kulaklık modu**, otomatik oynatma ve duraklatmanın tek bir kulaklığa tepki vermesini sağlar.

## AirPods ayarları
{: #airpods-settings }

Gürültü kontrolünü, basma kontrollerini ve diğer ayarları değiştirmek, AirPods ile doğrudan bir Bluetooth bağlantısı gerektirir. Android bu bağlantıyı ancak Google'ın Mart 2026'da yayınladığı bir düzeltmeden bu yana destekliyor:

- Android 17 ve buna dayanan ROM'ların çalışması bekleniyor.
- Android 16'da bu, üreticinin güncellemesine bağlıdır. Pixel telefonlar bunu Nisan 2026 güncellemesiyle aldı.
- Daha eski sürümlerde bu yoktur.

Telefonunuzda bu yoksa **Cihaz Ayarları**, **Gelişmiş ayarlar kullanılamıyor** gösterir. Pil, açılır pencereler, widget'lar ve otomatik oynatma ve duraklatma yine de çalışır. [Uyumluluk takipçisi](https://github.com/d4rken-org/capod/issues/538) hangi telefonların ve ROM'ların çalıştığını topluyor; kendi telefonunuzu oraya ekleyebilirsiniz.

CAPod yalnızca modelinizin desteklediği ayarları gösterir. En fazla ayar AirPods Pro 2 ve 3'te bulunur. Ekolayzer, güncel bir AirPods donanım yazılımı gerektirir. Donanım yazılımı güncellemeleri Android'de kullanılamaz; bunları bir iPhone, iPad veya Mac üzerinden yükleyin.

Doğrudan bağlantıyla CAPod, AirPods'un anahtarlarını da okur ve profile kaydeder, böylece bunları kendiniz çıkarmanız gerekmez.

## Desteklenen modeller
{: #models }

Modeli profilinizdeki **Cihaz modeli** altından seçin.

**AirPods:** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro:** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max:** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats:** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

Modeliniz eksik mi veya CAPod onu bilinmeyen olarak mı gösteriyor? Model adıyla birlikte [geliştiriciyle iletişime geçin](/tr/bugs#contact). Yeni modeller, onlardan bir miktar veri elde edildiğinde genellikle eklenebilir.

## Klonlar
{: #clones }

Bazı klonlar gerçek AirPods ile aynı verileri yayınlar. CAPod bunları soru işaretiyle biten modeller olarak listeler, örneğin **AirPods Pro?**. Bir klonun çalışıp çalışmayacağı önceden bilinemez; birçok ucuz klon, CAPod'un okuyabileceği hiçbir şey yayınlamaz.

CAPod, AirPods'un orijinal olup olmadığını anlayamaz. Tam olarak aynı verileri gönderen bir klon aynı görünür.
