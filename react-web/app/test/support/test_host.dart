import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:arcane_ui/arcane_ui.dart' show MemoryHistory, RouteHistory;
import 'package:http/http.dart' as http;
import 'package:react_web/host/app_files.dart';
import 'package:react_web/host/react_host.dart';
import 'package:react_web/mcp/surface.dart';
import 'package:react_web/model/heatmap.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/plot/palette.dart';
import 'package:react_web/service/react_log_socket_interface.dart';
import 'package:react_web/service/react_socket_interface.dart';
import 'package:react_web/service/relay_connection_interface.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/fleet_storage.dart';

import '../../../mcp_link/tool/build.dart';
import 'gzip_io.dart';
import 'test_link.dart';
import 'test_relay.dart';
import 'test_server.dart';

/// The browser for tests: everything in memory, and the servers of the test
/// behind it.
final class TestHost implements ReactHost {
  TestHost({
    List<TestServer> servers = const <TestServer>[],
    String address = '/',
    Map<String, String> kept = const <String, String>{},
    this.fromDisk = false,
    this.samples = false,
    this.languages = const <String>['en-US'],
    this.prefersDark = false,
  }) : servers = List<TestServer>.of(servers),
       history = MemoryHistory(Uri.parse(address)),
       kept = TestStorage(<String, String>{
         if (servers.isNotEmpty)
           FleetManager.storageKey: jsonEncode(<Object?>[
             for (final TestServer server in servers)
               server.credential.toJson(),
           ]),
         ...kept,
       });

  final List<TestServer> servers;

  @override
  final TestLink link = TestLink();

  @override
  final RouteHistory history;
  @override
  final TestStorage kept;
  @override
  final TestStorage tab = TestStorage(<String, String>{});
  @override
  final bool fromDisk;
  @override
  final bool samples;
  @override
  final List<String> languages;

  final StreamController<String> _keptChanges =
      StreamController<String>.broadcast(sync: true);
  final StreamController<bool> _sight = StreamController<bool>.broadcast(
    sync: true,
  );
  final StreamController<bool> _dark = StreamController<bool>.broadcast(
    sync: true,
  );

  /// The file that a person picks next, and those that were saved.
  PickedText? picks;
  final Map<String, Uint8List> saved = <String, Uint8List>{};
  final List<String> copied = <String>[];
  bool copies = true;
  bool saves = true;

  /// What the page last said about itself.
  PageDescription? description;
  bool warns = false;

  bool _visible = true;

  /// The files of the page that do not load, such as `languages/fr_FR.json`.
  final Set<String> missing = <String>{};

  @override
  late final AppFiles files = TestFiles(missing);

  @override
  String get origin => fromDisk ? 'null' : 'https://react.test';

  @override
  bool get keeps => !kept.refuses;

  @override
  Stream<String> get keptChanges => _keptChanges.stream;

  /// Another tab writes [key].
  void writeElsewhere(String key, String value) {
    kept.write(key, value);
    _keptChanges.add(key);
  }

  @override
  bool get visible => _visible;

  set visible(bool next) {
    _visible = next;
    _sight.add(next);
  }

  @override
  Stream<bool> get visibleChanges => _sight.stream;

  @override
  http.Client requests() => _TestClient(servers);

  @override
  IMetricsSocket? metricsSocket(ServerCredential credential) => null;

  @override
  ILogSocket? logSocket(ServerCredential credential) => null;

  @override
  IRelayConnection relay(String url, String fingerprint) {
    final TestServer server = servers.firstWhere(
      (TestServer each) => each.relayKey?.fingerprint == fingerprint,
    );
    return TestRelay(server, server.relayKey!);
  }

  @override
  Future<PickedText?> pickText(List<String> types) async => picks;

  @override
  Future<bool> saveFile(String name, String type, Uint8List bytes) async {
    if (saves) saved[name] = bytes;
    return saves;
  }

  @override
  Future<bool> copyText(String text) async {
    if (copies) copied.add(text);
    return copies;
  }

