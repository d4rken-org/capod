---
title: Konfiguracja i uprawnienia
description: "Zainstaluj CAPod, udziel mu uprawnień Bluetooth, skonfiguruj profil urządzenia i wybierz, jak dużo ma działać w tle."
permalink: /pl/setup
lang: pl
translation_key: setup
source_hash: 05078be09210db30
---
# Konfiguracja i uprawnienia
{: #setup--permissions }

Najpierw sparuj AirPods z telefonem w ustawieniach Bluetooth Androida. CAPod nie paruje urządzeń, korzysta z parowania, które Android już ma.

Zainstaluj CAPod z [Google Play, GitHuba lub F-Droid](/pl/#download), otwórz go i dotknij **Kontynuuj**. Panel pokaże wtedy kartę dla każdego uprawnienia, którego CAPod jeszcze potrzebuje.

## Uprawnienia
{: #permissions }

Dotknij **Udziel uprawnień** na każdej karcie. To, które uprawnienia zobaczysz, zależy od wersji Androida i od włączonych funkcji.

| Uprawnienie | Wersja Androida | Do czego |
|---|---|---|
| **Skanowanie Bluetooth** i **Połączenie Bluetooth** (Android nazywa je *Urządzenia w pobliżu*) | 12 i nowsze | Odbieranie transmisji AirPods i komunikacja z połączonymi AirPods. |
| **Wyświetl powiadomienia** | 13 i nowsze | Powiadomienie o baterii i przypomnienia. |
| **Bluetooth** i **Dostęp do dokładnej lokalizacji** | 11 i starsze | Android przekazuje wyniki skanowania Bluetooth tylko aplikacjom z dostępem do lokalizacji. CAPod nie używa twojej lokalizacji. |
| **Dostęp do lokalizacji w tle** | 10 i 11 | Tylko gdy **Automatyczne połączenie** jest włączone, aby skanowanie trwało w tle. |
| **Wyłącz optymalizację baterii** | wszystkie | Tylko gdy **Automatyczne połączenie** jest włączone, aby Android nie zatrzymywał CAPod. |
| **Okna alertów systemowych** (*Wyświetlanie nad innymi aplikacjami*) | wszystkie | Tylko dla wyskakujących okienek albo gdy naciśnięcie ma otwierać asystenta głosowego. |

Na Androidzie 12 i nowszym CAPod informuje Androida, że nigdy nie ustala twojej lokalizacji na podstawie skanowania Bluetooth, więc nie potrzebuje żadnego uprawnienia do lokalizacji.

## Skonfiguruj profil urządzenia
{: #profile }

Profil mówi CAPod, które słuchawki są twoje. Przy pierwszym uruchomieniu CAPod tworzy pusty profil o nazwie **Moje słuchawki**. Dotknij **Czy to twoje AirPods?** na panelu albo otwórz **Ustawienia**, a potem **Urządzenia**, albo dotknij **Zarządzaj urządzeniami** na panelu i edytuj go:

1. **Sparowane urządzenie**: wybierz swoje AirPods z listy urządzeń sparowanych z tym telefonem. AirPods i Beats są na początku listy. Jeśli twoich brakuje, najpierw sparuj je w ustawieniach Bluetooth Androida; lista zawiera skrót do tych ustawień. Bez sparowanego urządzenia CAPod może pokazywać baterię tylko wtedy, gdy aplikacja jest otwarta. Zobacz [Monitorowanie w tle](#background).
2. **Nazwa profilu**: dowolna nazwa. Dopóki brzmi ona **Moje słuchawki**, CAPod używa nazwy sparowanego urządzenia.
3. **Model urządzenia**: przy opcji **Wykryj automatycznie** CAPod uzupełni go sam, gdy połączy się z twoimi AirPods. Jeśli na twoim telefonie tak się nie stanie, wybierz dokładnie swój model. Zobacz [Kompatybilność](/pl/compatibility#models).
4. **Minimalna jakość sygnału**: dotknij, aby ją zmienić. CAPod ignoruje urządzenia ze słabszym sygnałem. Zwiększ ją, jeśli CAPod wykrywa AirPods innych osób. Zmniejsz ją, jeśli twoje są widoczne tylko tuż obok telefonu.
5. **Zaawansowane**: **Klucz identyfikacyjny** i **Klucz szyfrowania**, opcjonalne. Dają dokładne wartości procentowe baterii i sprawiają, że CAPod nigdy nie pokaże cudzych AirPods. Na wielu telefonach CAPod uzupełnia je sam. Zobacz [Klucze AirPods](/pl/airpod-keys).
6. Dotknij **Zapisz profil**. Na Androidzie 13 i nowszym Android zapyta wtedy, czy CAPod może powiązać się z twoimi AirPods, co pozwala mu uruchamiać się w tle. Twoje słuchawki pojawią się na panelu, gdy będą w pobliżu.

Możesz dodać profil dla każdej pary słuchawek. Przeciągaj profile na liście, aby zmienić ich kolejność; profile wyżej mają pierwszeństwo. Wersja bezpłatna pokazuje na panelu jeden profil, więcej wymaga Pro.

## Monitorowanie w tle
{: #background }

CAPod nie ma przełącznika monitorowania. Sam decyduje, jak dużo ma działać, na podstawie pierwszego profilu ze sparowanym urządzeniem:

- **Brak sparowanego urządzenia**: CAPod aktualizuje dane tylko wtedy, gdy aplikacja jest otwarta. Panel prosi o wybranie twoich AirPods albo wyświetla **Monitorowanie w tle jest wyłączone**, gdy żadnych nie ma w pobliżu. Wyskakujące okienka, automatyczne odtwarzanie i wstrzymywanie oraz powiadomienia nie działają.
- **Ustawione sparowane urządzenie**: CAPod działa w tle, dopóki te AirPods są połączone, i zatrzymuje się wkrótce po ich rozłączeniu.
- **Automatyczne połączenie włączone** w ustawieniach urządzenia tego profilu: CAPod działa cały czas, aby móc poprosić Androida o połączenie AirPods, gdy są w pobliżu.

Gdy CAPod działa w tle, Android wymaga powiadomienia. Nazywa się ono **Status urządzenia** i pokazuje poziom baterii. Aby monitorować bez tego powiadomienia, otwórz **Ustawienia**, potem pozycję **Ustawienia** z ogólnymi opcjami, i włącz **Dodatkowe powiadomienie** w sekcji **Inne**. CAPod pokazuje wtedy drugie powiadomienie tylko wtedy, gdy urządzenie jest połączone, a kanał **Status urządzenia** możesz wyciszyć w ustawieniach powiadomień Androida.

Niektórzy producenci zatrzymują aplikacje w tle, nawet gdy wyświetlają one powiadomienie. Jeśli CAPod po pewnym czasie przestaje aktualizować dane, pozwól mu działać w tle i wyłącz dla niego optymalizację baterii. [dontkillmyapp.com](https://dontkillmyapp.com) ma instrukcje dla większości telefonów.

## Ustawienia urządzenia
{: #device-settings }

Dotknij przycisku ustawień na karcie urządzenia na panelu, aby otworzyć **Ustawienia urządzenia**. To, co tam zobaczysz, zależy od połączenia:

- **Reakcje** (automatyczne odtwarzanie i wstrzymywanie, wyskakujące okienka, automatyczne połączenie, powiadomienia) wymagają w profilu sparowanego urządzenia, które jest połączone z telefonem.
- **Sterowanie hałasem**, **Dźwięk** i **Sterowanie** wymagają też bezpośredniego połączenia z AirPods. Jeśli Bluetooth telefonu go nie obsługuje, CAPod wyświetla **Zaawansowane ustawienia są niedostępne**. Zobacz [Kompatybilność](/pl/compatibility#airpods-settings).
- **Urządzenie nie jest w pobliżu** oznacza, że CAPod obecnie nic nie odbiera od urządzenia.
