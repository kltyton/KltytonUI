package io.github.kltyton.kltytonui.container.datasource;

import io.github.kltyton.kltytonui.container.filter.FilterUtil;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.IndexModifier;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;

/** 为当前菜单槽位保留可替换过滤器的 ResourceHandler 视图，并保证槽位交换的原子性。 */
final class MenuFilteredItemHandler implements ResourceHandler<ItemResource>, IndexModifier<ItemResource> {
    private final ResourceHandler<ItemResource> delegate;
    private FilterUtil filter;

    MenuFilteredItemHandler(ResourceHandler<ItemResource> delegate, FilterUtil filter) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.filter = filter;
    }

    void installFilter(FilterUtil filter) {
        this.filter = this.filter == null ? filter : this.filter.and(filter);
    }

    boolean supportsDirectSet() {
        return delegate instanceof ItemStacksResourceHandler;
    }

    @Override
    public int size() {
        return delegate.size();
    }

    @Override
    public ItemResource getResource(int index) {
        return delegate.getResource(index);
    }

    @Override
    public long getAmountAsLong(int index) {
        return delegate.getAmountAsLong(index);
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        return delegate.getCapacityAsLong(index, resource);
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        FilterUtil current = filter;
        return delegate.isValid(index, resource)
                && (current == null || resource.isEmpty() || current.test(resource.toStack()));
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        FilterUtil current = filter;
        if (current != null && !resource.isEmpty() && !current.test(resource.toStack(Math.max(1, amount)))) {
            return 0;
        }
        return delegate.insert(index, resource, amount, transaction);
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return delegate.extract(index, resource, amount, transaction);
    }

    /**
     * Simulates the maximum count of {@code resource} that this slot can accept in a real
     * transaction without committing any state changes.
     *
     * <p>When the slot holds a different item, the simulation verifies that the entire
     * existing stack can be extracted first and then probes how much of {@code resource}
     * can be inserted into the emptied slot. Returning a value smaller than the incoming
     * stack count lets {@link MenuFilteredSlotItemHandler#mayPlace(ItemStack)} and
     * {@link MenuFilteredSlotItemHandler#getMaxStackSize(ItemStack)} reject unsafe swaps
     * <em>before</em> {@code AbstractContainerMenu.doClick} mutates the cursor stack.</p>
     */
    int simulateMaxAcceptable(int index, ItemResource resource, int requestedLimit) {
        if (resource == null || resource.isEmpty() || requestedLimit <= 0) return 0;
        FilterUtil activeFilter = filter;
        if (activeFilter != null && !activeFilter.test(resource.toStack(Math.max(1, requestedLimit)))) {
            return 0;
        }
        if (!delegate.isValid(index, resource)) return 0;
        int cap = Math.min(requestedLimit, delegate.getCapacityAsInt(index, resource));
        if (cap <= 0) return 0;
        if (supportsDirectSet()) return cap;

        try (Transaction tx = Transaction.openRoot()) {
            ItemResource existing = delegate.getResource(index);
            int existingAmount = delegate.getAmountAsInt(index);
            if (!existing.isEmpty() && existingAmount > 0) {
                if (existing.equals(resource)) {
                    int room = Math.max(0, cap - existingAmount);
                    int added = room > 0 ? delegate.insert(index, resource, room, tx) : 0;
                    return Math.min(cap, existingAmount + Math.max(0, added));
                }
                int extracted = delegate.extract(index, existing, existingAmount, tx);
                if (extracted != existingAmount) {
                    return 0;
                }
            }
            return Math.max(0, delegate.insert(index, resource, cap, tx));
        }
    }

    /**
     * Simulates the maximum count that can be extracted from {@code index} in a single
     * uncommitted transaction.
     */
    int simulateMaxExtractable(int index) {
        ItemResource existing = delegate.getResource(index);
        int existingAmount = delegate.getAmountAsInt(index);
        if (existing.isEmpty() || existingAmount <= 0) return 0;
        if (supportsDirectSet()) return existingAmount;
        try (Transaction tx = Transaction.openRoot()) {
            return Math.max(0, delegate.extract(index, existing, existingAmount, tx));
        }
    }

    /**
     * Simulates whether {@link #set(int, ItemResource, int)} with the exact target
     * {@code (resource, amount)} would commit cleanly without rolling back.
     */
    boolean canSetExact(int index, ItemResource resource, int amount) {
        ItemResource target = resource == null ? ItemResource.EMPTY : resource;
        int targetAmount = target.isEmpty() ? 0 : Math.max(0, amount);
        if (supportsDirectSet()) {
            return true;
        }
        ItemResource current = delegate.getResource(index);
        int currentAmount = delegate.getAmountAsInt(index);
        if (current.equals(target) && currentAmount == targetAmount) {
            return true;
        }
        try (Transaction tx = Transaction.openRoot()) {
            if (!current.isEmpty() && current.equals(target)) {
                if (targetAmount > currentAmount) {
                    int delta = targetAmount - currentAmount;
                    return insert(index, target, delta, tx) == delta;
                }
                int delta = currentAmount - targetAmount;
                return delegate.extract(index, current, delta, tx) == delta;
            }
            if (!current.isEmpty() && currentAmount > 0) {
                if (delegate.extract(index, current, currentAmount, tx) != currentAmount) {
                    return false;
                }
            }
            if (!target.isEmpty() && targetAmount > 0) {
                if (insert(index, target, targetAmount, tx) != targetAmount) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * Atomically extracts up to {@code amount} from {@code index} via a single committed transaction.
     */
    ItemStack extractAmount(int index, int amount) {
        if (amount <= 0) return ItemStack.EMPTY;
        try (Transaction tx = Transaction.openRoot()) {
            ItemResource current = delegate.getResource(index);
            int currentAmount = delegate.getAmountAsInt(index);
            if (current.isEmpty() || currentAmount <= 0) return ItemStack.EMPTY;
            int toExtract = Math.min(amount, currentAmount);
            int extracted = delegate.extract(index, current, toExtract, tx);
            if (extracted <= 0) return ItemStack.EMPTY;
            tx.commit();
            return current.toStack(extracted);
        }
    }

    @Override
    public void set(int index, ItemResource resource, int amount) {
        ItemResource target = resource == null ? ItemResource.EMPTY : resource;
        int targetAmount = target.isEmpty() ? 0 : Math.max(0, amount);
        if (delegate instanceof ItemStacksResourceHandler stacksHandler) {
            stacksHandler.set(index, target, targetAmount);
            return;
        }
        ItemResource current = delegate.getResource(index);
        int currentAmount = delegate.getAmountAsInt(index);
        if (current.equals(target) && currentAmount == targetAmount) {
            return;
        }
        try (Transaction tx = Transaction.openRoot()) {
            if (!current.isEmpty() && current.equals(target)) {
                if (targetAmount > currentAmount) {
                    int delta = targetAmount - currentAmount;
                    int inserted = insert(index, target, delta, tx);
                    if (inserted != delta) {
                        return; // Abort without commit to prevent item loss on partial insertion.
                    }
                } else {
                    int delta = currentAmount - targetAmount;
                    int extracted = delegate.extract(index, current, delta, tx);
                    if (extracted != delta) {
                        return; // Abort without commit so the transaction rolls back atomically.
                    }
                }
                tx.commit();
                return;
            }
            if (!current.isEmpty() && currentAmount > 0) {
                int extracted = delegate.extract(index, current, currentAmount, tx);
                if (extracted != currentAmount) {
                    return; // Abort without commit so the transaction rolls back atomically.
                }
            }
            if (!target.isEmpty() && targetAmount > 0) {
                int inserted = insert(index, target, targetAmount, tx);
                if (inserted != targetAmount) {
                    return; // Abort without commit to prevent item loss on partial insertion.
                }
            }
            tx.commit();
        }
    }
}
