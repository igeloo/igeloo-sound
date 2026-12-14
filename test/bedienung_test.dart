import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:sound/daten.dart';
import 'package:sound/main.dart';
import 'package:sound/marke.dart';

void main() {
  setUpAll(() async {
    await initializeDateFormatting('de_DE');
    // Mit der echten Schrift stimmen Breiten und Umbrüche mit dem Handy überein.
    final schrift = FontLoader('Inter');
    for (final d in Directory('fonts').listSync().whereType<File>().where((d) => d.path.endsWith('.ttf'))) {
      schrift.addFont(d.readAsBytes().then((b) => ByteData.sublistView(b)));
    }
    await schrift.load();
  });

  Future<Sound> starten(WidgetTester t, String fall, {double schrift = 1, Size groesse = const Size(360, 780)}) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = groesse;
    t.platformDispatcher.textScaleFactorTestValue = schrift;
    addTearDown(t.view.reset);
    addTearDown(t.platformDispatcher.clearAllTestValues);
    final s = Sound.simuliert(fall);
    await t.pumpWidget(SoundScope(sound: s, child: const SoundApp()));
    await t.pumpAndSettle();
    return s;
  }

  testWidgets('Einführung führt in die App', (t) async {
    await starten(t, 'start');
    await t.tap(find.text('Weiter'));
    await t.pumpAndSettle();
    expect(find.text('Keine Kopfhörer in der Nähe'), findsOneWidget);
  });

  testWidgets('Modus wechseln wird bestätigt', (t) async {
    final s = await starten(t, 'voll');
    await t.tap(find.text('Transparenz'));
    await t.pump();
    expect([for (final m in s.modi) m.name2], ['Aus', 'ANC', 'Transparenz', 'Adaptiv']);
    expect(s.modusWartet, Modus.transparenz);
    await t.pump(const Duration(seconds: 1));
    expect(s.modus, Modus.transparenz);
    expect(s.modusWartet, null);
  });

  testWidgets('Abgelehnt und nicht im Ohr werden erklärt', (t) async {
    await starten(t, 'ablehnen');
    await t.tap(find.text('ANC'));
    await t.pump(const Duration(seconds: 1));
    await t.pumpAndSettle();
    expect(find.textContaining('nicht übernommen'), findsOneWidget);
    await t.pumpWidget(const SizedBox());
    await starten(t, 'warten');
    await t.tap(find.text('ANC'));
    await t.pumpAndSettle();
    expect(find.textContaining('sobald du die Kopfhörer trägst'), findsOneWidget);
  });

  testWidgets('Umbenennen, entfernen, rückgängig', (t) async {
    final s = await starten(t, 'voll');
    await t.tap(find.text('Geräte'));
    await t.pumpAndSettle();
    await t.tap(find.text('AirPods Max'));
    await t.pumpAndSettle();
    await t.enterText(find.byType(EditableText), 'Sofa');
    await t.tap(find.text('Sichern'));
    await t.pumpAndSettle();
    expect(find.text('Sofa'), findsOneWidget);

    await t.tap(find.text('Sofa'));
    await t.pumpAndSettle();
    await t.tap(find.text('Gerät entfernen'));
    await t.pumpAndSettle();
    expect(s.geraete.length, 1);
    await t.tap(find.text('Rückgängig'));
    await t.pumpAndSettle();
    expect(find.text('Sofa'), findsOneWidget);
  });

  testWidgets('Verbundenes Gerät bleibt', (t) async {
    final s = await starten(t, 'voll');
    await t.tap(find.text('Geräte'));
    await t.pumpAndSettle();
    await t.tap(find.text('Verbunden').last);
    await t.pumpAndSettle();
    await t.tap(find.text('Gerät entfernen'));
    await t.pump(const Duration(milliseconds: 500));
    expect(find.textContaining('gerade in der Nähe'), findsOneWidget);
    expect(s.geraete.length, 2);
    await t.pump(const Duration(seconds: 5));
    await t.pumpAndSettle();
  });

  Future<void> antippen(WidgetTester t, String text) async {
    await t.scrollUntilVisible(find.text(text), 250, scrollable: find.byType(Scrollable).last);
    await t.ensureVisible(find.text(text));
    await t.pumpAndSettle();
    await t.tap(find.text(text));
    await t.pumpAndSettle();
  }

  testWidgets('Case steht unter links und rechts', (t) async {
    await starten(t, 'voll');
    final links = t.getCenter(find.text('Links')), rechts = t.getCenter(find.text('Rechts')), gehaeuse = t.getCenter(find.text('Case', findRichText: true));
    expect(links.dy, rechts.dy);
    expect(links.dx < rechts.dx, true);
    expect(gehaeuse.dy > links.dy + 50, true);
    expect(find.text('Im Ohr · Mikrofon'), findsOneWidget);
  });

  testWidgets('Alter und Zustand sind sichtbar', (t) async {
    await starten(t, 'voll');
    expect(find.text('Aktualisiert: gerade eben'), findsOneWidget);
    expect(find.text('Noch ca. 1 volle Ladung · vor 12 Min.'), findsOneWidget);
    expect(find.text('Beide im Ohr, Musik läuft'), findsOneWidget);
    await t.pumpWidget(const SizedBox());
    await starten(t, 'warten');
    expect(find.textContaining('Offen', findRichText: true), findsOneWidget);
  });

  testWidgets('Anpassen: Schalter, Auswahl, Tasten, Equalizer', (t) async {
    final s = await starten(t, 'voll');
    expect(find.text('Gesprächserkennung'), findsNothing);
    await antippen(t, 'Kopfhörer anpassen');
    await t.scrollUntilVisible(find.text('Gesprächserkennung'), 250, scrollable: find.byType(Scrollable).last);
    expect(find.text('Gesprächserkennung'), findsOneWidget);
    await t.drag(find.byType(CustomScrollView).last, const Offset(0, 5000));
    await t.pumpAndSettle();
    await antippen(t, '„Aus“ erlauben');
    expect(s.wert('ALLOW_OFF'), 0);
    expect(s.modi.contains(Modus.aus), false);

    await antippen(t, 'Transparenz mit einem Hörer');
    expect(s.an('einerTransparent'), true);

    await antippen(t, 'Equalizer');
    await t.tap(find.text('Mehr Bass'));
    await t.pumpAndSettle();
    expect(s.equalizer!.tiefen, 70);
    await t.tapAt(const Offset(180, 20));
    await t.pumpAndSettle();

    await antippen(t, 'Wenn du sprichst');
    await t.tap(find.text('Musik pausieren'));
    await t.pumpAndSettle();
    expect(s.text('sprechen'), 'pause');

    await antippen(t, 'Tasten belegen');
    await t.tap(find.text('Zweimal drücken').first);
    await t.pumpAndSettle();
    await antippen(t, 'Lauter');
    expect(s.text('tasteL1'), 'lauter');
    expect(s.tastenBelegt, 1);
    await antippen(t, 'Alle auf Standard');
    expect(s.tastenBelegt, 0);
    await t.pump(const Duration(seconds: 6));
    await t.pumpAndSettle();
    await t.pageBack();
    await t.pumpAndSettle();

    await antippen(t, 'Kopfgesten');
    expect(s.an('gesten') && s.telefon, true);
    await antippen(t, 'Melden, wenn geladen');
    expect(find.text('Melden ab'), findsOneWidget);
  });

  testWidgets('Ohne Verbindung nur, was geht', (t) async {
    await starten(t, 'leer');
    await t.tap(find.bySemanticsLabel('Einstellungen'));
    await t.pumpAndSettle();
    await antippen(t, 'Kopfhörer anpassen');
    expect(find.textContaining('noch mehr Einstellungen'), findsOneWidget);
    expect(find.text('Equalizer'), findsNothing);
    expect(find.text('Automatische Pause'), findsOneWidget);
  });

  testWidgets('Support nur mit Link', (t) async {
    final alterLink = spendenLink, alteMail = feedbackMail;
    addTearDown(() {
      spendenLink = alterLink;
      feedbackMail = alteMail;
    });
    for (final link in ['', 'https://example.com']) {
      spendenLink = link;
      feedbackMail = link.isEmpty ? '' : 'test@example.com';
      await t.pumpWidget(const SizedBox());
      await starten(t, 'voll');
      await t.tap(find.bySemanticsLabel('Einstellungen'));
      await t.pumpAndSettle();
      await t.drag(find.byType(CustomScrollView).last, const Offset(0, -5000));
      await t.pumpAndSettle();
      expect(find.text('Projekt unterstützen'), link.isEmpty ? findsNothing : findsOneWidget);
    }
    expect(t.getCenter(find.text('Feedback senden')).dy < t.getCenter(find.text('Projekt unterstützen')).dy, true);
    await t.tap(find.text('Feedback senden'));
    await t.pumpAndSettle();
    expect(find.textContaining('Keine Mail-App'), findsNothing);
    await t.tap(find.text('Projekt unterstützen'));
    await t.pumpAndSettle();
    expect(find.textContaining('nicht öffnen'), findsNothing);
  });

  testWidgets('Datenschutz steht in der App', (t) async {
    await starten(t, 'voll', schrift: 2, groesse: const Size(320, 600));
    await t.tap(find.bySemanticsLabel('Einstellungen'));
    await t.pumpAndSettle();
    await antippen(t, 'Quellcode');
    expect(find.textContaining('nicht öffnen'), findsNothing);
    await antippen(t, 'Datenschutz');
    expect(find.textContaining('sammelt keine Daten'), findsOneWidget);
    expect(find.textContaining('igeloo.app@gmail.com'), findsWidgets);
    expect(t.takeException(), null);
  });

  testWidgets('Anpassen passt mit großer Schrift', (t) async {
    await starten(t, 'voll', schrift: 2, groesse: const Size(320, 600));
    await antippen(t, 'Kopfhörer anpassen');
    for (var i = 0; i < 30; i++) {
      await t.drag(find.byType(CustomScrollView).last, const Offset(0, -400));
      await t.pumpAndSettle();
    }
    expect(find.text('Seriennummer'), findsOneWidget);
    expect(t.takeException(), null);
  });

  for (final fall in ['start', 'leer', 'aus', 'voll', 'basis']) {
    testWidgets('Passt auf kleine Handys mit großer Schrift: $fall', (t) async {
      await starten(t, fall, schrift: 2, groesse: const Size(320, 600));
      expect(t.takeException(), null);
      if (fall == 'start') return;
      await t.tap(find.bySemanticsLabel('Einstellungen'));
      await t.pumpAndSettle();
      await t.drag(find.byType(CustomScrollView).last, const Offset(0, -5000));
      await t.pumpAndSettle();
      expect(find.text('Erstellt von Raphi'), findsOneWidget);
      await t.pageBack();
      await t.pumpAndSettle();
      await t.tap(find.bySemanticsLabel('Kopfhörer verbinden').last);
      await t.pumpAndSettle();
      expect(find.text('Bluetooth öffnen'), findsWidgets);
    });
  }
}
