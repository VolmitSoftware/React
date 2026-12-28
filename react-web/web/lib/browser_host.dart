import 'dart:convert';
import 'dart:typed_data';

import 'package:arcane_ui/arcane_ui.dart' show RouteHistory;
import 'package:http/http.dart' as http;
import 'package:mcp_link/mcp_link.dart' show LinkHost;
import 'package:mcp_link/web.dart';
import 'package:react_web/host/app_files.dart';
import 'package:react_web/host/react_host.dart';
import 'package:react_web/model/heatmap.dart';
import 'package:react_web/model/pairing_link.dart' as pairing;
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/plot/palette.dart';
import 'package:react_web/sample/sample_fleet.dart' deferred as recorded;
import 'package:react_web/sample/samples.dart';
import 'package:react_web/service/react_log_socket_interface.dart';
import 'package:react_web/service/react_socket_interface.dart';
import 'package:react_web/service/relay_connection_interface.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/fleet_storage.dart';
import 'package:web/web.dart' as web;

import 'app_files.dart';
import 'document.dart';
import 'files.dart' as disk;
import 'frames.dart';
import 'gzip.dart' as gzip;
import 'map_picture.dart' as picture;
import 'page_history.dart';
import 'relay_socket.dart';
import 'sockets.dart';
import 'storage.dart';

/// The page in a browser, hosted or opened from disk.
final class BrowserHost implements ReactHost {
  final PageHistory _history = PageHistory();
  final BrowserStorage _kept = BrowserStorage.kept();
  final BrowserStorage _tab = BrowserStorage.tab();
  late final BrowserDocument _document = BrowserDocument(fromDisk: fromDisk);

  @override
  final LinkHost link = BrowserLink('react');

  @override
  AppFiles get files => const BrowserFiles();

  @override
  RouteHistory get history => _history;

  /// A page on disk names itself `null` to a server.
  @override
  String get origin => fromDisk ? 'null' : web.window.location.origin;

  @override
  bool get fromDisk => _history.fromDisk;

  @override
  bool get samples => fromDisk;

  Samples? _samples;

  /// A page on disk starts with servers to look at, once. Whoever forgets
  /// them all does not get them back.
  Future<void> keepSamples() async {
    if (!samples) return;
    await recorded.loadLibrary();
    final Samples fleet = recorded.SampleFleet(files, pack: deflate);
    _samples = fleet;
    if (_kept.read(FleetManager.storageKey) != null) return;
    _kept.write(FleetManager.storageKey, jsonEncode(await fleet.saved()));
  }

  @override
  FleetStorage get kept => _kept;

  @override
  FleetStorage get tab => _tab;

  @override
  bool get keeps => _kept.keeps;

  @override
  Stream<String> get keptChanges => _kept.changes;

  @override
  bool get visible => _document.visible;

  @override
  Stream<bool> get visibleChanges => _document.visibleChanges;

  @override
  http.Client requests() => _samples?.requests(http.Client()) ?? http.Client();

  @override
  IMetricsSocket? metricsSocket(ServerCredential credential) =>
      Samples.answers(credential.host)
      ? null
      : BrowserMetricsSocket(credential);

  @override
  ILogSocket? logSocket(ServerCredential credential) =>
      Samples.answers(credential.host) ? null : BrowserLogSocket(credential);

  @override
  IRelayConnection relay(String url, String fingerprint) =>
      BrowserRelay(url, fingerprint);

  @override
  Future<PickedText?> pickText(List<String> types) => disk.pickText(types);

  @override
  Future<bool> saveFile(String name, String type, Uint8List bytes) =>
      disk.saveFile(name, type, bytes);

  @override
  Future<bool> copyText(String text) => disk.copyText(text);

  @override
  Stream<List<int>> inflate(Uint8List bytes) => gzip.inflate(bytes);

  @override
  Future<Uint8List> deflate(Uint8List bytes) => gzip.deflate(bytes);

  @override
  Future<Uint8List?> mapPicture(
    HeatmapGrid grid,
    MapPalette palette,
    String title,
  ) => picture.mapPicture(grid, palette, title);

  @override
  List<String> get languages => _document.languages;

  @override
  bool get prefersDark => _document.prefersDark;

  @override
  Stream<bool> get prefersDarkChanges => _document.prefersDarkChanges;

  @override
  String get browserName => pairing.browserName(web.window.navigator.userAgent);

  @override
  void describe(PageDescription page) => _document.describe(page);

  @override
  void warnBeforeClose(bool warns) => _document.warnBeforeClose(warns);

  @override
  FrameBeat beat(void Function() paint) => BrowserBeat(paint, visibleChanges);
}
