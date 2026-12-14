// Kleines Design-System im Apple-Stil (Liquid-Glass-Ära), siehe Design-Dokument:
// semantische Farben, Textstile aus der iOS-Skala, Kapsel-Buttons,
// "inset grouped"-Listen mit 29-pt-Squircle-Symbolen, konzentrische Radien.
import 'dart:async';
import 'dart:math' show max;
import 'dart:ui' show ImageFilter;

import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';


// ===========================================================================
// Farben (semantische Rollen, hell/dunkel)
// ===========================================================================

class F {
  final bool dunkel;
  const F._(this.dunkel);

  static F of(BuildContext c) => F._(Theme.of(c).brightness == Brightness.dark);

  Color get seite => dunkel ? const Color(0xFF000000) : const Color(0xFFF2F2F7);
  Color get zelle => dunkel ? const Color(0xFF1C1C1E) : const Color(0xFFFFFFFF);
  Color get zelle2 => dunkel ? const Color(0xFF2C2C2E) : const Color(0xFFF2F2F7);
  Color get label => dunkel ? const Color(0xFFFFFFFF) : const Color(0xFF000000);
  Color get label2 => dunkel ? const Color(0x99EBEBF5) : const Color(0x993C3C43);
  Color get label3 => dunkel ? const Color(0x4DEBEBF5) : const Color(0x4D3C3C43);
  Color get trenner => dunkel ? const Color(0x99545458) : const Color(0x4A3C3C43);
  Color get fuell => dunkel ? const Color(0x5C787880) : const Color(0x33787880);
  Color get fuell3 => dunkel ? const Color(0x3D767680) : const Color(0x1F767680);
  Color get akzent => dunkel ? const Color(0xFF0091FF) : const Color(0xFF0088FF);
  Color get gruen => dunkel ? const Color(0xFF30D158) : const Color(0xFF34C759);
  Color get rot => dunkel ? const Color(0xFFFF4245) : const Color(0xFFFF383C);
  Color get orange => dunkel ? const Color(0xFFFF9230) : const Color(0xFFFF8D28);
  Color get glas => dunkel ? const Color(0xB31E1E20) : const Color(0xB8FAFAFC);
  Color get glasRand => dunkel ? const Color(0x47FFFFFF) : const Color(0xBFFFFFFF);
}

// ===========================================================================
// Textstile (iOS Dynamic Type „Large“)
// ===========================================================================

class T {
  static const _f = ['Inter'];
  static TextStyle _s(double size, FontWeight w, double tracking, double hoehe) => TextStyle(
        fontFamily: 'Inter',
        fontSize: size,
        fontWeight: w,
        letterSpacing: size * tracking,
        height: hoehe / size,
        fontFamilyFallback: _f,
        fontFeatures: const [FontFeature.tabularFigures()],
      );
  static final largeTitle = _s(34, FontWeight.w700, -0.012, 41);
  static final title1 = _s(28, FontWeight.w700, -0.010, 34);
  static final title2 = _s(22, FontWeight.w700, -0.012, 28);
  static final title3 = _s(20, FontWeight.w600, -0.023, 25);
  static final headline = _s(17, FontWeight.w600, -0.026, 22);
  static final body = _s(17, FontWeight.w400, -0.026, 22);
  static final callout = _s(16, FontWeight.w400, -0.020, 21);
  static final subhead = _s(15, FontWeight.w400, -0.016, 20);
  static final footnote = _s(13, FontWeight.w400, -0.006, 18);
  static final caption = _s(12, FontWeight.w400, 0, 16);
  static final caption2 = _s(11, FontWeight.w500, 0.006, 13);
}

// ===========================================================================
// Formen
// ===========================================================================

ShapeBorder squircle(double r) => RoundedSuperellipseBorder(borderRadius: BorderRadius.circular(r));

const double kRadiusKarte = 22;
const double kRand = 16;

