# My Diet

Dziennik posiłków na Androida. Mówisz „200 g ryżu i 150 g piersi z kurczaka”, a aplikacja zapisuje to na dany dzień
i liczy kcal, białko, tłuszcz i węglowodany. Bez konta i bez reklam, a dziennik jest zapisany w telefonie.

## Instalacja

Potrzebujesz telefonu z Androidem 8.0 lub nowszym (sprawdzone na Androidzie 14 i 16). Do dyktowania potrzebna jest też
aplikacja Google, zwykle już zainstalowana.

### Z pliku APK (najprościej)
1. Skopiuj na telefon plik `my-diet.apk`, np. komunikatorem, mailem lub przez Dysk Google.
2. Otwórz go na telefonie. Aplikacji nie ma w Google Play, więc Android poprosi o zgodę na **instalowanie z tego źródła**. Zezwól i wróć.
3. Naciśnij **Zainstaluj**. Jeśli Play Protect ostrzeże o nieznanej aplikacji, rozwiń szczegóły i wybierz instalację mimo to.
4. Jeśli Samsung blokuje instalację, wyłącz na jej czas *Ustawienia → Zabezpieczenia i prywatność → Automatyczna blokada*, a potem włącz ją z powrotem.

Nową wersję instaluje się tak samo, na starą; wpisy zostają. **Odinstalowanie usuwa dziennik.**

### Z kodu
Potrzebne jest Android Studio i telefon podłączony kablem, z włączonym debugowaniem USB. Otwórz projekt w Android Studio
i naciśnij **Run** albo na Macu uruchom w katalogu projektu:
```
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew installDebug
```
Wersja zbudowana na innym komputerze ma inny podpis, więc nie zainstaluje się na wersji z otrzymanego pliku APK.

## Jak korzystać

Po instalacji są dwie ikony: **My Diet** (dziennik) i **Dietomat** (od razu włącza dyktowanie).
Przy pierwszym uruchomieniu aplikacja zapyta o dzienny cel kaloryczny.

### Dodawanie posiłku
- **Dyktowanie:** dotknij ikony Dietomat albo mikrofonu w My Diet i wymień składniki.
- **Bez szukania ikony:** powiedz „OK Google, otwórz My Diet” i dotknij mikrofonu.
- **Pisanie:** wpisz to samo w polu na dole ekranu.

| Co chcesz dodać | Przykład |
|---|---|
| Składniki z wagą | „200 g ryżu i 150 g piersi z kurczaka” |
| Sztuki i miary | „2 jajka, łyżka oliwy i dwie kromki chleba” |
| Wczorajszy posiłek | „wczoraj 300 g ziemniaków” |
| Gotowe danie ze znanymi wartościami | „obiad 650 kcal, 40 g białka, 20 g tłuszczu, 60 g węglowodanów” |

Gotowe danie możesz też wpisać w formularzu: **Dodaj gotowy posiłek** pod listą.

**Waga dotyczy produktu surowego lub suchego.** Ugotowany trzeba nazwać, np. „200 g gotowanego ryżu”, bo ma ok. 130 kcal
na 100 g, a suchy ok. 365.

### Gdy aplikacja nie zna produktu
Nie zgaduje, tylko pyta. Możesz wybrać podobny z listy, nacisnąć **Szukaj w internecie** (baza Open Food Facts) albo
**Wpisz z etykiety**. Przy zaznaczonym „Zapamiętaj” następnym razem już nie zapyta.

### Poprawianie i cele
- **Zmiana lub usunięcie wpisu:** dotknij go na liście. Zaraz po dodaniu działa też **Cofnij**.
- **Inny dzień:** strzałki u góry ekranu.
- **Cel domyślny:** menu w prawym górnym rogu → **Cel kaloryczny**. Zmiana działa od dziś i nie rusza minionych dni.
- **Cel na jeden dzień:** dotknij zielonego podsumowania i wybierz „Tylko ten dzień”.
- **Widżet:** przytrzymaj ekran główny → Widżety → My Diet. Pokazuje dzisiejszą sumę i ma mikrofon.

### Samsung Health i Health Connect
Posiłki mogą trafiać do Health Connect, a stamtąd do Samsung Health i innych aplikacji.
1. W My Diet: menu → **Wysyłaj do Health Connect** i zgoda na zapis odżywiania. Za pierwszym razem idzie cały dziennik.
2. W Samsung Health: *Ustawienia → Health Connect* – włącz synchronizację i pozwól Samsung Health czytać odżywianie.

Każdy wpis to osobna pozycja z kaloriami, białkiem, tłuszczem i węglowodanami (bez błonnika, jak w aplikacji). Pora
posiłku wynika z godziny dodania; wpis dodany na inny dzień, np. „wczoraj…”, trafia na 12:00. Zmiana i usunięcie wpisu
w My Diet zmienia go też w Health Connect. Gdy nie ma połączenia z Health Connect, zmiany czekają do następnego
otwarcia aplikacji. Wyłączenie wysyłania zostawia w Health Connect to, co już tam trafiło.

### Warto wiedzieć
- Wartości są orientacyjne. Większość wbudowanych produktów pochodzi z tabel USDA, reszta (m.in. pieczywo, wędliny, twaróg)
  to wartości typowe. Przy produktach ze sklepu najpewniejsza jest etykieta.
- Węglowodany są podawane bez błonnika, jak na polskich etykietach.
- Do internetu aplikacja wysyła tylko nazwę produktu, gdy naciśniesz „Szukaj w internecie”. Mowę na tekst zamienia usługa
  Google, a dziennik może trafić do kopii zapasowej Androida, jeśli masz ją włączoną.
- Gemini umie otworzyć My Diet, ale nie doda posiłku za Ciebie ani nie otworzy Dietomatu.

## Dla programistów
- `core/` – rozumienie wypowiedzi, dopasowanie odmienionych nazw i przeliczenia (czysty Kotlin, testy w `CoreTest`)
- `assets/products.csv` – baza produktów na 100 g; numer USDA FoodData Central w ostatniej kolumnie, puste = wartość typowa
- `Store` – SQLite w telefonie; tabela `health_pending` to kolejka zmian do wysłania
- `HealthSync` – zapis do Health Connect (`NutritionRecord`, `clientRecordId` = `entry-<id>`)
- Testy: `./gradlew testDebugUnitTest`
