import 'package:flutter/material.dart';

import '../ui.dart';

/// Derselbe Text steht in play/datenschutz.html. Immer beide ändern.
const datenschutzTexte = [
  ('Kurz gesagt', 'Igeloo Sound Connect sammelt keine Daten über dich. Die App hat keinen Internetzugang, keine Werbung, keine Statistik und braucht kein Konto.'),
  ('Was auf deinem Handy gespeichert wird', 'Deine Einstellungen, Name, Modell und Bluetooth-Adresse deiner Kopfhörer, der letzte Akkustand mit Uhrzeit, die gelernte Laufzeit und Schlüssel, mit denen die App die Signale deiner eigenen Kopfhörer lesen kann. Diese Daten liegen im geschützten Speicher der App. Niemand sonst bekommt sie, auch ich nicht.'),
  ('Wofür die App Berechtigungen braucht', 'Bluetooth: um deine Kopfhörer zu finden und zu steuern. Dabei empfängt die App auch Signale anderer Geräte in der Nähe. Sie wertet sie nur kurz aus und speichert sie nicht.\n\nStandort: nur bis Android 11, weil Android ihn dort für die Bluetooth-Suche verlangt. Dein Standort wird nicht ermittelt.\n\nMitteilungen und Einblenden über anderen Apps: um dir den Akkustand zu zeigen.\n\nTelefon: nur, wenn du Kopfgesten einschaltest. Die App erkennt dann, dass es klingelt, und nimmt den Anruf an oder lehnt ihn ab. Nummern und Gespräche liest sie nicht aus.'),
  ('Sicherung und Feedback', 'Eine Sicherung entsteht nur, wenn du sie erstellst. Sie enthält deine Einstellungen sowie Name, Modell, Bluetooth-Adresse und letzten Akkustand deiner Kopfhörer. Du entscheidest, wohin sie geht. „Feedback senden“ öffnet deine Mail-App mit App-Version, Handymodell und Kopfhörermodell. Du siehst alles vor dem Senden und kannst es löschen. Deine Mail nutze ich nur, um dir zu antworten und Fehler zu beheben. Auf Wunsch lösche ich sie.'),
  ('Daten löschen', 'Lösche in den Android-Einstellungen die Daten der App oder deinstalliere sie. Dann ist alles weg. Bis dahin bleiben die Daten auf deinem Handy.'),
  ('Kontakt', 'Fragen zum Datenschutz beantworte ich unter igeloo.app@gmail.com.'),
];

class DatenschutzSeite extends StatelessWidget {
  const DatenschutzSeite({super.key});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return Unterseite(
      titel: 'Datenschutz',
      slivers: [
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(kRand, 4, kRand, 28),
            child: Karte(
              padding: const EdgeInsets.all(20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Datenschutzerklärung für Igeloo Sound Connect', style: T.headline.copyWith(color: f.label)),
                  const SizedBox(height: 4),
                  Text('Stand: 14. Dezember 2026', style: T.footnote.copyWith(color: f.label2)),
                  for (final (titel, text) in datenschutzTexte) ...[
                    const SizedBox(height: 20),
                    Text(titel, style: T.headline.copyWith(color: f.label)),
                    const SizedBox(height: 6),
                    Text(text, style: T.subhead.copyWith(color: f.label)),
                  ],
                ],
              ),
            ),
          ),
        ),
      ],
    );
  }
}
