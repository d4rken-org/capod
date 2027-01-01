---
title: FAQ i rozwiązywanie problemów
description: "Odpowiedzi na pytania o wykrywanie, odczyty baterii, monitorowanie w tle, wyskakujące okienka, ustawienia urządzenia i Pro w CAPod."
permalink: /pl/faq
lang: pl
translation_key: faq
source_hash: 8148c24196277402
---
# FAQ i rozwiązywanie problemów
{: #faq--troubleshooting }

## CAPod nie wykrywa moich AirPods
{: #not-detected }

1. Sprawdź, czy **Model urządzenia** w profilu to **Wykryj automatycznie** albo dokładnie twój model. Przy konkretnym modelu CAPod ignoruje transmisje innych modeli.
2. Poszukaj na panelu karty **Niedopasowane urządzenia** i dotknij **Pokaż**. Jeśli twoje AirPods się tam pojawią, profil do nich nie pasuje. Jeśli nie widzisz tej karty, wyłącz **Ukryj niedopasowane urządzenia** w ustawieniach ogólnych.
3. Otwórz etui z AirPods w środku w pobliżu telefonu.
4. Uruchom **Rozwiązywanie problemów** w **Ustawienia**, **Wsparcie**. Narzędzie sprawdza po kolei opcje kompatybilności, zachowuje działającą kombinację i może utworzyć profil dla znalezionego urządzenia.
5. Uruchom ponownie telefon. Bluetooth czasem potrzebuje świeżego startu.

Jeśli nic się nie pojawia, nawet jako niedopasowane urządzenie, słuchawki mogą być klonem, który nie transmituje kompatybilnych danych, albo Bluetooth telefonu może działać zawodnie. Częstą przyczyną są niestandardowe ROM-y. [Skontaktuj się z programistą](/pl/bugs#contact) i podaj modele telefonu i słuchawek.

## Moje AirPods są przez chwilę wykrywane, a potem znikają
{: #detection-stops }

Jeśli wszystko działa zaraz po ponownym uruchomieniu, a potem przestaje, winny jest zwykle Bluetooth telefonu. Uruchom **Rozwiązywanie problemów** albo samodzielnie wypróbuj **Opcje kompatybilności** w ustawieniach ogólnych.

Jeśli przestaje działać tylko wtedy, gdy CAPod jest w tle, najpierw sprawdź, czy twój profil ma **Sparowane urządzenie**. Bez niego CAPod aktualizuje dane tylko wtedy, gdy aplikacja jest otwarta. Zobacz [Monitorowanie w tle](/pl/setup#background). Jeśli sparowane urządzenie jest ustawione, a CAPod nadal się zatrzymuje, zatrzymuje go Android albo producent. Wyłącz dla CAPod optymalizację baterii i sprawdź swój telefon na [dontkillmyapp.com](https://dontkillmyapp.com).

## Dlaczego bateria zmienia się tylko w krokach co 10%?
{: #ten-percent-steps }

Tylko tyle zawiera publiczna transmisja. CAPod pokazuje dokładne wartości procentowe, gdy ma [bezpośrednie połączenie](/pl/compatibility#airpods-settings) z AirPods albo gdy [klucze](/pl/airpod-keys) twoich AirPods są w profilu.

## Bateria etui się nie aktualizuje
{: #case-battery }

Etui zgłasza stan baterii przez AirPods, które są w środku. Włóż do etui co najmniej jedną słuchawkę i otwórz pokrywę w pobliżu telefonu, aby uzyskać świeży odczyt. Do tego czasu CAPod pokazuje ostatnią otrzymaną wartość.

## CAPod pokazuje cudze AirPods
{: #wrong-device }

Bez kluczy CAPod dopasowuje urządzenia według modelu i siły sygnału, więc inna para tego samego modelu w pobliżu może zostać wzięta za twoją. Dodaj [klucze](/pl/airpod-keys) do profilu, aby CAPod dokładnie rozpoznawał twoje AirPods, albo zwiększ wartość **Minimalna jakość sygnału** w profilu.

## Dlaczego CAPod potrzebuje dostępu do lokalizacji?
{: #location }

Tylko na Androidzie 11 i starszym, gdzie Android przekazuje wyniki skanowania Bluetooth wyłącznie aplikacjom z dostępem do lokalizacji. CAPod nie używa ani nie przechowuje twojej lokalizacji. Na Androidzie 12 i nowszym korzysta zamiast tego z uprawnienia **Skanowanie Bluetooth** i nie potrzebuje dostępu do lokalizacji. Zobacz [Uprawnienia](/pl/setup#permissions).

## Dlaczego widzę stałe powiadomienie?
{: #notification }

Android wymaga go, gdy aplikacja działa w tle. To, jak długo CAPod działa, zależy od twojego profilu, a powiadomienie możesz ukryć za pomocą **Dodatkowe powiadomienie**. Zobacz [Monitorowanie w tle](/pl/setup#background).

## Samsung twierdzi, że CAPod zużywa dużo baterii
{: #samsung-battery }

Funkcja Device Care w telefonach Samsung oznacza każdą aplikację z usługą w tle, niezależnie od tego, ile faktycznie zużywa. Sprawdź rzeczywiste zużycie w Androidzie w **Ustawienia**, **Bateria**. Jeśli CAPod zużywa dużo, wyłącz **Automatyczne połączenie** w ustawieniach urządzenia w profilu. CAPod działa wtedy tylko przy połączonych AirPods.

## Automatyczne wstrzymywanie jest powolne albo działa tylko dla jednej słuchawki
{: #autopause }

Bez [bezpośredniego połączenia](/pl/compatibility#airpods-settings) CAPod polega na transmisjach, a wiele telefonów zbiera transmisje i dostarcza je partiami. Włączenie opcji **Wyłącz sprzętowe przetwarzanie** w opcjach kompatybilności sprawia, że Android dostarcza je od razu, kosztem niewielkiego zużycia baterii.

Niektóre AirPods zgłaszają, że są w uchu, tylko dla słuchawki używanej jako mikrofon. Jeśli wstrzymywanie działa tylko dla jednej konkretnej słuchawki, to jest powód. **Tryb jednej słuchawki** w ustawieniach urządzenia sprawia, że automatyczne odtwarzanie i wstrzymywanie reaguje na jedną słuchawkę.

## Wyskakujące okienko się nie pojawia
{: #popup }

- Włącz **Wyświetl okienko etui** lub **Wyświetl okienko połączenia** w **Ustawienia urządzenia**. Obie opcje są domyślnie wyłączone i wymagają Pro.
- Okienka nie są wyświetlane, gdy sam CAPod jest otwarty.
- CAPod potrzebuje uprawnienia **Okna alertów systemowych** (*Wyświetlanie nad innymi aplikacjami*).
- Profil potrzebuje [sparowanego urządzenia](/pl/setup#background), aby CAPod działał w tle.

Okienko zamkniesz przyciskiem **Zamknij**, dotykając poza nim albo przesuwając je w dół.

## Ustawienia urządzenia wyświetlają „Zaawansowane ustawienia są niedostępne”
{: #advanced-settings-unavailable }

Bluetooth twojego telefonu nie obsługuje bezpośredniego połączenia, którego wymagają te ustawienia. Może je dodać aktualizacja systemu od producenta. Zobacz [Ustawienia AirPods](/pl/compatibility#airpods-settings).

Jeśli ustawień brakuje, choć telefon je obsługuje, sprawdź, czy AirPods są połączone w ustawieniach Bluetooth Androida i ustawione jako **Sparowane urządzenie** w profilu, a potem po otwarciu etui odczekaj kilka sekund.

## Czy CAPod może połączyć moje AirPods?
{: #connect }

Parowanie odbywa się w ustawieniach Bluetooth Androida. Gdy AirPods są już sparowane, **Automatyczne połączenie** w ustawieniach urządzenia prosi Androida o ich połączenie, gdy są w pobliżu. Android 12 i nowszy to ogranicza, więc może to nie działać na każdym telefonie.

## Co zawiera Pro?
{: #pro }

Bezpłatnie: bateria, stan ładowania i informacja, czy słuchawki są w uszach, automatyczne połączenie, przełączanie trybów sterowania hałasem, świadomość rozmowy, powiadomienie o baterii i ikona na pasku stanu oraz jedno urządzenie na panelu.

Pro odblokowuje:

- Okienko etui i okienko połączenia
- Automatyczne odtwarzanie, automatyczne wstrzymywanie i włączanie muzyki po założeniu
- Powiadomienie o naładowaniu i przypomnienie o baterii etui
- Widżet baterii, widżet sterowania hałasem i kafelek szybkich ustawień
- Sterowanie naciśnięciami, głośność dźwięku powitalnego, wybór mikrofonu, cykl długiego naciśnięcia i **Zezwól na tryb wyłączony**
- Wykrywanie snu i działania świadomości rozmowy
- Motywy i kolory
- Więcej niż jedno urządzenie na panelu

W Google Play Pro to zakup lub subskrypcja. Wersja FOSS z GitHuba, F-Droid i IzzyOnDroid odblokowuje Pro zamiast tego przez **Wesprzyj rozwój**, na przykład gdy płatności Google Play nie są dostępne w twoim kraju.

Pro nie sprawi, że zadziała funkcja, której nie obsługują twoje słuchawki lub telefon. Najpierw sprawdź, czy wykrywanie działa w wersji bezpłatnej. Zwrot pieniędzy możesz zgłosić przez Google Play; to, czy go otrzymasz, zależy od [zasad zwrotów Google Play](https://support.google.com/googleplay/answer/2479637).

## Czy CAPod potrafi stwierdzić, czy AirPods są oryginalne?
{: #genuine }

Nie. Klon, który wysyła te same dane co oryginalne AirPods, wygląda identycznie. Zobacz [Klony](/pl/compatibility#clones).
