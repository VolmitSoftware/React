import 'dart:async';

import 'package:arcane_ui/arcane_ui.dart' show RouteHistory;
import 'package:web/web.dart' as web;

/// The address of the page. A page on disk has no addresses of its own, so
/// the route stands behind the `#` there.
class PageHistory implements RouteHistory {
  final bool fromDisk = web.window.location.protocol == 'file:';

  @override
  Uri get location {
    final web.Location at = web.window.location;
    if (!fromDisk) return Uri.parse('${at.pathname}${at.search}${at.hash}');
    final String route = at.hash.length > 1 ? at.hash.substring(1) : '/';
    return Uri.tryParse(route) ?? Uri(path: '/');
  }

  @override
  Stream<Uri> get changes =>
      web.window.onPopState.map((web.PopStateEvent _) => location);

  @override
  void write(Uri location, {required bool replace}) {
    final String address = fromDisk ? '#$location' : '$location';
    if (replace) {
      web.window.history.replaceState(null, '', address);
    } else {
      web.window.history.pushState(null, '', address);
    }
  }

  @override
  void back() => web.window.history.back();
}
