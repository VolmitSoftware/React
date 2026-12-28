import 'package:arcane_ui/arcane_ui.dart';

/// Which part of the page has colours of its own.
enum PartLook {
  /// A switch among many others, of which only those that are off stand out.
  marksOff,

  /// The button in a message is not the main one of the page.
  message,

  /// In the dark the button that loses something is as full as the main one.
  /// The page needs the light red of the theme for its letters.
  danger,
}

/// Gives the controls in [child] other colours than the theme of the page.
class PartTheme extends StatelessWidget {
  const PartTheme(this.look, {required this.child, super.key});

  final PartLook look;
  final Widget child;

  static final Map<PartLook, Expando<ArcaneTheme>> _known =
      <PartLook, Expando<ArcaneTheme>>{
        for (final PartLook look in PartLook.values)
          look: Expando<ArcaneTheme>(),
      };

  /// [theme] with the colours of [look], the same object each time.
  static ArcaneTheme of(ArcaneTheme theme, PartLook look) =>
      _known[look]![theme] ??= _draw(theme, look);

  static ArcaneTheme _draw(ArcaneTheme theme, PartLook look) {
    final ThemePalette p = theme.colors.roles!;
    final Palette colors = Palette.fromThemePalette(switch (look) {
      PartLook.marksOff => _with(
        p,
        primary: p.mutedForeground,
        onPrimary: p.background,
        secondary: p.primaryContainer,
      ),
      PartLook.message => _with(
        p,
        primary: p.secondary,
        onPrimary: p.secondaryForeground,
      ),
      PartLook.danger =>
        p.isDark ? _with(p, danger: 0xffb42318, onDanger: 0xffffffff) : p,
    });
    return theme.recolor(theme.name, colors: colors, darkColors: colors);
  }

  static ThemePalette _with(
    ThemePalette p, {
    int? primary,
    int? onPrimary,
    int? secondary,
    int? danger,
    int? onDanger,
  }) => ThemePalette(
    isDark: p.isDark,
    background: p.background,
    backgroundSecondary: p.backgroundSecondary,
    backgroundTertiary: p.backgroundTertiary,
    foreground: p.foreground,
    card: p.card,
    cardForeground: p.cardForeground,
    cardHover: p.cardHover,
    popover: p.popover,
    popoverForeground: p.popoverForeground,
    primary: primary ?? p.primary,
    primaryForeground: onPrimary ?? p.primaryForeground,
    primaryContainer: p.primaryContainer,
    secondary: secondary ?? p.secondary,
    secondaryForeground: p.secondaryForeground,
    secondaryContainer: p.secondaryContainer,
    accent: p.accent,
    accentForeground: p.accentForeground,
    accentHover: p.accentHover,
    accentContainer: p.accentContainer,
    muted: p.muted,
    mutedForeground: p.mutedForeground,
    destructive: danger ?? p.destructive,
    destructiveForeground: onDanger ?? p.destructiveForeground,
    destructiveHover: danger ?? p.destructiveHover,
    destructiveContainer: p.destructiveContainer,
    success: p.success,
    successForeground: p.successForeground,
    successHover: p.successHover,
    successContainer: p.successContainer,
    warning: p.warning,
    warningForeground: p.warningForeground,
    warningHover: p.warningHover,
    warningContainer: p.warningContainer,
    info: p.info,
    infoForeground: p.infoForeground,
    infoHover: p.infoHover,
    infoContainer: p.infoContainer,
    border: p.border,
    input: p.input,
    ring: p.ring,
    overlay: p.overlay,
    navbar: p.navbar,
    codeBackground: p.codeBackground,
    textInks: p.textInks,
  );

  @override
  Widget build(BuildContext context) =>
      Theme(data: of(context.theme, look), child: child);
}
