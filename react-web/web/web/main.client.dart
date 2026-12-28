import 'package:arcane_ui_jaspr/arcane_ui_jaspr.dart';
import 'package:jaspr/client.dart' show Jaspr, runApp;
import 'package:react_web/console.dart';
import 'package:react_web/react_app.dart';
import 'package:react_web_site/browser_host.dart';
import 'package:react_web_site/slots.dart';
import 'package:web/web.dart' as web;

Future<void> main() async {
  Jaspr.initializeApp();
  final BrowserHost host = BrowserHost();
  await host.keepSamples();
  final ReactConsole console = ReactConsole(host);
  await console.start();
  runApp(
    ArcaneApp(slots: reactSlots(), child: ReactApp(console)),
    attachTo: '#app',
  );
  // Until then boot.js takes every error for a start that failed.
  web.document.getElementById('start')?.remove();
}
