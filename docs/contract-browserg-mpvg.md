CONTRACT_VERSION: 1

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
| `position` | Int, milisekundy | nie wysyła | pozycja startu; 0 oznacza brak. Long i Double nie zadziałają. |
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

## Zasady
- Nagłówki z intentu przechodzą na kolejne elementy playlisty tylko w obrębie tego samego hosta.
- Wartości nagłówków nie są logowane, tylko nazwy.
- Zmiana nazwy, typu lub znaczenia pola: podbij CONTRACT_VERSION, zaktualizuj ten plik i uzgodnij zmianę w BrowserG.
