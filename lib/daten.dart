import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'demo.dart';

class Akku {
  final int prozent;
  final bool laedt;

  /// false bei den groben 10-%-Schritten aus dem Bluetooth-Signal.
  final bool genau;

  /// Geschätzt: bis leer, beim Laden bis voll.
  final int? minuten;
  const Akku(this.prozent, this.laedt, this.genau, [this.minuten]);

  static Akku? von(Object? l) => l is List ? Akku(l[0] as int, l[1] as bool, l[2] as bool, l.length > 3 ? l[3] as int? : null) : null;

  String get text => '${genau ? '' : '≈ '}$prozent %';

  String? get dauer {
    final m = minuten;
    if (m == null || m <= 0) return null;
    final halbe = (m / 30).round();
    final t = m < 55 ? '${(m / 5).ceil() * 5} Min.' : '${halbe ~/ 2}${halbe.isOdd ? ',5' : ''} Std.';
    return laedt ? 'voll in $t' : t;
  }
}

/// Wo ein Hörer gerade steckt.
enum Ort { ohr, draussen, gehaeuse }

/// Drei Regler von 0 bis 100, 50 ist neutral.
class Equalizer {
  final bool an;
  final int tiefen, mitten, hoehen;
  const Equalizer(this.an, this.tiefen, this.mitten, this.hoehen);

  static const vorlagen = {
    'Mehr Bass': Equalizer(true, 70, 50, 50),
    'Weniger Bass': Equalizer(true, 35, 50, 50),
    'Mehr Höhen': Equalizer(true, 50, 50, 70),
    'Weniger Höhen': Equalizer(true, 50, 50, 35),
    'Stimmen': Equalizer(true, 40, 65, 50),
    'Kräftig': Equalizer(true, 65, 45, 60),
  };

  String get name => !an
      ? 'Aus'
      : vorlagen.entries.where((v) => v.value.tiefen == tiefen && v.value.mitten == mitten && v.value.hoehen == hoehen).firstOrNull?.key ?? 'Eigener Klang';
}

enum Verbindung { keine, nahe, aufbau, basis, voll }

enum Modus {
  aus('OFF', 1, 'Aus', 'Keine Geräuschkontrolle. Das schont den Akku.'),
  anc('ON', 2, 'ANC', 'Blendet Umgebungsgeräusche aus.'),
  transparenz('TRANSPARENCY', 4, 'Transparenz', 'Du hörst, was um dich herum passiert.'),
  adaptiv('ADAPTIVE', 8, 'Adaptiv', 'Passt sich laufend deiner Umgebung an.');

  final String code, name2, erklaerung;
  final int bit;
  const Modus(this.code, this.bit, this.name2, this.erklaerung);

  static Modus? von(Object? code) => values.where((m) => m.code == code).firstOrNull;
}

class Geraet {
  final String id;
  final String name;
  final String? modell;
  final bool paar;
  final DateTime gesehen;
  final String akku;
  Geraet(Map m)
      : id = m['id'] as String,
        name = (m['name'] ?? m['modell'] ?? 'Kopfhörer') as String,
        modell = m['modell'] as String?,
        paar = m['paar'] as bool,
        gesehen = DateTime.fromMillisecondsSinceEpoch(m['gesehen'] as int),
        akku = m['akku'] as String;
}

/// Alles, was die Oberfläche zeigt. Gespeichert und gesteuert wird im Android-Teil
/// (MainActivity.kt), damit es auch ohne geöffnete App funktioniert.
class Sound extends ChangeNotifier {
  static const _kanal = MethodChannel('igeloo/sound');
  static bool get handy => !kIsWeb && defaultTargetPlatform == TargetPlatform.android;

  Map _m;
  Demo? _demo;
  Sound._(this._m);

  static Future<Sound> laden() async {
    final s = Sound._(const {});
    if (handy) {
      _kanal.setMethodCallHandler((ruf) async {
        if (ruf.method == 'stand') s._neu(ruf.arguments as Map);
      });
      s._m = (await _kanal.invokeMethod<Map>('stand'))!;
    } else {
      s.demo(Uri.base.queryParameters['demo'] ?? 'start');
    }
    return s;
  }

