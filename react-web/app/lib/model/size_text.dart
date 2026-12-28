import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import 'units.dart';

/// "13.5 of 16.0 GB" from two sizes in bytes. A smaller unit is written with
/// the first.
String sizeOfTotal(double used, double total) {
  final (String value, String unit) = byteSize(used);
  final (String whole, String largest) = byteSize(total);
  return reactorText(SharedText.valueOfTotal, <String, Object?>{
    'used': unit == largest ? value : withUnit(value, unit),
    'total': withUnit(whole, largest),
  });
}
