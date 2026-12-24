package net.coreprotect.utility;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;

/**
 * Keeps both the typed and the censored form of a chat message or command in the single message column.
 *
 * <p>The typed text is stored, with each part the chat filter replaced by {@code ***} wrapped in {@link #START} and
 * {@link #END}. Clients can't send these control characters, and text searches for the typed words still match.
 */
public final class CensoredChat {

    public static final String CENSOR = "***";
    private static final char START = '\u0002';
    private static final char END = '\u0003';

    // Alignment costs. Text covered by a *** is slightly cheaper than text that was dropped, so that *** covers the
    // whole word, but dear enough that it doesn't swallow ordinary text next to it.
    private static final int COVER = 10;
    private static final int DROP = 11;
    private static final int INSERT = 10;
    private static final int SUBSTITUTE = 15;
    private static final int IMPOSSIBLE = 1_000_000_000;
    private static final int MAX_LENGTH = 1024;

    private static final char WILDCARD = '\0';

    private CensoredChat() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Marks the parts of the typed message that were replaced by {@code ***}.
     *
     * <p>The two texts can differ in other ways too (emojis replaced, capitals lowered, repeated characters cut), so
     * this finds the cheapest alignment instead of expecting the rest to be identical.
     */
    public static String mark(String typed, String filtered) {
        typed = strip(typed);
        if (typed.isEmpty() || typed.equals(filtered) || !filtered.contains(CENSOR)
                || typed.length() > MAX_LENGTH || filtered.length() > MAX_LENGTH) {
            return typed;
        }

        final String pattern = filtered.replace(WILDCARD, ' ').replace(CENSOR, String.valueOf(WILDCARD));
        final int n = typed.length();
        final int m = pattern.length();
        // cost[i][j]: aligning typed[i..] with pattern[j..]. covering[i][j]: same, with the *** at j already covering text.
        final int[][] cost = new int[n + 1][m + 1];
        final int[][] covering = new int[n + 1][m + 1];

        for (int i = n; i >= 0; i--) {
            for (int j = m; j >= 0; j--) {
                if (j == m) {
                    cost[i][j] = (n - i) * DROP;
                    continue;
                }
                if (pattern.charAt(j) == WILDCARD) {
                    covering[i][j] = Math.min(cost[i][j + 1], i < n ? COVER + covering[i + 1][j] : IMPOSSIBLE);
                    cost[i][j] = i < n ? Math.min(COVER + covering[i + 1][j], DROP + cost[i + 1][j]) : IMPOSSIBLE;
                    continue;
                }
                int best = INSERT + cost[i][j + 1];
                if (i < n) {
                    best = Math.min(best, DROP + cost[i + 1][j]);
                    best = Math.min(best, substitution(typed.charAt(i), pattern.charAt(j)) + cost[i + 1][j + 1]);
                }
                cost[i][j] = Math.min(best, IMPOSSIBLE);
            }
        }

        if (cost[0][0] >= IMPOSSIBLE) {
            return typed;
        }

        final StringBuilder result = new StringBuilder(n + 8);
        int i = 0;
        int j = 0;
        while (i < n) {
            if (j < m && pattern.charAt(j) == WILDCARD) {
                if (cost[i][j] != COVER + covering[i + 1][j]) {
                    result.append(typed.charAt(i++));
                    continue;
                }
                final int start = i++;
                while (covering[i][j] != cost[i][j + 1]) {
                    i++;
                }
                j++;
                final String covered = typed.substring(start, i);
                if (covered.equals(CENSOR)) { // typed as *** by the player
                    result.append(covered);
                } else {
                    result.append(START).append(covered).append(END);
                }
            } else if (j < m && cost[i][j] == substitution(typed.charAt(i), pattern.charAt(j)) + cost[i + 1][j + 1]) {
                result.append(typed.charAt(i++));
                j++;
            } else if (j < m && cost[i][j] == INSERT + cost[i][j + 1]) {
                j++;
            } else {
                result.append(typed.charAt(i++));
            }
        }
        return result.toString();
    }

    /**
     * Same as {@link #mark}, for commands. Plugins also rewrite commands for their own reasons, so a command is logged as
     * it was run unless the chat filter replaced part of it.
     */
    public static String markCommand(String typed, String run) {
        final String marked = mark(typed, run);
        return marked.indexOf(START) == -1 ? strip(run) : marked;
    }

    private static int substitution(char typed, char filtered) {
        return Character.toLowerCase(typed) == Character.toLowerCase(filtered) ? 0 : SUBSTITUTE;
    }

    /**
     * @return The message as typed, without markers.
     */
    public static String strip(String message) {
        if (message.indexOf(START) == -1 && message.indexOf(END) == -1) {
            return message;
        }
        return message.replace(String.valueOf(START), "").replace(String.valueOf(END), "");
    }

    /**
     * Shows marked parts as {@code ***}, with the typed text on hover.
     *
     * @param hover Whether the viewer can hover. If not (console), the typed text follows in brackets.
     */
    public static Component render(String message, boolean hover) {
        final TextComponent.Builder builder = Component.text();
        int position = 0;
        while (true) {
            final int start = message.indexOf(START, position);
            final int end = start == -1 ? -1 : message.indexOf(END, start);
            if (end == -1) {
                return builder.append(Component.text(strip(message.substring(position)))).build();
            }

            final String covered = message.substring(start + 1, end);
            builder.append(Component.text(strip(message.substring(position, start))));
            builder.append(hover
                    ? Component.text(CENSOR).hoverEvent(HoverEvent.showText(Component.text(covered)))
                    : Component.text(CENSOR + " (" + covered + ")"));
            position = end + 1;
        }
    }
}
