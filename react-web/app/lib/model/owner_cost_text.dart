/// "1.23 ms/s".
String ownerCostText(double msPerSecond) =>
    '${msPerSecond.toStringAsFixed(2)} ms/s';

/// "12.3%" for 0.123.
String ownerShareText(double share) => '${(share * 100).toStringAsFixed(1)}%';
