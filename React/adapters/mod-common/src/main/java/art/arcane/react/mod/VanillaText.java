package art.arcane.react.mod;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

import java.util.Optional;
import java.util.function.BiConsumer;

/** Walks a component's styled text runs. */
final class VanillaText {
    private VanillaText() {
    }

    static void visitStyled(Component component, BiConsumer<Style, String> visitor) {
        FormattedText.StyledContentConsumer<Object> consumer = (Style style, String text) -> {
            visitor.accept(style, text);
            return Optional.empty();
        };
        component.visitUnbounded(consumer, Style.EMPTY);
    }
}
