package net.coreprotect.utility;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class CensoredChatTest {

    private static void check(String expected, String typed, String filtered) {
        final String marked = CensoredChat.mark(typed, filtered);
        assertEquals(expected, marked.replace('\u0002', '[').replace('\u0003', ']'));
        assertEquals(typed, CensoredChat.strip(marked));
    }

    @Test
    void marksFilteredWords() {
        check("keep [darn] lc ig", "keep darn lc ig", "keep *** lc ig");
        check("[darn]", "darn", "***");
        check("[darn] you [heck] face", "darn you heck face", "*** you *** face");
        check("you [d a r n] fool", "you d a r n fool", "you *** fool");
    }

    @Test
    void leavesUnfilteredMessagesAlone() {
        check("no helmet tho", "no helmet tho", "no helmet tho");
        check("what the ***", "what the ***", "what the ***");
        check("*** [darn]", "*** darn", "*** ***");
        check("HELLO THERE", "HELLO THERE", "Hello there");
    }

    @Test
    void toleratesOtherRewrites() {
        check("[darn] :smile:", "darn :smile:", "*** ");
        check(":smile: you [darn] fool", ":smile: you darn fool", " you *** fool");
        check("GET OUT NOW [darn]", "GET OUT NOW darn", "Get out now ***");
        check("nooooooooooo [darn] it", "nooooooooooo darn it", "nooo *** it");
    }

    @Test
    void marksCommands() {
        assertEquals("/r oh \u0002darn\u0003", CensoredChat.markCommand("/r oh darn", "/r oh ***"));
        assertEquals("/msg Darnell what the \u0002heck\u0003", CensoredChat.markCommand("/msg Darnell what the heck", "/msg Darnell what the ***"));
        assertEquals("/pay Bob 1000", CensoredChat.markCommand("/pay Bob 1k", "/pay Bob 1000"));
        assertEquals("/pay *** 1000", CensoredChat.markCommand("/pay *** 1k", "/pay *** 1000"));
        assertEquals("/gc *** hi", CensoredChat.markCommand("/gc *** hi", "/gc *** hi"));
    }

    @Test
    void longMessagesFinish() {
        final String typed = "darn ".repeat(50).trim();
        check("[darn] ".repeat(50).trim(), typed, "*** ".repeat(50).trim());
        check("x", "x", "*** ***");
    }

    @Test
    void rendersHover() {
        final Component component = CensoredChat.render(CensoredChat.mark("keep darn ig", "keep *** ig"), true);
        assertEquals("keep *** ig", PlainTextComponentSerializer.plainText().serialize(component));
        assertEquals(HoverEvent.showText(Component.text("darn")), component.children().get(1).hoverEvent());
        assertEquals("keep *** (darn) ig", PlainTextComponentSerializer.plainText()
                .serialize(CensoredChat.render(CensoredChat.mark("keep darn ig", "keep *** ig"), false)));
        assertEquals("<red>old *** row", PlainTextComponentSerializer.plainText().serialize(CensoredChat.render("<red>old *** row", true)));
    }
}
