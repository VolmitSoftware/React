import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:clock/clock.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:react_web/host/app_files.dart';
import 'package:react_web/model/action_descriptor.dart';
import 'package:react_web/model/alert_thresholds.dart';
import 'package:react_web/model/config_tree.dart';
import 'package:react_web/model/control_item.dart';
import 'package:react_web/model/health.dart';
import 'package:react_web/model/heatmap.dart';
import 'package:react_web/model/log_line.dart';
import 'package:react_web/model/knob.dart';
import 'package:react_web/model/profiler.dart';
import 'package:react_web/model/range_history.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/model/server_revisions.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/model/snapshot.dart';
import 'package:react_web/sample/sample_fleet.dart';
import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:react_web/service/react_client.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:test/test.dart';

import '../../tool/sample/fleet.dart';
import '../support/test_server.dart';

/// The files of `sample/`, as `tool/sample_data.dart` writes them.
final class _Files extends AppFiles {
  _Files(Map<String, SampleJson> fleet)
    : _texts = <String, String>{
        for (final MapEntry<String, SampleJson> file in fleet.entries)
          'sample/${file.key}.json': jsonEncode(file.value),
      };

  final Map<String, String> _texts;

  @override
  Future<Uint8List> read(String path) async => switch (_texts[path]) {
    final String text => Uint8List.fromList(utf8.encode(text)),
    null => throw MissingFile(path),
  };
}

