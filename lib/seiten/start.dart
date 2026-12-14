import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';

import '../daten.dart';
import '../marke.dart';
import '../ui.dart';

/// Erster Start: Was die App kann und warum sie Bluetooth braucht.
class StartSeite extends StatefulWidget {
  const StartSeite({super.key});

  @override
  State<StartSeite> createState() => _StartSeiteState();
}

class _StartSeiteState extends State<StartSeite> {
  bool _fragt = false;

  Future<void> _weiter() async {
    final s = SoundScope.of(context);
    setState(() => _fragt = true);
    final r = await s.ruf<String>('rechte');
    if (!mounted) return;
    setState(() => _fragt = false);
    if (r == 'nein') {
      hinweis(context, 'Ohne diesen Zugriff findet die App deine Kopfhörer nicht. Tippe noch einmal auf „Weiter“ und dann auf „Zulassen“.');
    } else if (r == 'gesperrt') {
      final ja = await frage(context,
          titel: 'Zugriff fehlt',
          text: 'Dein Handy fragt nicht mehr nach. Öffne die Einstellungen, tippe auf „Berechtigungen“ und erlaube „Geräte in der Nähe“.',
          bestaetigen: 'Öffnen');
      if (ja) await s.ruf<bool>('oeffnen', 'app');
    }
  }

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    Widget punkt(IconData icon, Color farbe, String titel, String text) => Padding(
          padding: const EdgeInsets.only(bottom: 22),
          child: Row(
            children: [
              SymbolKachel(icon, farbe, groesse: 40),
              const SizedBox(width: 16),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(titel, style: T.headline.copyWith(color: f.label)),
                    Text(text, style: T.subhead.copyWith(color: f.label2)),
                  ],
                ),
              ),
            ],
          ),
        );
    return Scaffold(
      backgroundColor: f.seite,
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 480),
            child: Column(
              children: [
                Expanded(
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(28, 40, 28, 12),
                    children: [
                      Center(
                        child: ClipRRect(
                          borderRadius: BorderRadius.circular(24),
                          child: Image.asset('assets/igel.png', width: 96, height: 96, excludeFromSemantics: true),
                        ),
                      ),
                      const SizedBox(height: 20),
                      Text('Willkommen bei\n$appName', textAlign: TextAlign.center, style: T.title1.copyWith(color: f.label)),
                      const SizedBox(height: 32),
                      punkt(CupertinoIcons.battery_full, kGruen, 'Akku im Blick', 'Links, rechts und Case, sobald du das Case öffnest.'),
                      punkt(CupertinoIcons.ear, kBlau, 'Geräusche steuern', 'Wechsle zwischen ANC, Transparenz und Adaptiv.'),
                      punkt(CupertinoIcons.pause_fill, kOrange, 'Pause von selbst', 'Hörer raus, Musik aus. Hörer rein, Musik an.'),
                      punkt(CupertinoIcons.lock_fill, kGrau, 'Bleibt auf dem Handy', 'Kein Konto, keine Werbung, kein Internetzugang.'),
                    ],
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.fromLTRB(28, 4, 28, 20),
                  child: Column(
                    children: [
                      Text('Gleich fragt dein Handy nach Geräten in der Nähe und Benachrichtigungen. Tippe auf „Zulassen“.',
                          textAlign: TextAlign.center, style: T.footnote.copyWith(color: f.label2)),
                      const SizedBox(height: 12),
                      Knopf('Weiter', gross: true, laedt: _fragt, onTap: _weiter),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
