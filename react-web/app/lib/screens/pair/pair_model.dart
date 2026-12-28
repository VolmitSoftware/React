import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/pairing_link.dart';
import '../../routes/place.dart';
import '../../service/pairing_redeemer.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import 'pair_words.dart';

/// Turns a pairing link into a saved server. A pairing that was cancelled
/// never moves the page, also when the server had accepted it already.
final class PairModel extends PlaceModel {
  PairModel(this.console) : _browser = console.host.browserName {
    console.route.addListener(_takeCode);
  }

  final ReactConsole console;

  String? _again;
  PairingLink? _link;
  String _text = '';
  String? _fault;
  PairProblem? _problem;
  bool _wantsLink = false;
  bool _running = false;
  int _run = 0;
  String _browser;
  bool _remember = true;
  bool _detailsOpen = false;
  int _version = 0;

  /// Another number after each change.
  int get version => _version;

  /// What the link in use says. Null while there is none.
  PairingLink? get link => _link;

  /// What stands in the field for the link, and why it is none.
  String get text => _text;
  String? get fault => _fault;
  PairProblem? get problem => _problem;
  bool get running => _running;
  String get browser => _browser;
  bool get remember => _remember;
  bool get detailsOpen => _detailsOpen;

  /// The saved server that is to take the new pairing.
  ServerSession? get _before =>
      _again == null ? null : console.fleet.sessionFor(_again!);

  /// What prints a link on the server.
  String get command => pairCommandFor(_before?.credential);

  /// The field for the link came back on its own, and takes the focus.
  bool get wantsLink => _wantsLink;

  String get title => switch (_link?.serverName ?? _before?.label) {
    final String server => reactorText(
      ServersText.pairServer,
      <String, Object?>{'server': server},
    ),
    null => reactorText(SharedText.pairTitle),
  };

  /// The start is this place too while no server is saved.
  @override
  void open(Place place) {
    _again = place is PairPlace ? place.server : null;
    _wantsLink = false;
    _takeCode();
    notifyListeners();
  }

  @override
  void close() {
    if (_running) _stop();
  }

  /// A link that was opened in this tab, also a second one.
  void _takeCode() {
    if (!console.route.hasPairingCode) return;
    final String code = console.route.takePairingCode()!;
    switch (PairingLink.parse(code)) {
      case final PairingLink link:
        _use(link);
      case null:
        _stop();
        _fail(notALinkProblem());
    }
  }

  /// Takes a whole link at once, and keeps any other text.
  void write(String text) {
    if (PairingLink.parse(text) case final PairingLink link) {
      _use(link);
      return;
    }
    _text = text;
    _fault = null;
    notifyListeners();
  }

  /// Enter in the field with a text that was not taken.
  void submit() {
    _fault = _text.trim().isEmpty
        ? reactorText(ServersText.pairPasteLink)
        : reactorText(ServersText.pairProblemNotALink);
    notifyListeners();
  }

  void _use(PairingLink link) {
    _stop();
    _problem = null;
    _link = link;
    notifyListeners();
  }

  set browser(String next) {
    _browser = next;
    notifyListeners();
  }

  set remember(bool next) {
    _remember = next;
    notifyListeners();
  }

  set detailsOpen(bool next) {
    _detailsOpen = next;
    notifyListeners();
  }

  void _fail(PairProblem problem) {
    _problem = problem;
    if (problem.newLink) {
      _link = null;
      _wantsLink = true;
    }
    notifyListeners();
  }

  Future<void> pair() async {
    final PairingLink? link = _link;
    if (link == null || _running) return;
    final int run = ++_run;
    _running = true;
    _problem = null;
    notifyListeners();
    final String id;
    try {
      id = await console.pairings.pair(
        link,
        redeemer: PairingRedeemer(
          httpClient: console.host.requests,
          openRelay: console.host.relay,
          pageOrigin: console.host.origin,
        ),
        remember: _remember,
        client: _browser,
      );
    } on Object catch (error) {
      if (disposed || run != _run) return;
      _running = false;
      _fail(
        pairProblemFor(
          error is PairingRefused
              ? error
              : const PairingRefused(PairingFailure.other),
          pageOrigin: console.host.origin,
        ),
      );
      return;
    }
    if (disposed) return;
    final Map<String, Object?> name = <String, Object?>{
      'server': shortName(
        console.fleet.sessionFor(id)?.label ?? link.serverName,
      ),
    };
    if (run != _run) {
      console.messages.done(
        'pair',
        reactorText(ServersText.pairSaved, name),
        action: MessageAction(
          reactorText(SharedText.startOpen),
          () => console.route.go(NowPlace(id)),
        ),
      );
      return;
    }
    _stop();
    console.messages.done('pair', reactorText(ServersText.pairPaired, name));
    console.route.change(NowPlace(id));
  }

  /// Gives the link up, and leaves the pairing that is under way alone.
  void cancel() {
    _stop();
    _problem = null;
    _wantsLink = true;
    notifyListeners();
  }

  void _stop() {
    _run++;
    _running = false;
    _link = null;
    _text = '';
    _fault = null;
  }

  @override
  void notifyListeners() {
    _version++;
    super.notifyListeners();
  }

  /// Whether a file can bring the first servers. Later the list of servers
  /// has that.
  bool get importsHere =>
      console.preferences.advanced && console.fleet.servers.isEmpty;

  @override
  List<Watchable> get watches => <Watchable>[
    console.preferences,
    console.fleet,
  ];

  @override
  Object get headerState => (title, importsHere);

  @override
  void dispose() {
    if (disposed) return;
    console.route.removeListener(_takeCode);
    super.dispose();
  }
}
