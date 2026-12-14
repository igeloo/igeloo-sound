import 'package:flutter/material.dart';

import 'daten.dart';
import 'ui.dart';

/// Erklärt das Koppeln und führt in die Bluetooth-Einstellungen.
Future<void> verbinden(BuildContext context) => zeigeSheet(context, voll: false, (c) {
      final f = F.of(c);
      Widget schritt(int n, String text) => Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
            child: Row(
              children: [
                Container(
                  width: 29,
                  height: 29,
                  alignment: Alignment.center,
                  decoration: BoxDecoration(color: f.akzent, shape: BoxShape.circle),
                  child: Text('$n', textScaler: TextScaler.noScaling, style: T.subhead.copyWith(color: Colors.white, fontWeight: FontWeight.w600)),
                ),
                const SizedBox(width: 12),
                Expanded(child: Text(text, style: T.body.copyWith(color: f.label))),
              ],
            ),
          );
      return Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const SheetKopf(titel: 'Kopfhörer verbinden'),
          Flexible(
            child: SingleChildScrollView(
              padding: const EdgeInsets.only(top: 8),
              child: Gruppe(
                fusszeile: 'Schon gekoppelt? Dann tippe sie in den Bluetooth-Einstellungen nur an.',
                kinder: [
                  schritt(1, 'Leg beide Hörer ins Case und öffne den Deckel.'),
                  schritt(2, 'Halte die Taste am Case, bis das Licht weiß blinkt. Ohne Taste tippst du vorn doppelt auf das Case.'),
                  schritt(3, 'Öffne Bluetooth und tippe deine Kopfhörer an.'),
                ],
              ),
            ),
          ),
          SheetFuss(
            text: 'Bluetooth öffnen',
            onTap: () {
              final s = SoundScope.of(c);
              Navigator.pop(c);
              s.ruf<bool>('oeffnen', 'bluetooth');
            },
          ),
        ],
      );
    });
