# MewDroid Duo – inoffizieller Mewgenics-Port für Android, mit optionalem zweitem Bildschirm

Ein Fork von zwaetschges `mewgenics-android`, von dem der Port selbst stammt (das ursprüngliche Repository ist nicht mehr
auf GitHub). Neu sind der zweite Bildschirm ([`docs/second-screen.md`](docs/second-screen.md)) in sieben Sprachen, das Startmenü
und stabile 30 fps im eigenen Zug: Auf einem AYN Thor mit dem niedrigsten CPU-Profil fiel Version 0.3.7 dort auf 8 fps.

> **Ein Bildschirm reicht.** Läuft auf jedem normalen Android-Handy, Tablet oder Handheld mit einem Bildschirm. Der zweite
> Bildschirm ist nur ein Extra für Geräte, die einen haben: Ohne ihn spielt sich alles wie im ursprünglichen Port, es fehlt
> nichts und es muss nichts eingestellt werden.

<img src="docs/images/duo-play.webp" alt="Ein Kampf auf dem AYN Thor: Karte unten wählen, oben zielen" width="540">

[Video, 29 Sekunden](https://github.com/espi0207/mewdroid-duo/releases/download/v0.4.0/mewdroid-duo.mp4)

Die PC-Version von **Mewgenics** als native Android-App (arm64) auf einer eigenen kleinen
Win64-Laufzeit mit SDL3 und OpenGL ES – kein Emulator, kein Wine, kein Box64.

Neu dabei, wenn du möchtest:
- **Deine Erfolge auf deinem Steam-Konto:** Du bestätigst einen Code in der Steam-App und tippst dein Passwort nie ein.
  Nur für ein Konto, das das Spiel hat. Zum Spielen brauchst du es nicht: Ohne Konto reicht der Ordner des Spiels.
- **Mods direkt im Startmenü:** eine Bibliothek mit dem, was auf [GameBanana](https://gamebanana.com) veröffentlicht ist, mit dem
  Namen der Autoren; Mods aus einer ZIP-Datei; ausschalten oder entfernen. Bevor du mit anderen Mods spielst, werden deine
  Spielstände kopiert. Von [Nexus Mods](https://www.nexusmods.com/games/mewgenics/mods) lädst du den Mod als ZIP herunter und
  öffnest ihn mit MewDroid Duo. Mods sind für das PC-Spiel gemacht: Solche, die nur seine Daten ändern, können hier laufen;
  solche, die ein Windows-Programm (`.dll` oder `.exe`) brauchen, nicht.
- **Frühere Spielstände** im Startmenü: zurück zu jeder der Kopien, die das Spiel beim Spielen anlegt.

Zwei Modi werden unterstützt:
- **Clean-Room Lazy JIT (`--lazy`, Standard / empfohlen, die APK in den Releases):** Ein kleiner Übersetzer in Rust
  (`iced-x86` + **Cranelift**) macht aus **deiner eigenen** `Mewgenics.exe` auf dem Gerät ARM64-Code. Das ganze Spiel
  wird einmal vor dem ersten Start übersetzt, mit Fortschrittsbalken, und in `user/jit_cache/` behalten. Die APK (6 MB)
  enthält **keinen Spielcode und keine Spieldaten**.
- **Experten-AOT (Statische Rekompilierung):** Übersetzt `Mewgenics.exe` vorab mit `pcrecomp` nach
  C und kompiliert lokal mit dem Android-NDK (für Build `1.1.21239`).

**Hier werden keinerlei Spieldateien verteilt.** Du stellst `Mewgenics.exe` und `resources.gpak` aus
**deiner eigenen** Steam-Kopie auf dem Gerät bereit. Mewgenics ist © Glaiel Games / Edmund
McMillen und Tyler Glaiel; dieses Projekt steht in keiner Verbindung zu ihnen.

*English version: [README.md](README.md)*

Der Lazy-JIT-Modus unterstützt auch die **Butch-Jobs-Beta 1.2.21765** (Steam-Build 27561992). Verwende die EXE
und das Ressourcenpaket aus derselben Installation. Der [zweite Bildschirm](docs/second-screen.md) erkennt diese Beta.
Andere Versionen starten auch, ohne den zweiten Bildschirm.

Weitere Screenshots: [README.md](README.md#screenshots).

## Stand

Spielbar. Auf Geräten geprüft: Start, Menüs, Spielstände, Kampf-Tutorial, Karten-Ereignisse,
Inventar, Bosskampf, das Haus (Zucht, Tag beenden / Nacht / nächster Tag, Kätzchen), Abenteuer mit
Klassen-Halsbändern und Ausrüstung, Pausieren/Fortsetzen, „Speichern und Beenden“. Details und
Belege: [`port/RECOMP_STATUS.md`](port/RECOMP_STATUS.md).

| Gerät | GPU | Ergebnis |
|---|---|---|
| AYN Thor (Android 13, zwei Bildschirme) | Adreno 740 | 30 fps (Limit), auch mit dem niedrigsten CPU-Profil |
| Galaxy S24 Ultra (Android 17) | Adreno 750 | 60 fps (Limit) im Kampf, mit wenigen kurzen Einbrüchen (mindestens 54); Größe *Standard* und *Glatte Kanten*; getestet mit MewDroid Duo 0.8.0 |
| Galaxy Tab S8 Ultra (Android 16) | Adreno 730 | 60–120 fps, laut Original-Port |
| Galaxy Z Fold8 (Android 17) | Adreno 840 | 120 fps, laut Original-Port |

Voraussetzungen: arm64, Android 10+, OpenGL ES 3.1, etwa 6 GB freier Speicher für die Spieldaten.
8 GB Arbeitsspeicher empfohlen: Das Spiel braucht mit dem eingebauten Sparprofil rund 3,5 GB. Mit 6 GB läuft es auf
manchen Handys, auf anderen beendet Android es womöglich beim Laden.

## Bauen

### Option A: Clean-Room Lazy JIT APK (empfohlen, ~3 Minuten, keine EXE beim Bauen nötig)

Alternativ direkt die fertige Clean-Room-APK aus den [GitHub Releases](../../releases) laden – sie
enthält null Spielcode und nutzt deine Steam-`Mewgenics.exe` direkt auf dem Gerät.

```sh
git clone <dieses Repository> mewgenics-android && cd mewgenics-android
docker build -t mewgenics-build docker/                     # Rust + NDK + Android SDK
docker run --rm -v "$PWD":/w mewgenics-build tools/build.sh --lazy
```

Baut `jit/` und `panelkit/` (`libmewjit.a`), linkt `libmain.so` (null gelifteter Code) und schreibt
`out/MewDroid-Duo-<Version>.apk`.

### Option B: Experten-AOT-Rekompilierung (benötigt Steam-Build `1.1.21239`)

Du brauchst genau den Steam-Build für den AOT-Lift: `Mewgenics.exe` **1.1.21239**, SHA-256
`4127cd6a792ae528bca6f65a8873dd61789591937d87656c2b586a5e30eb77ea`, Docker und rund 20 GB Platz.

```sh
docker run --rm -v "$PWD":/w -v "/pfad/zu/steamapps/common/Mewgenics":/game:ro \
  mewgenics-build tools/build.sh /game/Mewgenics.exe
```

`tools/build.sh` holt die fest versionierten Fremdquellen (`tools/fetch_deps.sh`), katalogisiert und
übersetzt die EXE nach C (`gen/`, rund 56.000 Funktionen), kompiliert alles für arm64 (beim ersten
Mal 30–60 Minuten) und schreibt `out/MewDroid-Duo-AOT-<Version>.apk`. Mit eigenem Schlüssel
signieren: `MEW_KEYSTORE`, `MEW_KEYSTORE_PASSWORD`, `MEW_KEY_ALIAS`, `MEW_KEY_PASSWORD` setzen
(mit `-e` an `docker run` übergeben).

## Installieren und spielen

1. Die APK aus den [Releases](../../releases) installieren oder die eigene: `adb install -r out/MewDroid-Duo-<Version>.apk`.
   Sie hat eine eigene App-ID und lässt den ursprünglichen Port und seine Daten unberührt.
2. `Mewgenics.exe` und `resources.gpak` (5,1 GB) aus deinem Steam-Ordner aufs Gerät bringen –
   entweder im Launcher über „Spieldaten importieren“ (Mewgenics-Ordner wählen) oder beide Dateien
   nach `Android/data/io.github.espi0207.mewdroidduo/files/game/` oder `Android/obb/io.github.espi0207.mewdroidduo/` kopieren.
3. „MewDroid Duo“ starten, „Spielen“ tippen. Beim ersten Mal bereitet die App das Spiel aus deiner Kopie vor
   (Fortschrittsbalken) und baut dann die Textur-Atlanten (rund 30 s).

Bedienung: Tippen = Klicken (auf einem Kampffeld wird sofort gehandelt; mit **Zweimal tippen zum Handeln** unter
*Steuerung* zeigt das erste Tippen nur, was passieren würde, und ein zweites schnelles auf dasselbe Feld führt es
aus), mit einem Finger ziehen = Ziehen (Katzen ins Haus, Gegenstände), Zwei-Finger-Tipp = Rechtsklick,
Drei-Finger-Tipp = Mittelklick (Taktikansicht), Android-Zurück = Escape (Pausenmenü). **Im Haus mit zwei Fingern
zoomen**: das ganze Haus oder ein Zimmer, auch beim Aufstellen der Möbel. Eine kompakte, verschiebbare & einklappbare **R / M**-Leiste
(im Launcher standardmäßig aktiv) macht Rechtsklick (`R` tippen = einmalig, `R` gedrückt halten =
dauerhaft) und Mittelklick / Taktikansicht (`M` tippen) bequem mit einem Daumen nutzbar.

Das Startmenü hat für jede Sache eine Zeile: **Spielstände**, **Mods**, **Bild und Leistung**, **Steuerung**, **Zweiter Bildschirm**
(nur wenn es einen gibt), **Steam**, **App** und **Hilfe**. Es spricht die Sprache, die du unter *App* für das Spiel wählst (seine
Texte gibt es auf Englisch, Spanisch und Deutsch). Unter *Bild und Leistung* stehen die Bildratengrenze, 30, 45 oder 60, auf
schnelleren Displays auch 90 (empfohlen sind 30), die Bildgröße (720, 854, 960, 1280 oder 1920 px Breite oder alle Pixel des
Displays) und zwei leichtere Modi für langsamere Geräte. Mit **Spiel direkt öffnen** unter *App* wird das Menü übersprungen; langes
Drücken auf das Symbol und dann **Optionen** bringt es zurück. Wenn du unter **Bilddetails** nichts
anderes wählst, wird in `settings.txt` ein Sparprofil erzwungen (`texture_scale_big 0.5`, `curve_resolution 2.5`, kleinerer
Sound-Cache, kein MSAA), weil manche Hersteller Vordergrund-Apps über rund 4 GB anonymem Speicher beenden. *Glatte Kanten*
schaltet MSAA ein; *Wie auf dem PC* nimmt die Werte des PCs und braucht 1,2 GB mehr.

**Deine Spielstände vom PC.** Es sind die Dateien `steamcampaign01.sav` bis `03.sav` in
`%APPDATA%\Glaiel Games\Mewgenics\<eine Zahl>\saves` (mit Proton in `steamapps/compatdata/686060/pfx`). Bring eine davon aufs
Gerät und wähle **Spielstände**, **PC-Spielstand importieren**; dort lassen sie sich auch exportieren. Wenn du eine von Hand
in den Ordner der App kopierst und das Spiel sie nicht sieht, findet das Startmenü sie und bietet an, sie an ihren Platz zu
legen. Das Spiel liest sie aus
`Android/data/io.github.espi0207.mewdroidduo/files/user/pref/Glaiel Games/Mewgenics/76561197960265729/saves/`; diese Zahl ist
hier immer dieselbe, nicht die deines Kontos.

Die App nutzt das Internet nur für die Mod-Bibliothek, solange sie offen ist, und für dein Steam-Konto, falls du dich anmeldest.
Der Schlüssel, den Steam ihr gibt, wird mit dem Keystore deines Geräts verschlüsselt, landet in keiner Sicherung und geht nur an Steam.

Läuft das Spiel auf deinem Gerät langsam, schalte **Leistungsbericht** unter **Hilfe** ein, spiele die langsame
Stelle ein, zwei Minuten, tippe dann auf **Protokoll exportieren** und hänge die Datei an ein Issue an. Er ist normalerweise aus
und bremst das Spiel ein wenig, solange er an ist.

## Wie es funktioniert

- **Ausführung (Lazy JIT oder AOT):**
  - *Lazy JIT (`jit/`, `runtime/src/w64_jit.c`):* Clean-Room-Rust-Crate mit `iced-x86` und
    `cranelift-codegen` kompiliert x86-64-Funktionen direkt aus dem gemappten PE-Abbild bei Bedarf
    in nativen ARM64-Maschinencode (mit 1.024-Instruktionen-Chunking für riesige Funktionen,
    Win64-`.pdata`-C++-EH-Unterstützung und ASLR-sicherem On-Device-Cache in `user/jit_cache/`).
  - *Experten-AOT-Lift:* `generate64` von [pcrecomp](https://github.com/sp00nznet/pcrecomp) (fest
    versioniert, plus [`tools/patches/pcrecomp-mewgenics.patch`](tools/patches/pcrecomp-mewgenics.patch))
    übersetzt jede Funktion nach C; `tools/directcalls.py` und `tools/shadowcpu.py` machen daraus
    direkte Aufrufe und halten die Register für die Geschwindigkeit in lokalen Variablen.
- **Laufzeit** (`runtime/src`): PE-Lader an der bevorzugten Basisadresse, TEB/PEB/TLS, der Teil von
  kernel32, den CRT und Spiel nutzen, Win32-GUI-Stubs, Steam-API-Stubs (auf Android gibt es kein
  Steam; wer sich anmeldet, bekommt die Erfolge über `android/native/steam/` auf sein Konto), Win64-Varargs-printf, Host-Ersatz für die heißesten Bibliotheksroutinen (miniz, stb_dxt).
- **SDL**: Das Spiel bindet SDL 3.2.12 statisch *mit dynapi* ein; die Laufzeit beantwortet
  `SDL_DYNAPI_entry` und füllt die Sprungtabelle mit Thunks auf das echte SDL3 unter Android.
- **OpenGL → GLES**: 3.293 generierte GL-Thunks (Khronos `gl.xml`); GLSL-150-Shader werden zur
  Laufzeit mit glslang + SPIRV-Cross nach ESSL 3.10 übersetzt; DXT-Texturen werden nach RGBA8
  dekodiert; Unterschiede bei Blit, Caps und Formaten behandelt `gl_es.c`.
- **Android-App** (`android/`): Launcher (Datenimport, Optionen) und eine SDL-Activity; die
  Touch→Maus-Zuordnung mit Rechtsklick und Ziehen steckt in `runtime/src/sdl_bridge.c`.

## Entwicklung

Ein Linux-Debug-Host (Xvfb + Mesa, Desktop-GL oder GLES) führt dieselbe Laufzeit und denselben
übersetzten Code aus: `tools/build_host_deps.sh`, `tools/build_stale.sh`, `tools/hostlink.sh`,
dann `GAME_DIR=/pfad/zu/Mewgenics tools/hostrun.sh <name> <sekunden>`. Debug-Schalter (`W64_*`-
Umgebungsvariablen: Tracing, GL-Fehlerprüfung, Profiler, Skript-Eingaben, Frame-Capture) und der
Ablauf auf Geräten stehen in [`AGENTS.md`](AGENTS.md).

## Lizenz

Ab 0.5.2 ist MewDroid Duo freie Software unter der [GNU GPL, Version 3 oder später](LICENSE). Eigene Versionen sind erlaubt: Quellcode
unter derselben Lizenz veröffentlichen, die Namensnennung behalten und einen eigenen Namen, ein eigenes Symbol und eine eigene
App-ID verwenden. Der ursprüngliche Port von zwaetschge und alles bis 0.5.1 bleiben unter der [MIT-Lizenz](LICENSE-MIT.txt). Katzen vom zweiten Bildschirm
aus umziehen, die Filter nach Mutation und Zimmer und die Kürzel auf dem Steuerkreuz kommen aus
[MewDroid DS](https://github.com/MaximilianoCortes/mewdroid-DS), Maximiliano Cortés' Version dieser App, unter derselben Lizenz.
Einzelheiten: [`NOTICE.md`](NOTICE.md).

**Die Mods von espi0207 stehen nicht unter der GPL.** Ab 0.8.0 gilt für die Klassen Hacker, Grandmaster, Chef, Handyman und Pyromaniac:
© 2026 espi0207, alle Rechte vorbehalten. Spielen und in Videos zeigen ist frei. Wer sie weitergeben, ändern oder Teile davon verwenden
will, braucht vorher eine schriftliche Erlaubnis (Anfrage als Issue) und muss immer den Autor nennen. Eine eigene Version der App muss
sie weglassen. [Die ganze Lizenz (auf Englisch)](android/app/src/main/assets/own/LICENSE-MODS.md).

Fremdkomponenten und ihre Lizenzen: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). Das Spiel, sein Code und seine
Daten sind davon nicht erfasst und gehören ihren Eigentümern.
