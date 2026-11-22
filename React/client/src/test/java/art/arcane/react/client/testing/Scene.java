package art.arcane.react.client.testing;

import art.arcane.react.client.ui.kit.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * One screen state for {@link LayoutParityTest}: built fresh for each skin at {@code width} by {@code height}, it
 * returns the components whose bounds must not depend on the skin, already laid out.
 */
public record Scene(String name, int width, int height, Supplier<List<Component>> build) {
}
