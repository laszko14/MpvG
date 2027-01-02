@AGENTS.md

# Mapa kodu i polecenia

Mapa mówi, gdzie co jest. Nie wpisuj tu długości plików, numerów wersji ani historii, bo szybko się starzeją. Gdy zmiana przenosi, dodaje lub usuwa plik z mapy, popraw mapę w tym samym commicie.

## Projekt
- Oparty na libmpv, jeden moduł `:app`. Namespace i pakiety to nadal `app.marlboroadvance.mpvex` (inne niż applicationId). Nie zmieniaj namespace.
- Wersja aplikacji: tylko `versionCode`/`versionName` w `app/build.gradle.kts`. Wersje bibliotek: `gradle/libs.versions.toml`.
- Tylko arm64-v8a. Aplikacja nie ma testów automatycznych, małe testy ma `native/denoise/src/guard.rs`.

## Mapa (J = app/src/main/java/app/marlboroadvance/mpvex)
- Odtwarzacz, `J/ui/player/`:
  - `PlayerActivity.kt`: linki i extras z 1DM i BrowserG (`getPlayableUri`, `setIntentExtras`, `onNewIntent`), nagłówki HTTP (`setHttpHeadersFromExtras`), opcje strumienia (`applyStreamOptions`), ponawianie po błędzie (`recoverStreamAfterError`), kopiowanie `mpv.conf`, skryptów i shaderów (`sync...`), zapis pozycji, PiP, odtwarzanie w tle.
  - `PlayerViewModel.kt`: stan odtwarzacza i menedżery. `MPVView.kt`: start i opcje mpv. `PlayerObserver.kt`: zdarzenia z mpv.
  - Menedżery: `PlaybackManager.kt` (przewijanie, prędkość), `SubtitleManager.kt`, `TrackSelector.kt` (wybór ścieżek), `PlaylistManager.kt`, `AmbientModeManager.kt` (Ambient), `NightFilterManager.kt` (filtr nocny). `MediaPlaybackService.kt`: odtwarzanie w tle.
  - `proxy/StreamProxy.kt`: pobieranie strumienia kilkoma połączeniami, mpv dostaje adres `127.0.0.1`.
- Ekran odtwarzacza, `J/ui/player/controls/`:
  - `PlayerControls.kt` (całość), `PlayerControlsLandscape.kt` i `PlayerControlsPortrait.kt` (układ), `PlayerControlsShared.kt` (rysowanie guzików), `GestureHandler.kt` (gesty).
  - `PlayerSheets.kt` i `PlayerPanels.kt` otwierają okna z `components/sheets/` (menu ⋮ to `MoreSheet.kt`) i `components/panels/`.
  - `components/`: `HudOverlay.kt` (HUD w rogach), `Seekbar.kt`, `MiniProgressBar.kt` (cienki pasek z buforem), `NightDimLayer.kt` (przyciemnienie).
- Silnik Media3: `J/ui/player/engine/`: `PlaybackEngine.kt` (wybór silnika), `Media3PlayerActivity.kt` (DASH i zapas, gdy mpv nie otworzy linku), `RemoteVideoActivity.kt` (wideo grające na stronie w BrowserG).
- Własne guziki (Lua):
  - W filmie: `J/ui/player/CustomButtonManager.kt` (skrypty Lua), w `controls/`: `CustomButtonsOverlay.kt` (rysowanie), `GestureButtons.kt` (guziki z gestem), `TripleSeekButton.kt`, `QuadSpeedButton.kt`.
  - Ustawienia w `J/ui/preferences/`: `CustomButtonScreen.kt` (całość), `CustomButtonPage.kt` (jeden guzik), `CustomButtonModel.kt` (dane), `CustomButtonsEditor.kt` i `ButtonLayoutEditor.kt` (układ), `PillFields.kt` i `PillFieldsGroup.kt` (pola potrójnych i poczwórnego guzika), `SettingsFolders.kt` (foldery). Te same ustawienia otwiera w filmie `CustomButtonsPanel.kt`.
