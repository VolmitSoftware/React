import 'dart:async';

import 'package:clock/clock.dart';
import 'package:fake_async/fake_async.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/ages_clock.dart';
import 'package:react_web/state/polled.dart';
import 'package:test/test.dart';

final class _Sight implements PageSight {
  final StreamController<bool> _changes = StreamController<bool>.broadcast(
    sync: true,
  );
  bool _visible = true;

  @override
  bool get visible => _visible;

  set visible(bool next) {
    _visible = next;
    _changes.add(next);
  }

  @override
  Stream<bool> get visibleChanges => _changes.stream;
}

const Duration _every = Duration(seconds: 5);

void main() {
  late _Sight sight;
  int reads = 0;
  Object? refuses;
  Completer<int>? waits;

  setUp(() {
    sight = _Sight();
    reads = 0;
    refuses = null;
    waits = null;
  });

  Future<int> read() async {
    reads++;
    if (refuses case final Object error) throw error;
    return waits?.future ?? reads;
  }

  void run(void Function(FakeAsync time, Polled<int> polled) body) => fakeAsync(
    (FakeAsync time) {
      final Polled<int> polled = Polled<int>(read, every: _every, sight: sight);
      body(time, polled);
      polled.dispose();
      time.flushMicrotasks();
      expect(time.pendingTimers, isEmpty);
    },
  );

  test('should read at once and then again and again', () {
    run((FakeAsync time, Polled<int> polled) {
      polled.start();
      time.flushMicrotasks();
      expect(polled.value, 1);
      time.elapse(_every * 2);
      expect(polled.value, 3);
      polled.stop();
      time.elapse(_every * 2);
      expect(reads, 3);
    });
  });

  test('should wait for the answer before it asks again', () {
    run((FakeAsync time, Polled<int> polled) {
      waits = Completer<int>();
      polled.start();
      time.elapse(_every * 4);
      expect(reads, 1);
      expect(polled.loading, isTrue);
      waits!.complete(7);
      waits = null;
      time.flushMicrotasks();
      expect(polled.value, 7);
      expect(polled.loading, isFalse);
    });
  });

  test('should join a read that is under way', () {
    run((FakeAsync time, Polled<int> polled) {
      waits = Completer<int>();
      polled.now().ignore();
      polled.now().ignore();
      time.flushMicrotasks();
      expect(reads, 1);
      waits!.complete(1);
      time.flushMicrotasks();
    });
  });

  test('should keep the last value and its age when a read fails', () {
    run((FakeAsync time, Polled<int> polled) {
      polled.start();
      time.flushMicrotasks();
      final DateTime? at = polled.readAt;
      final int stamp = polled.stamp;
      refuses = StateError('no');
      time.elapse(_every);
      expect(polled.value, 1);
      expect(polled.stale, isTrue);
      expect(polled.readAt, at);
      expect(polled.stamp, stamp);
      refuses = null;
      time.elapse(_every);
      expect(polled.stale, isFalse);
      expect(polled.stamp, stamp + 1);
    });
  });

  test('should rest while the page is hidden and catch up after', () {
    run((FakeAsync time, Polled<int> polled) {
      polled.start();
      time.flushMicrotasks();
      sight.visible = false;
      time.elapse(_every * 3);
      expect(reads, 1);
      sight.visible = true;
      time.flushMicrotasks();
      expect(reads, 2);
    });
  });

  test('should not ask again on its own once the pairing has ended', () {
    run((FakeAsync time, Polled<int> polled) {
      polled.start();
      time.flushMicrotasks();
      refuses = const ReactRevoked();
      time.elapse(_every);
      expect(polled.stale, isTrue);
      expect(reads, 2);
      time.elapse(_every * 4);
      sight
        ..visible = false
        ..visible = true;
      polled
        ..stop()
        ..start();
      time.elapse(_every * 4);
      expect(reads, 2);

      refuses = null;
      polled.now().ignore();
      time.elapse(_every);
      expect(polled.stale, isFalse);
      expect(reads, 4, reason: 'an answer sets it going again');
    });
  });

  test('should not ask again for what is still fresh', () {
    run((FakeAsync time, Polled<int> polled) {
      polled.start();
      time.flushMicrotasks();
      polled.stop();
      time.elapse(const Duration(seconds: 2));
      polled.start();
      time.flushMicrotasks();
      expect(reads, 1);
      time.elapse(const Duration(seconds: 3));
      expect(reads, 2);
    });
  });

  test('should prefer what it is told to a read that began before', () {
    run((FakeAsync time, Polled<int> polled) {
      polled.start();
      time.elapse(_every);
      expect(polled.value, 2);
      waits = Completer<int>();
      time.elapse(_every);
      expect(polled.loading, isTrue);
      polled.put(40);
      expect(polled.value, 40);
      waits!.complete(3);
      time.flushMicrotasks();
      expect((polled.value, polled.loading), (40, false));

      waits = null;
      time.elapse(_every);
      expect(polled.value, 4);
      time.elapse(_every ~/ 2);
      polled.put(50);
      time.elapse(_every ~/ 2);
      expect(polled.value, 50, reason: 'it is as fresh as a read');
    });
  });

  test('should take over another pace at once', () {
    run((FakeAsync time, Polled<int> polled) {
      polled.start();
      time.flushMicrotasks();
      polled.every = const Duration(seconds: 1);
      time.elapse(const Duration(seconds: 1));
      expect(reads, 2);
    });
  });

  group('AgesClock', () {
    test('should run only while somebody listens and the page shows', () {
      fakeAsync((FakeAsync time) {
        final AgesClock ages = AgesClock(sight);
        int told = 0;
        void hear() => told++;
        expect(time.pendingTimers, isEmpty);
        ages.addListener(hear);
        time.elapse(AgesClock.every);
        expect(told, 1);
        sight.visible = false;
        time.elapse(AgesClock.every * 5);
        expect(told, 1);
        sight.visible = true;
        expect(told, 2);
        ages.removeListener(hear);
        expect(time.pendingTimers, isEmpty);
        ages.dispose();
      }, initialTime: clock.now());
    });
  });
}
