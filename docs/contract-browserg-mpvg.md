CONTRACT_VERSION: 3

# Kontrakt BrowserG → MpvG

Strona odbiorcy sprawdzona w kodzie MpvG 0.46 (versionCode 248). Kolumna „BrowserG" pochodzi z raportu opartego na BrowserG 0.9.41 i nie była sprawdzana w kodzie BrowserG przy tworzeniu tego pliku.

## Intent
- Akcja: `android.intent.action.VIEW`, jawny komponent.
- Pakiet: `io.github.laszko14.mpvg` (także z sufiksem `.preview` lub `.debug`).
- Klasa: `app.marlboroadvance.mpvex.ui.player.PlayerActivity` (exported, singleTask).
- Dane: `setDataAndType(url, mime)`.

## Dane i extras

| Element | Typ | BrowserG | MpvG |
|---|---|---|---|
| data | Uri | adres strumienia http/https | `intent.data`, adres do odtworzenia |
| MIME | String | HLS `application/vnd.apple.mpegurl`, DASH `application/dash+xml`, inaczej `video/*` | rozpoznanie HLS/DASH (`applyStreamOptions`, `PlaybackEngineSelector`) |
| `headers` | String[] | Cookie, User-Agent, Referer i inne | pary `[nazwa, wartość, ...]`; niepełne i puste pary są pomijane. User-Agent ustawia też `user-agent` w mpv, całość trafia do `http-header-fields`. `Referer` zastępuje automatyczny. |
| `title` | String | tytuł | nazwa wyświetlana, przed `filename` |
| `filename` | String | nie wysyła | nazwa wyświetlana, gdy brak `title` |
| `position` | Int, milisekundy | miejsce filmu na stronie (od 0.9.64) | pozycja startu; 0 oznacza brak. Long i Double nie zadziałają. Od 0.54 ma pierwszeństwo przed zapamiętanym miejscem. |
| `subs`, `subs.enable` | Parcelable[] (Uri) | nie wysyła | napisy do dodania i do włączenia (silnik mpv) |
| `browserg_stream_info` | String (JSON) | metadane strumienia | patrz niżej |

## `browserg_stream_info`
Parser: `utils/media/BrowserGStreamInfo.kt`. Wszystkie pola są opcjonalne, nieznane są ignorowane, a błędny JSON traktowany jest jak brak danych. Bez cookies i nagłówków.

| Pole | Typ | Uwagi |
|---|---|---|
| `type` | String | `hls` lub `dash` ma znaczenie przy wyborze jakości |
| `resolution` | String | `SZERxWYS`, czytana jest wysokość |
| `bandwidth` | Long | większe od 0 |
| `isMaster` | Boolean | domyślnie false |
| `isLive` | Boolean | domyślnie false |
| `durationSeconds` | Double | |
| `expiresAtMillis` | Long | większe od 0 |

## Zdalny obraz (przycisk „MpvG (test)”)

Od wersji 2 kontraktu: BrowserG 0.9.59, MpvG 0.53. Prototyp, niesprawdzony na telefonie. Film odtwarza strona w BrowserG, a MpvG dostaje jej obraz i sterowanie. MpvG nie dostaje adresu, ciasteczek ani danych filmu.

Kod: BrowserG `remotevideo/` i `browser/delegates/MainRemoteVideoDelegate.kt`, MpvG `ui/player/engine/RemoteVideoActivity.kt`.

1. BrowserG otwiera jawnie `app.marlboroadvance.mpvex.ui.player.engine.RemoteVideoActivity` (pakiety `io.github.laszko14.mpvg`, `.preview`, `.debug`) z extras: `browserg_remote_package` (String, pakiet BrowserG) i `browserg_remote_token` (String, 32 znaki szesnastkowe, jednorazowy).
2. MpvG łączy się przez Media3 `MediaController` z `com.jhaiian.clint.remotevideo.RemoteVideoService` w podanym pakiecie i podaje `browserg_remote_token` w `connectionHints`. BrowserG odrzuca inny klucz, pakiet lub UID. Limit czasu po obu stronach: 10 s.
3. Pauza, przewijanie i prędkość to zwykłe polecenia odtwarzacza Media3.
4. Obraz idzie przez polecenia własne sesji:

| Polecenie | Argumenty | Działanie |
| --- | --- | --- |
| `browserg.remote.SET_SURFACE` | `surface` (Surface), `width`, `height` (Int, 1–8192) | Strona rysuje na tej powierzchni; ponownie po zmianie rozmiaru |
| `browserg.remote.CLEAR_SURFACE` | brak | Po odpowiedzi MpvG może zwolnić powierzchnię |

Koniec: MpvG się rozłącza, a BrowserG zatrzymuje film, albo BrowserG wraca na ekran i zamyka sesję, a film gra dalej na stronie.

## Most: film przez BrowserG

Od wersji 3 kontraktu: BrowserG 0.9.64. Dla HLS i zwykłych plików, których serwer nie wydaje odtwarzaczowi. Włącza go „Odtwórz przez BrowserG” w menu filmu na liście multimediów, a sam tylko wtedy, gdy serwer odmówił BrowserG listy HLS poza stroną.

Ten sam intent co przy wykrytym strumieniu, z różnicami:

- data: `http://127.0.0.1:<port>/<losowy klucz>/film.m3u8` albo `.../film.mp4`. Adres działa tylko na tym telefonie i do końca sesji.
- Bez `headers`; BrowserG dodaje je sam.
- `browserg_stream_info` bez `originalUrl`, `expiresAtMillis`, `ipBoundHint` i `status`.

Dane są przekazywane bez zmian i bez zapisywania; zmieniane są tylko adresy w listach HLS. Kluczem AES-128 z listy zajmuje się odtwarzacz. Serwer przyjmuje GET i HEAD, obsługuje Range, a jedno połączenie to jedno żądanie. Sesję kończy nowy film, przycisk w powiadomieniu albo 30 minut bez żądań; potem adres przestaje działać.

## Zasady
- Nagłówki z intentu przechodzą na kolejne elementy playlisty tylko w obrębie tego samego hosta.
- Wartości nagłówków nie są logowane, tylko nazwy.
- Zmiana nazwy, typu lub znaczenia pola: podbij CONTRACT_VERSION, zaktualizuj ten plik i uzgodnij zmianę w BrowserG.
