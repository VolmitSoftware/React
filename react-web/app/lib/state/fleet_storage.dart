/// Small texts kept by name. The browser keeps them in `localStorage` or
/// `sessionStorage`, tests in memory.
abstract interface class FleetStorage {
  String? read(String key);
  void write(String key, String value);
  void remove(String key);
}
