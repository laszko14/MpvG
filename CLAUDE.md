# MpvG (mpvRex) – notatki dla Claude Code

Android video player (libmpv, Kotlin, Jetpack Compose). Fork mpvEx/mpvRex. Pakiet: `app.marlboroadvance.mpvex`, applicationId `xyz.mpv.rex`.

## Zasady pracy
- Odpowiadaj po polsku, krótko. Najpierw plan, potem zmiany; nie czytaj zbędnych plików.
- Nie używaj subagentów. Jedno zadanie = jedna sesja.
- `git push`, PR i merge tylko na wyraźne polecenie użytkownika. Rozwijaj na gałęzi `claude/bold-cannon-03yt2e`.
- Kompilację APK robi GitHub Actions (`.github/workflows/debug-apk.yml`, artefakt „mpvRex-debug-arm64-v8a-…”, 7 dni). Lokalnie tylko szybkie sprawdzenia; długie logi tnij `| tail -50`.
- Postęp zapisuj w `PROGRESS.md`. Sekrety/klucze nigdy w repo (`KeyStore.jks` jest w .gitignore).

## Struktura (`app/src/main/java/app/marlboroadvance/mpvex/`)
- `ui/` – ekrany Compose: `browser`, `player`, `preferences`, `mediainfo`, `theme`, `utils`
- `presentation/` – wspólne komponenty i ekran crash
- `domain/` – logika (anime4k, network, media, playbackstate, thumbnail…)
- `database/` – Room (dao, entities, repository, converters)
- `preferences/` – ustawienia aplikacji
- `repository/`, `di/` (Koin), `utils/`
- Warianty: `app/src/{main,debug,fdroid,playstore}`; wersje zależności w `gradle/libs.versions.toml`

## Budowanie
- Wymaga JDK 17+ i Android SDK 36 (`ANDROID_HOME=/opt/android-sdk` w środowisku chmurowym).
- Debug: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (jest też universal, x86…)
- Release jest niepodpisany bez `releaseKeyStore*` (patrz `app/build.gradle.kts`).
- Sprawdzenie konfiguracji: `./gradlew :app:help`

## Konwencje
- Kotlin „official” style, 2 spacje (`.editorconfig`), Compose + Material 3.
- Nowe teksty UI do `res/values/strings.xml`.
