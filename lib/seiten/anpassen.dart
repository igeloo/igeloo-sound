import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';

import '../daten.dart';
import '../ui.dart';

/// Öffnet eine Liste, jede Auswahl gilt sofort.
void auswahl<W>(BuildContext context, String titel, Map<W, String> optionen, W? wert, ValueChanged<W> onChanged) {
  zeigeSheet<void>(
    context,
    voll: false,
    (c) => ConstrainedBox(
      constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(c).height * 0.8),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          SheetKopf(titel: titel, abbrechen: false),
          Flexible(
            child: SingleChildScrollView(
              padding: EdgeInsets.only(top: 4, bottom: MediaQuery.paddingOf(c).bottom),
              child: Gruppe(
                einzug: 16,
                kinder: [
                  for (final o in optionen.entries)
                    Semantics(
                      selected: o.key == wert,
                      child: Zeile(
                        titel: o.value,
                        hinten: o.key == wert ? Icon(CupertinoIcons.checkmark_alt, size: 22, color: F.of(c).akzent) : null,
                        onTap: () {
                          onChanged(o.key);
                          Navigator.of(c).pop();
                        },
                      ),
                    ),
                ],
              ),
            ),
          ),
        ],
      ),
    ),
  );
}

/// Schieberegler. Gesendet wird erst beim Loslassen.
class Regler extends StatefulWidget {
  final String titel;
  final String? untertitel;
  final int wert, von, bis, schritt;
  final String Function(int) text;
  final ValueChanged<int>? onChanged;
  const Regler({
    super.key,
    required this.titel,
    required this.wert,
    required this.onChanged,
    this.untertitel,
    this.von = 0,
    this.bis = 100,
    this.schritt = 5,
    this.text = prozent,
  });

  static String prozent(int w) => '$w %';

  @override
  State<Regler> createState() => _ReglerState();
}

