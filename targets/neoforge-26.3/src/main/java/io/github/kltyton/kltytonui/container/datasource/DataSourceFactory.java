package io.github.kltyton.kltytonui.container.datasource;

import io.github.kltyton.kltytonui.config.KltytonSavedData;
import io.github.kltyton.kltytonui.container.bind.ContainerBindType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;

import java.util.Map;

/**
 * 数据源工厂：根据绑定类型创建对应的 ContainerDataSource。
 */
public final class DataSourceFactory {
    public static ContainerDataSource resolve(ServerPlayer player,
                                              String containerId,
                                              ContainerBindType bindType,
                                              Map<String, String> args,
                                              int capacity) {
        if (player == null || bindType == null) return null;
        if (ContainerBindType.isPlayer(bindType)) return null;

        return switch (bindType) {
            case SAVED_DATA -> resolveSavedData(player, containerId, args, capacity);
            case BLOCK_ENTITY -> resolveBlockEntity(player, containerId, args, capacity);
            case ENTITY -> resolveEntity(player, containerId, args, capacity);
            default -> null;
        };
    }

    private static ContainerDataSource resolveSavedData(ServerPlayer player,
                                                        String containerId,
                                                        Map<String, String> args,
                                                        int capacity) {
        if (player.level().getServer() == null) return null;

        String dataName = getArg(args, "data_name", "kltytonui_data");
        String inventoryKey = containerId != null && !containerId.isBlank() ? containerId : "__default__";
        int normalizedCapacity = Math.max(1, capacity);

        KltytonSavedData savedData = KltytonSavedData.get(player.level().getServer(), dataName);
        ItemStacksResourceHandler handler = savedData.getOrCreate(inventoryKey, normalizedCapacity);

        return new SavedDataDataSource(ContainerBindType.SAVED_DATA, savedData, inventoryKey, handler);
    }

    private static ContainerDataSource resolveBlockEntity(ServerPlayer player,
                                                          String containerId,
                                                          Map<String, String> args,
                                                          int capacity) {
        BlockPos pos = parseBlockPos(args);
        if (pos == null) return null;
        return BlockEntityDataSource.resolve(player, pos, capacity);
    }

    private static ContainerDataSource resolveEntity(ServerPlayer player,
                                                     String containerId,
                                                     Map<String, String> args,
                                                     int capacity) {
        Integer entityId = parseIntArg(args, "entity_id");
        if (entityId == null) return null;
        return EntityDataSource.resolve(player, entityId, capacity);
    }

    private static BlockPos parseBlockPos(Map<String, String> args) {
        Integer x = parseIntArg(args, "x");
        Integer y = parseIntArg(args, "y");
        Integer z = parseIntArg(args, "z");
        if (x == null || y == null || z == null) return null;
        return new BlockPos(x, y, z);
    }

    private static Integer parseIntArg(Map<String, String> args, String key) {
        if (args == null || key == null) return null;
        String value = args.get(key);
        if (value == null || value.isBlank()) return null;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String getArg(Map<String, String> args, String key, String fallback) {
        if (args == null || key == null) return fallback;
        String value = args.get(key);
        if (value == null || value.isBlank()) return fallback;
        return value.trim();
    }
}