/// Container mit kontinuierlichen Ecken.
class Karte extends StatelessWidget {
  final Widget child;
  final EdgeInsetsGeometry padding;
  final double radius;
  final Color? farbe;
  const Karte({super.key, required this.child, this.padding = EdgeInsets.zero, this.radius = kRadiusKarte, this.farbe});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return DecoratedBox(
      decoration: ShapeDecoration(
        color: farbe ?? f.zelle,
        shape: squircle(radius),
        shadows: f.dunkel ? null : const [BoxShadow(color: Color(0x0A000000), blurRadius: 24, offset: Offset(0, 4))],
      ),
      child: ClipRSuperellipse(
        borderRadius: BorderRadius.circular(radius),
        child: Padding(padding: padding, child: child),
      ),
    );
  }
}

// ===========================================================================
// Druck-Feedback (leichtes Verkleinern + Abdunkeln, keine Ripples)
// ===========================================================================

class Druck extends StatefulWidget {
  final Widget child;
  final VoidCallback? onTap;
  final VoidCallback? onLongPress;
  final double skala;
  const Druck({super.key, required this.child, this.onTap, this.onLongPress, this.skala = 0.97});

  @override
  State<Druck> createState() => _DruckState();
}

class _DruckState extends State<Druck> {
  bool _gedrueckt = false;

  @override
  Widget build(BuildContext context) {
    final aktiv = widget.onTap != null || widget.onLongPress != null;
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTapDown: aktiv ? (_) => setState(() => _gedrueckt = true) : null,
      onTapUp: aktiv ? (_) => setState(() => _gedrueckt = false) : null,
      onTapCancel: aktiv ? () => setState(() => _gedrueckt = false) : null,
      onTap: widget.onTap == null
          ? null
          : () {
              HapticFeedback.selectionClick();
              widget.onTap!();
            },
      onLongPress: widget.onLongPress,
      child: AnimatedScale(
        scale: _gedrueckt ? widget.skala : 1,
        duration: const Duration(milliseconds: 140),
        curve: Curves.easeOutCubic,
        child: AnimatedOpacity(
          opacity: _gedrueckt ? 0.7 : 1,
          duration: const Duration(milliseconds: 120),
          child: widget.child,
        ),
      ),
    );
  }
}

// ===========================================================================
// Buttons
// ===========================================================================

enum KnopfStil { gefuellt, getoent, grau, schlicht }

class Knopf extends StatelessWidget {
  final String text;
  final IconData? icon;
  final VoidCallback? onTap;
  final KnopfStil stil;
  final bool gross;
  final bool laedt;
  final Color? farbe;

  const Knopf(this.text,
      {super.key, this.icon, this.onTap, this.stil = KnopfStil.gefuellt, this.gross = false, this.laedt = false, this.farbe});

  static (String, DateTime)? _zuletzt;

