---
title: Kompatybilność
description: "Które modele AirPods i Beats rozpoznaje CAPod i czego każda funkcja wymaga od słuchawek i telefonu."
permalink: /pl/compatibility
lang: pl
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# Kompatybilność
{: #compatibility }

To, czy funkcja działa, zależy nie tylko od modelu. CAPod otrzymuje informacje na trzy sposoby, a każdy z nich wymaga trochę więcej niż poprzedni.

## Bateria i stan
{: #battery-and-status }

AirPods i Beats transmitują swój stan do każdego telefonu w pobliżu. Zależnie od modelu obejmuje to poziom baterii, stan ładowania, pokrywę etui i informację, czy słuchawki są w uszach. CAPod odczytuje te transmisje dla wszystkich modeli wymienionych poniżej. Słuchawki nie muszą być sparowane z telefonem, ale CAPod aktualizuje dane tylko wtedy, gdy aplikacja jest otwarta, chyba że twój profil ma [sparowane urządzenie](/pl/setup#background).

Publiczna transmisja podaje baterię w krokach co 10%. Dzięki [kluczom](/pl/airpod-keys) twoich AirPods CAPod odszyfrowuje prywatną część i pokazuje dokładne wartości procentowe. [Bezpośrednie połączenie](#airpods-settings) również daje dokładne wartości procentowe.

## Funkcje w tle
{: #background-features }

Automatyczne odtwarzanie i wstrzymywanie, wyskakujące okienka, automatyczne połączenie, powiadomienie o naładowaniu i przypomnienie o baterii etui wymagają słuchawek sparowanych z telefonem i ustawionych jako **Sparowane urządzenie** w profilu. Zobacz [Konfiguracja](/pl/setup#profile).

Wykrywanie ucha zależy od słuchawek. Niektóre AirPods zgłaszają, że są w uchu, tylko dla słuchawki używanej jako mikrofon. **Tryb jednej słuchawki** w ustawieniach urządzenia sprawia, że automatyczne odtwarzanie i wstrzymywanie reaguje na jedną słuchawkę.

## Ustawienia AirPods
{: #airpods-settings }

Zmiana sterowania hałasem, sterowania naciśnięciami i innych ustawień wymaga bezpośredniego połączenia Bluetooth z AirPods. Android obsługuje to połączenie dopiero od poprawki, którą Google wydał w marcu 2026:

- Android 17 i oparte na nim ROM-y powinny działać.
- Na Androidzie 16 zależy to od aktualizacji producenta. Telefony Pixel otrzymały ją w aktualizacji z kwietnia 2026.
- Starsze wersje jej nie mają.

Jeśli twój telefon jej nie ma, **Ustawienia urządzenia** wyświetlają **Zaawansowane ustawienia są niedostępne**. Bateria, wyskakujące okienka, widżety oraz automatyczne odtwarzanie i wstrzymywanie nadal działają. [Lista kompatybilności](https://github.com/d4rken-org/capod/issues/538) zbiera informacje o tym, które telefony i ROM-y działają; możesz tam dodać swój.

CAPod pokazuje tylko ustawienia, które obsługuje twój model. Najwięcej mają AirPods Pro 2 i 3. Korektor (EQ) wymaga aktualnego oprogramowania AirPods. Aktualizacje oprogramowania nie są dostępne na Androidzie, więc zainstaluj je z iPhone'a, iPada lub Maca.

Przy bezpośrednim połączeniu CAPod odczytuje też klucze AirPods i zapisuje je w profilu, więc nie musisz wyodrębniać ich sam.

## Obsługiwane modele
{: #models }

Wybierz model w polu **Model urządzenia** w swoim profilu.

**AirPods:** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro:** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max:** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats:** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

Brakuje twojego modelu albo CAPod pokazuje go jako nieznany? [Skontaktuj się z programistą](/pl/bugs#contact) i podaj nazwę modelu. Nowe modele zwykle można dodać, gdy są z nich jakieś dane.

## Klony
{: #clones }

Niektóre klony transmitują te same dane co oryginalne AirPods. CAPod wymienia je jako modele zakończone znakiem zapytania, na przykład **AirPods Pro?**. Nie da się z góry przewidzieć, czy klon będzie działał; wiele tanich klonów nie transmituje niczego, co CAPod potrafi odczytać.

CAPod nie potrafi stwierdzić, czy AirPods są oryginalne. Klon, który wysyła dokładnie te same dane, wygląda tak samo.