void main() {
  group('one server', () {
    late DateTime now;
    late TestServer server;
    late ReactClient client;

    /// Runs [body] at the time that the test has set.
    Future<T> at<T>(Future<T> Function() body) =>
        withClock(Clock(() => now), body);

    void open({
      String role = 'admin',
      ServerHealth health = ServerHealth.healthy,
    }) {
      now = DateTime(2026, 11, 20, 14, 30);
      server = TestServer.named('Survival', role: role, health: health);
      client = ReactClient(
        server.credential,
        client: MockClient(server.answer),
      );
    }

    setUp(open);

    test(
      'should answer every read in the shape that the page takes',
      () => at(() async {
        expect((await client.identity()).serverName, 'Survival');
        expect((await client.whoami()).role, 'admin');
        expect(await client.historyCatalog(), isNotEmpty);
        expect(await client.owners(), isNotEmpty);
        await client.ownerCostBreakdown();
        expect(await client.players(), isNotEmpty);
        expect(await client.features(), isNotEmpty);
        expect(await client.tweaks(), isNotEmpty);
        expect(await client.worlds(), isNotEmpty);
        expect(await client.actions(), isNotEmpty);
        await client.incidents();
        await client.environment();
        expect((await client.config()).sections, isNotEmpty);
        await client.pluginApiPacks();
        for (final HeatmapSummary map in await client.heatmaps()) {
          final HeatmapGrid grid = await client.heatmap(map.id, radius: 4);
          expect(grid.label, map.label);
        }
      }),
    );

    test(
      'should move its readings and agree with its charts',
      () => at(() async {
        double read(ServerSnapshot frame) => frame.byId['tick-time']!.value;
        final ServerSnapshot first = await client.metrics();
        now = now.add(const Duration(minutes: 1));
        final ServerSnapshot second = await client.metrics();
        expect(read(second), isNot(read(first)));
        final RangeView hour = (await client.metricRange(
          ChartRange.hour,
          ids: <String>['tick-time'],
        )).view(<String>['tick-time']);
        expect(hour.times, hasLength(ChartRange.buckets));
        expect(
          hour.values['tick-time']!.last,
          closeTo(read(second), read(second) * .1),
        );
      }),
    );

    test(
      'should tell one size of the heap in all its readings',
      () => at(() async {
        for (int step = 0; step < 20; step++) {
          now = now.add(const Duration(minutes: 7));
          final ServerSnapshot frame = await client.metrics();
          double read(String id) => frame.byId[id]!.value;
          final double size = read('jvm-heap-max');
          expect(read('memory-used'), lessThan(size));
          expect(
            read('memory-used') + read('memory-free'),
            closeTo(size, 1024),
          );
          expect(read('memory-used-after-gc'), lessThan(read('memory-used')));
          expect(
            read('jvm-heap-utilization'),
            closeTo(read('memory-used') / size * 100, .1),
          );
        }
      }),
    );

    for (final ServerHealth health in ServerHealth.values) {
      test(
        'should keep to its side of every limit when it is ${health.name}',
        () => at(() async {
          open(health: health);
          final Set<String> seen = <String>{};
          for (int step = 0; step < 200; step++) {
            now = now.add(const Duration(minutes: 13, seconds: 7));
            final ServerSnapshot frame = await client.metrics();
            seen.add(
              <String>[
                for (final HealthMetric metric in HealthMetric.values)
                  metricHealth(
                    metric,
                    frame.byId[metric.samplerId]!.value,
                    AlertThresholds.defaults,
                  ).name,
              ].join(' '),
            );
          }
          expect(seen, hasLength(1));
        }),
      );
    }

    test(
      'should keep what is written for the visit',
      () => at(() async {
        final ControlItem feature = (await client.features()).first;
        final ServerSnapshot before = await client.metrics();
        await client.setFeatureEnabled(feature.id, !feature.enabled);
        expect((await client.feature(feature.id)).enabled, !feature.enabled);
        final ServerSnapshot after = await client.metrics();
        expect(
          after.revisions!.values[RevisionKind.features],
          before.revisions!.values[RevisionKind.features]! + 1,
        );
      }),
    );

    test(
      'should finish an action after it ran',
      () => at(() async {
        final ActionDescriptor action = (await client.actions()).firstWhere(
          (ActionDescriptor each) => !each.destructive,
        );
        final ActionTicket ticket = await client.executeAction(
          action.id,
          params: const <String, Object?>{},
          confirm: false,
        );
        expect(
          (await client.actionTicket(ticket.ticketId)).state,
          ActionTicketState.running,
        );
        final ActionTicketStatus done = await client.actionTicket(
          ticket.ticketId,
        );
        expect(done.state, ActionTicketState.done);
        expect(done.message, contains(action.name));
      }),
    );

    test(
      'should go on with its log and take commands',
      () => at(() async {
        final List<LogLine> lines = await client.logLines();
        expect(lines, isNotEmpty);
        await client.executeConsole('list');
        final List<LogLine> next = await client.logLines(after: lines.last.seq);
        expect(next.last.text, contains('/list'));
      }),
    );

    test(
      'should profile, and keep the result as a snapshot',
      () => at(() async {
        await client.controlProfiler(const ProfilerStart());
        now = now.add(const Duration(seconds: 20));
        expect((await client.profiler()).running, isTrue);
        expect((await client.profilerOwners()).owners, isNotEmpty);
        await client.profilerHot();
        await client.profilerTree();
        await client.profilerThreads();
        final SnapshotMeta made = await client.createSnapshot(
          const SnapshotRequest.profile(label: 'Before the event'),
        );
        expect(
          (await client.snapshots()).map((SnapshotMeta each) => each.label),
          contains('Before the event'),
        );
        expect((await client.snapshot(made.id)).meta.id, made.id);
        final SnapshotExport file = await client.exportSnapshot(made);
        expect(jsonDecode(utf8.decode(gzip.decode(file.bytes))), isA<Map>());
        await client.deleteSnapshot(made.id);
        await expectLater(
          client.snapshot(made.id),
          throwsA(isA<ReactNotFound>()),
        );
      }),
    );

    test(
      'should change settings for an admin and refuse a viewer',
      () => at(() async {
        Iterable<Knob> knobs(ConfigTree tree) =>
            tree.sections.expand((ConfigSection section) => section.nodes);
        final Knob knob = knobs(await client.config())
            .firstWhere((Knob each) => each.value is bool);
        final bool next = !(knob.value! as bool);
        final ConfigTree changed = await client.applyConfig(<String, Object?>{
          knob.key: next,
        });
        expect(
          knobs(changed).firstWhere((Knob each) => each.key == knob.key).value,
          next,
        );
        open(role: 'viewer');
        await expectLater(
          client.applyConfig(<String, Object?>{knob.key: next}),
          throwsA(isA<ReactForbidden>()),
        );
        await expectLater(
          client.executeConsole('list'),
          throwsA(isA<ReactForbidden>()),
        );
      }),
    );
  });

  group('the servers of a page from disk', () {
    final DateTime recorded = DateTime(2026, 11, 20, 14, 30);
    late SampleFleet fleet;
    late http.Client requests;
    late List<ServerCredential> saved;

    setUp(() async {
      fleet = SampleFleet(
        _Files(sampleFleet(recorded)),
        pack: (List<int> bytes) async => gzip.encode(bytes),
      );
      requests = fleet.requests(
        MockClient((http.Request _) async => http.Response('elsewhere', 200)),
      );
      saved = <ServerCredential>[
        for (final Object? entry in await fleet.saved())
          ServerCredential.fromJson(entry! as Map<String, Object?>),
      ];
    });

    ReactClient of(String label) => ReactClient(
      saved.firstWhere((ServerCredential each) => each.label == label),
      client: requests,
    );

    test('should be one in trouble, one that is fine, a proxy and one whose '
        'pairing has ended', () async {
      expect(saved, hasLength(4));
      await of('Survival').metrics();
      await of('Creative').metrics();
      // The proxy counts itself.
      expect((await of('Network').network()).servers, hasLength(3));
      await expectLater(of('Old test').metrics(), throwsA(isA<ReactRevoked>()));
    });

    test(
      'should show the present also long after the recording',
      () => withClock(
        Clock.fixed(recorded.add(const Duration(days: 200))),
        () async {
          final ServerSnapshot frame = await of('Survival').metrics();
          expect(
            frame.at.difference(clock.now()).abs(),
            lessThan(const Duration(seconds: 1)),
          );
          final RangeView hour = (await of('Survival').metricRange(
            ChartRange.hour,
            ids: <String>['tick-time'],
          )).view(<String>['tick-time']);
          expect(
            clock.now().difference(hour.times.last),
            lessThan(const Duration(minutes: 1)),
          );
        },
      ),
    );

    test('should leave every other address to the network', () async {
      final http.Response answer = await requests.get(
        Uri.parse('https://play.example.org/api/v1/ping'),
      );
      expect(answer.body, 'elsewhere');
    });
  });
}
