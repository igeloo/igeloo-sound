import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/date_symbol_data_local.dart';

import 'daten.dart';
import 'marke.dart';
import 'seiten/geraete.dart';
import 'seiten/kopfhoerer.dart';
import 'seiten/start.dart';
import 'ui.dart';
import 'verbinden.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await initializeDateFormatting('de_DE');
  final sound = await Sound.laden();
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  runApp(SoundScope(sound: sound, child: const SoundApp()));
}

ThemeData _thema(Brightness b) {
  final dunkel = b == Brightness.dark;
  final akzent = dunkel ? const Color(0xFF0091FF) : const Color(0xFF0088FF);
  final seite = dunkel ? Colors.black : const Color(0xFFF2F2F7);
  final label = dunkel ? Colors.white : Colors.black;
  return ThemeData(
    brightness: b,
    useMaterial3: true,
    colorScheme: ColorScheme.fromSeed(seedColor: akzent, brightness: b, primary: akzent),
    scaffoldBackgroundColor: seite,
    canvasColor: seite,
    splashFactory: NoSplash.splashFactory,
    highlightColor: Colors.transparent,
    splashColor: Colors.transparent,
    fontFamily: 'Inter',
    platform: TargetPlatform.iOS, // iOS-Scrollverhalten, Übergänge und Textauswahl
    cupertinoOverrideTheme: CupertinoThemeData(
      brightness: b,
      primaryColor: akzent,
      textTheme: CupertinoTextThemeData(
        primaryColor: akzent,
        textStyle: T.body.copyWith(color: label),
        navTitleTextStyle: T.headline.copyWith(color: label),
        navLargeTitleTextStyle: T.largeTitle.copyWith(color: label),
        navActionTextStyle: T.body.copyWith(color: akzent),
        actionTextStyle: T.body.copyWith(color: akzent),
      ),
    ),
    pageTransitionsTheme: const PageTransitionsTheme(builders: {
      TargetPlatform.android: CupertinoPageTransitionsBuilder(),
      TargetPlatform.iOS: CupertinoPageTransitionsBuilder(),
    }),
  );
}

class SoundApp extends StatelessWidget {
  const SoundApp({super.key});

  @override
  Widget build(BuildContext context) {
    final s = SoundScope.of(context);
    return MaterialApp(
      title: appName,
      debugShowCheckedModeBanner: false,
      locale: const Locale('de', 'DE'),
      supportedLocales: const [Locale('de', 'DE')],
      localizationsDelegates: const [
        GlobalMaterialLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
      ],
      theme: _thema(Brightness.light),
      darkTheme: _thema(Brightness.dark),
      themeMode: switch (s.design) {
        'hell' => ThemeMode.light,
        'dunkel' => ThemeMode.dark,
        _ => ThemeMode.system,
      },
      builder: (context, kind) {
        final f = F.of(context);
        return AnnotatedRegion<SystemUiOverlayStyle>(
          value: (f.dunkel ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark).copyWith(
            statusBarColor: Colors.transparent,
            systemNavigationBarColor: Colors.transparent,
            systemNavigationBarContrastEnforced: false,
          ),
          child: kind!,
        );
      },
      home: const Anfang(),
    );
  }
}

/// Ohne Zugriff auf Bluetooth geht nichts, darum zuerst die Einführung.
class Anfang extends StatelessWidget {
  const Anfang({super.key});

  @override
  Widget build(BuildContext context) => SoundScope.of(context).bereit ? const Hauptansicht() : const StartSeite();
}

class Hauptansicht extends StatefulWidget {
  const Hauptansicht({super.key});

  @override
  State<Hauptansicht> createState() => _HauptansichtState();
}

class _HauptansichtState extends State<Hauptansicht> {
  int _tab = 0;

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return Scaffold(
      backgroundColor: f.seite,
      resizeToAvoidBottomInset: false,
      body: Stack(
        children: [
          IndexedStack(index: _tab, children: const [KopfhoererSeite(), GeraeteSeite()]),
          Positioned(
            left: kRand,
            right: kRand,
            bottom: MediaQuery.paddingOf(context).bottom + 10,
            child: Row(
              children: [
                Expanded(child: _TabLeiste(index: _tab, onTap: (i) => setState(() => _tab = i))),
                const SizedBox(width: 10),
                Semantics(
                  label: 'Kopfhörer verbinden',
                  button: true,
                  child: Druck(
                    skala: 0.92,
                    onTap: () => verbinden(context),
                    child: Container(
                      width: 62,
                      height: 62,
                      decoration: BoxDecoration(
                        color: f.akzent,
                        shape: BoxShape.circle,
                        boxShadow: [BoxShadow(color: f.akzent.withValues(alpha: 0.35), blurRadius: 20, offset: const Offset(0, 6))],
                      ),
                      child: const Icon(CupertinoIcons.add, color: Colors.white, size: 28),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _TabLeiste extends StatelessWidget {
  final int index;
  final ValueChanged<int> onTap;
  const _TabLeiste({required this.index, required this.onTap});

  static const _tabs = [
    (CupertinoIcons.headphones, 'Kopfhörer'),
    (CupertinoIcons.list_bullet, 'Geräte'),
  ];

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return Glas(
      child: SizedBox(
        height: 62,
        child: Padding(
          padding: const EdgeInsets.all(4),
          child: Row(
            children: [
              for (var i = 0; i < _tabs.length; i++)
                Expanded(
                  child: Semantics(
                    selected: i == index,
                    button: true,
                    label: _tabs[i].$2,
                    excludeSemantics: true,
                    onTap: () => onTap(i),
                    child: GestureDetector(
                      behavior: HitTestBehavior.opaque,
                      onTap: () {
                        HapticFeedback.selectionClick();
                        onTap(i);
                      },
                      child: AnimatedContainer(
                        duration: const Duration(milliseconds: 250),
                        curve: Curves.easeOutCubic,
                        decoration: ShapeDecoration(
                          color: i == index ? f.fuell : Colors.transparent,
                          shape: const StadiumBorder(),
                        ),
                        child: Column(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            Icon(_tabs[i].$1, size: 23, color: i == index ? f.akzent : f.label),
                            const SizedBox(height: 2),
                            // Feste Größe wie bei iOS: Die Leiste wächst nicht mit der Systemschrift.
                            Text(_tabs[i].$2,
                                textScaler: TextScaler.noScaling,
                                style: T.caption2.copyWith(fontSize: 10, color: i == index ? f.akzent : f.label, fontWeight: FontWeight.w500)),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}
