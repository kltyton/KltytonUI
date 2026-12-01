package io.github.kltyton.kltytonui.container.datasource;

import io.github.kltyton.kltytonui.container.filter.FilterUtil;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;

/**
 * 仅供当前菜单使用的 ResourceHandler 过滤视图。
 */
final class FilteredItemHandler implements ResourceHandler<ItemResource> {
    private final ResourceHandler<ItemResource> delegate;
    private final FilterUtil filter;

    private FilteredItemHandler(ResourceHandler<ItemResource> delegate, FilterUtil filter) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.filter = Objects.requireNonNull(filter, "filter");
    }

    static ResourceHandler<ItemResource> of(ResourceHandler<ItemResource> handler, FilterUtil filter) {
        return filter == null ? handler : new FilteredItemHandler(handler, filter);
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
        return delegate.isValid(index, resource) && (resource.isEmpty() || filter.test(resource.toStack()));
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        if (!resource.isEmpty() && !filter.test(resource.toStack(Math.max(1, amount)))) return 0;
        return delegate.insert(index, resource, amount, transaction);
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return delegate.extract(index, resource, amount, transaction);
    }
}