  /// Im Browser und in Tests: simulierte Kopfhörer.
  @visibleForTesting
  Sound.simuliert(String fall) : _m = const {} {
    demo(fall);
  }

  void demo(String fall) {
    _demo = Demo(fall, _neu);
    _m = _demo!.m;
  }

  void _neu(Map m) {
    _m = Map.of(m);
    notifyListeners();
  }

  Future<T?> ruf<T>(String name, [Object? arg]) async {
    final d = _demo;
    if (d != null) return d.ruf(name, arg) as T?;
    try {
      return await _kanal.invokeMethod<T>(name, arg);
    } catch (e) {
      debugPrint('Sound.$name: $e');
      return null;
    }
  }

  Future<void> setzen(String name, Object wert) => ruf<void>('setzen', {'name': name, 'wert': wert});

  bool get bereit => _m['bereit'] == true;
  bool get ueberlagern => _m['ueberlagern'] == true;
  bool get akkuFrei => _m['akkuFrei'] == true;

  // Einstellungen der App. Namen und Vorgaben stehen in State.kt.
  Object _e(String name) => (_m['einstellungen'] as Map)[name] as Object;
  bool an(String name) => _e(name) as bool;
  int zahl(String name) => _e(name) as int;
  String text(String name) => _e(name) as String;
  String get design => text('design');
  static const tasten = ['tasteL0', 'tasteL1', 'tasteL2', 'tasteL3', 'tasteR0', 'tasteR1', 'tasteR2', 'tasteR3'];
  int get tastenBelegt => tasten.where((t) => text(t) != 'standard').length;

  // Einstellungen in den Kopfhörern. Namen und Werte stehen in PodSetting.kt.
  bool kann(String name) => (_m['kann'] as List?)?.contains(name) == true;
  int? wert(String name) => (_m['werte'] as Map?)?[name] as int?;
  Future<void> setzeWert(String name, int wert) => ruf<void>('wert', {'name': name, 'wert': wert});
  int get wechsel => wert('CYCLE') ?? 14;
  bool imWechsel(Modus m) => wechsel & m.bit != 0;
  Equalizer? get equalizer => switch (_m['equalizer']) {
        [final bool an, final int t, final int m, final int h] => Equalizer(an, t, m, h),
        _ => null,
      };

  /// Zugriff auf Anrufe, nur für Kopfgesten.
  bool get telefon => _m['telefon'] == true;
  bool get kannGesten => _m['kannGesten'] == true && _m['gestenMoeglich'] == true;
  bool get verbindenGesperrt => _m['verbindenGesperrt'] == true;

  bool get bluetooth => _m['bluetooth'] == true;
  Verbindung get verbindung => switch (_m['verbindung']) {
        'NEARBY' => Verbindung.nahe,
        'CONNECTING' => Verbindung.aufbau,
        'BASIC' => Verbindung.basis,
        'FULL' => Verbindung.voll,
        _ => Verbindung.keine,
      };
  String? get id => _m['id'] as String?;
  String get name => (_m['name'] ?? _m['modell'] ?? 'Kopfhörer') as String;
  String? get modell => _m['modell'] as String?;
  String? get firmware => angabe('firmware');
  String? get firmwareNeu => angabe('firmwareNeu');
  String? get kopfhoererName => angabe('kopfhoererName');
  String? angabe(String name) => _m[name] as String?;
  String get bild => _m['bild'] as String? ?? 'pro';
  int? get empfang => _m['empfang'] as int?;
  int? get gesundheit => _m['gesundheit'] as int?;
  List<String> get verbundene => ((_m['verbundene'] as List?) ?? const []).cast<String>();
  String? get tonquelle => angabe('tonquelle');

