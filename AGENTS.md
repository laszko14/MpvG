# MpvG – zasady pracy

Projekt: MpvG (fork REX Player, repo laszko14/MpvG). Język rozmów: polski. Odpowiedzi krótkie: najpierw wynik, potem uzasadnienie i następny krok.

## Przeznaczenie
Aplikacja służy tylko do odtwarzania linków do strumieni wideo z 1DM (Android) i BrowserG, wyłącznie na telefonie Łukasza. YouTube nie jest używany. Nie udostępniamy APK innym (licencja GPLv3 libmpv/FFmpeg wymagałaby wtedy dołączenia źródeł i licencji).

## Sposób pracy
- Nie używaj agentów ani subagentów (Agent, Task, równoległe sesje). Wszystko rób bezpośrednio narzędziami.
- Oszczędzaj limit: czytaj tylko potrzebne pliki i fragmenty, nie przeszukuj całego repo bez potrzeby, nie powtarzaj poleceń, nie uruchamiaj zbędnych buildów i testów.
- Nie kosztem jakości: zrozum kod przed zmianą, po zmianie sprawdź diff, błędy naprawiaj u przyczyny.
- Nie zmieniaj niczego w GitHubie (commit, push, merge, ustawienia, workflow) bez wyraźnej zgody Łukasza.
- Repo jest publiczne: żadnych haseł, linków do filmów, ciasteczek, adresów z sieci domowej ani prywatnych danych w kodzie, commitach i opisach PR.
- O zgodę na commit, push i build oraz o inne wybory pytaj kartą z przyciskami.
- Kompilacja kontrolna przy każdej zmianie w kodzie. Pełne próby na komputerze tylko przy większych zmianach w dźwięku, obrazie i odtwarzaniu; drobiazgi (napisy, kolory, suwaki) Łukasz sprawdza na telefonie.
- Bez emulatora: na telefonie sprawdza Łukasz.
- Superpowers tylko przy błędach o nieoczywistej przyczynie (systematic-debugging), przed zgłoszeniem większej zmiany (verification-before-completion) i przy dużej nowej funkcji (brainstorming, najpierw uzgodnij projekt z Łukaszem). Przy drobiazgach i pytaniach nie używaj. Nigdy umiejętności opartych na subagentach. Zasady projektu mają pierwszeństwo. Gdy użyjesz umiejętności, napisz w jednym zdaniu której.

## Jedna gałąź
- Najnowszy kod jest zawsze na `master`. Stąd zaczyna się każda zmiana, tu trafia każdy commit i stąd idzie każdy build.
- Na początku pracy i tuż przed pushem: `git fetch origin master`. Gdy ktoś dołożył commit, przenieś swoje zmiany na `origin/master` i sprawdź je ponownie.
- Zatwierdzony commit wypychaj prosto na master: `git push origin HEAD:master`. Bez `--force`, bez osobnych gałęzi na GitHubie i bez pull requestów, chyba że Łukasz o nie poprosi. Dotyczy to także wątków, które dostały własną gałąź `claude/...`.
- Build uruchamiaj z `ref=master`, wtedy korzysta z pamięci podręcznej poprzednich buildów.
- `rex-player` to kopia oryginalnego REX Playera, tylko do podglądu.

## Funkcje
- Zachowaj: odtwarzanie strumieni z 1DM i BrowserG, mpv.conf, Ambient, filtry audio, skrypty, gesty.
- Wyłączone na razie (w konfiguracji, bez usuwania kodu): yt-dlp, Jellyfin, SMB, FTP, WebDAV, Web Share, Shorts, skanowanie biblioteki, aktualizator REX Playera. Kod usuwamy dopiero po osobnej zgodzie Łukasza.

## Build i wersje
- APK buduj tylko w GitHub Actions, po zatwierdzonej zmianie. Po uruchomieniu workflow zatrzymaj się i czekaj na informację od Łukasza, bez odpytywania statusu.
- Po każdym buildzie podaj krótką, prostą instrukcję: co doszło i gdzie są opcje.
- Wersje: v0.1, v0.2 itd., rosnący versionCode, stały podpis.
- applicationId: io.github.laszko14.mpvg.

## Podpis i sekrety
- Klucz podpisu i hasła nigdy w repozytorium, logach ani rozmowach. Hasła trafiają do sekretów GitHub, które wpisuje sam Łukasz.
- Klucz generuje się lokalnie na komputerze Łukasza, nie w chmurze.
- Kopia zapasowa pliku klucza leży poza repozytorium (utrata klucza uniemożliwia aktualizacje).