class _ReglerState extends State<Regler> {
  double? _zieht;

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final w = widget;
    final an = w.onChanged != null;
    final jetzt = _zieht?.round() ?? w.wert;
    return Opacity(
      opacity: an ? 1 : 0.45,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 11, 16, 6),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(child: Text(w.titel, style: T.body.copyWith(color: f.label))),
                const SizedBox(width: 8),
                Text(w.text(jetzt), style: T.body.copyWith(color: f.label2)),
              ],
            ),
            if (w.untertitel != null) Text(w.untertitel!, style: T.subhead.copyWith(color: f.label2)),
            Semantics(
              label: w.titel,
              child: SizedBox(
                width: double.infinity,
                child: CupertinoSlider(
                  value: (_zieht ?? w.wert.toDouble()).clamp(w.von.toDouble(), w.bis.toDouble()),
                  min: w.von.toDouble(),
                  max: w.bis.toDouble(),
                  divisions: (w.bis - w.von) ~/ w.schritt,
                  activeColor: f.akzent,
                  onChanged: an ? (v) => setState(() => _zieht = v) : null,
                  onChangeEnd: (v) {
                    w.onChanged?.call(v.round());
                    setState(() => _zieht = null);
                  },
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Zeile mit dem gewählten Wert. Tippen öffnet die Auswahl.
class _Wahl<W> extends StatelessWidget {
  final IconData icon;
  final Color farbe;
  final String titel;
  final Map<W, String> optionen;
  final W? wert;
  final ValueChanged<W> onChanged;
  const _Wahl(this.icon, this.farbe, this.titel, this.optionen, this.wert, this.onChanged);

  @override
  Widget build(BuildContext context) => Zeile(
        fuehrend: SymbolKachel(icon, farbe),
        titel: titel,
        untertitel: optionen[wert] ?? 'Noch nicht bekannt',
        pfeil: true,
        onTap: () => auswahl<W>(context, titel, optionen, wert, onChanged),
      );
}

/// Alles, was sich an den Kopfhörern und am Verhalten der App einstellen lässt.
class AnpassenSeite extends StatelessWidget {
  const AnpassenSeite({super.key});

  @override
  Widget build(BuildContext context) {
    final s = SoundScope.of(context);
    final f = F.of(context);
    final voll = s.verbindung == Verbindung.voll;
    bool kann(String name) => voll && s.kann(name);

    Widget schalter(IconData icon, Color farbe, String titel, String text, String name) => Schalter(
          icon: icon,
          farbe: farbe,
          titel: titel,
          untertitel: text,
          wert: s.wert(name) == 1,
          onChanged: (v) => s.setzeWert(name, v ? 1 : 0),
        );
    Widget einstellung(IconData icon, Color farbe, String titel, String text, String name) => Schalter(
          icon: icon,
          farbe: farbe,
          titel: titel,
          untertitel: text,
          wert: s.an(name),
          onChanged: (v) => s.setzen(name, v),
        );
    Widget wahl(IconData icon, Color farbe, String titel, Map<int, String> optionen, String name) =>
        _Wahl<int>(icon, farbe, titel, optionen, s.wert(name), (v) => s.setzeWert(name, v));

    final gruppen = <(String, String?, List<Widget>)>[
      (
        'Geräusche',
        null,
        [
          if (kann('CYCLE'))
            Zeile(
              fuehrend: const SymbolKachel(CupertinoIcons.arrow_2_circlepath, kBlau),
              titel: 'Gedrückt halten',
              untertitel: 'Wechselt zwischen ${_aufzaehlen([for (final m in Modus.values) if (s.imWechsel(m)) m.name2])}',
              pfeil: true,
              onTap: () => zeigeSheet<void>(context, voll: false, (_) => const _WechselSheet()),
            ),
          if (kann('ALLOW_OFF'))
            schalter(CupertinoIcons.power, kGrau, '„Aus“ erlauben', 'Zeigt „Aus“ als eigenen Modus', 'ALLOW_OFF'),
          if (kann('ONE_BUD'))
            schalter(CupertinoIcons.ear, kIndigo, 'ANC mit einem Hörer', 'Dämpft auch, wenn du nur einen trägst', 'ONE_BUD'),
          if (voll && s.paar && s.modi.contains(Modus.transparenz))
            einstellung(CupertinoIcons.arrow_right_arrow_left, kGruen, 'Transparenz mit einem Hörer',
                'Schaltet um, wenn du einen herausnimmst, und danach zurück', 'einerTransparent'),
          if (kann('STRENGTH'))
            Regler(
              titel: 'Dämpfung bei Adaptiv',
              untertitel: s.modus == Modus.adaptiv ? 'Mehr heißt: Du hörst weniger von außen' : 'Nur im Modus Adaptiv einstellbar',
              wert: s.wert('STRENGTH') ?? 50,
              onChanged: s.modus == Modus.adaptiv ? (v) => s.setzeWert('STRENGTH', v) : null,
            ),
        ]
      ),
      (
        'Ton',
        null,
        [
          if (voll && s.equalizer != null)
            Zeile(
              fuehrend: const SymbolKachel(CupertinoIcons.slider_horizontal_3, kOrange),
              titel: 'Equalizer',
              untertitel: s.equalizer!.name,
              pfeil: true,
              onTap: () => zeigeSheet<void>(context, voll: false, (_) => const _EqualizerSheet()),
            ),
          if (kann('PERSONAL_VOLUME'))
            schalter(CupertinoIcons.volume_up, kRot, 'Lautstärke anpassen', 'Regelt die Lautstärke passend zur Umgebung', 'PERSONAL_VOLUME'),
          if (kann('CHIME'))
            Regler(
              titel: 'Signaltöne',
              untertitel: 'Lautstärke der Töne aus den Kopfhörern',
              wert: s.wert('CHIME') ?? 80,
              von: 15,
              onChanged: (v) => s.setzeWert('CHIME', v),
            ),
        ]
      ),
      (
        'Gespräche',
        null,
        [
          if (kann('CONVERSATION')) ...[
            schalter(CupertinoIcons.chat_bubble_2_fill, kGruen, 'Gesprächserkennung', 'Merkt, wenn du zu sprechen beginnst', 'CONVERSATION'),
            _Wahl<String>(CupertinoIcons.volume_down, kIndigo, 'Wenn du sprichst',
                const {'leiser': 'Musik leiser machen', 'pause': 'Musik pausieren', 'nichts': 'Nichts ändern'}, s.text('sprechen'), (v) => s.setzen('sprechen', v)),
            if (s.text('sprechen') == 'leiser')
              Regler(titel: 'Leiser um', wert: s.zahl('leiserUm'), von: 10, schritt: 10, onChanged: (v) => s.setzen('leiserUm', v)),
          ],
        ]
      ),
      (
        'Bedienung',
        null,
        [
          if (kann('STEM'))
            Zeile(
              fuehrend: const SymbolKachel(CupertinoIcons.hand_draw_fill, kBlau),
              titel: 'Tasten belegen',
              untertitel: s.tastenBelegt == 0 ? 'Alles wie ab Werk' : '${s.tastenBelegt} geändert',
              pfeil: true,
              onTap: () => oeffne(context, const TastenSeite()),
            ),
          if (kann('PRESS_SPEED'))
            wahl(CupertinoIcons.timer, kOrange, 'Tempo beim Mehrfachdrücken', const {0: 'Standard', 1: 'Langsamer', 2: 'Am langsamsten'}, 'PRESS_SPEED'),
          if (kann('HOLD'))
            wahl(CupertinoIcons.hourglass, kTeal, 'Dauer beim Halten', const {0: 'Standard', 1: 'Kürzer', 2: 'Am kürzesten'}, 'HOLD'),
          if (kann('CALLS'))
            wahl(CupertinoIcons.phone_fill, kGruen, 'Im Anruf',
                const {3: 'Einmal drücken: stumm, zweimal: auflegen', 2: 'Einmal drücken: auflegen, zweimal: stumm'}, 'CALLS'),
          if (kann('SWIPE'))
            schalter(CupertinoIcons.arrow_up_down, kIndigo, 'Lautstärke wischen', 'Am Stiel nach oben oder unten streichen', 'SWIPE'),
          if (kann('SWIPE_LENGTH') && s.wert('SWIPE') != 0)
            wahl(CupertinoIcons.pause_circle, kGrau, 'Pause zwischen dem Wischen', const {0: 'Standard', 1: 'Länger', 2: 'Am längsten'}, 'SWIPE_LENGTH'),
          if (kann('MIC'))
            wahl(CupertinoIcons.mic_fill, kRot, 'Mikrofon', const {0: 'Automatisch', 2: 'Immer links', 1: 'Immer rechts'}, 'MIC'),
          if (voll && s.kannGesten)
            Schalter(
              icon: CupertinoIcons.person_crop_circle_badge_checkmark,
              farbe: kCyan,
              titel: 'Kopfgesten',
              untertitel: 'Nicken nimmt Anrufe an, Kopfschütteln lehnt ab',
              wert: s.an('gesten') && s.telefon,
              onChanged: (v) => _gesten(context, s, v),
            ),
        ]
      ),
      (
        'Automatik',
        s.verbindenGesperrt && s.an('autoVerbinden')
            ? 'Dein Handy lässt das automatische Verbinden durch Apps nicht zu. Tippe dann in den Bluetooth-Einstellungen auf deine Kopfhörer.'
            : null,
        [
          einstellung(CupertinoIcons.pause_fill, kOrange, 'Automatische Pause', 'Wenn du einen Hörer herausnimmst', 'autoPause'),
          if (s.an('autoPause'))
            einstellung(CupertinoIcons.play_fill, kGruen, 'Automatisch weiterspielen', 'Wenn du ihn wieder einsetzt', 'autoPlay'),
          einstellung(CupertinoIcons.music_note, kRot, 'Beim Einsetzen starten', 'Spielt los, auch wenn vorher nichts lief', 'beimEinsetzen'),
          if (s.paar)
            einstellung(CupertinoIcons.ear, kTeal, 'Ein-Hörer-Modus', 'Ein Hörer reicht. Pause erst, wenn beide draußen sind', 'einHoerer'),
          if (kann('EAR_DETECTION'))
            schalter(CupertinoIcons.eye_fill, kBlau, 'Ohrerkennung', 'Ohne sie gibt es keine automatische Pause', 'EAR_DETECTION'),
          if (kann('SLEEP'))
            schalter(CupertinoIcons.moon_fill, kIndigo, 'Schlaferkennung', 'Pausiert die Musik, wenn du einschläfst', 'SLEEP'),
          einstellung(CupertinoIcons.bluetooth, kBlau, 'Automatisch verbinden', 'Hilft nach, wenn dein Handy es nicht selbst tut', 'autoVerbinden'),
          if (s.an('autoVerbinden'))
            _Wahl<String>(CupertinoIcons.link, kGrau, 'Verbinden, sobald',
                const {'gesehen': 'sie in der Nähe sind', 'case': 'das Case offen ist', 'ohr': 'du sie trägst'}, s.text('verbindenWenn'), (v) => s.setzen('verbindenWenn', v)),
        ]
      ),
      (
        'Akku',
        s.gesundheit == null ? null : 'Deine Kopfhörer erreichen noch etwa ${s.gesundheit} % der angegebenen Laufzeit.',
        [
          einstellung(CupertinoIcons.clock_fill, kBlau, 'Laufzeit schätzen', 'Lernt, wie lange dein Akku wirklich hält', 'laufzeit'),
          if (s.an('laufzeit'))
            Zeile(
              fuehrend: const SymbolKachel(CupertinoIcons.arrow_counterclockwise, kGrau),
              titel: 'Gelerntes zurücksetzen',
              onTap: () async {
                final ja = await frage(context,
                    titel: 'Gelerntes zurücksetzen?',
                    text: 'Die Schätzung beginnt wieder mit den Angaben des Herstellers.',
                    bestaetigen: 'Zurücksetzen',
                    destruktiv: true);
                if (!ja) return;
                await s.ruf<void>('laufzeitVergessen');
                if (context.mounted) hinweis(context, 'Zurückgesetzt');
              },
            ),
          if (kann('CHARGE_LIMIT'))
            schalter(CupertinoIcons.battery_75_percent, kGruen, 'Laden schonen', 'Stoppt bei etwa 80 % und lädt erst kurz vor der Nutzung voll', 'CHARGE_LIMIT'),
          einstellung(CupertinoIcons.bell_fill, kRot, 'Melden, wenn geladen', 'Schickt dir eine Mitteilung', 'geladen'),
          if (s.an('geladen')) ...[
            Regler(titel: 'Melden ab', wert: s.zahl('geladenAb'), von: 50, schritt: 10, onChanged: (v) => s.setzen('geladenAb', v)),
            if (s.paar)
              _Wahl<String>(CupertinoIcons.checkmark_circle_fill, kGrau, 'Melden für',
                  const {'alles': 'Hörer und Case', 'hoerer': 'Nur die Hörer', 'case': 'Nur das Case'}, s.text('geladenWas'), (v) => s.setzen('geladenWas', v)),
          ],
          if (s.paar) ...[
            einstellung(CupertinoIcons.battery_25_percent, kOrange, 'Ans Case erinnern', 'Wenn du die Hörer in ein fast leeres Case legst', 'caseLeer'),
            if (s.an('caseLeer'))
              Regler(titel: 'Erinnern ab', wert: s.zahl('caseAb'), von: 10, bis: 50, schritt: 10, onChanged: (v) => s.setzen('caseAb', v)),
          ],
        ]
      ),
      (
        'Verbundene Geräte',
        'Diese Geräte sind gerade mit deinen Kopfhörern verbunden, dein Handy eingeschlossen.',
        [
          if (voll)
            for (final (i, adresse) in s.verbundene.indexed)
              Zeile(
                fuehrend: const SymbolKachel(CupertinoIcons.device_phone_portrait, kGrau),
                titel: 'Gerät ${i + 1}',
                untertitel: adresse == s.tonquelle ? '$adresse, spielt gerade' : adresse,
              ),
        ]
      ),
      (
        'Details',
        s.firmwareNeu == null ? null : 'Neue Software liegt bereit: ${s.firmwareNeu}. Die Kopfhörer installieren sie beim Laden von selbst.',
        [
          if (s.modell != null) Zeile(titel: 'Modell', untertitel: s.modell),
          if (voll && s.kopfhoererName != null)
            Zeile(
              titel: 'Name in den Kopfhörern',
              untertitel: s.kopfhoererName,
              hinten: Icon(CupertinoIcons.pencil, size: 20, color: f.akzent),
              onTap: () => zeigeSheet<void>(context, voll: false, (_) => _NameSheet(s.kopfhoererName!)),
            ),
          if (s.empfang != null && s.verbindung != Verbindung.keine)
            Zeile(titel: 'Empfang', untertitel: const ['Sehr schwach', 'Schwach', 'Gut', 'Sehr gut'][s.empfang!]),
          if (s.firmware != null) Zeile(titel: 'Software der Kopfhörer', untertitel: s.firmware),
          for (final (titel, schluessel) in const [
            ('Seriennummer', 'seriennummer'),
            ('Seriennummer links', 'seriennummerLinks'),
            ('Seriennummer rechts', 'seriennummerRechts'),
          ])
            if (s.angabe(schluessel) != null) Zeile(titel: titel, untertitel: s.angabe(schluessel)),
        ]
      ),
    ];

    final hinweisOben = !voll
        ? 'Sind deine Kopfhörer verbunden, erscheinen hier noch mehr Einstellungen.'
        : s.imOhr == 0
            ? 'Setz die Kopfhörer ein. Erst dann übernehmen sie deine Änderungen.'
            : null;
    return Unterseite(
      titel: 'Anpassen',
      slivers: [
        if (hinweisOben != null)
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(kRand, 4, kRand, 24),
              child: Karte(
                padding: const EdgeInsets.all(16),
                child: Row(
                  children: [
                    Icon(CupertinoIcons.info_circle_fill, color: f.akzent, size: 22),
                    const SizedBox(width: 12),
                    Expanded(child: Text(hinweisOben, style: T.subhead.copyWith(color: f.label))),
                  ],
                ),
              ),
            ),
          ),
        for (final (titel, fuss, kinder) in gruppen)
          if (kinder.isNotEmpty)
            SliverToBoxAdapter(child: Gruppe(titel: titel, fusszeile: fuss, einzug: titel == 'Details' ? 16 : 57, kinder: kinder)),
      ],
    );
  }

  static Future<void> _gesten(BuildContext context, Sound s, bool an) async {
    if (an && !s.telefon) {
      final antwort = await s.ruf<String>('telefonRechte');
      if (antwort != 'ja') {
        if (!context.mounted) return;
        if (antwort == 'gesperrt') {
          hinweis(context, 'Erlaube in den App-Infos unter „Berechtigungen“ den Zugriff auf „Telefon“.',
              aktion: 'Öffnen', onAktion: () => s.ruf<bool>('oeffnen', 'app'));
        } else {
          hinweis(context, 'Ohne Zugriff auf „Telefon“ kann die App keine Anrufe annehmen.');
        }
        return;
      }
    }
    await s.setzen('gesten', an);
  }
}

String _aufzaehlen(List<String> l) => l.length < 2 ? l.join() : '${l.sublist(0, l.length - 1).join(', ')} und ${l.last}';

/// Zwischen welchen Modi das Gedrückthalten wechselt. Mindestens zwei.
class _WechselSheet extends StatelessWidget {
  const _WechselSheet();

  @override
  Widget build(BuildContext context) {
    final s = SoundScope.of(context);
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        const SheetKopf(titel: 'Gedrückt halten', abbrechen: false),
        Padding(
          padding: EdgeInsets.only(top: 4, bottom: MediaQuery.paddingOf(context).bottom),
          child: Gruppe(
            einzug: 16,
            fusszeile: 'Hältst du den Hörer gedrückt, wechselt er zwischen diesen Modi. Wähle mindestens zwei. '
                'Die Kachel „Geräusche“ in den Schnelleinstellungen nutzt dieselbe Auswahl.',
            kinder: [
              for (final m in s.modi)
                Semantics(
                  checked: s.imWechsel(m),
                  child: Zeile(
                    titel: m.name2,
                    hinten: s.imWechsel(m) ? Icon(CupertinoIcons.checkmark_alt, size: 22, color: F.of(context).akzent) : null,
                    onTap: () {
                      final maske = s.wechsel ^ m.bit;
                      if (Modus.values.where((x) => maske & x.bit != 0).length < 2) {
                        hinweis(context, 'Mindestens zwei Modi müssen bleiben.');
                      } else {
                        s.setzeWert('CYCLE', maske);
                      }
                    },
                  ),
                ),
            ],
          ),
        ),
      ],
    );
  }
}

