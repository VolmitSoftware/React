/// Takes one change back.
final class Undo {
  const Undo(this.run, {this.whenGone});

  final void Function() run;

  /// What follows once nobody can take the change back any more.
  final void Function()? whenGone;
}