  /// Ein versehentlicher Doppeltipp soll nicht zweimal sichern.
  void _tippen() {
    final jetzt = DateTime.now();
    final z = _zuletzt;
    if (z != null && z.$1 == text && jetzt.difference(z.$2).inMilliseconds.abs() < 600) return;
    _zuletzt = (text, jetzt);
    onTap!();
  }

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final akzent = farbe ?? f.akzent;
    final (bg, fg) = switch (stil) {
      KnopfStil.gefuellt => (akzent, Colors.white),
      KnopfStil.getoent => (akzent.withValues(alpha: 0.15), akzent),
      KnopfStil.grau => (f.fuell3, akzent),
      KnopfStil.schlicht => (Colors.transparent, akzent),
    };
    final deaktiviert = onTap == null && !laedt;
    return Opacity(
      opacity: deaktiviert ? 0.4 : 1,
      child: Druck(
        onTap: laedt || onTap == null ? null : _tippen,
        child: Container(
          height: gross ? 50 : 40,
          width: gross ? double.infinity : null,
          padding: EdgeInsets.symmetric(horizontal: stil == KnopfStil.schlicht ? 8 : (gross ? 20 : 16)),
          decoration: ShapeDecoration(color: bg, shape: const StadiumBorder()),
          child: Row(
            mainAxisSize: gross ? MainAxisSize.max : MainAxisSize.min,
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              if (laedt) ...[
                CupertinoActivityIndicator(color: fg, radius: 9),
                const SizedBox(width: 8),
              ] else if (icon != null) ...[
                Icon(icon, size: gross ? 19 : 17, color: fg),
                const SizedBox(width: 6),
              ],
              Flexible(
                child: Text(text,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: (gross ? T.headline : T.subhead.copyWith(fontWeight: FontWeight.w600)).copyWith(color: fg)),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Runder Symbol-Button (z. B. in der Navigationsleiste).
class RundKnopf extends StatelessWidget {
  final IconData icon;
  final VoidCallback? onTap;
  final bool prominent;
  final double groesse;
  final String? hinweisText;
  const RundKnopf(this.icon, {super.key, this.onTap, this.prominent = false, this.groesse = 36, this.hinweisText});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final w = Druck(
      onTap: onTap,
      skala: 0.92,
      child: Container(
        width: groesse,
        height: groesse,
        decoration: BoxDecoration(color: prominent ? f.akzent : f.fuell3, shape: BoxShape.circle),
        child: Icon(icon, size: groesse * 0.5, color: prominent ? Colors.white : f.akzent),
      ),
    );
    return hinweisText == null ? w : Semantics(label: hinweisText, button: true, child: w);
  }
}

// ===========================================================================
// Seite mit Large Title, der beim Scrollen einklappt
// ===========================================================================

class Seite extends StatelessWidget {
  final String titel;
  final Widget? trailing;
  final Widget? leading;
  final List<Widget> slivers;
  final bool zurueck;
  const Seite({super.key, required this.titel, required this.slivers, this.trailing, this.leading, this.zurueck = false});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return ColoredBox(
      color: f.seite,
      child: CustomScrollView(
        physics: const BouncingScrollPhysics(parent: AlwaysScrollableScrollPhysics()),
        slivers: [
          CupertinoSliverNavigationBar(
            largeTitle: Text(titel),
            backgroundColor: f.seite.withValues(alpha: 0.82),
            border: null,
            transitionBetweenRoutes: false,
            automaticallyImplyLeading: zurueck,
            previousPageTitle: zurueck ? 'Zurück' : null,
            leading: leading,
            trailing: trailing,
          ),
          ...slivers,
          SliverToBoxAdapter(child: SizedBox(height: 130 + MediaQuery.paddingOf(context).bottom)),
        ],
      ),
    );
  }
}

/// Unterseite (per Navigation geöffnet) mit Zurück-Pfeil.
class Unterseite extends StatelessWidget {
  final String titel;
  final List<Widget> slivers;
  final Widget? trailing;
  const Unterseite({super.key, required this.titel, required this.slivers, this.trailing});

  @override
  Widget build(BuildContext context) => Scaffold(
        backgroundColor: F.of(context).seite,
        body: Seite(titel: titel, slivers: slivers, trailing: trailing, zurueck: true),
      );
}

/// Ein Kontext, der auch nach dem Schließen eines Sheets gültig bleibt.
BuildContext wurzel(BuildContext c) => Navigator.of(c, rootNavigator: true).overlay!.context;

Future<T?> oeffne<T>(BuildContext c, Widget seite) =>
    Navigator.of(c).push<T>(CupertinoPageRoute(builder: (_) => seite));

// ===========================================================================
// Listen im Settings-Stil („inset grouped“)
// ===========================================================================

class Gruppe extends StatelessWidget {
  final String? titel;
  final String? fusszeile;
  final List<Widget> kinder;
  final Widget? titelAktion;
  final double einzug;
  const Gruppe({super.key, this.titel, this.fusszeile, required this.kinder, this.titelAktion, this.einzug = 57});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final zeilen = <Widget>[];
    for (var i = 0; i < kinder.length; i++) {
      if (i > 0) {
        zeilen.add(Padding(
          padding: EdgeInsets.only(left: einzug),
          child: Container(height: 0.5, color: f.trenner),
        ));
      }
      zeilen.add(kinder[i]);
    }
    return Padding(
      padding: const EdgeInsets.fromLTRB(kRand, 0, kRand, 28),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (titel != null)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 4, 7),
              child: Row(
                children: [
                  Expanded(child: Text(titel!, style: T.footnote.copyWith(color: f.label2))),
                  if (titelAktion != null) titelAktion!,
                ],
              ),
            ),
          Karte(child: Column(children: zeilen)),
          if (fusszeile != null)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 7, 16, 0),
              child: Text(fusszeile!, style: T.footnote.copyWith(color: f.label2)),
            ),
        ],
      ),
    );
  }
}

