# My Diet

Prywatny dziennik posiłków na Androida (8.0+). Mówisz „200 g ryżu i 150 g piersi z kurczaka”, a aplikacja
zapisuje to na dany dzień i liczy kcal, białko, tłuszcz i węglowodany.

## Dodawanie
- **Głosem:** „OK Google, otwórz Dietomat” (druga ikona aplikacji, od razu słucha), mikrofon na widżecie albo w aplikacji.
- **Tekstem:** pole na dole ekranu, ta sama składnia.
- Rozumie gramy, dag, kg, ml, sztuki, łyżki, kromki itp., liczebniki słowne oraz „wczoraj” i „przedwczoraj”.
- Gotowy posiłek bez składników: „obiad 650 kcal, 40 g białka, 20 g tłuszczu, 60 g węglowodanów” albo formularz pod listą.
- Produkty są domyślnie surowe/suche. Ugotowane trzeba nazwać, np. „gotowany ryż”.
- Nieznanego produktu aplikacja nie zgaduje: pyta, pozwala poszukać w Open Food Facts lub przepisać etykietę i zapamiętuje odpowiedź.

## Cel kaloryczny
Domyślny (menu, działa od dnia ustawienia) lub tylko na wybrany dzień (dotknij podsumowania). Podsumowanie pokazuje pasek
zjedzone/cel i udział białka, tłuszczu i węglowodanów w kaloriach (4/9/4 kcal na gram).

## Kod
- `core/` – parser wypowiedzi, dopasowanie odmienionych nazw, przeliczenia (czysty Kotlin, testy w `CoreTest`)
- `assets/products.csv` – wbudowana baza produktów na 100 g; większość z USDA FoodData Central (numer źródła w ostatniej kolumnie), reszta to wartości typowe
- `Store` – SQLite na telefonie; nie ma kont ani serwera

Gemini nie może zapisywać bezpośrednio do aplikacji, bo wymaga to AppFunctions (Android 16+ i developer preview Google).

## Budowanie
```
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew testDebugUnitTest installDebug
```
