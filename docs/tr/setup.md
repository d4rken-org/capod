---
title: Kurulum ve izinler
description: "CAPod'u yükleyin, Bluetooth izinlerini verin, bir cihaz profili oluşturun ve arka planda ne kadar çalışacağını seçin."
permalink: /tr/setup
lang: tr
translation_key: setup
source_hash: 05078be09210db30
---
# Kurulum ve izinler
{: #setup--permissions }

Önce AirPods'unuzu Android'in Bluetooth ayarlarından telefonunuzla eşleştirin. CAPod cihaz eşleştirmez, Android'in zaten sahip olduğu eşleştirmeyle çalışır.

CAPod'u [Google Play, GitHub veya F-Droid'den](/tr/#download) yükleyin, açın ve **Devam et**'e dokunun. Ana ekran ardından CAPod'un hâlâ ihtiyaç duyduğu her izin için bir kart gösterir.

## İzinler
{: #permissions }

Her karttaki **İzin ver**'e dokunun. Hangi izinleri göreceğiniz Android sürümünüze ve açtığınız özelliklere bağlıdır.

| İzin | Android sürümü | Neden |
|---|---|---|
| **Bluetooth tarama** ve **Bluetooth bağlantısı** (Android bunlara *Yakındaki cihazlar* der) | 12 ve üzeri | AirPods'unuzun yayınlarını almak ve bağlı AirPods ile iletişim kurmak için. |
| **Bildirimleri göster** | 13 ve üzeri | Pil bildirimi ve hatırlatmalar. |
| **Bluetooth** ve **Hassas konum erişimi** | 11 ve öncesi | Android, Bluetooth tarama sonuçlarını yalnızca konum erişimi olan uygulamalara verir. CAPod konumunuzu kullanmaz. |
| **Arka plan konum erişimi** | 10 ve 11 | Yalnızca **Otomatik bağlan** açıkken, taramanın arka planda devam etmesi için. |
| **Pil optimizasyonlarını devre dışı bırak** | tümü | Yalnızca **Otomatik bağlan** açıkken, Android CAPod'u durdurmasın diye. |
| **Sistem Uyarı Penceresi** (*Diğer uygulamaların üzerinde göster*) | tümü | Yalnızca açılır pencereler için veya bir basma, sesli asistanı açacak şekilde ayarlandığında. |

Android 12 ve üzerinde CAPod, Android'e Bluetooth taramalarından asla konumunuzu çıkarmadığını bildirir, bu yüzden hiçbir konum iznine ihtiyaç duymaz.

## Cihaz profilinizi oluşturun
{: #profile }

Profil, CAPod'a hangi kulaklığın sizin olduğunu söyler. CAPod ilk açılışta **Kulaklıklarım** adında boş bir profil oluşturur. Ana ekrandaki **Bunlar sizin AirPods'unuz mu?** kartına dokunun ya da **Ayarlar**'ı, ardından **Cihazlar**'ı açın veya ana ekrandaki **Cihazları yönet**'e dokunun ve profili düzenleyin:

1. **Eşleştirilmiş cihaz**: bu telefonla eşleştirilmiş cihazlar listesinden AirPods'unuzu seçin. AirPods ve Beats listede önce gelir. Sizinkiler yoksa önce Android'in Bluetooth ayarlarından eşleştirin; listede bunun için bir kısayol vardır. Eşleştirilmiş bir cihaz olmadan CAPod pil durumunu yalnızca uygulama açıkken gösterebilir. Bkz. [Arka plan izleme](#background).
2. **Profil adı**: istediğiniz herhangi bir ad. Ad hâlâ **Kulaklıklarım** olduğu sürece CAPod eşleştirilmiş cihazın adını kullanır.
3. **Cihaz modeli**: **Otomatik algıla** seçiliyken CAPod, AirPods'unuza bağlandığında modeli kendisi doldurur. Telefonunuzda bu olmazsa tam modelinizi seçin. Bkz. [Uyumluluk](/tr/compatibility#models).
4. **Minimum sinyal kalitesi**: değiştirmek için dokunun. CAPod sinyali bundan zayıf olan cihazları yok sayar. CAPod başkalarının AirPods'unu algılıyorsa yükseltin. Sizinkiler yalnızca telefonun hemen yanındayken görülüyorsa düşürün.
5. **Gelişmiş**: **Kimlik anahtarı** ve **Şifreleme anahtarı**, isteğe bağlı. Tam pil yüzdeleri sağlarlar ve CAPod'un asla başkasının AirPods'unu göstermemesini garanti ederler. Birçok telefonda CAPod bunları kendisi doldurur. Bkz. [AirPods anahtarları](/tr/airpod-keys).
6. **Profili kaydet**'e dokunun. Android 13 ve üzerinde Android ardından CAPod'un AirPods'unuzla ilişkilendirilmesine izin verip vermediğinizi sorar; bu, CAPod'un arka planda başlamasını sağlar. Kulaklığınız yakındayken ana ekranda görünür.

Her kulaklık için ayrı bir profil ekleyebilirsiniz. Sıralarını değiştirmek için listedeki profilleri sürükleyin; üstteki profiller önceliklidir. Ücretsiz sürüm ana ekranda bir profil gösterir, fazlası Pro gerektirir.

## Arka plan izleme
{: #background }

CAPod'da izleme anahtarı yoktur. Ne kadar çalışacağına, eşleştirilmiş cihaz ayarlanmış ilk profilinize göre karar verir:

- **Eşleştirilmiş cihaz yok**: CAPod yalnızca uygulama açıkken güncellenir. Ana ekran sizden AirPods'unuzu seçmenizi ister veya yakında hiçbiri yoksa **Arka Plan İzlemesi Kapalı** yazar. Açılır pencereler, otomatik oynatma ve duraklatma ve bildirimler çalışmaz.
- **Eşleştirilmiş cihaz ayarlı**: CAPod bu AirPods bağlıyken arka planda çalışır ve bağlantı kesildikten kısa süre sonra durur.
- **Otomatik bağlan o profilin cihaz ayarlarında açık**: CAPod sürekli çalışır, böylece AirPods yakındayken Android'den onlara bağlanmasını isteyebilir.

CAPod arka planda çalışırken Android bir bildirim gösterilmesini zorunlu tutar. Bu bildirimin adı **Aygıt durumu**'dur ve pil seviyelerinizi gösterir. Bunu görmeden izlemeye devam etmek için **Ayarlar**'ı, ardından genel ayarlar için olan **Ayarlar** girişini açın ve **Diğer** altındaki **Ek bildirim**'i açın. CAPod bundan sonra yalnızca bir cihaz bağlıyken ikinci bir bildirim gösterir ve **Aygıt durumu** kanalını Android'in bildirim ayarlarından sessize alabilirsiniz.

Bazı üreticiler, bildirim gösterseler bile arka plan uygulamalarını durdurur. CAPod bir süre sonra güncellenmeyi bırakıyorsa arka planda çalışmasına izin verin ve onu pil optimizasyonundan hariç tutun. [dontkillmyapp.com](https://dontkillmyapp.com) çoğu telefon için talimatlar içerir.

## Cihaz ayarları
{: #device-settings }

**Cihaz Ayarları**'nı açmak için bir cihazın ana ekran kartındaki ayarlar düğmesine dokunun. Orada gördükleriniz bağlantıya bağlıdır:

- **Tepkiler** (otomatik oynatma ve duraklatma, açılır pencereler, otomatik bağlanma, bildirimler), profilde telefona bağlı bir eşleştirilmiş cihaz gerektirir.
- **Gürültü Kontrolü**, **Ses** ve **Kontroller** ayrıca AirPods ile doğrudan bağlantı gerektirir. Telefonun Bluetooth'u bunu desteklemiyorsa CAPod **Gelişmiş ayarlar kullanılamıyor** gösterir. Bkz. [Uyumluluk](/tr/compatibility#airpods-settings).
- **Cihaz yakında değil**, CAPod'un şu anda cihazdan hiçbir şey almadığı anlamına gelir.
