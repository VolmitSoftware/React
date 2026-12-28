library;

import 'package:react_web/model/environment_info.dart';
import 'package:react_web/model/host_facts.dart';
import 'package:test/test.dart';

void main() {
  test('sections stand known first, without what is about React', () {
    final List<HostSection> sections = hostSections(
      const EnvironmentInfo(
        sections: <String, Map<String, Object?>>{
          'gpu': <String, Object?>{'name': 'Card'},
          'react': <String, Object?>{'version': '1'},
          'server': <String, Object?>{'reactVersion': '1'},
          'jvm': <String, Object?>{'vendor': 'Temurin', 'reactHomePath': 'x'},
          'cpu': <String, Object?>{'cores': 16},
        },
      ),
    );
    expect(
      <String>[for (final HostSection section in sections) section.title],
      <String>['CPU', 'JVM', 'Gpu'],
      reason: 'a section that only spoke of React is left out',
    );
    expect(sections[1].facts, <(String, String)>[('vendor', 'Temurin')]);
  });

  test('looksLikeBytes asks the name and its section', () {
    expect(looksLikeBytes('memory', 'Physical Total'), isTrue);
    expect(looksLikeBytes('disk', 'free'), isTrue);
    expect(looksLikeBytes('jvm', 'heapBytes'), isTrue);
    expect(looksLikeBytes('memory', 'usedMb'), isFalse);
    expect(looksLikeBytes('memory', 'usedPercent'), isFalse);
    expect(looksLikeBytes('cpu', 'total'), isFalse);
  });

  test('factText shows sizes, lists and names without colour codes', () {
    expect(factText('memory', 'total', 1073741824), '1.0 GB');
    expect(factText('cpu', 'cores', 16), '16');
    expect(factText('server', 'motd', '§aHello §lthere'), 'Hello there');
    expect(
      factText('jvm', 'arguments', <Object?>['-Xmx1G', '-server']),
      '-Xmx1G, -server',
    );
    expect(factText('jvm', 'x', null), '');
  });
}
