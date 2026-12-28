import 'package:react_web/ui/table_plan.dart';
import 'package:test/test.dart';

typedef _Row = (String name, double? value);

void main() {
  final List<TableColumn<_Row>> columns = <TableColumn<_Row>>[
    TableColumn<_Row>('name', 'Name', text: (_Row row) => row.$1, width: 160),
    TableColumn<_Row>(
      'value',
      'Value',
      text: (_Row row) => '${row.$2 ?? '--'}',
      order: (_Row row) => row.$2 as Comparable<Object>?,
      priority: 1,
      width: 80,
      end: true,
    ),
    TableColumn<_Row>('note', 'Note', text: (_Row _) => '', priority: 3),
    TableColumn<_Row>('kind', 'Kind', text: (_Row _) => '', priority: 2),
  ];
  List<String> idsIn(double? room) => columnsThatFit<_Row>(columns, room);

  group('columns', () {
    test('should all show while nobody knows the room', () {
      expect(idsIn(null), <String>['name', 'value', 'note', 'kind']);
    });

    test('should leave by priority and stay in their order', () {
      expect(idsIn(456), <String>['name', 'value', 'note', 'kind']);
      expect(idsIn(455), <String>['name', 'value', 'kind']);
      expect(idsIn(353), <String>['name', 'value']);
      expect(idsIn(251), <String>['name']);
    });

    test('should keep the first one in no room at all', () {
      expect(idsIn(10), <String>['name']);
    });

    test('should let none jump over one that matters more', () {
      final List<TableColumn<_Row>> uneven = <TableColumn<_Row>>[
        TableColumn<_Row>('a', 'A', text: (_Row _) => '', width: 100),
        TableColumn<_Row>(
          'wide',
          'Wide',
          text: (_Row _) => '',
          priority: 1,
          width: 300,
        ),
        TableColumn<_Row>(
          'thin',
          'Thin',
          text: (_Row _) => '',
          priority: 2,
          width: 20,
        ),
      ];
      expect(columnsThatFit<_Row>(uneven, 200), <String>['a']);
    });

    test('should share two lines on a phone by priority', () {
      final ({List<TableColumn<_Row>> first, List<TableColumn<_Row>> second})
      lines = phoneLines<_Row>(columns);
      List<String> ids(List<TableColumn<_Row>> some) =>
          some.map((TableColumn<_Row> column) => column.id).toList();
      expect(ids(lines.first), <String>['name', 'value']);
      expect(ids(lines.second), <String>['note', 'kind']);
    });
  });

  group('order', () {
    const List<_Row> rows = <_Row>[
      ('a', 3),
      ('b', null),
      ('c', 1),
      ('d', 3),
      ('e', null),
    ];
    String by(TableSort? sort) =>
        sortedRows<_Row>(rows, sort, columns).map((_Row row) => row.$1).join();

    test('should put rows without a value last in both directions', () {
      expect(by(const TableSort('value')), 'cadbe');
      expect(by(const TableSort('value', descending: true)), 'adcbe');
    });

    test('should stay as it is without a column that sorts', () {
      expect(by(null), 'abcde');
      expect(by(const TableSort('name')), 'abcde');
      expect(by(const TableSort('gone')), 'abcde');
    });

    test('should hold what is on screen and add new rows at the end', () {
      expect(
        heldOrder(<String>['a', 'b', 'c'], <String>['c', 'new', 'a', 'newer']),
        <String>['a', 'c', 'new', 'newer'],
      );
    });
  });
}