  /// Modell, Akku und Empfang fremder Kopfhörer.
  List<(String, String, int)> get fremde =>
      [for (final g in (_m['fremde'] as List?) ?? const []) (g['modell'] as String, g['akku'] as String, g['empfang'] as int)];
  bool get paar => _m['paar'] != false;
  Akku? get links => Akku.von(_m['links']);
  Akku? get rechts => Akku.von(_m['rechts']);
  Akku? get gehaeuse => Akku.von(_m['case']);
  Akku? get einzeln => Akku.von(_m['einzeln']);
  Ort? _ort(String name) => switch (_m[name]) { 'EAR' => Ort.ohr, 'OUT' => Ort.draussen, 'CASE' => Ort.gehaeuse, _ => null };
  Ort? get ortLinks => _ort('ortLinks');
  Ort? get ortRechts => _ort('ortRechts');
  DateTime? _zeit(String name) => _m[name] == null ? null : DateTime.fromMillisecondsSinceEpoch(_m[name] as int);
  DateTime? get aktualisiert => _zeit('aktualisiert');
  DateTime? get caseAktualisiert => _zeit('caseAktualisiert');

  /// Zustand des Case, soweit bekannt.
  String? get caseZustand {
    final laedt = gehaeuse?.laedt == true;
    return switch (_m['deckel']) {
      'OPEN' => laedt ? 'Offen, lädt' : 'Offen',
      'CLOSED' => laedt ? 'Geschlossen, lädt' : 'Geschlossen',
      _ => laedt ? 'Lädt' : null,
    };
  }

  bool? get mikroLinks => _m['mikroLinks'] as bool?;

  /// Was das Case noch hergibt.
  String? get ladungen {
    final l = _m['ladungen'] as double?;
    if (l == null) return null;
    final n = (l + 0.001).floor();
    return switch (n) {
      0 => l == 0 ? 'Das Case ist leer' : 'Keine volle Ladung mehr',
      1 => 'Noch ca. 1 volle Ladung',
      _ => 'Noch ca. $n volle Ladungen',
    };
  }

  bool get akkuBekannt => links != null || rechts != null || gehaeuse != null || einzeln != null;
  int? get imOhr => _m['erkenntOhr'] == true ? _m['imOhr'] as int? : null;

  List<Modus> get modi => [for (final c in _m['modi'] as List) ?Modus.von(c)];
  Modus? get modus => Modus.von(_m['modus']);
  Modus? get modusWartet => Modus.von(_m['modusWartet']);
  bool get modusAbgelehnt => _m['modusAbgelehnt'] == true;

  List<Geraet> get geraete => [for (final g in _m['geraete'] as List) Geraet(g as Map)];

  String get status => switch (verbindung) {
        Verbindung.keine => 'Nicht verbunden, letzter Akkustand',
        Verbindung.nahe => switch (_m['taetigkeit']) {
            'DISCONNECTED' when _m['deckel'] == 'OPEN' => 'Bereit zum Verbinden',
            null || 'DISCONNECTED' => 'In der Nähe, nicht verbunden',
            _ => 'Mit anderem Gerät verbunden',
          },
        Verbindung.aufbau => 'Verbindung wird aufgebaut …',
        _ => '$_sitz$_tut',
      };

  String get _sitz => ortLinks == Ort.gehaeuse && ortRechts == Ort.gehaeuse
      ? 'Beide im Case'
      : switch (imOhr) {
          null => 'Verbunden',
          0 => paar ? 'Verbunden, nicht im Ohr' : 'Verbunden, abgesetzt',
          1 when paar => 'Ein Hörer im Ohr',
          _ => paar ? 'Beide im Ohr' : 'Wird getragen',
        };

  String get _tut => switch (_m['taetigkeit']) {
        'MUSIC' => ', Musik läuft',
        'CALL' => ', im Anruf',
        'RINGING' => ', es klingelt',
        _ => '',
      };
}

/// Wie lange etwas her ist, zum Beispiel: vor 5 Min.
String alter(DateTime zeit) {
  final d = DateTime.now().difference(zeit);
  if (d.inSeconds < 60) return 'gerade eben';
  if (d.inMinutes < 60) return 'vor ${d.inMinutes} Min.';
  if (d.inHours < 24) return 'vor ${d.inHours} Std.';
  return d.inDays == 1 ? 'vor 1 Tag' : 'vor ${d.inDays} Tagen';
}

/// Stellt den Stand im ganzen Widget-Baum bereit.
class SoundScope extends InheritedNotifier<Sound> {
  const SoundScope({super.key, required Sound sound, required super.child}) : super(notifier: sound);

  static Sound of(BuildContext context) => context.dependOnInheritedWidgetOfExactType<SoundScope>()!.notifier!;
}
