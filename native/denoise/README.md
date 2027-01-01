# Usuwanie szumu DeepFilterNet3

`app/src/main/jniLibs/arm64-v8a/libmpvg_denoise.so` powstaje z tego folderu. Jedna biblioteka ma dwa wejścia:

- **LADSPA** (`src/ladspa.rs`): wtyczki `dfn3_mono` i `dfn3_stereo` dla filtra `ladspa` w mpv. Kontrolka `c0` to limit
  tłumienia w dB (0-24), `c1` = 1 oszczędza muzykę (`src/music.rs`: tłumi ją najwyżej o 3 dB). Działa
  tylko przy 48 kHz, opóźnienie (0,54 s, w tym 0,5 s zapasu) zgłasza przez port `latency`, a filtr je wyrównuje.
  Model liczy się w osobnym wątku (`src/worker.rs`), bo mpv filtruje dźwięk w tym samym wątku, który podaje obraz:
  liczony tam gubił klatki.
  To brzmienie „Klasyczne”.
- Wtyczki `dialogue_mono`, `dialogue_middle` i `dialogue_stereo` (`src/dialogue.rs`), brzmienie „Nowe”. Model oddziela
  głos, a reszta jest ściszana o wybraną liczbę dB. `dialogue_middle` liczy model tylko na środku (L+R)/2, co zajmuje ok.
  1/3 mniej procesora. Kontrolki: `c0` szum (dB), `c1` oszczędzanie muzyki, `c2` wszystko poza głosem (dB), `c3` boki (dB),
  `c4` wyrównanie głośności (0-1), tylko samego głosu. Tło jest ściszane w pełni, gdy ktoś mówi, a poza tym w 30%. Opóźnienie 1,14 s, też wyrównywane.
- **Tryb Auto** (`src/auto.rs`): kontrolka `c5` w tych samych wtyczkach. 0 = wyłączony, 1-3 = siła; wtedy `c0`-`c4` nic nie znaczą.
  Co 0,25 s porównuje oddzielony głos z resztą i sam dobiera: tłumienie szumu (3-12 dB, przy nagraniu całym szeptem najwyżej 6), buczenie
  sieci 50/60 Hz, za piskliwy i za cienki głos oraz głośność szeptu i krzyku wobec zwykłej głośności mówiącego. Dobrego nagrania prawie nie rusza.
  Żeby dźwięk nie falował, głośność stoi w miejscu przy zwykłej mowie (`Steady`), a tło zmienia się najwyżej o 0,7 dB na sekundę.
  `DialogueScout.kt` wyjmuje z bufora mpv (`dump-cache`) 4 s z każdych 12 s filmu do 84 s naprzód i podaje je do `scanAuto`.
  Bez tego (brak bufora, nieobsługiwany kodek) liczy się to, co już zagrało.
  Ocena nagrania przetrwa przewinięcie, `DenoiseNative.onNewRecording` ją zeruje. Pomiary na stderr: `--features trace`.
- **JNI** (`src/jni.rs`): `DenoiseNative.kt`, czyli wczytanie modelu przed filmem i test szybkości.

Obie strony korzystają z tego samego wczytanego modelu, więc nowy filtr (np. po przewinięciu) powstaje od razu.
**Ochrona przed zacinaniem** (`src/guard.rs`): gdy model zajmuje ponad 80% dostępnego czasu, odpoczywa od 5 do 60 s, a dźwięk
leci bez zmian. Po zwolnieniu filmu wraca od razu. Prędkość podaje `DenoiseNative.onSpeed`. Testy: `rustc --test --edition 2021 -o /tmp/guard src/guard.rs && /tmp/guard`.
Gdy model zawiedzie, wtyczka przepuszcza dźwięk bez zmian.

- **Model:** DeepFilterNet3 z repozytorium Rikorose/DeepFilterNet (commit w `Cargo.toml`), wbudowany w bibliotekę.
  Nie używać wersji „low latency”: przy limicie tłumienia daje echo.
- **Budowanie:** `ANDROID_NDK=/ścieżka/android-ndk-r29 native/denoise/build.sh` (Rust z celem `aarch64-linux-android`).
  Potrzebny jest `Cargo.lock` z repozytorium, nowsze wersje bibliotek się nie kompilują.
- **Wymaga** filtra `ladspa`, czyli `libavfilter.so` z `buildscripts/libavfilter`.
- **Licencja:** DeepFilterNet na MIT lub Apache 2.0.