/// Farbiges 29-pt-Squircle mit weißem Symbol.
class SymbolKachel extends StatelessWidget {
  final IconData icon;
  final Color farbe;
  final double groesse;
  const SymbolKachel(this.icon, this.farbe, {super.key, this.groesse = 29});

  @override
  Widget build(BuildContext context) => Container(
        width: groesse,
        height: groesse,
        decoration: ShapeDecoration(color: farbe, shape: squircle(groesse * 0.24)),
        child: Icon(icon, color: Colors.white, size: groesse * 0.6),
      );
}

class Zeile extends StatelessWidget {
  final Widget? fuehrend;
  final String titel;
  final String? untertitel;
  final String? wert;
  final Widget? hinten;
  final bool pfeil;
  final VoidCallback? onTap;
  final Color? titelFarbe;
  const Zeile({
    super.key,
    required this.titel,
    this.fuehrend,
    this.untertitel,
    this.wert,
    this.hinten,
    this.pfeil = false,
    this.onTap,
    this.titelFarbe,
  });

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final inhalt = ConstrainedBox(
      constraints: BoxConstraints(minHeight: untertitel == null ? 44 : 60),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
        child: Row(
          children: [
            if (fuehrend != null) ...[fuehrend!, const SizedBox(width: 12)],
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(titel,
                      maxLines: 2, overflow: TextOverflow.ellipsis, style: T.body.copyWith(color: titelFarbe ?? f.label)),
                  if (untertitel != null)
                    Padding(
                      padding: const EdgeInsets.only(top: 1),
                      child: Text(untertitel!,
                          maxLines: 3, overflow: TextOverflow.ellipsis, style: T.subhead.copyWith(color: f.label2)),
                    ),
                ],
              ),
            ),
            if (wert != null) ...[
              const SizedBox(width: 8),
              Text(wert!, style: T.body.copyWith(color: f.label2)),
            ],
            if (hinten != null) ...[const SizedBox(width: 8), hinten!],
            if (pfeil) ...[
              const SizedBox(width: 6),
              Icon(CupertinoIcons.chevron_forward, size: 17, color: f.label3),
            ],
          ],
        ),
      ),
    );
    if (onTap == null) return inhalt;
    return _Hervorheben(onTap: onTap!, child: inhalt);
  }
}

class _Hervorheben extends StatefulWidget {
  final Widget child;
  final VoidCallback onTap;
  const _Hervorheben({required this.child, required this.onTap});
  @override
  State<_Hervorheben> createState() => _HervorhebenState();
}

class _HervorhebenState extends State<_Hervorheben> {
  bool _an = false;
  @override
  Widget build(BuildContext context) => GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTapDown: (_) => setState(() => _an = true),
        onTapCancel: () => setState(() => _an = false),
        onTapUp: (_) => setState(() => _an = false),
        onTap: () {
          HapticFeedback.selectionClick();
          widget.onTap();
        },
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 120),
          color: _an ? F.of(context).fuell : Colors.transparent,
          child: widget.child,
        ),
      );
}

// ===========================================================================
// Kleinteile
// ===========================================================================

