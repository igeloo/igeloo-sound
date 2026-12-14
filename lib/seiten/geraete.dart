import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../daten.dart';
import '../ui.dart';
import '../verbinden.dart';

String _wann(DateTime d) {
  final jetzt = DateTime.now();
  final tage = DateTime(jetzt.year, jetzt.month, jetzt.day).difference(DateTime(d.year, d.month, d.day)).inHours / 24;
  return switch (tage.round()) {
    0 => 'Heute, ${DateFormat('HH:mm', 'de_DE').format(d)} Uhr',
    1 => 'Gestern, ${DateFormat('HH:mm', 'de_DE').format(d)} Uhr',
    _ => DateFormat('dd.MM.yyyy', 'de_DE').format(d),
  };
}

/// Alle Kopfhörer, die das Handy schon gesehen hat.
class GeraeteSeite extends StatelessWidget {
  const GeraeteSeite({super.key});

  @override
  Widget build(BuildContext context) {
    final s = SoundScope.of(context);
    final geraete = s.geraete;
    return Seite(
      titel: 'Geräte',
      slivers: [
        SliverToBoxAdapter(
          child: geraete.isEmpty
              ? LeerZustand(
                  icon: CupertinoIcons.headphones,
                  titel: 'Noch keine Geräte',
                  text: 'Sobald du Kopfhörer verbindest, erscheinen sie hier von selbst.',
                  knopf: Knopf('Kopfhörer verbinden', stil: KnopfStil.getoent, onTap: () => verbinden(context)),
                )
              : Padding(
                  padding: const EdgeInsets.only(top: 4),
                  child: Gruppe(
                    fusszeile: 'Tippe ein Gerät an, um es umzubenennen oder zu entfernen.',
                    kinder: [
                      for (final g in geraete)
                        Zeile(
                          fuehrend: SymbolKachel(g.paar ? CupertinoIcons.ear : CupertinoIcons.headphones, g.paar ? kBlau : kIndigo),
                          titel: g.name,
                          untertitel: s.id == g.id && s.verbindung.index >= Verbindung.aufbau.index ? 'Verbunden' : 'Zuletzt ${_wann(g.gesehen).replaceFirst('Heute', 'heute').replaceFirst('Gestern', 'gestern')}',
                          pfeil: true,
                          onTap: () => zeigeSheet(context, voll: false, (_) => _GeraetSheet(g)),
                        ),
                    ],
                  ),
                ),
        ),
        if (s.fremde.isNotEmpty)
          SliverToBoxAdapter(
            child: Gruppe(
              fusszeile: 'Gehören sie dir? Dann verbinde sie mit dem blauen Plus.',
              kinder: [
                Zeile(
                  fuehrend: const SymbolKachel(CupertinoIcons.antenna_radiowaves_left_right, kGrau),
                  titel: 'Fremde Kopfhörer in der Nähe',
                  wert: '${s.fremde.length}',
                  pfeil: true,
                  onTap: () => zeigeSheet<void>(context, voll: false, (_) => const _FremdeSheet()),
                ),
              ],
            ),
          ),
      ],
    );
  }
}

class _FremdeSheet extends StatelessWidget {
  const _FremdeSheet();

  @override
  Widget build(BuildContext context) {
    final fremde = SoundScope.of(context).fremde;
    return ConstrainedBox(
      constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * 0.8),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const SheetKopf(titel: 'In der Nähe', abbrechen: false),
          Flexible(
            child: SingleChildScrollView(
              padding: EdgeInsets.only(top: 4, bottom: MediaQuery.paddingOf(context).bottom),
              child: Gruppe(
                einzug: 16,
                fusszeile: fremde.isEmpty ? 'Gerade ist nichts mehr in Reichweite.' : 'Kopfhörer senden Modell und Akkustand offen. Steuern lassen sie sich nur, wenn sie mit deinem Handy gekoppelt sind.',
                kinder: [
                  for (final (modell, akku, empfang) in fremde)
                    Zeile(titel: modell, untertitel: akku, wert: const ['Weit weg', 'Weit weg', 'Nah', 'Sehr nah'][empfang]),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _GeraetSheet extends StatefulWidget {
  final Geraet g;
  const _GeraetSheet(this.g);

  @override
  State<_GeraetSheet> createState() => _GeraetSheetState();
}

class _GeraetSheetState extends State<_GeraetSheet> {
  late final _name = TextEditingController(text: widget.g.name);

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  Future<void> _sichern() async {
    final nav = Navigator.of(context);
    final s = SoundScope.of(context);
    if (_name.text.trim() != widget.g.name) await s.ruf<void>('umbenennen', {'id': widget.g.id, 'name': _name.text});
    nav.pop();
  }

  Future<void> _entfernen() async {
    final nav = Navigator.of(context), w = wurzel(context);
    final s = SoundScope.of(context);
    if (await s.ruf<bool>('vergessen', widget.g.id) != true) {
      if (mounted) hinweis(context, 'Diese Kopfhörer sind gerade in der Nähe. Schließe das Case oder trenne sie, dann kannst du sie entfernen.');
      return;
    }
    nav.pop();
    if (w.mounted) hinweis(w, '„${widget.g.name}“ entfernt', aktion: 'Rückgängig', onAktion: () => s.ruf<void>('rueckgaengig'));
  }

  @override
  Widget build(BuildContext context) {
    final g = widget.g;
    final f = F.of(context);
    Widget zeile(String titel, String wert) => Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 11),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(titel, style: T.body.copyWith(color: f.label)),
              const SizedBox(width: 16),
              Expanded(child: Text(wert, textAlign: TextAlign.end, style: T.body.copyWith(color: f.label2))),
            ],
          ),
        );
    return SingleChildScrollView(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          SheetKopf(titel: 'Gerät', aktion: 'Sichern', onAktion: _sichern),
          Padding(
            padding: const EdgeInsets.fromLTRB(kRand, 8, kRand, 6),
            child: Feld(controller: _name, platzhalter: 'Name', icon: CupertinoIcons.pencil, onSubmitted: (_) => _sichern()),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(kRand + 16, 0, kRand + 16, 20),
            child: Align(
              alignment: Alignment.centerLeft,
              child: Text('Leer lassen, um den ursprünglichen Namen zu nehmen.', style: T.footnote.copyWith(color: f.label2)),
            ),
          ),
          Gruppe(
            einzug: 16,
            kinder: [
              if (g.modell != null) zeile('Modell', g.modell!),
              if (g.akku.isNotEmpty) zeile('Akku', g.akku.replaceFirst('Akku ', '').replaceAll('  ·  ', '\n')),
              zeile('Zuletzt', _wann(g.gesehen)),
            ],
          ),
          Padding(
            padding: EdgeInsets.fromLTRB(kRand, 0, kRand, 20 + MediaQuery.paddingOf(context).bottom),
            child: Knopf('Gerät entfernen', icon: CupertinoIcons.trash, stil: KnopfStil.grau, farbe: f.rot, gross: true, onTap: _entfernen),
          ),
        ],
      ),
    );
  }
}
