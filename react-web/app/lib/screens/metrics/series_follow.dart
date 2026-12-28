import 'package:arcane_ui/arcane_ui.dart';

import '../../model/range_history.dart';
import '../../model/series_view.dart';
import '../../state/notifier.dart';
import '../../state/series_store.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';

/// The values of one chart, built again when they or the range change.
class SeriesFollow extends StatelessWidget {
  const SeriesFollow({
    required this.server,
    required this.id,
    required this.builder,
    this.companions = const <String>[],
    this.offers = ChartRange.values,
    super.key,
  });

  final ServerSession server;
  final String id;

  /// The other samplers of the chart, without [id].
  final List<String> companions;

  /// The ranges of this chart. The pick of a person counts while it is one of
  /// them, else the first one.
  final List<ChartRange> offers;
  final Widget Function(
    BuildContext context,
    SeriesView series,
    ChartRange range,
  )
  builder;

  static const SeriesView _none = SeriesView();

  @override
  Widget build(BuildContext context) {
    final SeriesStore? store = server.series;
    return Follow<(SeriesView, ChartRange)>(
      of: <Watchable>[?store, server.ranges],
      pick: () {
        final ChartRange range = server.ranges.within(offers);
        return (store?.view(id, range, companions: companions) ?? _none, range);
      },
      builder: (BuildContext context, (SeriesView, ChartRange) now) =>
          builder(context, now.$1, now.$2),
    );
  }
}
