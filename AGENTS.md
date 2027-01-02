# MpvG – zasady aplikacji

Fork REX Player, repo laszko14/MpvG. Tu są zasady dotyczące aplikacji i repo, a w `CLAUDE.md` mapa kodu i polecenia. Zasady współpracy z Łukaszem (język, zgody, próby, modele, porządek) są w instrukcjach projektu w Claude.

## Przeznaczenie
- Aplikacja służy tylko do odtwarzania linków do strumieni wideo z 1DM (Android) i BrowserG, wyłącznie na telefonie Łukasza. YouTube nie jest używany.
- Nie udostępniamy APK innym (licencja GPLv3 libmpv/FFmpeg wymagałaby wtedy dołączenia źródeł i licencji).

## Funkcje
- Zachowaj: odtwarzanie strumieni z 1DM i BrowserG, mpv.conf, Ambient, filtry audio, skrypty, gesty.
- Wyłączone na razie (bez usuwania kodu): yt-dlp, Jellyfin, SMB, FTP, WebDAV, Web Share, Shorts, skanowanie biblioteki, aktualizator REX Playera. Kod usuwamy dopiero po osobnej zgodzie Łukasza.
- Każdy nowy tekst w aplikacji po angielsku (`res/values`) i po polsku (`res/values-pl`).

## Jedna gałąź
- Najnowszy kod jest zawsze na `master`. Stąd zaczyna się każda zmiana, tu trafia każdy commit i stąd idzie każdy build.
- Na początku pracy i tuż przed pushem: `git fetch origin master`. Gdy ktoś dołożył commit, przenieś swoje zmiany na `origin/master` i sprawdź je ponownie.
- Zatwierdzony commit wypychaj prosto na master: `git push origin HEAD:master`. Bez `--force`, bez osobnych gałęzi na GitHubie i bez pull requestów, chyba że Łukasz o nie poprosi. Dotyczy to także wątków, które dostały własną gałąź `claude/...`.
- `rex-player` to kopia oryginalnego REX Playera, tylko do podglądu.

## Build i wersje
- APK buduje tylko GitHub Actions (`build.yml`, uruchamiany ręcznie z `ref=master`, wtedy korzysta z pamięci podręcznej).
- Wersje: v0.1, v0.2 itd., rosnący versionCode, stały podpis, applicationId `io.github.laszko14.mpvg`.

## Bezpieczeństwo
- Repo jest publiczne: żadnych haseł, linków do filmów, ciasteczek, adresów z sieci domowej ani prywatnych danych w kodzie, commitach i opisach.
- Klucz podpisu i hasła nigdy w repo, logach ani rozmowach. Hasła są w sekretach GitHub i wpisuje je sam Łukasz. Klucz powstaje na jego komputerze, a kopia zapasowa leży poza repo (bez niej nie da się aktualizować aplikacji).
- Dodawaj do commita pliki z nazwy, nie `git add -A`.
- Nie loguj wartości nagłówków HTTP (Cookie, Authorization), najwyżej nazwy.
- `PlayerActivity` jest exported i nie sprawdza nadawcy: każde nowe extra waliduj.