/// Hauptaktion am unteren Rand eines Sheets, immer in Daumennähe und über der Tastatur.
class SheetFuss extends StatelessWidget {
  final String text;
  final VoidCallback? onTap;
  const SheetFuss({super.key, required this.text, this.onTap});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final tastatur = MediaQuery.viewInsetsOf(context).bottom;
    final unten = tastatur > 0 ? tastatur : MediaQuery.viewPaddingOf(context).bottom;
    return Container(
      decoration: BoxDecoration(border: Border(top: BorderSide(color: f.trenner, width: 0.5))),
      padding: EdgeInsets.fromLTRB(kRand, 10, kRand, 10 + unten),
      child: Knopf(text, gross: true, onTap: onTap),
    );
  }
}

class LeerZustand extends StatelessWidget {
  final IconData icon;
  final String titel;
  final String text;
  final Widget? knopf;
  const LeerZustand({super.key, required this.icon, required this.titel, required this.text, this.knopf});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(32, 48, 32, 32),
      child: Column(
        children: [
          Icon(icon, size: 56, color: f.label3),
          const SizedBox(height: 16),
          Text(titel, style: T.title2.copyWith(color: f.label), textAlign: TextAlign.center),
          const SizedBox(height: 8),
          Text(text, style: T.body.copyWith(color: f.label2), textAlign: TextAlign.center),
          if (knopf != null) ...[const SizedBox(height: 20), knopf!],
        ],
      ),
    );
  }
}

class Segmente<W extends Object> extends StatelessWidget {
  final Map<W, String> optionen;
  final W wert;
  final ValueChanged<W> onChanged;
  const Segmente({super.key, required this.optionen, required this.wert, required this.onChanged});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return SizedBox(
      width: double.infinity,
      child: CupertinoSlidingSegmentedControl<W>(
        groupValue: wert,
        backgroundColor: f.fuell3,
        thumbColor: f.dunkel ? const Color(0xFF636366) : Colors.white,
        padding: const EdgeInsets.all(3),
        children: {
          for (final e in optionen.entries)
            e.key: Padding(
              padding: const EdgeInsets.symmetric(vertical: 6),
              child: Text(e.value, style: T.subhead.copyWith(fontWeight: FontWeight.w600, color: f.label)),
            ),
        },
        onValueChanged: (v) {
          if (v != null) {
            HapticFeedback.selectionClick();
            onChanged(v);
          }
        },
      ),
    );
  }
}

class Feld extends StatelessWidget {
  final TextEditingController controller;
  final String platzhalter;
  final IconData? icon;
  final TextInputType? tastatur;
  final bool autofocus;
  final ValueChanged<String>? onChanged;
  final ValueChanged<String>? onSubmitted;
  final int maxZeilen;
  final bool verdeckt;
  final TextStyle? stil;
  final Widget? suffix;
  final FocusNode? focusNode;
  const Feld({
    super.key,
    required this.controller,
    required this.platzhalter,
    this.icon,
    this.tastatur,
    this.autofocus = false,
    this.onChanged,
    this.onSubmitted,
    this.maxZeilen = 1,
    this.verdeckt = false,
    this.stil,
    this.suffix,
    this.focusNode,
  });

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return CupertinoTextField(
      controller: controller,
      focusNode: focusNode,
      placeholder: platzhalter,
      keyboardType: tastatur,
      autofocus: autofocus,
      obscureText: verdeckt,
      onChanged: onChanged,
      onSubmitted: onSubmitted,
      maxLines: maxZeilen,
      minLines: 1,
      textCapitalization: TextCapitalization.sentences,
      style: (stil ?? T.body).copyWith(color: f.label),
      placeholderStyle: (stil ?? T.body).copyWith(color: f.label3),
      cursorColor: f.akzent,
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      prefix: icon == null ? null : Padding(padding: const EdgeInsets.only(left: 12), child: Icon(icon, size: 18, color: f.label2)),
      suffix: suffix,
      decoration: BoxDecoration(color: f.fuell3, borderRadius: BorderRadius.circular(14)),
    );
  }
}

// ===========================================================================
// Sheets, Dialoge, Hinweise
// ===========================================================================

