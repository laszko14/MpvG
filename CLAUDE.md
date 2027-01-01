@AGENTS.md

# Dodatki techniczne dla Claude Code

## Projekt
- Fork REX Player/mpvEx na libmpv, jeden moduł `:app`. Namespace i pakiety to nadal `app.marlboroadvance.mpvex` (inne niż applicationId). Nie zmieniaj namespace.
- Wersja aplikacji: tylko `versionCode`/`versionName` w `app/build.gradle.kts`. Wersje bibliotek: `gradle/libs.versions.toml`.
- Tylko arm64-v8a. Brak testów aplikacji (`app/src/test` nie istnieje), małe testy ma tylko `native/denoise/src/guard.rs`.

## Mapa (J = app/src/main/java/app/marlboroadvance/mpvex)
- Odtwarzacz, `J/ui/player/`:
  - `PlayerActivity.kt` (ok. 4200 linii): linki i extras z 1DM i BrowserG (`getPlayableUri`, `setIntentExtras`, `onNewIntent`), nagłówki HTTP (`setHttpHeadersFromExtras`), opcje strumienia (`applyStreamOptions`), ponawianie po błędzie (`recoverStreamAfterError`), kopiowanie `mpv.conf`, skryptów i shaderów (`sync...`), zapis pozycji, PiP, odtwarzanie w tle.
  - `PlayerViewModel.kt` (ok. 2000): stan odtwarzacza i menedżery. `MPVView.kt`: start i opcje mpv. `PlayerObserver.kt`: zdarzenia z mpv.
  - Menedżery: `PlaybackManager.kt` (przewijanie, prędkość), `SubtitleManager.kt`, `TrackSelector.kt` (wybór ścieżek), `PlaylistManager.kt`, `AmbientModeManager.kt` (Ambient), `NightFilterManager.kt` (filtr nocny). `MediaPlaybackService.kt`: odtwarzanie w tle.
  - `proxy/StreamProxy.kt`: pobieranie strumienia kilkoma połączeniami, mpv dostaje adres `127.0.0.1`.
- Ekran odtwarzacza, `J/ui/player/controls/`:
  - `PlayerControls.kt` (ok. 1500, całość), `PlayerControlsLandscape.kt` i `PlayerControlsPortrait.kt` (układ), `PlayerControlsShared.kt` (ok. 1500, rysowanie guzików), `GestureHandler.kt` (ok. 1300, gesty).
  - `PlayerSheets.kt` i `PlayerPanels.kt` otwierają okna z `components/sheets/` (menu ⋮ to `MoreSheet.kt`) i `components/panels/`.
  - `components/`: `HudOverlay.kt` (HUD w rogach), `Seekbar.kt`, `MiniProgressBar.kt` (cienki pasek z buforem), `NightDimLayer.kt` (przyciemnienie).
- Silnik Media3: `J/ui/player/engine/`: `PlaybackEngine.kt` (wybór silnika), `Media3PlayerActivity.kt` (DASH i zapas, gdy mpv nie otworzy linku), `RemoteVideoActivity.kt` (wideo grające na stronie w BrowserG).
- Własne guziki (Lua):
  - W filmie: `J/ui/player/CustomButtonManager.kt` (skrypty Lua), w `controls/`: `CustomButtonsOverlay.kt` (rysowanie), `GestureButtons.kt` (guziki z gestem), `TripleSeekButton.kt`, `QuadSpeedButton.kt`.
  - Ustawienia w `J/ui/preferences/`: `CustomButtonScreen.kt` (ok. 1400, całość), `CustomButtonPage.kt` (jeden guzik), `CustomButtonModel.kt` (dane), `CustomButtonsEditor.kt` i `ButtonLayoutEditor.kt` (układ), `PillFields.kt` i `PillFieldsGroup.kt` (pola potrójnych i poczwórnego guzika), `SettingsFolders.kt` (foldery). Te same ustawienia otwiera w filmie `CustomButtonsPanel.kt`.
