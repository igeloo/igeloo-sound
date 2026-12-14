import 'dart:convert';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:intl/intl.dart';
import 'package:share_plus/share_plus.dart';

import '../daten.dart';
import '../marke.dart';
import '../ui.dart';
import 'anpassen.dart';
import 'datenschutz.dart';

class EinstellungenSeite extends StatelessWidget {
  const EinstellungenSeite({super.key});

  @override
  Widget build(BuildContext context) {
    final s = SoundScope.of(context);
    final f = F.of(context);
    final popup = s.an('popup') || s.an('popupVerbunden');
    final popupFehlt = popup && !s.ueberlagern;
    return Unterseite(
      titel: 'Einstellungen',
      slivers: [
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(kRand, 4, kRand, 28),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Padding(
                  padding: const EdgeInsets.only(left: 16, bottom: 7),
                  child: Text('Design', style: T.footnote.copyWith(color: f.label2)),
                ),
                Segmente<String>(
                  optionen: const {'hell': 'Hell', 'dunkel': 'Dunkel', 'auto': 'Automatisch'},
                  wert: s.design,
                  onChanged: (v) => s.setzen('design', v),
                ),
                Padding(
                  padding: const EdgeInsets.fromLTRB(16, 7, 16, 0),
                  child: Text('„Automatisch“ richtet sich nach deinem Handy.', style: T.footnote.copyWith(color: f.label2)),
                ),
              ],
            ),
          ),
        ),
        SliverToBoxAdapter(
          child: Gruppe(
            kinder: [
              Zeile(
                fuehrend: const SymbolKachel(CupertinoIcons.headphones, kIndigo),
                titel: 'Kopfhörer anpassen',
                untertitel: 'Tasten, Ton, Pause, Akku und mehr',
                pfeil: true,
                onTap: () => oeffne(context, const AnpassenSeite()),
              ),
            ],
          ),
        ),
        SliverToBoxAdapter(
          child: Gruppe(
            titel: 'Popup',
            fusszeile: popupFehlt
                ? 'Die App darf noch nicht über anderen Apps erscheinen. Tippe auf „Einblenden erlauben“ und schalte Igeloo Sound ein. '
                    'Ist der Schalter grau? Dann öffne die App-Info, tippe oben rechts auf die drei Punkte und auf „Eingeschränkte Einstellungen zulassen“.'
                : 'Der Akkustand erscheint kurz unten auf dem Bildschirm.',
            kinder: [
              Schalter(
                icon: CupertinoIcons.rectangle_dock,
                farbe: kBlau,
                titel: 'Beim Öffnen des Case',
                wert: s.an('popup'),
                onChanged: (v) => s.setzen('popup', v),
              ),
              Schalter(
                icon: CupertinoIcons.bluetooth,
                farbe: kIndigo,
                titel: 'Beim Verbinden',
                wert: s.an('popupVerbunden'),
                onChanged: (v) => s.setzen('popupVerbunden', v),
              ),
              if (popupFehlt) ...[
                Zeile(
                  fuehrend: const SymbolKachel(CupertinoIcons.checkmark_shield_fill, kGruen),
                  titel: 'Einblenden erlauben',
                  pfeil: true,
                  onTap: () => s.ruf<bool>('oeffnen', 'ueberlagern'),
                ),
                Zeile(
                  fuehrend: const SymbolKachel(CupertinoIcons.info, kGrau),
                  titel: 'App-Info öffnen',
                  pfeil: true,
                  onTap: () => s.ruf<bool>('oeffnen', 'app'),
                ),
              ] else if (popup)
                Zeile(
                  fuehrend: const SymbolKachel(CupertinoIcons.eye_fill, kTeal),
                  titel: 'Popup ausprobieren',
                  onTap: () => Sound.handy ? s.ruf<void>('popupZeigen') : hinweis(context, 'Das geht nur in der App auf dem Handy.'),
                ),
            ],
          ),
        ),
        SliverToBoxAdapter(
          child: Gruppe(
            titel: 'Hintergrund',
            fusszeile: s.akkuFrei
                ? 'Dein Handy beendet die App nicht von selbst.'
                : 'Dein Handy kann die App zum Stromsparen beenden. Suche in der Liste Igeloo Sound und schalte die Optimierung dafür aus.',
            kinder: [
              Zeile(
                fuehrend: const SymbolKachel(CupertinoIcons.battery_full, kGruen),
                titel: 'Akku-Optimierung',
                wert: s.akkuFrei ? 'Aus' : 'Ein',
                pfeil: true,
                onTap: () => s.ruf<bool>('oeffnen', 'akku'),
              ),
            ],
          ),
        ),
        SliverToBoxAdapter(
          child: Gruppe(
            titel: 'Daten',
            fusszeile: 'Die Sicherung enthält deine Einstellungen und die Namen deiner Geräte. Alles bleibt auf deinem Handy, bis du sie selbst teilst.',
            kinder: [
              Zeile(
                fuehrend: const SymbolKachel(CupertinoIcons.cloud_upload_fill, kBlau),
                titel: 'Sicherung erstellen',
                onTap: () => _sichern(context),
              ),
              Zeile(
                fuehrend: const SymbolKachel(CupertinoIcons.cloud_download_fill, kCyan),
                titel: 'Sicherung wiederherstellen',
                onTap: () => _wiederherstellen(context),
              ),
            ],
          ),
        ),
        SliverToBoxAdapter(
          child: Gruppe(
            titel: 'Info',
            fusszeile: 'Unabhängiges Projekt ohne Verbindung zu Apple. Nutzt Code aus CAPod und LibrePods und steht unter der Lizenz GPL 3.0. Schrift: Inter (OFL).',
            kinder: [
              Zeile(titel: 'Kopfhörer', untertitel: s.modell ?? 'Noch nicht erkannt'),
              Zeile(titel: 'Datenschutz', pfeil: true, onTap: () => oeffne(context, const DatenschutzSeite())),
              Zeile(titel: 'Quellcode', untertitel: 'Öffnet GitHub im Browser', pfeil: true, onTap: () => _link(context, quellcodeLink, 'Die Seite ließ sich nicht öffnen.')),
            ],
          ),
        ),
        if (feedbackMail.isNotEmpty || spendenLink.isNotEmpty)
          SliverToBoxAdapter(
            child: Gruppe(
              titel: 'Support',
              fusszeile: spendenLink.isEmpty ? null : 'Spenden sind freiwillig. Alle Funktionen bleiben kostenlos.',
              kinder: [
                if (feedbackMail.isNotEmpty)
                  Zeile(
                    fuehrend: const SymbolKachel(CupertinoIcons.envelope_fill, kBlau),
                    titel: 'Feedback senden',
                    untertitel: 'Fehler gefunden oder eine Idee? Schreib mir',
                    pfeil: true,
                    onTap: () => _link(context, _feedback(s), 'Keine Mail-App gefunden. Schreib an $feedbackMail'),
                  ),
                if (spendenLink.isNotEmpty)
                  Zeile(
                    fuehrend: const SymbolKachel(CupertinoIcons.heart_fill, kRot),
                    titel: 'Projekt unterstützen',
                    untertitel: 'Öffnet die Spendenseite im Browser',
                    pfeil: true,
                    onTap: () => _link(context, spendenLink, 'Die Seite ließ sich nicht öffnen.'),
                  ),
              ],
            ),
          ),
        const SliverToBoxAdapter(child: MarkenFuss(zusatz: 'Version $appVersion')),
      ],
    );
  }

  static Future<void> _link(BuildContext context, String link, String fehler) async {
    final ok = await SoundScope.of(context).ruf<bool>('link', link);
    if (ok != true && context.mounted) hinweis(context, fehler);
  }

  /// Fertige Mail. Was darin steht, sieht man vor dem Senden und kann es löschen.
  static String _feedback(Sound s) {
    final text = '\n\n\n---\nApp: $appVersion\nHandy: ${s.angabe('handy') ?? '-'}\nKopfhörer: ${s.modell ?? '-'}${s.firmware == null ? '' : ', Software ${s.firmware}'}';
    return 'mailto:$feedbackMail?subject=${Uri.encodeComponent('Feedback zu $appName')}&body=${Uri.encodeComponent(text)}';
  }

  static bool _teilt = false; // Schutz vor Doppeltipp

  static Future<void> _sichern(BuildContext context) async {
    if (_teilt) return;
    _teilt = true;
    try {
      final text = await SoundScope.of(context).ruf<String>('sicherung');
      if (text == null) {
        if (context.mounted) hinweis(context, 'Die Sicherung hat nicht geklappt. Versuch es noch einmal.');
        return;
      }
      final name = 'igeloo_sound_sicherung_${DateFormat('yyyy-MM-dd').format(DateTime.now())}.json';
      await SharePlus.instance.share(ShareParams(
        files: [XFile.fromData(Uint8List.fromList(utf8.encode(text)), name: name, mimeType: 'application/json')],
        fileNameOverrides: [name],
        subject: appName,
      ));
    } finally {
      _teilt = false;
    }
  }

  static Future<void> _wiederherstellen(BuildContext context) async {
    final s = SoundScope.of(context);
    final ja = await frage(context,
        titel: 'Sicherung wiederherstellen?',
        text: 'Deine Einstellungen und Gerätenamen werden durch die Sicherung ersetzt.',
        bestaetigen: 'Wiederherstellen',
        destruktiv: true);
    if (!ja) return;
    final datei = await FilePicker.pickFile();
    if (datei == null) return;
    var ok = false;
    try {
      ok = await s.ruf<bool>('einspielen', utf8.decode(await datei.readAsBytes())) == true;
    } catch (_) {
      // Kein Text, also keine Sicherung
    }
    if (!context.mounted) return;
    if (ok) {
      hinweis(context, 'Sicherung wiederhergestellt', aktion: 'Rückgängig', onAktion: () => s.ruf<void>('rueckgaengig'));
    } else {
      frage(context, titel: 'Datei nicht lesbar', text: 'Wähle eine Sicherungsdatei (.json) dieser App.', bestaetigen: 'OK');
    }
  }
}
