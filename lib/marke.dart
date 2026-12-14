import 'package:flutter/material.dart';

import 'ui.dart';

const appName = 'Igeloo Sound Connect';
const appVersion = '1.0.13';

/// Fassung für Google Play (igeloo-sound-play-bauen.ps1). Dort sind Links zu anderen Bezahlwegen eingeschränkt.
const fuerPlay = bool.fromEnvironment('PLAY');

/// Seite zum Spenden. Leer: Der Punkt in den Einstellungen fehlt.
String spendenLink = fuerPlay ? '' : 'https://ko-fi.com/igeloo';

/// Öffentlicher Quellcode. Die Lizenz GPL 3.0 verlangt, dass ihn jeder bekommen kann.
const quellcodeLink = 'https://github.com/igeloo/igeloo-sound';

/// Empfänger für Feedback. Steht für alle sichtbar in der App. Leer: Der Punkt fehlt.
String feedbackMail = 'igeloo.app@gmail.com';

/// Fußzeile mit Igel, App-Namen und Urheber.
class MarkenFuss extends StatelessWidget {
  final String? zusatz;
  const MarkenFuss({super.key, this.zusatz});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
      child: Column(
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(14),
            child: Image.asset('assets/igel.png', width: 56, height: 56, filterQuality: FilterQuality.medium, excludeFromSemantics: true),
          ),
          const SizedBox(height: 10),
          Text(appName, style: T.headline.copyWith(color: f.label)),
          const SizedBox(height: 2),
          Text('Erstellt von Raphi', style: T.footnote.copyWith(color: f.label2)),
          if (zusatz != null) ...[
            const SizedBox(height: 2),
            Text(zusatz!, style: T.footnote.copyWith(color: f.label2)),
          ],
        ],
      ),
    );
  }
}