- Wyraźne dialogi, `J/ui/player/`:
  - `DialogueEnhancer.kt` buduje łańcuch filtrów, `DialogueManager.kt` pilnuje go w mpv, w `controls/components/panels/`: `DialoguePanel.kt` (okno z zakładkami) i `DialogueLevels.kt` (stopnie na guzikach plus i minus). Źródło wybiera `dialogueSource`.
  - `DialogueScout.kt` sprawdza film z wyprzedzeniem dla „Auto”. `AudioChannelsControl.kt`: mono i kanały.
  - Test podczas filmu: `DialogueTest.kt`, `DialogueTestLog.kt`, `controls/components/DialogueTestBar.kt`. Test szybkości odszumiania: `DenoiseBenchmark.kt`.
  - Wtyczka w Rust (model głosu, Auto, wyrównanie głośności): `native/denoise/`, po stronie Kotlina `DenoiseNative.kt`. Przed zmianą przeczytaj `native/denoise/README.md`. Zmiana w Rust = przebudowa `libmpvg_denoise.so`.
- Ustawienia: ekrany w `J/ui/preferences/` (lista główna: `PreferencesScreen.kt`), zapisane wartości w `J/preferences/*Preferences.kt`. Nową opcję dodaj w obu miejscach.
- Poza filmem: `J/ui/browser/` (`MainScreen.kt`, wklejanie linku: `sheets/PlayLinkSheet.kt`), dane od BrowserG: `J/utils/media/BrowserGStreamInfo.kt`.
- Flagi funkcji: `J/config/FeatureFlags.kt`. `JELLYFIN` i `WEB_SHARE` niczego nie bramkują.
- Baza Room: `J/database/MpvExDatabase.kt`, schematy w `app/schemas/`, migracje w `J/di/DatabaseModule.kt`. Zmiana schematu = podbicie wersji, nowa migracja i nowy plik schematu.
- libavfilter: `app/src/main/jniLibs/arm64-v8a/libavfilter.so` zastępuje plik z `.aar` (dochodzi filtr `ladspa`). Po zmianie `.aar` trzeba go przebudować: `buildscripts/libavfilter/README.md`.
- Pomijaj bez potrzeby: `app/libs/*.aar` oraz kod wyłączonych funkcji (`J/ui/browser/networkstreaming/`, `J/ui/browser/shorts/`, `J/utils/update/`).

## Kontrakt z BrowserG
- Opis: `docs/contract-browserg-mpvg.md`. Przeczytaj przed zmianą extras, MIME lub intent-filter odtwarzacza.
- Zmiana kontraktu = aktualizacja pliku, podbicie CONTRACT_VERSION i pytanie do Łukasza, bo wymaga zmiany w BrowserG.

## Build
- Kompilacja kontrolna Kotlina: `./gradlew :app:compileDebugKotlin`. Nie obejmuje kodu w Rust.
- Maven Central często odmawia w chmurze (błąd 429). Lustro ustawia skrypt startowy środowiska w `/root/.gradle/init.d/central-mirror.gradle`; gdy tego pliku brak, utwórz go z lustrem `https://maven-central.storage-download.googleapis.com/maven2`, poza repo.
- Sekrety w `build.yml` (tylko nazwy): `SIGNING_KEYSTORE`, `SIGNING_KEY_ALIAS`, `SIGNING_STORE_PASSWORD`, `KEY_PASSWORD`.

## Duże pliki
- Największe pliki (np. `PlayerActivity.kt`, `PlayerViewModel.kt`, `PlayerControls.kt`) czytaj fragmentami: najpierw `grep -n`, potem Read z `offset` i `limit`.

# Compact instructions
Zachowaj: listę zmienionych plików, wyniki poleceń weryfikacyjnych, otwarte błędy, decyzje Łukasza.
