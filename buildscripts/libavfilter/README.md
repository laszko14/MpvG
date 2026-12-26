# libavfilter z obsługą wtyczek LADSPA

`app/src/main/jniLibs/arm64-v8a/libavfilter.so` zastępuje tę samą bibliotekę z `app/libs/mpv-android-lib-v0.0.1.aar`.
Jedyna różnica: dochodzi filtr `ladspa`, który wczytuje wtyczki dźwięku (potrzebny do odszumiania DeepFilterNet3).
Reszta plików z `.aar` zostaje bez zmian.

- **Powrót do starej wersji:** usuń ten plik `.so`. Aplikacja znów weźmie bibliotekę z `.aar`.
- **Po zmianie `.aar`:** zbuduj bibliotekę ponownie z tego samego commita FFmpeg, z którego powstał nowy `.aar`
  (`strings libavutil.so | grep "FFmpeg version"`), i popraw `FFMPEG_COMMIT` w `build.sh`. Mieszanie wersji grozi awarią.
- **Budowanie:** `ANDROID_NDK=/ścieżka/android-ndk-r29 buildscripts/libavfilter/build.sh`
- **Licencja:** FFmpeg z `--enable-gpl --enable-version3` (GPLv3), `ladspa.h` na LGPL 2.1.
