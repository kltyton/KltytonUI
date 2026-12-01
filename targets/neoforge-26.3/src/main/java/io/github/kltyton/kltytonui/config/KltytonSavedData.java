package io.github.kltyton.kltytonui.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.kltyton.kltytonui.KltytonUI;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通用世界级库存 SavedData（NeoForge 26.3 Transfer API）。
 */
public class KltytonSavedData extends SavedData {
    private static final String INVENTORIES_KEY = "inventories";

    public static final Codec<KltytonSavedData> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.unboundedMap(Codec.STRING, ItemStack.OPTIONAL_CODEC.listOf())
                            .fieldOf(INVENTORIES_KEY)
                            .forGetter(KltytonSavedData::exportInventories)
            ).apply(instance, KltytonSavedData::fromInventories));

    private final LinkedHashMap<String, ItemStacksResourceHandler> inventories = new LinkedHashMap<>();

    public static KltytonSavedData get(MinecraftServer server, String dataName) {
        String name = dataName == null || dataName.isBlank() ? "kltytonui_data" : dataName.trim();
        Identifier id;
        try {
            id = Identifier.fromNamespaceAndPath(KltytonUI.MODID, name);
        } catch (Exception e) {
            id = Identifier.fromNamespaceAndPath(KltytonUI.MODID, "kltytonui_data");
        }
        SavedDataType<KltytonSavedData> type = new SavedDataType<>(id, KltytonSavedData::new, CODEC);
        return server.overworld().getDataStorage().computeIfAbsent(type);
    }

    private Map<String, List<ItemStack>> exportInventories() {
        LinkedHashMap<String, List<ItemStack>> result = new LinkedHashMap<>();
        for (Map.Entry<String, ItemStacksResourceHandler> entry : inventories.entrySet()) {
            ItemStacksResourceHandler handler = entry.getValue();
            ArrayList<ItemStack> stacks = new ArrayList<>(handler.size());
            for (int i = 0; i < handler.size(); i++) {
                ItemResource resource = handler.getResource(i);
                int amount = handler.getAmountAsInt(i);
                stacks.add(resource.isEmpty() || amount <= 0 ? ItemStack.EMPTY : resource.toStack(amount));
            }
            result.put(entry.getKey(), stacks);
        }
        return result;
    }

    private static KltytonSavedData fromInventories(Map<String, List<ItemStack>> map) {
        KltytonSavedData data = new KltytonSavedData();
        if (map != null) {
            map.forEach((key, stacks) -> {
                if (key == null || stacks == null) return;
                ItemStacksResourceHandler handler = data.createTrackedHandler(stacks.size());
                for (int i = 0; i < stacks.size(); i++) {
                    ItemStack stack = stacks.get(i);
                    if (stack != null && !stack.isEmpty()) {
                        handler.set(i, ItemResource.of(stack), stack.getCount());
                    }
                }
                data.inventories.put(key, handler);
            });
        }
        return data;
    }

    public ItemStacksResourceHandler getOrCreate(String inventoryKey, int slotCount) {
        String key = normalizeInventoryKey(inventoryKey);
        int normalizedSlotCount = Math.max(1, slotCount);

        ItemStacksResourceHandler existing = inventories.get(key);
        if (existing == null) {
            ItemStacksResourceHandler created = createTrackedHandler(normalizedSlotCount);
            inventories.put(key, created);
            setDirty();
            return created;
        }

        if (existing.size() == normalizedSlotCount) {
            return existing;
        }

        ItemStacksResourceHandler resized = createTrackedHandler(normalizedSlotCount);
        int copyCount = Math.min(existing.size(), normalizedSlotCount);
        for (int i = 0; i < copyCount; i++) {
            ItemResource resource = existing.getResource(i);
            int amount = existing.getAmountAsInt(i);
            if (resource.isEmpty() || amount <= 0) continue;
            resized.set(i, resource, amount);
        }
        inventories.put(key, resized);
        setDirty();
        return resized;
    }

    private String normalizeInventoryKey(String inventoryKey) {
        if (inventoryKey == null || inventoryKey.trim().isEmpty()) {
            return "__default__";
        }
        return inventoryKey.trim();
    }

    private ItemStacksResourceHandler createTrackedHandler(int slotCount) {
        int normalized = Math.max(1, slotCount);
        return new ItemStacksResourceHandler(normalized) {
            @Override
            protected void onContentsChanged(int index, ItemStack previousContents) {
                setDirty();
            }
        };
    }
}