Future<T?> zeigeSheet<T>(BuildContext context, Widget Function(BuildContext) builder, {bool voll = true}) {
  final f = F.of(context);
  return showModalBottomSheet<T>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    backgroundColor: f.dunkel ? const Color(0xFF101012) : f.seite, // Karten müssen sich abheben
    barrierColor: Colors.black.withValues(alpha: 0.25),
    shape: const RoundedSuperellipseBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(34))),
    clipBehavior: Clip.antiAlias,
    showDragHandle: true,
    builder: (c) => voll
        ? FractionallySizedBox(heightFactor: 0.94, child: builder(c))
        : Padding(padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(c).bottom), child: builder(c)),
  );
}

/// Kopfzeile eines Sheets: Abbrechen links, Titel mittig, Hauptaktion rechts.
class SheetKopf extends StatelessWidget {
  final String titel;
  final String? aktion;
  final VoidCallback? onAktion;
  final bool abbrechen; // false, wenn jede Auswahl sofort gilt
  const SheetKopf({super.key, required this.titel, this.aktion, this.onAktion, this.abbrechen = true});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(8, 0, 8, 8),
      child: SizedBox(
        height: 44,
        child: Stack(
          alignment: Alignment.center,
          children: [
            if (abbrechen)
              Align(
              alignment: Alignment.centerLeft,
              child: Knopf('Abbrechen', stil: KnopfStil.schlicht, onTap: () => Navigator.of(context).pop()),
            ),
            Text(titel, style: T.headline.copyWith(color: f.label)),
            if (aktion != null)
              Align(
                alignment: Alignment.centerRight,
                child: Knopf(aktion!, stil: KnopfStil.gefuellt, onTap: onAktion),
              ),
          ],
        ),
      ),
    );
  }
}

Future<bool> frage(BuildContext context,
    {required String titel, required String text, required String bestaetigen, bool destruktiv = false}) async {
  final r = await showCupertinoDialog<bool>(
    context: context,
    barrierDismissible: true,
    builder: (c) => CupertinoAlertDialog(
      title: Text(titel),
      content: Text(text),
      actions: [
        if (bestaetigen != 'OK') // reine Information: nichts abzubrechen
          CupertinoDialogAction(onPressed: () => Navigator.pop(c, false), child: const Text('Abbrechen')),
        CupertinoDialogAction(
          isDestructiveAction: destruktiv,
          isDefaultAction: !destruktiv,
          onPressed: () => Navigator.pop(c, true),
          child: Text(bestaetigen),
        ),
      ],
    ),
  );
  return r ?? false;
}

OverlayEntry? _hinweis;

/// Kurzer Hinweis über allem, also auch über offenen Sheets und der Tastatur.
void hinweis(BuildContext context, String text, {String? aktion, VoidCallback? onAktion}) {
  final overlay = Navigator.of(context, rootNavigator: true).overlay!;
  _hinweis?.remove();
  late final OverlayEntry e;
  void weg() {
    if (!identical(_hinweis, e)) return;
    _hinweis = null;
    e.remove();
  }

  e = OverlayEntry(builder: (_) => _Hinweis(text: text, aktion: aktion, onAktion: onAktion, weg: weg));
  _hinweis = e;
  overlay.insert(e);
}

class _Hinweis extends StatefulWidget {
  final String text;
  final String? aktion;
  final VoidCallback? onAktion;
  final VoidCallback weg;
  const _Hinweis({required this.text, this.aktion, this.onAktion, required this.weg});
  @override
  State<_Hinweis> createState() => _HinweisState();
}

class _HinweisState extends State<_Hinweis> with SingleTickerProviderStateMixin {
  late final _ein = AnimationController(vsync: this, duration: const Duration(milliseconds: 220))..forward();
  late final Timer _timer;

  @override
  void initState() {
    super.initState();
    _timer = Timer(Duration(seconds: widget.aktion == null ? 4 : 8), _zu);
  }

  @override
  void dispose() {
    _timer.cancel();
    _ein.dispose();
    super.dispose();
  }

