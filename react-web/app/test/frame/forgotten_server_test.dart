import 'dart:mirrors';

import 'package:react_web/routes/addresses.dart';
import 'package:react_web/state/notifier.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

/// Nobody but a [Notifier] itself can say who still listens to it.
int _listenersOf(Notifier notifier) {
  final InstanceMirror mirror = reflect(notifier);
  final LibraryMirror library = reflectClass(Notifier).owner! as LibraryMirror;
  final Object? listeners = mirror
      .getField(MirrorSystem.getSymbol('_listeners', library))
      .reflectee;
  return (listeners! as List<Object?>).nonNulls.length;
}

void main() {
  for (final String place in <String>[
    '',
    '/metrics',
    '/map',
    '/plugins',
    '/plugins?tab=packs',
    '/tuning',
    '/console',
    '/profiler',
  ]) {
    test('should let go of all when its server is forgotten at "$place"', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[
          TestServer.named('Survival'),
          TestServer.named('Creative', index: 3),
        ],
        address: '/settings',
      );
      tester.wait(const Duration(seconds: 1));
      final List<Notifier> kept = <Notifier>[
        tester.console.preferences,
        tester.console.layout,
        tester.console.fleet.ranges,
        tester.console.roles,
        tester.console.route,
      ];
      final List<int> before = kept.map(_listenersOf).toList();
      tester.go(placeAt(Uri.parse('/server/s1$place')));
      tester.wait(const Duration(seconds: 3));
      tester.page.run(() => tester.console.fleet.remove('s1'));
      tester.wait(const Duration(seconds: 1));
      tester.go(placeAt(Uri.parse('/settings')));
      tester.wait(const Duration(seconds: 1));
      expect(kept.map(_listenersOf).toList(), before);
    });
  }
}
