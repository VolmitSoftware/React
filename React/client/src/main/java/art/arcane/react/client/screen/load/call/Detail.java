package art.arcane.react.client.screen.load.call;

/** A row the inspector can describe: a frame, an owner or a thread. */
interface Detail {
  String title();

  /** Adds this row's label and value lines to {@code sink}. */
  void facts(Sink sink, TraceWords words);

  /** Where a detail writes its lines. */
  @FunctionalInterface
  interface Sink {
    void add(String label, String value);
  }
}
