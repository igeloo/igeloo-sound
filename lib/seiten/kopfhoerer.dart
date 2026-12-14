import 'dart:async';
import 'dart:math' show pi;

import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../daten.dart';
import '../ui.dart';
import '../verbinden.dart';
import 'anpassen.dart';
import 'einstellungen.dart';

class KopfhoererSeite extends StatelessWidget {
  const KopfhoererSeite({super.key});

  @override
  Widget build(BuildContext context) {
    final s = SoundScope.of(context);
    return Seite(
      titel: 'Kopfhörer',
      trailing: RundKnopf(CupertinoIcons.gear_alt_fill,
          hinweisText: 'Einstellungen', onTap: () => oeffne(context, const EinstellungenSeite())),
      slivers: [
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.only(top: 4),
            child: Column(
              children: [
                if (!s.bluetooth)
                  LeerZustand(
                    icon: CupertinoIcons.bluetooth,
                    titel: 'Bluetooth ist aus',
                    text: 'Schalte es ein, damit die App deine Kopfhörer findet.',
                    knopf: Knopf('Bluetooth öffnen', stil: KnopfStil.getoent, onTap: () => s.ruf<bool>('oeffnen', 'bluetooth')),
                  )
                else if (s.verbindung == Verbindung.keine && !s.akkuBekannt)
                  LeerZustand(
                    icon: CupertinoIcons.headphones,
                    titel: 'Keine Kopfhörer in der Nähe',
                    text: 'Öffne das Case neben deinem Handy. Neue Kopfhörer verbindest du hier.',
                    knopf: Knopf('Kopfhörer verbinden', stil: KnopfStil.getoent, onTap: () => verbinden(context)),
                  )
                else ...[
                  _Hauptkarte(s),
                  if (s.verbindung == Verbindung.voll && s.modi.isNotEmpty) _Geraeusche(s),
                  if (s.verbindung == Verbindung.basis) _OhneSteuerung(s),
                  Gruppe(
                    kinder: [
                      Zeile(
                        fuehrend: const SymbolKachel(CupertinoIcons.slider_horizontal_3, kBlau),
                        titel: 'Kopfhörer anpassen',
                        untertitel: 'Tasten, Ton, Pause, Akku und mehr',
                        pfeil: true,
                        onTap: () => oeffne(context, const AnpassenSeite()),
                      ),
                    ],
                  ),
                ],
              ],
            ),
          ),
        ),
      ],
    );
  }
}

/// Links und rechts nebeneinander, das Case darunter.
class _Hauptkarte extends StatelessWidget {
  final Sound s;
  const _Hauptkarte(this.s);

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(kRand, 0, kRand, 28),
      child: Karte(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 14),
        child: Column(
          children: [
            Text(s.name, textAlign: TextAlign.center, maxLines: 2, overflow: TextOverflow.ellipsis, style: T.title2.copyWith(color: f.label)),
            const SizedBox(height: 2),
            Semantics(
              liveRegion: true,
              child: Text(s.status, textAlign: TextAlign.center, style: T.subhead.copyWith(color: f.label2)),
            ),
            if (s.aktualisiert != null)
              MitAlter(s.aktualisiert!, (a) => Text('Aktualisiert: $a', textAlign: TextAlign.center, style: T.footnote.copyWith(color: f.label2))),
            const SizedBox(height: 14),
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (s.paar) ...[
                  Expanded(child: AkkuRing('Links', '${s.bild}_links', s.links, ort: s.ortLinks, mikro: s.mikroLinks == true && s.ortLinks == Ort.ohr)),
                  const SizedBox(width: 8),
                  Expanded(child: AkkuRing('Rechts', '${s.bild}_rechts', s.rechts, ort: s.ortRechts, mikro: s.mikroLinks == false && s.ortRechts == Ort.ohr)),
                ] else
                  Expanded(child: AkkuRing('Akku', s.bild == 'buegel' ? s.bild : '${s.bild}_links', s.einzeln)),
              ],
            ),
            if (s.paar) ...[
              Padding(padding: const EdgeInsets.only(top: 14, bottom: 8), child: Container(height: 0.5, color: f.trenner)),
              _CaseZeile(s.gehaeuse, s.ladungen, s.caseZustand, s.caseAktualisiert),
            ],
          ],
        ),
      ),
    );
  }
}

