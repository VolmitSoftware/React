library;

import 'dart:convert';

import 'package:clock/clock.dart';

import '../localization/reactor_text.dart';
import '../localization/text/servers_text.dart';
import '../model/server_credential.dart';

class FleetParseResult {
  final List<ServerCredential> servers;
  final int skipped;
  final String? error;

  const FleetParseResult({
    required this.servers,
    required this.skipped,
    this.error,
  });

  bool get ok => error == null;
}

String buildFleetExportJson(List<ServerCredential> servers) {
  final Map<String, Object> envelope = <String, Object>{
    'kind': 'reactor-fleet',
    'version': 1,
    'exportedAt': clock.now().millisecondsSinceEpoch,
    'servers': servers.map((ServerCredential c) => c.toJson()).toList(),
  };
  return jsonEncode(envelope);
}

FleetParseResult parseFleetImportJson(String raw) {
  Object? decoded;
  try {
    decoded = jsonDecode(raw);
  } on Object {
    return FleetParseResult(
      servers: const <ServerCredential>[],
      skipped: 0,
      error: reactorText(ServersText.fleetImportInvalidJson),
    );
  }
  if (decoded is! Map<String, Object?>) {
    return FleetParseResult(
      servers: const <ServerCredential>[],
      skipped: 0,
      error: reactorText(ServersText.fleetImportInvalidFile),
    );
  }
  if (decoded['kind'] != 'reactor-fleet') {
    return FleetParseResult(
      servers: const <ServerCredential>[],
      skipped: 0,
      error: reactorText(ServersText.fleetImportWrongKind),
    );
  }
  final Object? rawList = decoded['servers'];
  if (rawList is! List<Object?>) {
    return FleetParseResult(
      servers: const <ServerCredential>[],
      skipped: 0,
      error: reactorText(ServersText.fleetImportInvalidServerList),
    );
  }
  final List<ServerCredential> valid = <ServerCredential>[];
  int skipped = 0;
  for (final Object? item in rawList) {
    if (item is! Map<String, Object?>) {
      skipped++;
      continue;
    }
    try {
      valid.add(ServerCredential.fromJson(item));
    } on Object {
      skipped++;
    }
  }
  if (valid.isEmpty) {
    return FleetParseResult(
      servers: const <ServerCredential>[],
      skipped: skipped,
      error: skipped > 0
          ? reactorText(
              ServersText.fleetImportNoValidServers,
              <String, Object?>{'count': skipped},
            )
          : reactorText(ServersText.fleetImportNoServers),
    );
  }
  return FleetParseResult(servers: valid, skipped: skipped);
}
