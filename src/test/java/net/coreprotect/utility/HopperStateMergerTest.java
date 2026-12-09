package net.coreprotect.utility;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

class HopperStateMergerTest {

    /** Stands in for ItemStack: an empty stack is similar to nothing, as on the server. */
    private static final class Stack {
        final String item;
        int amount;

        Stack(String item, int amount) {
            this.item = item;
            this.amount = amount;
        }

        boolean isSimilar(Stack other) {
            return other != null && amount > 0 && other.amount > 0 && item.equals(other.item);
        }

        Stack copy() {
            return new Stack(item, amount);
        }

        @Override
        public String toString() {
            return item + "x" + amount;
        }
    }

    private static final HopperStateMerger.StackOps<Stack> OPS = new HopperStateMerger.StackOps<>() {

        @Override
        public Object key(Stack stack) {
            return stack.item;
        }

        @Override
        public int amount(Stack stack) {
            return stack.amount;
        }

        @Override
        public void setAmount(Stack stack, int amount) {
            stack.amount = amount;
        }
    };

    /** The loop this class replaced, kept here as the definition of correct output. */
    private static Stack[] reference(Stack[] state, List<Object> entries) {
        Stack[] merged = new Stack[state.length + entries.size()];
        int count = 0;
        for (int i = 0; i < state.length; i++) {
            merged[i] = state[i];
            count++;
        }
        for (Object entry : entries) {
            Stack addItem = null;
            Stack removeItem = null;
            if (entry instanceof Stack) {
                addItem = (Stack) entry;
            }
            else if (entry != null) {
                addItem = ((Stack[]) entry)[0];
                removeItem = ((Stack[]) entry)[1];
            }
            if (addItem != null) {
                merged[count] = addItem;
                count++;
            }
            if (removeItem != null) {
                for (Stack check : merged) {
                    if (check != null && check.isSimilar(removeItem)) {
                        check.amount = check.amount - 1;
                        break;
                    }
                }
            }
        }
        return merged;
    }

    private static String[] describe(Stack[] stacks) {
        String[] out = new String[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            out[i] = String.valueOf(stacks[i]);
        }
        return out;
    }

    private static Stack[] copyState(Stack[] state) {
        Stack[] out = new Stack[state.length];
        for (int i = 0; i < state.length; i++) {
            out[i] = state[i] == null ? null : state[i].copy();
        }
        return out;
    }

    private static List<Object> copyEntries(List<Object> entries) {
        List<Object> out = new ArrayList<>();
        for (Object entry : entries) {
            if (entry instanceof Stack) {
                out.add(((Stack) entry).copy());
            }
            else {
                out.add(new Stack[] { null, ((Stack[]) entry)[1].copy() });
            }
        }
        return out;
    }

    @Test
    void additionsAreAppendedAndRemovalsTakeFromTheFirstMatch() {
        Stack[] state = { new Stack("stone", 2), null, new Stack("dirt", 5), new Stack("stone", 3) };
        List<Object> entries = new ArrayList<>();
        entries.add(new Stack("dirt", 1));
        entries.add(new Stack[] { null, new Stack("stone", 1) });
        entries.add(new Stack[] { null, new Stack("stone", 1) });
        entries.add(new Stack[] { null, new Stack("stone", 1) });
        entries.add(new Stack[] { null, new Stack("gold", 1) });

        Stack[] merged = HopperStateMerger.merge(state, entries, Stack.class, OPS);

        assertArrayEquals(new String[] { "stonex0", "null", "dirtx5", "stonex2", "dirtx1", "null", "null", "null", "null" }, describe(merged));
    }

    @Test
    void removalOnlySeesAdditionsRecordedBeforeIt() {
        Stack[] state = { null };
        List<Object> entries = new ArrayList<>();
        entries.add(new Stack[] { null, new Stack("stone", 1) });
        entries.add(new Stack("stone", 1));
        entries.add(new Stack[] { null, new Stack("stone", 1) });
        entries.add(new Stack[] { null, new Stack("stone", 1) });

        Stack[] merged = HopperStateMerger.merge(state, entries, Stack.class, OPS);

        assertArrayEquals(new String[] { "null", "stonex0", "null", "null", "null" }, describe(merged));
    }

    @Test
    void matchesTheReplacedLoopOnRandomInput() {
        Random random = new Random(20261209L);
        String[] items = { "stone", "dirt", "gold", "iron", "wheat" };

        for (int round = 0; round < 2000; round++) {
            Stack[] state = new Stack[random.nextInt(28)];
            for (int i = 0; i < state.length; i++) {
                if (random.nextInt(4) != 0) {
                    state[i] = new Stack(items[random.nextInt(items.length)], random.nextInt(5));
                }
            }
            List<Object> entries = new ArrayList<>();
            int size = random.nextInt(60);
            for (int i = 0; i < size; i++) {
                Stack moved = new Stack(items[random.nextInt(items.length)], 1 + random.nextInt(3));
                entries.add(random.nextBoolean() ? moved : new Stack[] { null, moved });
            }

            Stack[] expected = reference(copyState(state), copyEntries(entries));
            Stack[] actual = HopperStateMerger.merge(copyState(state), copyEntries(entries), Stack.class, OPS);

            assertArrayEquals(describe(expected), describe(actual), "round " + round);
        }
    }

    @Test
    void longHopperListFinishesQuickly() {
        // The shape that stalled Survival's shutdown: a chest left open over a running hopper.
        // The replaced loop needs minutes for this many entries.
        int moves = 400_000;
        Stack[] state = new Stack[54];
        for (int i = 0; i < state.length; i++) {
            state[i] = new Stack("item" + (i % 6), 64);
        }
        List<Object> entries = new ArrayList<>(moves);
        for (int i = 0; i < moves; i++) {
            Stack moved = new Stack("item" + (i % 9), 1);
            entries.add(i % 2 == 0 ? moved : new Stack[] { null, moved });
        }

        Stack[] merged = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> HopperStateMerger.merge(state, entries, Stack.class, OPS));

        assertEquals(state.length + moves, merged.length);
    }
}