class _EqualizerSheet extends StatelessWidget {
  const _EqualizerSheet();

  @override
  Widget build(BuildContext context) {
    final s = SoundScope.of(context);
    final e = s.equalizer;
    if (e == null) return const SizedBox(height: 120);
    String text(int w) => w == 50 ? 'Neutral' : '${w > 50 ? '+' : '−'}${(w - 50).abs()}';
    void setze(Equalizer neu) => s.ruf<void>('equalizer', [neu.an, neu.tiefen, neu.mitten, neu.hoehen]);
    return SingleChildScrollView(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const SheetKopf(titel: 'Equalizer', abbrechen: false),
          const SizedBox(height: 4),
          Gruppe(
            fusszeile: 'Ausgeschaltet klingen die Kopfhörer wie ab Werk.',
            einzug: 16,
            kinder: [
              Schalter(
                icon: CupertinoIcons.slider_horizontal_3,
                farbe: kOrange,
                titel: 'Eigener Klang',
                wert: e.an,
                onChanged: (v) => setze(Equalizer(v, e.tiefen, e.mitten, e.hoehen)),
              ),
              Regler(titel: 'Tiefen', wert: e.tiefen, text: text, onChanged: e.an ? (v) => setze(Equalizer(true, v, e.mitten, e.hoehen)) : null),
              Regler(titel: 'Mitten', wert: e.mitten, text: text, onChanged: e.an ? (v) => setze(Equalizer(true, e.tiefen, v, e.hoehen)) : null),
              Regler(titel: 'Höhen', wert: e.hoehen, text: text, onChanged: e.an ? (v) => setze(Equalizer(true, e.tiefen, e.mitten, v)) : null),
            ],
          ),
          Padding(
            padding: EdgeInsets.fromLTRB(kRand, 0, kRand, 24 + MediaQuery.paddingOf(context).bottom),
            child: Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final v in Equalizer.vorlagen.entries)
                  Knopf(v.key, stil: e.name == v.key ? KnopfStil.gefuellt : KnopfStil.grau, onTap: () => setze(v.value)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _NameSheet extends StatefulWidget {
  final String name;
  const _NameSheet(this.name);

  @override
  State<_NameSheet> createState() => _NameSheetState();
}

class _NameSheetState extends State<_NameSheet> {
  late final _name = TextEditingController(text: widget.name);

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  Future<void> _sichern() async {
    final nav = Navigator.of(context), w = wurzel(context);
    if (_name.text.trim().isEmpty) return hinweis(context, 'Gib einen Namen ein.');
    final ok = await SoundScope.of(context).ruf<bool>('kopfhoererName', _name.text);
    nav.pop();
    if (w.mounted) hinweis(w, ok == true ? 'Name gespeichert' : 'Das hat nicht geklappt. Sind die Kopfhörer verbunden?');
  }

  @override
  Widget build(BuildContext context) => Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          SheetKopf(titel: 'Name', aktion: 'Sichern', onAktion: _sichern),
          Padding(
            padding: const EdgeInsets.fromLTRB(kRand, 8, kRand, 6),
            child: Feld(controller: _name, platzhalter: 'Name', icon: CupertinoIcons.pencil, onSubmitted: (_) => _sichern()),
          ),
          Padding(
            padding: EdgeInsets.fromLTRB(kRand + 16, 0, kRand + 16, 28 + MediaQuery.paddingOf(context).bottom),
            child: Text(
              'Dieser Name wird in den Kopfhörern gespeichert. Andere Geräte sehen ihn auch. In den Bluetooth-Einstellungen deines Handys bleibt manchmal der alte stehen.',
              style: T.footnote.copyWith(color: F.of(context).label2),
            ),
          ),
        ],
      );
}

class TastenSeite extends StatelessWidget {
  const TastenSeite({super.key});

  static const aktionen = {
    'standard': 'Standard',
    'pause': 'Pause / Wiedergabe',
    'weiter': 'Nächster Titel',
    'zurueck': 'Voriger Titel',
    'lauter': 'Lauter',
    'leiser': 'Leiser',
    'stumm': 'Ton aus / an',
    'stopp': 'Stopp',
    'vorspulen': 'Vorspulen',
    'zurueckspulen': 'Zurückspulen',
    'modus': 'Geräuschmodus wechseln',
    'transparenz': 'Transparenz an / aus',
    'assistent': 'Sprachassistent',
    'nichts': 'Keine Aktion',
  };
  static const _arten = ['Einmal drücken', 'Zweimal drücken', 'Dreimal drücken', 'Gedrückt halten'];
  static const _symbole = [CupertinoIcons.circle_fill, CupertinoIcons.circle_grid_hex_fill, CupertinoIcons.ellipsis, CupertinoIcons.hand_point_right_fill];

  @override
  Widget build(BuildContext context) {
    final s = SoundScope.of(context);
    return Unterseite(
      titel: 'Tasten',
      slivers: [
        for (final (titel, seite) in const [('Links', 'L'), ('Rechts', 'R')])
          SliverToBoxAdapter(
            child: Gruppe(
              titel: titel,
              fusszeile: seite == 'L' ? null : '„Standard“ macht, was die Kopfhörer ab Werk tun.',
              kinder: [
                for (var i = 0; i < 4; i++)
                  _Wahl<String>(_symbole[i], seite == 'L' ? kBlau : kIndigo, _arten[i], aktionen, s.text('taste$seite$i'),
                      (v) => s.setzen('taste$seite$i', v)),
              ],
            ),
          ),
        if (s.tastenBelegt > 0)
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: kRand),
              child: Knopf('Alle auf Standard', stil: KnopfStil.grau, gross: true, onTap: () {
                final alt = {for (final t in Sound.tasten) t: s.text(t)};
                for (final t in Sound.tasten) {
                  s.setzen(t, 'standard');
                }
                hinweis(context, 'Tasten zurückgesetzt', aktion: 'Rückgängig', onAktion: () => alt.forEach(s.setzen));
              }),
            ),
          ),
      ],
    );
  }
}
