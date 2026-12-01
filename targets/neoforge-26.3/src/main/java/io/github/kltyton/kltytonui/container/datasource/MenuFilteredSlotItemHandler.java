package io.github.kltyton.kltytonui.container.datasource;

import io.github.kltyton.kltytonui.container.filter.FilterUtil;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ResourceHandlerSlot;

/**
 * 可在菜单打开后安装服务端过滤器的 NeoForge 26.3 物品槽。
 *
 * <p>对于非 {@code ItemStacksResourceHandler} 的通用 {@link ResourceHandler}：
 * <ul>
 *   <li>保留 {@link ResourceHandlerSlot#mayPickup} 的单件可提取语义，确保合法的部分取物（如右键取半或受单次提取上限约束的取物）不被误拦；</li>
 *   <li>在 {@link #mayPlace(ItemStack)} 与 {@link #getMaxStackSize(ItemStack)} 中通过只读模拟事务预检实际可提取与可插入数量，避免 {@code PICKUP} 异种交换在失败前先改写鼠标手持物品；</li>
 *   <li>向 {@code KltytonContainerMenu} 暴露 {@link #canSwapWithHotbar(ItemStack)} 与 {@link #simulateMaxExtractable()}，仅在确实需要搬走整组或指定数量的 {@code SWAP}/{@code QUICK_MOVE} 操作前做整组/定额可提取预检。</li>
 * </ul></p>
 */
public final class MenuFilteredSlotItemHandler extends ResourceHandlerSlot implements FilterableSlot {
    private final MenuFilteredItemHandler handler;

    MenuFilteredSlotItemHandler(ResourceHandler<ItemResource> handler, int index, int x, int y, FilterUtil filter) {
        this(new MenuFilteredItemHandler(handler, filter), index, x, y);
    }

    private MenuFilteredSlotItemHandler(MenuFilteredItemHandler handler, int index, int x, int y) {
        super(handler, handler, index, x, y);
        this.handler = handler;
    }

    @Override
    public void installFilter(FilterUtil filter) {
        handler.installFilter(filter);
    }

    public boolean supportsDirectSet() {
        return handler.supportsDirectSet();
    }

    public int simulateMaxExtractable() {
        return handler.simulateMaxExtractable(getSlotIndex());
    }

    /**
     * Pre-validates a {@code ContainerInput.SWAP} hotbar swap against the exact post-split
     * target stack that {@code AbstractContainerMenu.doClick} will pass to {@code setByPlayer(...)},
     * before vanilla mutates the hotbar or player inventory.
     */
    public boolean canSwapWithHotbar(ItemStack hotbarStack) {
        if (handler.supportsDirectSet()) return true;
        ItemStack slotStack = getItem();
        boolean hotbarEmpty = hotbarStack == null || hotbarStack.isEmpty();
        if (slotStack.isEmpty() && hotbarEmpty) {
            return true;
        }
        if (hotbarEmpty) {
            return handler.canSetExact(getSlotIndex(), ItemResource.EMPTY, 0);
        }
        int maxStackSize = getMaxStackSize(hotbarStack);
        if (maxStackSize <= 0) {
            return false;
        }
        int actualTargetCount = Math.min(hotbarStack.getCount(), maxStackSize);
        if (actualTargetCount <= 0) {
            return false;
        }
        if (!slotStack.isEmpty()
                && !ItemStack.isSameItemSameComponents(slotStack, hotbarStack)
                && actualTargetCount < hotbarStack.getCount()) {
            return false;
        }
        return handler.canSetExact(getSlotIndex(), ItemResource.of(hotbarStack), actualTargetCount);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        int base = super.getMaxStackSize(stack);
        if (stack == null || stack.isEmpty() || base <= 0 || handler.supportsDirectSet()) {
            return base;
        }
        int probeLimit = Math.min(base, stack.getMaxStackSize());
        int accepted = handler.simulateMaxAcceptable(getSlotIndex(), ItemResource.of(stack), probeLimit);
        return Math.min(base, accepted);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        if (!super.mayPlace(stack)) return false;
        if (handler.supportsDirectSet()) return true;
        int base = super.getMaxStackSize(stack);
        if (base <= 0) return false;
        int probeLimit = Math.min(base, Math.max(stack.getMaxStackSize(), stack.getCount()));
        ItemResource resource = ItemResource.of(stack);
        int accepted = handler.simulateMaxAcceptable(getSlotIndex(), resource, probeLimit);
        if (accepted <= 0) return false;
        ItemStack existing = getItem();
        if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) {
            return accepted >= stack.getCount()
                    && handler.canSetExact(getSlotIndex(), resource, stack.getCount());
        }
        return true;
    }

    @Override
    public ItemStack remove(int amount) {
        if (handler.supportsDirectSet()) {
            return super.remove(amount);
        }
        ItemStack extracted = handler.extractAmount(getSlotIndex(), amount);
        clearCachedReturnStack();
        return extracted;
    }
}
