package net.coreprotect.utility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class ChatUtilsTest {

    @Test
    void keepsMultiLineTooltipsOnOneChatLine() {
        final String text = ChatUtils.createTooltip("Raid Cannon Blueprint", "Owner: Bob's alt\nBlock: beacon");
        assertFalse(text.contains("\n"));

        final Component component = MiniMessage.miniMessage().deserialize(text);
        assertEquals("Raid Cannon Blueprint", PlainTextComponentSerializer.plainText().serialize(component));

        final HoverEvent<?> hover = component.hoverEvent();
        assertEquals("Owner: Bob's alt\nBlock: beacon", PlainTextComponentSerializer.plainText().serialize((Component) hover.value()));
    }
}
