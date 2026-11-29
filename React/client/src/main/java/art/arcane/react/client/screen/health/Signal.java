package art.arcane.react.client.screen.health;

import art.arcane.react.api.web.dto.IncidentContributorDto;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.Readable;
import art.arcane.react.client.data.Status;
import art.arcane.react.client.ui.Tokens;

/** One incident contributor with its readable label, value and unit, built when the incidents arrive. */
final class Signal {
  final String id;
  final String label;
  final String compact;
  final String shown;
  final int status;
  final String minimum;
  final String maximum;
  final String pressure;
  final String weight;
  final double rank;

  Signal(IncidentContributorDto dto, String catalogUnit) {
    id = dto.id == null ? "" : dto.id;
    label = Readable.label(id, dto.label);
    compact = Readable.compact(id, label);
    String display = dto.display == null ? "" : dto.display.trim();
    int space = display.indexOf(' ');
    String unit = Readable.unit(id, space < 0 ? "" : display.substring(space + 1), catalogUnit);
    shown = dto.available ? HealthPlace.measure(Readable.value(id, dto.value), unit) : Tokens.MISSING;
    rank = dto.available ? dto.pressure + dto.weight / 100.0 : -1.0;
    status = dto.available ? Status.pressure(dto.pressure) : 0;
    minimum = HealthPlace.measure(Readable.value(id, dto.minimum), unit);
    maximum = HealthPlace.measure(Readable.value(id, dto.maximum), unit);
    pressure = Format.percent(Math.max(0.0, dto.pressure) * 100.0);
    weight = Format.percent(dto.weight * 100.0);
  }
}
