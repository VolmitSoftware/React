import 'package:react_web/model/owner_cost_text.dart';
import 'package:test/test.dart';

void main() {
  test('should read with two places as a cost and with one as a share', () {
    expect(ownerCostText(1.234), '1.23 ms/s');
    expect(ownerShareText(0.1234), '12.3%');
  });
}
