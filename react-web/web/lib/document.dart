import 'dart:async';
import 'dart:js_interop';

import 'package:react_web/host/react_host.dart' show PageDescription;
import 'package:web/web.dart' as web;

/// What the page says about itself, and what the browser tells it.
final class BrowserDocument {
  BrowserDocument({required this.fromDisk}) {
    const web.EventStreamProvider<web.MouseEvent>('click')
        .forTarget(web.document)
        .listen(_stayOnPage);
  }

  final bool fromDisk;
  StreamSubscription<web.BeforeUnloadEvent>? _closing;

  static final web.MediaQueryList _dark = web.window.matchMedia(
    '(prefers-color-scheme: dark)',
  );

  bool get visible => !web.document.hidden;

  Stream<bool> get visibleChanges =>
      const web.EventStreamProvider<web.Event>('visibilitychange')
          .forTarget(web.document)
          .map((web.Event _) => visible);

  bool get prefersDark => _dark.matches;

  Stream<bool> get prefersDarkChanges =>
      const web.EventStreamProvider<web.MediaQueryListEvent>('change')
          .forTarget(_dark)
          .map((web.MediaQueryListEvent event) => event.matches);

  List<String> get languages => <String>[
    for (final JSString language in web.window.navigator.languages.toDart)
      if (language.toDart.isNotEmpty) language.toDart,
  ];

  void describe(PageDescription page) {
    final web.Element root = web.document.documentElement!;
    root
      ..setAttribute('lang', page.languageTag)
      ..setAttribute('dir', page.rightToLeft ? 'rtl' : 'ltr');
    root.classList
      ..toggle('dark', page.dark)
      ..toggle('light', !page.dark);
    web.document.title = page.title;
    _meta('meta[name="theme-color"]', page.dark ? '#1b1c1f' : '#ffffff');
    _meta('meta[name="description"]', page.description);
    for (final String card in const <String>['property="og', 'name="twitter']) {
      _meta('meta[$card:title"]', page.title);
      _meta('meta[$card:description"]', page.description);
    }
    // A page on disk cannot be installed, and asking for the manifest there
    // is an error in the console.
    if (!fromDisk) {
      web.document
          .getElementById('reactor-manifest')
          ?.setAttribute('href', page.manifest);
    }
  }

  void _meta(String selector, String content) =>
      web.document.querySelector(selector)?.setAttribute('content', content);

  void warnBeforeClose(bool warns) {
    if (!warns) {
      unawaited(_closing?.cancel());
      _closing = null;
      return;
    }
    _closing ??=
        const web.EventStreamProvider<web.BeforeUnloadEvent>('beforeunload')
            .forTarget(web.window)
            .listen((web.BeforeUnloadEvent event) {
              event.preventDefault();
              // Older browsers ask only when this is set.
              event.returnValue = 'ask';
            });
  }

  /// A plain click on an address of the app is a step inside the page, which
  /// the control itself takes. With Ctrl, Cmd or the middle button the
  /// browser opens another tab as usual.
  void _stayOnPage(web.MouseEvent event) {
    if (event.button != 0 ||
        event.ctrlKey ||
        event.metaKey ||
        event.shiftKey ||
        event.altKey) {
      return;
    }
    final web.EventTarget? target = event.target;
    if (target == null || !target.isA<web.Element>()) return;
    final web.Element? link = (target as web.Element).closest('a[href]');
    if (link == null || !link.isA<web.HTMLAnchorElement>()) return;
    final web.HTMLAnchorElement anchor = link as web.HTMLAnchorElement;
    if (anchor.target.isNotEmpty || anchor.hasAttribute('download')) return;
    final bool inside = fromDisk
        ? anchor.getAttribute('href')!.startsWith('#')
        : anchor.origin == web.window.location.origin;
    if (inside) event.preventDefault();
  }
}
