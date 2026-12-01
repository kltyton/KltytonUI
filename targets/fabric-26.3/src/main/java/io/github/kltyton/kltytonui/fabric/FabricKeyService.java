package io.github.kltyton.kltytonui.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.kltyton.kltytonui.mixin.accessor.KeyMappingAccessor;
import io.github.kltyton.kltytonui.registry.Keybindings;
import io.github.kltyton.kltytonui.spi.KeyCodes;
import io.github.kltyton.kltytonui.spi.KuiKeyService;
import io.github.kltyton.kltytonui.spi.PhysicalKeyState;
import io.github.kltyton.kltytonui.spi.SdlKeyMapper;
import net.minecraft.client.KeyMapping;

public final class FabricKeyService implements KuiKeyService {
    public static final FabricKeyService INSTANCE = new FabricKeyService();
    private FabricKeyService() { }

    public boolean isReleaseMouseDown() { return PhysicalKeyState.isDown(boundKey(Keybindings.RELEASE_MOUSE)); }
    public int devToolsKey() { return keyCodeOrUnknown(Keybindings.DEV_TOOLS); }
    public int resourceManagerKey() { return keyCodeOrUnknown(Keybindings.RESOURCE_MANAGER); }
    public int reloadKey() { return keyCodeOrUnknown(Keybindings.RELOAD); }

    private static InputConstants.Key boundKey(KeyMapping mapping) {
        return ((KeyMappingAccessor) (Object) mapping).kui$key();
    }

    private static int keyCodeOrUnknown(KeyMapping mapping) {
        InputConstants.Key key = boundKey(mapping);
        if (key == null || key.equals(InputConstants.UNKNOWN) || key.getType() != InputConstants.Type.KEYBOARD) {
            return KeyCodes.KEY_UNKNOWN;
        }
        return SdlKeyMapper.fromSdlScancode(key.getValue());
    }
}
