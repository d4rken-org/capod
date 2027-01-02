---
title: SSS ve sorun giderme
description: "CAPod'un algılaması, pil değerleri, arka plan izleme, açılır pencereler, cihaz ayarları ve Pro hakkında yanıtlar."
permalink: /tr/faq
lang: tr
translation_key: faq
source_hash: 8148c24196277402
---
# SSS ve sorun giderme
{: #faq--troubleshooting }

## CAPod AirPods'umu algılamıyor
{: #not-detected }

1. Profilinizdeki **Cihaz modeli**'nin **Otomatik algıla** ya da tam olarak sizin modeliniz olduğunu kontrol edin. Belirli bir model seçiliyken CAPod diğer modellerin yayınlarını yok sayar.
2. Ana ekranda **Eşleşmeyen cihazlar**'ı arayın ve **Göster**'e dokunun. AirPods'unuz orada görünüyorsa profil onlarla eşleşmiyordur. Kartı görmüyorsanız genel ayarlarda **Eşleşmeyen cihazları gizle**'yi kapatın.
3. İçinde AirPods varken kutuyu telefonun yakınında açın.
4. **Ayarlar**, **Destek** içinden **Sorun giderici**'yi çalıştırın. Uyumluluk seçeneklerini tek tek dener, çalışan kombinasyonu korur ve bulduğu bir cihaz için profil oluşturabilir.
5. Telefonu yeniden başlatın. Bluetooth bazen yeniden başlatılmaya ihtiyaç duyar.

Hiçbir şey görünmüyorsa, eşleşmeyen cihaz olarak bile, kulaklık uyumlu veri yayınlamayan bir klon olabilir veya telefonun Bluetooth'u güvenilir olmayabilir. Özel ROM'lar sık görülen bir nedendir. Telefon ve kulaklık modellerinizle birlikte [geliştiriciyle iletişime geçin](/tr/bugs#contact).

## AirPods'um bir süre algılanıyor, sonra kayboluyor
{: #detection-stops }

Yeniden başlattıktan hemen sonra çalışıp sonra duruyorsa, sorun genellikle telefonun Bluetooth'udur. **Sorun giderici**'yi çalıştırın veya genel ayarlardaki **Uyumluluk seçenekleri**'ni kendiniz deneyin.

Yalnızca CAPod arka plandayken duruyorsa, önce profilinizde bir **Eşleştirilmiş cihaz** olduğunu kontrol edin. Bu olmadan CAPod yalnızca uygulama açıkken güncellenir. Bkz. [Arka plan izleme](/tr/setup#background). Eşleştirilmiş cihaz ayarlı olduğu hâlde CAPod yine duruyorsa, onu Android veya üretici durduruyordur. CAPod'u pil optimizasyonundan hariç tutun ve telefonunuz için [dontkillmyapp.com](https://dontkillmyapp.com) adresine bakın.

## Pil neden yalnızca %10'luk adımlarla değişiyor?
{: #ten-percent-steps }

Herkese açık yayının içerdiği bilgi bu kadar. CAPod, AirPods ile [doğrudan bağlantısı](/tr/compatibility#airpods-settings) varken veya AirPods'unuzun [anahtarları](/tr/airpod-keys) profilde olduğunda tam yüzdeleri gösterir.

## Kutu pili güncellenmiyor
{: #case-battery }

Kutu, pil durumunu içindeki AirPods aracılığıyla bildirir. Güncel bir değer almak için en az bir AirPod'u kutuya koyun ve kapağı telefonun yakınında açın. O zamana kadar CAPod aldığı son değeri gösterir.

## CAPod başkasının AirPods'unu gösteriyor
{: #wrong-device }

Anahtarlar olmadan CAPod cihazları model ve sinyal gücüne göre eşleştirir, bu yüzden yakındaki aynı modelden başka bir çift sizinkiyle karıştırılabilir. CAPod'un AirPods'unuzu tam olarak tanıması için profile [anahtarları](/tr/airpod-keys) ekleyin veya profildeki **Minimum sinyal kalitesi**'ni yükseltin.

## CAPod neden konum erişimine ihtiyaç duyuyor?
{: #location }

Yalnızca Android 11 ve öncesinde; burada Android, Bluetooth tarama sonuçlarını yalnızca konum erişimi olan uygulamalara verir. CAPod konumunuzu kullanmaz veya saklamaz. Android 12 ve üzerinde bunun yerine **Bluetooth tarama** iznini kullanır ve konum erişimine ihtiyaç duymaz. Bkz. [İzinler](/tr/setup#permissions).

## Neden kalıcı bir bildirim var?
{: #notification }

Android, bir uygulama arka planda çalışırken bunu zorunlu tutar. CAPod'un ne kadar süre çalışacağı profilinize bağlıdır ve bildirimi **Ek bildirim** ile gizleyebilirsiniz. Bkz. [Arka plan izleme](/tr/setup#background).

## Samsung, CAPod'un çok pil kullandığını söylüyor
{: #samsung-battery }

Samsung'un cihaz bakımı, gerçekte ne kadar kullandığına bakmaksızın arka plan hizmeti olan her uygulamayı işaretler. Gerçek kullanımı Android'de **Ayarlar**, **Pil** altından kontrol edin. CAPod çok kullanıyorsa profilin cihaz ayarlarında **Otomatik bağlan**'ı kapatın. CAPod bundan sonra yalnızca AirPods'unuz bağlıyken çalışır.

## Otomatik duraklatma yavaş veya yalnızca bir AirPod için çalışıyor
{: #autopause }

[Doğrudan bağlantı](/tr/compatibility#airpods-settings) olmadan CAPod yayınlara dayanır ve birçok telefon yayınları toplayıp toplu hâlde iletir. Uyumluluk seçeneklerinde **Donanımsal toplu işlemeyi kapat**'ı açmak, Android'in bunları küçük bir pil maliyetiyle hemen iletmesini sağlar.

Bazı AirPods, kulakta olma durumunu yalnızca mikrofon olarak kullanılan kulaklık için bildirir. Duraklatma yalnızca belirli bir kulaklıkta çalışıyorsa nedeni budur. Cihaz ayarlarındaki **Tek kulaklık modu**, otomatik oynatma ve duraklatmanın tek bir kulaklığa tepki vermesini sağlar.

## Açılır pencere görünmüyor
{: #popup }

- Cihazın **Cihaz Ayarları**'nda **Şarj kutusu için açılır pencere göster** veya **Bağlandığında açılır pencere göster**'i açın. İkisi de varsayılan olarak kapalıdır ve Pro gerektirir.
- CAPod'un kendisi açıkken açılır pencereler gösterilmez.
- CAPod, **Sistem Uyarı Penceresi** iznine (*Diğer uygulamaların üzerinde göster*) ihtiyaç duyar.
- CAPod'un arka planda çalışması için profilde bir [eşleştirilmiş cihaz](/tr/setup#background) olması gerekir.

Açılır pencereyi **Kapat** ile, dışına dokunarak veya aşağı kaydırarak kapatın.

## Cihaz ayarlarında "Gelişmiş ayarlar kullanılamıyor" yazıyor
{: #advanced-settings-unavailable }

Telefonunuzun Bluetooth'u, bu ayarların gerektirdiği doğrudan bağlantıyı desteklemiyor. Üreticinizden gelecek bir sistem güncellemesi bunu ekleyebilir. Bkz. [AirPods ayarları](/tr/compatibility#airpods-settings).

Telefonunuz desteklediği hâlde ayarlar görünmüyorsa, AirPods'un Android'in Bluetooth ayarlarında bağlı olduğunu ve profilde **Eşleştirilmiş cihaz** olarak ayarlandığını kontrol edin, ardından kutuyu açtıktan sonra birkaç saniye bekleyin.

## CAPod AirPods'umu bağlayabilir mi?
{: #connect }

Eşleştirme, Android'in Bluetooth ayarlarında yapılır. AirPods eşleştirildikten sonra cihaz ayarlarındaki **Otomatik bağlan**, AirPods yakındayken Android'den onları bağlamasını ister. Android 12 ve üzeri bunu kısıtlar, bu yüzden her telefonda çalışmayabilir.

## Pro neleri içeriyor?
{: #pro }

Ücretsiz: pil, şarj ve kulakta olma durumu, otomatik bağlanma, gürültü kontrolü modları arasında geçiş, konuşma farkındalığı, pil bildirimi ve durum çubuğu simgesi ve ana ekranda bir cihaz.

Pro'nun açtıkları:

- Kutu açılır penceresi ve bağlantı açılır penceresi
- Otomatik oynatma, otomatik duraklatma ve takınca müziği başlatma
- Şarj tamamlandı bildirimi ve şarj kutusu pil hatırlatması
- Pil widget'ı, gürültü kontrolü widget'ı ve Hızlı Ayarlar kutucuğu
- Basma kontrolleri, zil sesi düzeyi, mikrofon seçimi, uzun basma döngüsü ve **Kapalı moda izin ver**
- Uyku algılama ve konuşma farkındalığı eylemleri
- Temalar ve renkler
- Ana ekranda birden fazla cihaz

Google Play'de Pro bir satın alma veya abonelikle edinilir. GitHub, F-Droid ve IzzyOnDroid'den alınan FOSS sürümü ise Pro'yu bunun yerine **Geliştirmeyi destekleyin** üzerinden açar; örneğin ülkenizde Google Play ödemeleri kullanılamadığında.

Pro, kulaklığınızın veya telefonunuzun desteklemediği bir özelliği çalıştıramaz. Önce algılamanın ücretsiz sürümle çalıştığını kontrol edin. Google Play üzerinden iade talep edebilirsiniz; iade alıp almayacağınız [Google Play'in iade politikasına](https://support.google.com/googleplay/answer/2479637) bağlıdır.

## CAPod, AirPods'un orijinal olup olmadığını anlayabilir mi?
{: #genuine }

Hayır. Gerçek AirPods ile aynı verileri gönderen bir klon tıpatıp aynı görünür. Bkz. [Klonlar](/tr/compatibility#clones).