  /// How large a file from a server gets once it is unpacked, null for its
  /// own size.
  int? unpacksTo;

  @override
  Stream<List<int>> inflate(Uint8List bytes) => switch (unpacksTo) {
    final int length => Stream<List<int>>.value(Uint8List(length)),
    null => inflateGzip(bytes),
  };

  @override
  Future<Uint8List> deflate(Uint8List bytes) async =>
      Uint8List.fromList(gzip.encode(bytes));

  @override
  Future<Uint8List?> mapPicture(
    HeatmapGrid grid,
    MapPalette palette,
    String title,
  ) async => Uint8List.fromList(utf8.encode(title));

  @override
  bool prefersDark;

  @override
  Stream<bool> get prefersDarkChanges => _dark.stream;

  /// The computer turns dark or light.
  void turn({required bool dark}) {
    prefersDark = dark;
    _dark.add(dark);
  }

  @override
  String get browserName => 'Chrome on macOS';

  @override
  void describe(PageDescription page) => description = page;

  @override
  void warnBeforeClose(bool warns) => this.warns = warns;

  @override
  FrameBeat beat(void Function() paint) => _TimerBeat(this, paint);
}

final class TestStorage implements FleetStorage {
  TestStorage(this.values);

  final Map<String, String> values;

  /// The browser refuses to store anything.
  bool refuses = false;

  @override
  String? read(String key) => values[key];

  @override
  void write(String key, String value) => values[key] = value;

  @override
  void remove(String key) => values.remove(key);
}

/// The files of the page as the build lays them out.
final class TestFiles extends AppFiles {
  const TestFiles([this._missing = const <String>{}]);

  final Set<String> _missing;

  static const List<String> _areas = <String>[
    'shared',
    'servers',
    'watch',
    'code',
    'operate',
  ];

  @override
  Future<Uint8List> read(String path) async {
    if (_missing.contains(path)) throw MissingFile(path);
    if (path == reactSurface.file) {
      return utf8.encode(programOf(reactSurface));
    }
    final RegExpMatch? language = RegExp(r'^languages/([^/]+)\.json$')
        .firstMatch(path);
    if (language != null) {
      final Map<String, Object?> texts = <String, Object?>{};
      for (final String area in _areas) {
        final File file = File('../languages/${language[1]}/$area.json');
        if (!file.existsSync()) throw MissingFile(path);
        texts.addAll(
          jsonDecode(file.readAsStringSync()) as Map<String, Object?>,
        );
      }
      return utf8.encode(jsonEncode(texts));
    }
    final File file = File('../web/web/$path');
    if (!file.existsSync()) throw MissingFile(path);
    return file.readAsBytesSync();
  }
}

/// Paints with the next frame, and never while the page is out of sight.
final class _TimerBeat implements FrameBeat {
  _TimerBeat(this._host, this._paint) {
    _sight = _host.visibleChanges.listen((bool visible) {
      if (visible && _due) schedule();
    });
  }

  final TestHost _host;
  final void Function() _paint;
  late final StreamSubscription<bool> _sight;
  Timer? _timer;
  bool _due = false;

  @override
  void schedule() {
    _due = true;
    if (!_host.visible) return;
    _timer ??= Timer(const Duration(milliseconds: 16), () {
      _timer = null;
      if (!_host.visible) return;
      _due = false;
      _paint();
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    _sight.cancel().ignore();
  }
}

final class _TestClient extends http.BaseClient {
  _TestClient(this._servers);

  final List<TestServer> _servers;

  @override
  Future<http.StreamedResponse> send(http.BaseRequest request) async {
    for (final TestServer server in _servers) {
      if (server.host != request.url.host) continue;
      final http.Response answer = await server.answer(request as http.Request);
      return http.StreamedResponse(
        Stream<List<int>>.value(answer.bodyBytes),
        answer.statusCode,
        headers: answer.headers,
        request: request,
      );
    }
    throw http.ClientException('No such server', request.url);
  }
}
