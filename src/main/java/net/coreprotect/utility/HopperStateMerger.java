package net.coreprotect.utility;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.inventory.ItemStack;

/**
 * Applies the hopper moves recorded for a container (ConfigHandler.transactingChest) to a
 * snapshot of that container, so the snapshot reflects what the viewing player did rather
 * than what hoppers did while the container was open.
 *
 * Each entry is either a stack (a hopper took it out, so it is appended to the state) or a
 * two element array whose second element is a stack a hopper put in (so one item is taken
 * off the first matching stack in the state).
 *
 * The result is identical to scanning the whole state for every entry, but matching stacks
 * are found through a hash index, so the cost grows linearly with the number of entries.
 * A chest left open over a running hopper collects tens of thousands of entries, and the
 * scan-per-entry version then kept the consumer thread busy for minutes.
 */
public final class HopperStateMerger {

    /**
     * The stack operations the merge needs, separated out so it can be tested without a server.
     */
    public interface StackOps<T> {

        /**
         * @return a key that is equal for two stacks exactly when they hold the same item,
         *         ignoring amount, and that does not change when the stack's amount changes
         */
        Object key(T stack);

        int amount(T stack);

        void setAmount(T stack, int amount);
    }

    private static final StackOps<ItemStack> ITEM_STACK_OPS = new StackOps<>() {

        @Override
        public Object key(ItemStack stack) {
            return stack.asOne();
        }

        @Override
        public int amount(ItemStack stack) {
            return stack.getAmount();
        }

        @Override
        public void setAmount(ItemStack stack, int amount) {
            stack.setAmount(amount);
        }
    };

    private HopperStateMerger() {
        throw new IllegalStateException("Utility class");
    }

    public static ItemStack[] merge(ItemStack[] state, List<?> entries) {
        return merge(state, entries, ItemStack.class, ITEM_STACK_OPS);
    }

    public static <T> T[] merge(T[] state, List<?> entries, Class<T> type, StackOps<T> ops) {
        T[] merged = Arrays.copyOf(state, state.length + entries.size());
        int count = state.length;
        Map<Object, ArrayDeque<T>> index = null; // built on the first removal; most lists only hold additions

        for (Object entry : entries) {
            T addItem = null;
            T removeItem = null;
            if (type.isInstance(entry)) {
                addItem = type.cast(entry);
            }
            else if (entry != null) {
                Object[] pair = (Object[]) entry;
                addItem = type.cast(pair[0]);
                removeItem = type.cast(pair[1]);
            }

            // item was removed by hopper, add back to state
            if (addItem != null) {
                merged[count] = addItem;
                count++;
                if (index != null) {
                    addToIndex(index, addItem, ops);
                }
            }

            // item was added by hopper, remove from state
            if (removeItem != null) {
                if (index == null) {
                    index = new HashMap<>();
                    for (int i = 0; i < count; i++) {
                        addToIndex(index, merged[i], ops);
                    }
                }

                ArrayDeque<T> matches = index.get(ops.key(removeItem));
                while (matches != null && !matches.isEmpty()) {
                    T match = matches.peekFirst();
                    int amount = ops.amount(match);
                    if (amount <= 0) { // emptied since it was indexed
                        matches.pollFirst();
                        continue;
                    }

                    ops.setAmount(match, amount - 1);
                    if (amount - 1 <= 0) {
                        matches.pollFirst();
                    }
                    break;
                }
            }
        }

        return merged;
    }

    private static <T> void addToIndex(Map<Object, ArrayDeque<T>> index, T stack, StackOps<T> ops) {
        // an empty stack matches nothing, the same as ItemStack#isSimilar on an empty stack
        if (stack == null || ops.amount(stack) <= 0) {
            return;
        }

        index.computeIfAbsent(ops.key(stack), key -> new ArrayDeque<>()).add(stack);
    }
}
