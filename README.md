# Igeloo Sound Connect

Android-App (ab Android 8) für AirPods und Beats: Akkustand, Geräuschmodi, automatische Pause,
Gesprächserkennung, Tastenbelegung, Equalizer, Kopfgesten, Popup, Widget und Schnelleinstellungs-Kachel.
Kein Konto, keine Werbung, kein Internetzugang.

Die volle Steuerung braucht Android 17 oder ein Android 16 mit passender Bluetooth-Korrektur.
Sonst bleiben Akkustand, Popup und automatische Pause.

- Datenschutzerklärung: `docs/index.html`
- Kontakt: igeloo.app@gmail.com

## Bauen

Du brauchst das [Flutter SDK](https://docs.flutter.dev/get-started/install) und das Android SDK.

    flutter pub get
    flutter test
    flutter build apk --release

Die Fassung für Google Play hat keinen Spendenlink:

    flutter build appbundle --release --dart-define=PLAY=true

Ohne eigenen Schlüssel wird mit dem Debug-Schlüssel deines PCs unterschrieben. Für einen eigenen Schlüssel zeigt die
Umgebungsvariable `PLAY_KEY_FILE` auf eine Datei mit `storeFile`, `storePassword` und `keyAlias`.

Im Browser läuft die App mit simulierten Kopfhörern: `flutter run -d chrome`, dann `?demo=voll` an die Adresse hängen.

## Lizenz

GPL-3.0, siehe `LICENSE`. Enthält Code und Protokollwissen aus
[CAPod](https://github.com/d4rken-org/capod) und [LibrePods](https://github.com/librepods-org/librepods), beide GPL-3.0.
Übernommene Dateien sind am Anfang gekennzeichnet. Schrift: Inter (OFL, `licenses/`).

Unabhängiges Projekt ohne Verbindung zu Apple. AirPods und Beats sind Marken der Apple Inc.