library;

import 'package:test/test.dart';

import 'package:react_web/model/alert.dart';
import 'package:react_web/model/alert_thresholds.dart';
import 'package:react_web/state/alert_store.dart';
import 'package:react_web/state/memory_fleet_storage.dart';

FleetAlert _alert(
  String serverId,
  String metricId, {
  AlertSeverity severity = AlertSeverity.warning,
  DateTime? firstSeen,
}) {
  final DateTime ts = firstSeen ?? DateTime(2026, 6, 28, 12, 0, 0);
  return FleetAlert(
    serverId: serverId,
    serverName: serverId,
    metricId: metricId,
    severity: severity,
    title: 'Test',
    message: 'msg',
    value: 1.0,
    threshold: 0.5,
    firstSeen: ts,
    lastSeen: ts,
  );
}

void main() {
  group('AlertStore.acknowledge', () {
    test('persists across store instances', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      AlertStore(storage).acknowledge(<String>['s1/x']);
      expect(AlertStore(storage).isAcknowledged('s1/x'), isTrue);
    });
  });

  group('AlertStore.thresholds persistence', () {
    test('empty storage returns AlertThresholds.defaults', () {
      final AlertStore store = AlertStore(InMemoryFleetStorage());
      expect(
        store.thresholds.tpsWarn,
        equals(AlertThresholds.defaults.tpsWarn),
      );
    });

    test('thresholds setter persists across store instances', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      AlertStore(storage).thresholds = AlertThresholds.defaults.copyWith(
        tpsWarn: 19.0,
      );
      expect(AlertStore(storage).thresholds.tpsWarn, equals(19.0));
    });
  });

  group('AlertStore.reconcile', () {
    test('keeps an acknowledged alert in the list', () {
      final AlertStore store = AlertStore(InMemoryFleetStorage())
        ..acknowledge(<String>['s1/x']);
      final List<FleetAlert> live = store.reconcile(<FleetAlert>[
        _alert('s1', 'x'),
        _alert('s1', 'y'),
      ]);
      expect(live.map((FleetAlert a) => a.key), <String>['s1/x', 's1/y']);
    });

    test('counts what an older version cleared as acknowledged', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write(AlertStore.resolvedKey, '["s1/x"]');
      final AlertStore store = AlertStore(storage);
      expect(store.isAcknowledged('s1/x'), isTrue);
      store.reopen(<String>['s1/x']);
      expect(AlertStore(storage).isAcknowledged('s1/x'), isFalse);
    });

    test('an alert that ended and came back counts again', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write(AlertStore.resolvedKey, '["s1/y"]');
      final AlertStore store = AlertStore(storage)
        ..acknowledge(<String>['s1/x']);
      store.reconcile(const <FleetAlert>[], reporting: <String>{'s1'});
      expect(AlertStore(storage).isAcknowledged('s1/x'), isFalse);
      expect(AlertStore(storage).isAcknowledged('s1/y'), isFalse);
    });

    test('a server without data keeps its marks', () {
      final AlertStore store = AlertStore(InMemoryFleetStorage())
        ..acknowledge(<String>['s1/x']);
      store.reconcile(const <FleetAlert>[], reporting: <String>{'s2'});
      expect(store.isAcknowledged('s1/x'), isTrue);
    });

    test('orders critical before warning, then the oldest first', () {
      final AlertStore store = AlertStore(InMemoryFleetStorage());
      final List<FleetAlert> live = store.reconcile(<FleetAlert>[
        _alert('s1', 'young', firstSeen: DateTime(2026, 6, 28, 13)),
        _alert('s1', 'old', firstSeen: DateTime(2026, 6, 28, 11)),
        _alert('s1', 'tps', severity: AlertSeverity.critical),
      ]);
      expect(live.map((FleetAlert a) => a.metricId), <String>[
        'tps',
        'old',
        'young',
      ]);
    });
  });

  group('AlertStore with two tabs', () {
    test('keeps what the other tab acknowledged in the meantime', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      final AlertStore first = AlertStore(storage);
      final AlertStore second = AlertStore(storage);
      first.acknowledge(<String>['s1/x']);
      second.acknowledge(<String>['s1/y']);
      expect(AlertStore(storage).isAcknowledged('s1/x'), isTrue);
      expect(AlertStore(storage).isAcknowledged('s1/y'), isTrue);
      first.reload();
      expect(first.isAcknowledged('s1/y'), isTrue);
    });
  });

  group('AlertStore.clearServer', () {
    test('removes only the selected server persisted alert state', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write(AlertStore.resolvedKey, '["s1/mspt","s2/mspt"]');
      AlertStore(storage)
        ..acknowledge(<String>['s1/tps', 's2/tps'])
        ..clearServer('s1');

      final AlertStore reloaded = AlertStore(storage);
      expect(reloaded.isAcknowledged('s1/tps'), isFalse);
      expect(reloaded.isAcknowledged('s1/mspt'), isFalse);
      expect(reloaded.isAcknowledged('s2/tps'), isTrue);
      expect(reloaded.isAcknowledged('s2/mspt'), isTrue);
    });
  });

  group('AlertStore.reconcile firstSeen preservation', () {
    test('earliest firstSeen is preserved across reconcile calls', () {
      final AlertStore store = AlertStore(InMemoryFleetStorage());
      final DateTime t1 = DateTime(2026, 6, 28, 10, 0, 0);
      final DateTime t2 = DateTime(2026, 6, 28, 12, 0, 0);
      store.reconcile(<FleetAlert>[_alert('s1', 'x', firstSeen: t1)]);
      final List<FleetAlert> second = store.reconcile(<FleetAlert>[
        _alert('s1', 'x', firstSeen: t2),
      ]);
      expect(second.first.firstSeen, equals(t1));
    });
  });

  group('AlertStore corrupt storage', () {
    test('corrupt acked value constructs without throwing', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      storage.write('reactor.alerts.acked', 'NOT_JSON{{{{');
      expect(() => AlertStore(storage), returnsNormally);
    });

    test('corrupt acked value results in empty acked set', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      storage.write('reactor.alerts.acked', 'NOT_JSON{{{{');
      final AlertStore store = AlertStore(storage);
      expect(store.isAcknowledged('anything'), isFalse);
    });

    test('corrupt thresholds value results in defaults', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      storage.write('reactor.alerts.thresholds', 'NOT_JSON{{{{');
      final AlertStore store = AlertStore(storage);
      expect(
        store.thresholds.tpsWarn,
        equals(AlertThresholds.defaults.tpsWarn),
      );
    });
  });
}
