import 'package:react_web/model/knob.dart';

class ActionParam {
  final String key;
  final String label;
  final KnobType type;
  final bool required;
  final Object? defaultValue;
  final List<String> options;

  const ActionParam({
    required this.key,
    required this.label,
    required this.type,
    required this.required,
    required this.defaultValue,
    this.options = const <String>[],
  });

  factory ActionParam.fromJson(Map<String, Object?> j) {
    return ActionParam(
      key: j['key'] as String,
      label: j['label'] as String,
      type: KnobType.fromWire(j['type'] as String),
      required: (j['required'] as bool?) ?? false,
      defaultValue: j['default'],
      options:
          (j['options'] as List<Object?>?)
              ?.map((Object? e) => e as String)
              .toList() ??
          const <String>[],
    );
  }

  Map<String, Object?> toJson() => <String, Object?>{
    'key': key,
    'label': label,
    'type': type.wire,
    'required': required,
    'default': defaultValue,
    'options': options,
  };
}

class ActionDescriptor {
  final String id;
  final String name;
  final String description;
  final bool destructive;
  final List<ActionParam> params;

  const ActionDescriptor({
    required this.id,
    required this.name,
    required this.description,
    required this.destructive,
    this.params = const <ActionParam>[],
  });

  factory ActionDescriptor.fromJson(Map<String, Object?> j) {
    return ActionDescriptor(
      id: j['id'] as String,
      name: j['name'] as String,
      description: (j['description'] as String?) ?? '',
      destructive: (j['destructive'] as bool?) ?? false,
      params:
          (j['params'] as List<Object?>?)
              ?.map(
                (Object? e) => ActionParam.fromJson(e as Map<String, Object?>),
              )
              .toList() ??
          const <ActionParam>[],
    );
  }

  Map<String, Object?> toJson() => <String, Object?>{
    'id': id,
    'name': name,
    'description': description,
    'destructive': destructive,
    'params': params.map((ActionParam p) => p.toJson()).toList(),
  };
}

/// The first sentence of [text]: an action's effect in one line.
String firstSentence(String text) {
  final int end = text.indexOf('. ');
  return end < 0 ? text.trim() : text.substring(0, end + 1).trim();
}

final RegExp _configPreamble = RegExp(r'^Configuration for [^.]+\.\s+');

/// The plugin's config comment ("Configuration for Collect Garbage action.
/// Requests JVM garbage collection ...") without its opening sentence, which
/// only repeats the name; kept when nothing follows it.
String whatItDoes(String description) {
  final RegExpMatch? preamble = _configPreamble.firstMatch(description);
  return preamble == null ? description : description.substring(preamble.end);
}

class ActionTicket {
  final String ticketId;
  final String status;

  const ActionTicket({required this.ticketId, required this.status});

  factory ActionTicket.fromJson(Map<String, Object?> j) {
    return ActionTicket(
      ticketId: j['ticketId'] as String,
      status: j['status'] as String,
    );
  }

  Map<String, Object?> toJson() => <String, Object?>{
    'ticketId': ticketId,
    'status': status,
  };
}

enum ActionTicketState {
  queued,
  running,
  done,
  failed,
  unknown;

  bool get finished => this == done || this == failed;

  static ActionTicketState fromWire(Object? raw) {
    final String value = raw is String ? raw.toLowerCase() : '';
    for (final ActionTicketState state in ActionTicketState.values) {
      if (state.name == value) return state;
    }
    return switch (value) {
      'completed' || 'success' || 'succeeded' => ActionTicketState.done,
      'error' => ActionTicketState.failed,
      _ => ActionTicketState.unknown,
    };
  }
}

class ActionTicketStatus {
  final String id;
  final ActionTicketState state;
  final String message;

  const ActionTicketStatus({
    required this.id,
    required this.state,
    this.message = '',
  });

  factory ActionTicketStatus.fromJson(Map<String, Object?> j) {
    return ActionTicketStatus(
      id: (j['id'] ?? j['ticketId']) as String,
      state: ActionTicketState.fromWire(j['state'] ?? j['status']),
      message: (j['message'] as String?) ?? '',
    );
  }
}
