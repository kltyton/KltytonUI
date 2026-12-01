package io.github.kltyton.kltytonui.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.kltyton.kltytonui.registry.Keybindings;
import io.github.kltyton.kltytonui.spi.KeyCodes;
import io.github.kltyton.kltytonui.spi.KuiKeyService;
import io.github.kltyton.kltytonui.spi.PhysicalKeyState;
import io.github.kltyton.kltytonui.spi.SdlKeyMapper;

/**
 * NeoForge 26.3 implementation of {@link KuiKeyService}, translating SDL3
 * {@link InputConstants} bindings to canonical {@link KeyCodes}.
 */
public final class KeyService implements KuiKeyService {
    public static final KeyService INSTANCE = new KeyService();

    private KeyService() {
    }

    @Override
    public boolean isReleaseMouseDown() {
        return PhysicalKeyState.isDown(Keybindings.RELEASE_MOUSE.getKey());
    }

    @Override
    public int devToolsKey() {
        return keyCodeOrUnknown(Keybindings.DEV_TOOLS);
    }

    @Override
    public int resourceManagerKey() {
        return keyCodeOrUnknown(Keybindings.RESOURCE_MANAGER);
    }

    @Override
    public int reloadKey() {
        return keyCodeOrUnknown(Keybindings.RELOAD);
    }

    private static int keyCodeOrUnknown(net.minecraft.client.KeyMapping mapping) {
        InputConstants.Key key = mapping.getKey();
        if (key == null || key.equals(InputConstants.UNKNOWN) || key.getType() != InputConstants.Type.KEYBOARD) {
            return KeyCodes.KEY_UNKNOWN;
        }
        return SdlKeyMapper.fromSdlScancode(key.getValue());
    }
}