- Wyraźne dialogi: `DialogueEnhancer.kt` buduje łańcuch filtrów, `DialogueManager.kt` pilnuje go w mpv (oba w `J/ui/player/`), `DialoguePanel.kt` to okno z kartami: „Moje”, „Scena” i „Głos” (guziki plus i minus, `DialogueLevels.kt`), „Auto” (włącznik i siła, decyduje wtyczka: `native/denoise/src/auto.rs`, film z wyprzedzeniem sprawdza `J/ui/player/DialogueScout.kt`) oraz „Obecny” (przełączniki, brzmienia Nowe i Klasyczne). Źródło „Auto”, „Moje”, „Głos” albo „Obecny” wybiera `dialogueSource`, „Scena” działa z każdym.
- Ustawienia: ekrany w `J/ui/preferences/` (lista główna: `PreferencesScreen.kt`), zapisane wartości w `J/preferences/*Preferences.kt`. Nową opcję dodaj w obu miejscach.
- Poza filmem: `J/ui/browser/` (`MainScreen.kt`, wklejanie linku: `sheets/PlayLinkSheet.kt`), dane od BrowserG: `J/utils/media/BrowserGStreamInfo.kt`.
- Flagi funkcji: `J/config/FeatureFlags.kt`. `JELLYFIN` i `WEB_SHARE` niczego nie bramkują.
- Baza Room: `J/database/MpvExDatabase.kt` (wersja 13), schematy w `app/schemas/`, migracje w `J/di/DatabaseModule.kt`. Zmiana schematu = podbicie wersji, nowa migracja i nowy plik schematu.
- libavfilter: `app/src/main/jniLibs/arm64-v8a/libavfilter.so` zastępuje plik z `.aar` (dochodzi filtr `ladspa`). Po zmianie `.aar` trzeba go przebudować: `buildscripts/libavfilter/README.md`.
- Usuwanie szumu DeepFilterNet3: `native/denoise/` (Rust, wtyczka dla filtra `ladspa` i JNI), `J/ui/player/DenoiseNative.kt`. Brzmienie „Nowe” (głos oddzielony od tła, wyrównanie głośności): `src/dialogue.rs`; „Klasyczne”: `dialogueClassic`. Zmiana w Rust = przebudowa `libmpvg_denoise.so`: `native/denoise/README.md`.
- Test ulepszaczy dialogów podczas filmu: `J/ui/player/DialogueTest.kt` (przebieg i pomiary), `DialogueTestLog.kt` (plik w „Pobranych”, bez linku do filmu), `controls/components/DialogueTestBar.kt`.
- Teksty: każdy nowy tekst w `res/values` (EN) i `res/values-pl` (PL).
- Pomijaj bez potrzeby: `website/`, `fastlane/`, `app/libs/*.aar` oraz kod wyłączonych funkcji (`J/ui/browser/networkstreaming/`, `J/ui/browser/shorts/`, `J/utils/update/`).

## Kontrakt z BrowserG
- Opis: `docs/contract-browserg-mpvg.md` (CONTRACT_VERSION: 2). Przeczytaj przed zmianą extras, MIME lub intent-filter odtwarzacza.
- Zmiana kontraktu = aktualizacja pliku, podbicie CONTRACT_VERSION i pytanie do Łukasza, bo wymaga zmiany w BrowserG.

## Build
- Kompilacja kontrolna Kotlina: `./gradlew :app:compileDebugKotlin`. Nie obejmuje kodu w Rust.
- Maven Central często odmawia w chmurze (błąd 429). Lustro ustawia skrypt startowy środowiska w `/root/.gradle/init.d/central-mirror.gradle`; gdy tego pliku brak, utwórz go z lustrem `https://maven-central.storage-download.googleapis.com/maven2`, poza repo.
- `.github/workflows/build.yml`, uruchamiany ręcznie, buduje podpisany release.
- Sekrety (tylko nazwy): `SIGNING_KEYSTORE`, `SIGNING_KEY_ALIAS`, `SIGNING_STORE_PASSWORD`, `KEY_PASSWORD`.

## Bezpieczeństwo
- Nie loguj wartości nagłówków HTTP (Cookie, Authorization), najwyżej nazwy.
- `PlayerActivity` jest exported i nie sprawdza nadawcy: każde nowe extra waliduj.

## Oszczędzanie limitu
- Pliki powyżej 1200 linii: najpierw `grep -n`, potem Read z `offset` i `limit` (pilnuje tego hook).

# Compact instructions
Zachowaj: listę zmienionych plików, wyniki poleceń weryfikacyjnych, otwarte błędy, decyzje Łukasza.