  Future<void> _zu() async {
    await _ein.reverse();
    if (mounted) widget.weg();
  }

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    final unten = max(MediaQuery.viewInsetsOf(context).bottom, MediaQuery.viewPaddingOf(context).bottom);
    final kurve = CurvedAnimation(parent: _ein, curve: Curves.easeOutCubic);
    return Positioned(
      left: 24,
      right: 24,
      bottom: unten + 88,
      child: FadeTransition(
        opacity: kurve,
        child: SlideTransition(
          position: Tween(begin: const Offset(0, 0.4), end: Offset.zero).animate(kurve),
          child: GestureDetector(
            onTap: widget.aktion == null ? _zu : null,
            onVerticalDragEnd: (_) => _zu(),
            child: Semantics(
              liveRegion: true,
              container: true,
              child: Material(
                color: f.dunkel ? const Color(0xF2F2F2F7) : const Color(0xF21C1C1E),
                shape: squircle(22),
                child: Padding(
                  padding: EdgeInsets.fromLTRB(18, 8, widget.aktion == null ? 18 : 8, 8),
                  child: Row(
                    children: [
                      Expanded(
                        child: Padding(
                          padding: const EdgeInsets.symmetric(vertical: 8),
                          child: Text(widget.text, style: T.subhead.copyWith(color: f.dunkel ? Colors.black : Colors.white)),
                        ),
                      ),
                      if (widget.aktion != null)
                        Knopf(widget.aktion!, stil: KnopfStil.schlicht, onTap: () {
                          widget.weg();
                          widget.onAktion?.call();
                        }),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

// ===========================================================================
// Glas (nur für die schwebende Funktionsebene)
// ===========================================================================

class Glas extends StatelessWidget {
  final Widget child;
  final ShapeBorder form;
  const Glas({super.key, required this.child, this.form = const StadiumBorder()});

  @override
  Widget build(BuildContext context) {
    final f = F.of(context);
    return DecoratedBox(
      decoration: ShapeDecoration(
        shape: form,
        shadows: const [BoxShadow(color: Color(0x1F000000), blurRadius: 32, offset: Offset(0, 8))],
      ),
      child: ClipPath(
        clipper: ShapeBorderClipper(shape: form),
        child: BackdropFilter(
          filter: ImageFilter.blur(sigmaX: 18, sigmaY: 18),
          child: DecoratedBox(
            decoration: ShapeDecoration(
              color: f.glas,
              shape: form is StadiumBorder
                  ? StadiumBorder(side: BorderSide(color: f.glasRand, width: 0.6))
                  : form,
            ),
            child: child,
          ),
        ),
      ),
    );
  }
}

// ===========================================================================
// Ergänzungen für Igeloo Sound
// ===========================================================================

const kBlau = Color(0xFF0088FF);
const kRot = Color(0xFFFF383C);
const kOrange = Color(0xFFFF8D28);
const kGruen = Color(0xFF34C759);
const kTeal = Color(0xFF00C3D0);
const kCyan = Color(0xFF00C0E8);
const kIndigo = Color(0xFF6155F5);
const kGrau = Color(0xFF8E8E93);

/// Zeile mit Schalter. Die ganze Zeile reagiert, nicht nur der Schalter.
class Schalter extends StatelessWidget {
  final IconData icon;
  final Color farbe;
  final String titel;
  final String? untertitel;
  final bool wert;
  final ValueChanged<bool> onChanged;
  const Schalter({super.key, required this.icon, required this.farbe, required this.titel, this.untertitel, required this.wert, required this.onChanged});

  @override
  Widget build(BuildContext context) => MergeSemantics(
        child: Zeile(
          fuehrend: SymbolKachel(icon, farbe),
          titel: titel,
          untertitel: untertitel,
          onTap: () => onChanged(!wert),
          hinten: CupertinoSwitch(value: wert, activeTrackColor: F.of(context).gruen, onChanged: onChanged),
        ),
      );
}