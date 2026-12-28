import 'package:arcane_ui/arcane_ui.dart' show RouteHistory, Router;

import '../model/pairing_link.dart';
import '../state/notifier.dart';
import 'addresses.dart';
import 'place.dart';

/// The place on screen and the address that names it. It tells its listeners
/// after each change, also after Back and Forward of the browser.
final class RouteState extends Notifier {
  RouteState(this._history, {required this._fromDisk}) {
    _router = Router<Place>(
      history: _history,
      initial: const StartPlace(),
      parse: _read,
      encode: (Place place) => place.address,
      onChanged: (Place place) {
        _correct(place);
        if (!_opening) {
          _cameFrom = null;
          _opened = false;
        }
        notifyListeners();
      },
    );
    _correct(_router.current);
  }

  final RouteHistory _history;
  final bool _fromDisk;
  late final Router<Place> _router;
  String? _pairingCode;

  /// The place that opened this one, unknown after Back and Forward.
  Place? _cameFrom;
  bool _opening = false;
  bool _opened = false;

  Place get place => _router.current;

  /// Whether the place came up as a new step, and not on the way back.
  bool get opened => _opened;

  /// Opens [place] as a new step, which Back takes back.
  void go(Place place) {
    final Place from = this.place;
    if (place == from) return;
    _cameFrom = from;
    _opening = true;
    _opened = true;
    try {
      _router.go(place);
    } finally {
      _opening = false;
    }
  }

  /// Puts [place] in place of the current step: a tab, a filter or a pick is
  /// no step of its own.
  void change(Place place) {
    if (place == this.place) return;
    _opening = true;
    _opened = false;
    try {
      _router.go(place, replace: true);
    } finally {
      _opening = false;
    }
  }

  /// Leaves a place that shows one saved thing for the list it is in: a step
  /// back when the list opened it, so that filters and picks return.
  void back(Place otherwise) {
    final Place? from = _cameFrom;
    if (from != null && from.runtimeType == otherwise.runtimeType) {
      _router.back();
    } else {
      change(otherwise);
    }
  }

  /// What a link carries, so that a new tab opens [place] too.
  String href(Place place) =>
      _fromDisk ? '#${place.address}' : '${place.address}';

  /// The code of a pairing link that was opened, or what was left of one that
  /// got damaged on its way. It is given once and is gone from the address
  /// before the page draws.
  String? takePairingCode() {
    final String? code = _pairingCode;
    _pairingCode = null;
    return code;
  }

  bool get hasPairingCode => _pairingCode != null;

  Place _read(Uri uri) {
    _takeCode(uri);
    return placeAt(uri.removeFragment());
  }

  void _takeCode(Uri uri) {
    final String carried = uri.fragment.trim();
    if (carried.isEmpty || placeAt(uri.removeFragment()) is! PairPlace) return;
    _pairingCode = linkCodeIn(carried) ?? carried;
  }

  /// The address of [place] in place of the one that opened it: an old
  /// address turns into the new one, and a code leaves the history.
  void _correct(Place place) {
    if (place is UnknownPlace || _history.location == place.address) return;
    _history.write(place.address, replace: true);
  }

  @override
  void dispose() {
    if (disposed) return;
    _router.dispose();
    super.dispose();
  }
}
