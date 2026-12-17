# My Diet

Prywatny dziennik posiłków na Androida (8.0+). Mówisz „200 g ryżu i 150 g piersi z kurczaka”, a aplikacja
zapisuje to na dany dzień i liczy kcal, białko, tłuszcz i węglowodany.

## Dodawanie
- **Głosem:** „OK Google, otwórz Dyktuj posiłek” (druga ikona aplikacji, od razu słucha), mikrofon na widżecie albo w aplikacji.
- **Tekstem:** pole na dole ekranu, ta sama składnia.
- Rozumie gramy, dag, kg, ml, sztuki, łyżki, kromki itp., liczebniki słowne oraz „wczoraj” i „przedwczoraj”.
- Produkty są domyślnie surowe/suche. Ugotowane trzeba nazwać, np. „gotowany ryż”.
- Nieznanego produktu aplikacja nie zgaduje: pyta, pozwala poszukać w Open Food Facts lub przepisać etykietę i zapamiętuje odpowiedź.

## Kod
- `core/` – parser wypowiedzi, dopasowanie odmienionych nazw, przeliczenia (czysty Kotlin, testy w `CoreTest`)
- `assets/products.csv` – wbudowana baza produktów, wartości typowe na 100 g
- `Store` – SQLite na telefonie; nie ma kont ani serwera

Gemini nie może zapisywać bezpośrednio do aplikacji, bo wymaga to AppFunctions (Android 16+ i developer preview Google).

## Budowanie
```
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew testDebugUnitTest installDebug
```
