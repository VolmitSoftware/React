/// What only the browser can do, behind one interface.
library;

import 'dart:typed_data';

import 'package:arcane_ui/arcane_ui.dart' show RouteHistory;
import 'package:http/http.dart' as http;
import 'package:mcp_link/mcp_link.dart' show LinkHost;

import '../model/heatmap.dart';
import '../model/server_credential.dart';
import '../plot/palette.dart';
import '../service/react_log_socket_interface.dart';
import '../service/react_socket_interface.dart';
import '../service/relay_connection_interface.dart';
import '../state/fleet_storage.dart';
import '../state/polled.dart' show PageSight;
import 'app_files.dart';

/// One object for the life of the page.
abstract interface class ReactHost implements PageSight {
  AppFiles get files;
  RouteHistory get history;

  /// What leads to a program on this computer.
  LinkHost get link;

  /// Scheme, host and port of the page, for the setup line of a server.
  /// `null` as a word when the page was opened from disk.
  String get origin;
  bool get fromDisk;

  /// Whether the answers of the servers are made up. Only on a page from disk,
  /// which cannot reach a real one.
  bool get samples;

  /// `localStorage`.
  FleetStorage get kept;

  /// `sessionStorage`, gone with the tab.
  FleetStorage get tab;

  /// False once the browser has refused to store something. It then lives as
  /// long as the page.
  bool get keeps;

  /// Keys of [kept] that another tab has written or removed.
  Stream<String> get keptChanges;

  http.Client requests();

  /// Null when this server has no socket and has to be asked instead.
  IMetricsSocket? metricsSocket(ServerCredential credential);
  ILogSocket? logSocket(ServerCredential credential);
  IRelayConnection relay(String url, String fingerprint);

  /// Lets a person pick a file of [types], such as `.json`. Null when they
  /// cancel. Throws when the file cannot be read.
  Future<PickedText?> pickText(List<String> types);
  Future<bool> saveFile(String name, String type, Uint8List bytes);
  Future<bool> copyText(String text);
  Stream<List<int>> inflate(Uint8List bytes);
  Future<Uint8List> deflate(Uint8List bytes);

  /// [grid] as a PNG under a line with [title].
  Future<Uint8List?> mapPicture(
    HeatmapGrid grid,
    MapPalette palette,
    String title,
  );

  /// The languages that the browser asks for, best first.
  List<String> get languages;
  bool get prefersDark;
  Stream<bool> get prefersDarkChanges;

  /// "Chrome on macOS". A server lists its pairings by it.
  String get browserName;
  void describe(PageDescription page);

  /// Whether the browser asks before the page closes.
  void warnBeforeClose(bool warns);
  FrameBeat beat(void Function() paint);
}

/// A text file that a person picked.
final class PickedText {
  const PickedText(this.name, this.text);

  final String name;
  final String text;
}

/// What the document says about itself.
final class PageDescription {
  const PageDescription({
    required this.languageTag,
    required this.title,
    required this.description,
    required this.manifest,
    required this.rightToLeft,
    required this.dark,
  });

  final String languageTag;
  final String title;
  final String description;

  /// The path of the manifest below the page.
  final String manifest;
  final bool rightToLeft;
  final bool dark;
}

/// Runs its paint once before the next frame, and not while the page is
/// hidden.
abstract interface class FrameBeat {
  void schedule();
  void dispose();
}
