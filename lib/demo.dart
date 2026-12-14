import 'dart:async';
import 'dart:convert';

/// Spielt im Browser und in Tests echte Kopfhörer nach. Aufruf: ?demo=voll
/// Fälle: start, leer, aus, voll, basis, warten (nicht im Ohr), ablehnen.
class Demo {
  final String fall;
  final void Function(Map) melden;
  late Map<String, Object?> m;
  Map<String, Object?>? _vorher;

  Demo(this.fall, this.melden) {
    final da = fall == 'voll' || fall == 'basis' || fall == 'warten' || fall == 'ablehnen';
    final bezug = DateTime.now();
    m = {
      'bereit': fall != 'start',
      'ueberlagern': false,
      'akkuFrei': false,
      'telefon': false,
      'gestenMoeglich': true,
      'einstellungen': {
        'design': 'auto', 'autoPause': true, 'autoPlay': true, 'beimEinsetzen': false, 'einHoerer': false, 'einerTransparent': false,
        'schlafPause': true, 'sprechen': 'leiser', 'leiserUm': 60, 'autoVerbinden': false, 'verbindenWenn': 'gesehen',
        'gesten': false, 'popup': true, 'popupVerbunden': false, 'laufzeit': true, 'geladen': false, 'geladenAb': 100,
        'geladenWas': 'alles', 'caseLeer': false, 'caseAb': 20,
        for (final t in ['L', 'R']) for (var i = 0; i < 4; i++) 'taste$t$i': 'standard',
      },
      'fremde': [
        if (da) ...[
          {'modell': 'AirPods 4', 'akku': 'Links 60 %  ·  Rechts 70 %', 'empfang': 2},
          {'modell': 'Beats Studio Pro', 'akku': 'Akku 40 %', 'empfang': 1},
        ],
      ],
      'bluetooth': fall != 'aus',
      'verbindung': 'NONE',
      'paar': true,
      'modi': const [],
      'geraete': [
        if (da)
          {'id': 'A', 'name': 'Meine Kopfhörer', 'modell': 'AirPods Pro 3', 'paar': true, 'gesehen': bezug.millisecondsSinceEpoch, 'akku': 'Links 100 %  ·  Rechts 92 %  ·  Case 87 %'},
        if (da)
          {'id': 'B', 'name': 'AirPods Max', 'modell': 'AirPods Max', 'paar': false, 'gesehen': bezug.subtract(const Duration(days: 1)).millisecondsSinceEpoch, 'akku': 'Akku 40 %'},
      ],
      if (da) ..._verbunden(),
    };
  }

  Map<String, Object?> _verbunden() => {
        'id': 'A',
        'name': 'Meine Kopfhörer',
        'modell': 'AirPods Pro 3',
        'bild': 'pro',
        'ortLinks': fall == 'warten' ? 'OUT' : 'EAR',
        'ortRechts': fall == 'warten' ? 'CASE' : 'EAR',
        'mikroLinks': false,
        'aktualisiert': DateTime.now().millisecondsSinceEpoch,
        'caseAktualisiert': DateTime.now().millisecondsSinceEpoch - (fall == 'warten' ? 0 : 12 * 60000),
        'deckel': fall == 'warten' ? 'OPEN' : null,
        'taetigkeit': fall == 'warten' ? 'IDLE' : 'MUSIC',
        'empfang': 3,
        'ladungen': fall == 'basis' ? 1.2 : 1.74,
        'kannGesten': true,
        'kopfhoererName': 'Meine Kopfhörer',
        'seriennummer': 'DEMO000001',
        'equalizer': [false, 50, 50, 50],
        'verbundene': ['02:00:00:00:00:01', '02:00:00:00:00:02'],
        'tonquelle': '02:00:00:00:00:01',
        'kann': const [
          'MIC', 'EAR_DETECTION', 'PRESS_SPEED', 'HOLD', 'CYCLE', 'ONE_BUD', 'CHIME', 'SWIPE_LENGTH', 'CALLS', 'SWIPE',
          'PERSONAL_VOLUME', 'CONVERSATION', 'STRENGTH', 'ALLOW_OFF', 'SLEEP', 'STEM', 'CHARGE_LIMIT',
        ],
        'werte': {
          'MIC': 0, 'EAR_DETECTION': 1, 'PRESS_SPEED': 0, 'HOLD': 0, 'CYCLE': 14, 'ONE_BUD': 0, 'CHIME': 80, 'SWIPE_LENGTH': 0,
          'CALLS': 3, 'SWIPE': 1, 'PERSONAL_VOLUME': 0, 'CONVERSATION': 1, 'STRENGTH': 50, 'ALLOW_OFF': 1, 'SLEEP': 0, 'CHARGE_LIMIT': 1,
        },
        'erkenntOhr': true,
        'imOhr': fall == 'warten' ? 0 : 2,
        'verbindung': fall == 'basis' ? 'BASIC' : 'FULL',
        'links': [fall == 'basis' ? 90 : 100, false, fall != 'basis', fall == 'basis' ? 430 : 480],
        'rechts': [fall == 'basis' ? 10 : 92, false, fall != 'basis', fall == 'basis' ? 48 : 442],
        'case': [fall == 'basis' ? 60 : 87, fall == 'basis', fall != 'basis', null],
        'modi': const ['OFF', 'ON', 'TRANSPARENCY', 'ADAPTIVE'],
        'modus': 'ADAPTIVE',
        'firmware': '8B34',
      };

