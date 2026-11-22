package art.arcane.react.client.screen.health;

import art.arcane.react.client.data.Readable;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.core.incident.IncidentRecord;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** One incident from the server with the text its row and the inspector print. */
final class Incident {
  final String title;
  final int status;
  final long startedAtMs;
  final String age;
  final String started;
  final String severity;
  final String kind;
  final String phase;
  final String source;
  final String cause;

  Incident(IncidentRecord record, int status, ZoneId zone) {
    this.status = status;
    String name = record.title() != null && !record.title().isBlank() ? record.title() : record.kind();
    title = name == null ? Tokens.MISSING : name;
    startedAtMs = record.startedAtMs() > 0L ? record.startedAtMs() : record.occurredAtMs();
    age = startedAtMs > 0L ? HealthPlace.CLOCK.format(Instant.ofEpochMilli(startedAtMs).atZone(zone)) : "";
    started = startedAtMs > 0L ? HealthPlace.CLOCK_SECONDS.format(Instant.ofEpochMilli(startedAtMs).atZone(zone)) : "";
    severity = record.severity() == null ? "" : Readable.clean(record.severity());
    kind = record.kind() == null ? "" : Readable.clean(record.kind());
    phase = record.phase() == null ? "" : Readable.clean(record.phase());
    source = record.source() == null ? "" : record.source();
    cause = record.cause() == null ? "" : record.cause();
  }
}