class _CaseZeile extends StatelessWidget {
  final Akku? akku;
  final String? ladungen, zustand;
  final DateTime? zeit;
  const _CaseZeile(this.akku, this.ladungen, this.zustand, this.zeit);

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final a = akku;
    return Semantics(
      label: a == null ? 'Case: unbekannt' : 'Case: ${a.prozent} Prozent${zustand == null ? '' : ', $zustand'}${ladungen == null ? '' : '. $ladungen'}',
      excludeSemantics: true,
      child: Row(
        children: [
          Image.asset('assets/case.png', width: 52, height: 52, color: f.label, filterQuality: FilterQuality.medium),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      flex: 7,
                      child: FittedBox(
                        fit: BoxFit.scaleDown,
                        alignment: Alignment.centerLeft,
                        child: Text.rich(
                          TextSpan(text: 'Case', children: [
                            if (zustand != null) TextSpan(text: '  $zustand', style: T.footnote.copyWith(color: f.label, fontWeight: FontWeight.w500)),
                          ]),
                          style: T.body.copyWith(color: f.label2),
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      flex: 4,
                      child: FittedBox(
                        fit: BoxFit.scaleDown,
                        alignment: Alignment.centerRight,
                        child: Row(
                          children: [
                            if (a?.laedt == true) Padding(padding: const EdgeInsets.only(right: 4), child: Icon(CupertinoIcons.bolt_fill, size: 15, color: f.gruen)),
                            Text(a?.text ?? '–', style: T.headline.copyWith(color: f.label)),
                          ],
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 7),
                ClipRRect(
                  borderRadius: BorderRadius.circular(4),
                  child: TweenAnimationBuilder<double>(
                    tween: Tween(end: (a?.prozent ?? 0) / 100),
                    duration: const Duration(milliseconds: 500),
                    curve: Curves.easeOutCubic,
                    builder: (_, anteil, _) => LinearProgressIndicator(
                      value: anteil,
                      minHeight: 8,
                      backgroundColor: f.fuell3,
                      color: _akkuFarbe(f, a),
                      borderRadius: BorderRadius.circular(4),
                    ),
                  ),
                ),
                if (a != null) ...[
                  const SizedBox(height: 6),
                  MitAlter(
                    zeit ?? DateTime.now(),
                    (alter) => Text(
                      [?ladungen, if (zeit != null) alter == 'gerade eben' ? 'aktuell' : alter].join(' · '),
                      style: T.footnote.copyWith(color: f.label2),
                    ),
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// Zählt das Alter von selbst weiter, auch wenn nichts Neues kommt.
class MitAlter extends StatefulWidget {
  final DateTime zeit;
  final Widget Function(String alter) bauen;
  const MitAlter(this.zeit, this.bauen, {super.key});

  @override
  State<MitAlter> createState() => _MitAlterState();
}

class _MitAlterState extends State<MitAlter> {
  Timer? _uhr;

  @override
  void initState() {
    super.initState();
    _uhr = Timer.periodic(const Duration(seconds: 10), (_) => setState(() {}));
  }

  @override
  void dispose() {
    _uhr?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.bauen(alter(widget.zeit));
}

/// Rot ab 20 %, dazu immer die Zahl.
Color _akkuFarbe(F f, Akku? a) => a != null && a.prozent <= 20 && !a.laedt ? f.rot : f.gruen;

/// Bild des Hörers im Akkuring, darunter Stand, Restzeit und wo er steckt.
class AkkuRing extends StatelessWidget {
  final String titel, bild;
  final Akku? akku;
  final Ort? ort;
  final bool mikro;
  const AkkuRing(this.titel, this.bild, this.akku, {super.key, this.ort, this.mikro = false});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final a = akku;
    final marken = [
      if (ort == Ort.ohr) 'Im Ohr',
      if (ort == Ort.gehaeuse) a?.laedt == true ? 'Lädt im Case' : 'Im Case',
      if (mikro) 'Mikrofon',
    ];
    return Semantics(
      label: [
        a == null ? '$titel: unbekannt' : '$titel: ${a.prozent} Prozent${a.laedt ? ', lädt' : ''}',
        ?a?.dauer,
        ...marken,
      ].join(', '),
      excludeSemantics: true,
      child: Column(
        children: [
          TweenAnimationBuilder<double>(
            tween: Tween(end: (a?.prozent ?? 0) / 100),
            duration: const Duration(milliseconds: 500),
            curve: Curves.easeOutCubic,
            builder: (_, anteil, kind) => CustomPaint(
              painter: _Ring(anteil, _akkuFarbe(f, a), f.fuell3),
              child: SizedBox(width: 106, height: 106, child: kind),
            ),
            child: Center(child: Image.asset('assets/$bild.png', width: 66, height: 66, color: f.label, filterQuality: FilterQuality.medium)),
          ),
          const SizedBox(height: 8),
          Text(titel, style: T.subhead.copyWith(color: f.label2)),
          FittedBox(
            fit: BoxFit.scaleDown,
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (a?.laedt == true) Padding(padding: const EdgeInsets.only(right: 4), child: Icon(CupertinoIcons.bolt_fill, size: 17, color: f.gruen)),
                Text(a?.text ?? '–', style: T.title2.copyWith(color: f.label)),
                if (a?.dauer != null) Text('  ${a!.dauer}', style: T.footnote.copyWith(color: f.label2)),
              ],
            ),
          ),
          if (marken.isNotEmpty)
            Padding(
              padding: const EdgeInsets.only(top: 6),
              child: FittedBox(
                fit: BoxFit.scaleDown,
                child: Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                  decoration: ShapeDecoration(color: f.fuell3, shape: const StadiumBorder()),
                  child: Text(marken.join(' · '), style: T.footnote.copyWith(fontWeight: FontWeight.w500, color: f.label)),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

class _Ring extends CustomPainter {
  final double anteil;
  final Color farbe, grund;
  const _Ring(this.anteil, this.farbe, this.grund);

  @override
  void paint(Canvas canvas, Size size) {
    final r = (Offset.zero & size).deflate(3.5);
    final p = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 7
      ..strokeCap = StrokeCap.round
      ..color = grund;
    canvas.drawArc(r, 0, 2 * pi, false, p);
    if (anteil > 0) canvas.drawArc(r, -pi / 2, 2 * pi * anteil, false, p..color = farbe);
  }

  @override
  bool shouldRepaint(_Ring alt) => alt.anteil != anteil || alt.farbe != farbe || alt.grund != grund;
}

class _Geraeusche extends StatelessWidget {
  final Sound s;
  const _Geraeusche(this.s);

  static const _symbole = {
    Modus.aus: CupertinoIcons.power,
    Modus.transparenz: CupertinoIcons.ear,
    Modus.adaptiv: CupertinoIcons.sparkles,
    Modus.anc: CupertinoIcons.waveform,
  };

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final gewaehlt = s.modusWartet ?? s.modus;
    final fuss = s.modusAbgelehnt
        ? 'Das haben die Kopfhörer nicht übernommen. Setz beide Hörer ein und versuch es noch einmal.'
        : s.modusWartet != null && s.imOhr == 0
            ? 'Wird aktiv, sobald du die Kopfhörer trägst.'
            : gewaehlt?.erklaerung;
    final modi = s.modi;
    final stelle = gewaehlt == null ? -1 : modi.indexOf(gewaehlt);
    return Gruppe(
      titel: 'Geräusche',
      fusszeile: fuss,
      kinder: [
        Padding(
          padding: const EdgeInsets.fromLTRB(8, 8, 8, 12),
          child: LayoutBuilder(builder: (context, platz) {
            final breite = platz.maxWidth / modi.length;
            return Stack(
              children: [
                Container(height: 52, decoration: ShapeDecoration(color: f.fuell3, shape: const StadiumBorder())),
                if (stelle >= 0)
                  AnimatedPositioned(
                    duration: const Duration(milliseconds: 280),
                    curve: Curves.easeOutCubic,
                    left: breite * stelle,
                    top: 0,
                    width: breite,
                    height: 52,
                    child: AnimatedOpacity(
                      opacity: s.modusWartet == null ? 1 : 0.55,
                      duration: const Duration(milliseconds: 150),
                      child: Container(
                        margin: const EdgeInsets.all(4),
                        decoration: ShapeDecoration(
                          color: f.dunkel ? const Color(0xFF636366) : Colors.white,
                          shape: const StadiumBorder(),
                          shadows: const [BoxShadow(color: Color(0x1F000000), blurRadius: 8, offset: Offset(0, 2))],
                        ),
                      ),
                    ),
                  ),
                Row(
                  children: [
                    for (final m in modi)
                      Expanded(
                        child: Semantics(
                          label: m.name2,
                          selected: m == gewaehlt,
                          button: true,
                          inMutuallyExclusiveGroup: true,
                          excludeSemantics: true,
                          onTap: () => s.ruf<void>('modus', m.code),
                          child: GestureDetector(
                            behavior: HitTestBehavior.opaque,
                            onTap: () {
                              HapticFeedback.selectionClick();
                              s.ruf<void>('modus', m.code);
                            },
                            child: Column(
                              children: [
                                SizedBox(height: 52, child: Icon(_symbole[m], size: 24, color: m == gewaehlt ? f.label : f.label2)),
                                const SizedBox(height: 6),
                                Padding(
                                  padding: const EdgeInsets.symmetric(horizontal: 2),
                                  child: FittedBox(
                                    fit: BoxFit.scaleDown,
                                    child: Text(m.name2,
                                        style: T.caption
                                            .copyWith(fontWeight: FontWeight.w500, color: m == gewaehlt ? f.label : f.label2)),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
              ],
            );
          }),
        ),
      ],
    );
  }
}

class _OhneSteuerung extends StatelessWidget {
  final Sound s;
  const _OhneSteuerung(this.s);

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(kRand, 0, kRand, 28),
      child: Karte(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Steuerung nicht verfügbar', style: T.headline.copyWith(color: f.label)),
            const SizedBox(height: 6),
            Text(
              'Akkustand und automatische Pause funktionieren trotzdem. Zum Steuern brauchst du Android 17 oder ein Android 16 '
              'mit Bluetooth-Korrektur. Beende außerdem andere Kopfhörer-Apps, denn nur eine kann steuern.',
              style: T.subhead.copyWith(color: f.label2),
            ),
            const SizedBox(height: 14),
            Knopf('Erneut verbinden', stil: KnopfStil.getoent, onTap: () {
              s.ruf<void>('erneut');
              hinweis(context, 'Neuer Versuch. Das dauert bis zu einer Minute.');
            }),
          ],
        ),
      ),
    );
  }
}
