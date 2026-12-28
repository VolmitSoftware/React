import '../../model/ages.dart';

/// The state of a server as a plain text for a chat. It needs no request.
String nowReport({
  required String server,
  required String software,
  required String state,
  required DateTime at,
  required String problemsTitle,
  required List<String> problems,
  required List<(String, String)> vitals,
}) => <String>[
  if (software.isEmpty) server else '$server, $software',
  state,
  stampText(at),
  if (problems.isNotEmpty) ...<String>[
    '',
    problemsTitle,
    for (final String problem in problems) '- $problem',
  ],
  '',
  for (final (String name, String value) in vitals) '$name: $value',
].join('\n');
