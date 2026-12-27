@AGENTS.md

# Dodatki techniczne dla Claude Code

## Projekt
- Fork REX Player/mpvEx na libmpv, jeden moduł `:app`. Namespace i pakiety to nadal `app.marlboroadvance.mpvex` (inne niż applicationId). Nie zmieniaj namespace.
- Wersja aplikacji: tylko `versionCode`/`versionName` w `app/build.gradle.kts`. Wersje bibliotek: `gradle/libs.versions.toml`.
- Tylko arm64-v8a. Brak testów (`app/src/test` nie istnieje).

## Mapa (J = app/src/main/java/app/marlboroadvance/mpvex)
- Odtwarzacz: `J/ui/player/`: `PlayerActivity.kt` (ok. 4200 linii), `PlayerViewModel.kt` (ok. 2000), `MPVView.kt`, `MediaPlaybackService.kt`, `DialogueEnhancer.kt`, `controls/PlayerControls.kt` (ok. 1500), `proxy/`.
- Silnik Media3: `J/ui/player/engine/` (`Media3PlayerActivity.kt`, wybór silnika w `PlaybackEngine.kt`).
- Przyciski Lua: `J/ui/player/CustomButtonManager.kt`, `J/ui/preferences/CustomButtonScreen.kt` (ok. 1400), `CustomButtonPage.kt`; pola potrójnych i poczwórnego guzika: `PillFields.kt`, `PillFieldsGroup.kt`; foldery ustawień: `SettingsFolders.kt`.
- Flagi funkcji: `J/config/FeatureFlags.kt`. `JELLYFIN` i `WEB_SHARE` niczego nie bramkują.
- Baza Room: `J/database/MpvExDatabase.kt` (wersja 13), schematy w `app/schemas/`, migracje w `J/di/DatabaseModule.kt`. Zmiana schematu = podbicie wersji, nowa migracja i nowy plik schematu.
- libavfilter: `app/src/main/jniLibs/arm64-v8a/libavfilter.so` zastępuje plik z `.aar` (dochodzi filtr `ladspa`). Po zmianie `.aar` trzeba go przebudować: `buildscripts/libavfilter/README.md`.
- Usuwanie szumu DeepFilterNet3: `native/denoise/` (Rust, wtyczka dla filtra `ladspa` i JNI), `J/ui/player/DenoiseNative.kt`. Brzmienie „Nowe” (głos oddzielony od tła, wyrównanie głośności): `src/dialogue.rs`; „Klasyczne”: `dialogueClassic`. Zmiana w Rust = przebudowa `libmpvg_denoise.so`: `native/denoise/README.md`.
- Test ulepszaczy dialogów podczas filmu: `J/ui/player/DialogueTest.kt` (przebieg i pomiary), `DialogueTestLog.kt` (plik w „Pobranych”, bez linku do filmu), `controls/components/DialogueTestBar.kt`.
- Teksty: każdy nowy tekst w `res/values` (EN) i `res/values-pl` (PL).
- Pomijaj bez potrzeby: `website/`, `fastlane/`, `app/libs/*.aar`.

## Kontrakt z BrowserG
- Opis: `docs/contract-browserg-mpvg.md` (CONTRACT_VERSION: 2). Przeczytaj przed zmianą extras, MIME lub intent-filter odtwarzacza.
- Zmiana kontraktu = aktualizacja pliku, podbicie CONTRACT_VERSION i pytanie do Łukasza, bo wymaga zmiany w BrowserG.

## Build
- `.github/workflows/build.yml`, uruchamiany ręcznie, buduje podpisany release.
- Sekrety (tylko nazwy): `SIGNING_KEYSTORE`, `SIGNING_KEY_ALIAS`, `SIGNING_STORE_PASSWORD`, `KEY_PASSWORD`.

## Bezpieczeństwo
- Nie loguj wartości nagłówków HTTP (Cookie, Authorization), najwyżej nazwy.
- `PlayerActivity` jest exported i nie sprawdza nadawcy: każde nowe extra waliduj.

## Oszczędzanie limitu
- Pliki powyżej 1200 linii: najpierw `grep -n`, potem Read z `offset` i `limit` (pilnuje tego hook).

# Compact instructions
Zachowaj: listę zmienionych plików, wyniki poleceń weryfikacyjnych, otwarte błędy, decyzje Łukasza.
