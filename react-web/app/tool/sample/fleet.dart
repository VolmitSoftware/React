import 'package:react_web/sample/sample_metrics.dart' show SampleJson;

import '../fake_server/plugin_source.dart';
import '../fake_server/server_profile.dart';
import 'record.dart';

/// The servers of a page that was opened from disk: one in trouble, one that
/// is fine, a proxy whose second server never answers, and one whose pairing
/// has ended. File name to content, `index` among them.
Map<String, SampleJson> sampleFleet(DateTime at) {
  final PluginControlSource controls = PluginControlSource.read(
    PluginControlSource.defaultContent(),
  );
  const FakeServerProfile survival = FakeServerProfile(
    0,
    playerCount: 86,
    health: ServerHealth.critical,
  );
  const FakeServerProfile creative = FakeServerProfile(3, playerCount: 12);
  const FakeServerProfile proxy = FakeServerProfile(
    7,
    playerCount: 64,
    label: 'Network',
    brand: 'Velocity',
  );
  const FakeServerProfile skyblock = FakeServerProfile(
    1,
    playerCount: 61,
    health: ServerHealth.degraded,
  );
  const FakeServerProfile minigames = FakeServerProfile(4);
  const FakeServerProfile old = FakeServerProfile(
    5,
    label: 'Old test',
    health: ServerHealth.healthy,
  );

  SampleJson record(FakeServerProfile profile, {String? ended}) =>
      recordServer(profile, at: at, controls: controls, ended: ended);

  final SampleJson network = recordProxy(
    proxy,
    const <(FakeServerProfile, {bool answers})>[
      (skyblock, answers: true),
      (minigames, answers: false),
    ],
    at: at,
    controls: controls,
  );
  final SampleJson behind = record(skyblock);
  // Servers behind a proxy are reached with the pairing of the proxy.
  behind['token'] = network['token'];

  const Map<String, FakeServerProfile> saved = <String, FakeServerProfile>{
    'survival.sample': survival,
    'creative.sample': creative,
    'network.sample': proxy,
    'old.sample': old,
  };
  return <String, SampleJson>{
    'survival': record(survival),
    'creative': record(creative),
    'network': network,
    'skyblock': behind,
    'old': record(old, ended: 'token_revoked'),
    'index': <String, Object?>{
      'saved': <SampleJson>[
        for (final MapEntry<String, FakeServerProfile> entry in saved.entries)
          sampleCredential(entry.value, entry.key).toJson(),
      ],
      'hosts': <String, Object?>{
        'survival.sample': const <String, Object?>{'': 'survival'},
        'creative.sample': const <String, Object?>{'': 'creative'},
        'network.sample': <String, Object?>{
          '': 'network',
          memberPath(skyblock): 'skyblock',
          memberPath(minigames): null,
        },
        'old.sample': const <String, Object?>{'': 'old'},
      },
    },
  };
}