  void _setze(Map<String, Object?> neu) {
    m = {...m, ...neu};
    melden(m);
  }

  Object? ruf(String name, Object? arg) {
    switch (name) {
      case 'rechte':
        _setze({'bereit': true});
        return 'ja';
      case 'modus':
        _setze({'modusWartet': arg, 'modusAbgelehnt': false});
        if (fall != 'warten') {
          Timer(const Duration(milliseconds: 600), () {
            if (m['modusWartet'] != arg) return;
            _setze({'modusWartet': null, if (fall == 'ablehnen') 'modusAbgelehnt': true else 'modus': arg});
          });
        }
      case 'link':
        return true;
      case 'telefonRechte':
        _setze({'telefon': true});
        return 'ja';
      case 'wert':
        final name = (arg as Map)['name'];
        final an = !(name == 'ALLOW_OFF' && arg['wert'] == 0);
        _setze({
          'werte': {...m['werte'] as Map, name as String: arg['wert']},
          if (name == 'ALLOW_OFF') 'modi': [if (an) 'OFF', 'ON', 'TRANSPARENCY', 'ADAPTIVE'],
        });
      case 'equalizer':
        _setze({'equalizer': arg});
      case 'kopfhoererName':
        _setze({'kopfhoererName': (arg as String).trim()});
        return true;
      case 'setzen':
        _setze({'einstellungen': {...m['einstellungen'] as Map, (arg as Map)['name'] as String: arg['wert']}});
        return true;
      case 'umbenennen':
        final id = (arg as Map)['id'];
        final text = (arg['name'] as String?)?.trim() ?? '';
        final geraete = [
          for (final g in m['geraete'] as List) g['id'] == id ? {...g as Map, 'name': text.isEmpty ? null : text} : g,
        ];
        _setze({'geraete': geraete, if (m['id'] == id) 'name': text.isEmpty ? null : text});
      case 'vergessen':
        if (arg == m['id']) return false;
        _vorher = m;
        _setze({'geraete': (m['geraete'] as List).where((g) => g['id'] != arg).toList()});
        return true;
      case 'sicherung':
        return jsonEncode({'app': 'igeloo_sound', 'einstellungen': m['einstellungen'], 'geraete': m['geraete']});
      case 'einspielen':
        try {
          final neu = jsonDecode(arg as String) as Map<String, Object?>;
          if (neu.remove('app') != 'igeloo_sound') return false;
          _vorher = m;
          _setze(neu);
          return true;
        } catch (_) {
          return false;
        }
      case 'rueckgaengig':
        _setze(_vorher ?? {});
      case 'oeffnen':
        if (arg == 'ueberlagern') _setze({'ueberlagern': true});
        if (arg == 'akku') _setze({'akkuFrei': true});
        if (arg == 'bluetooth') _setze({'bluetooth': true});
        return true;
    }
    return null;
  }
}
