package io.github.kltyton.kltytonui.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.kltyton.kltytonui.KltytonUI;
import io.github.kltyton.kltytonui.spi.KeyCodes;
import io.github.kltyton.kltytonui.spi.SdlKeyMapper;

/** Defensive entry points used by the Fabric 26.3 keyboard and mouse mixins. */
public final class FabricInput {
    private FabricInput() {
    }

    public static boolean keyPress(int key, int keycode, int rawAction, int rawModifiers) {
        if (rawAction != InputConstants.PRESS
                && rawAction != InputConstants.REPEAT
                && rawAction != InputConstants.RELEASE) {
            return false;
        }
        try {
            int canonicalKey = SdlKeyMapper.fromSdlScancode(key);
            int canonicalModifiers = SdlKeyMapper.fromSdlModifiers(rawModifiers);
            int action = rawAction == InputConstants.RELEASE ? KeyCodes.ACTION_RELEASE
                    : (rawAction == InputConstants.REPEAT ? KeyCodes.ACTION_REPEAT : KeyCodes.ACTION_PRESS);
            return io.github.kltyton.kltytonui.client.Client.handleKeyInput(
                    canonicalKey, keycode, action, canonicalModifiers);
        } catch (Throwable exception) {
            KltytonUI.LOGGER.error("[KUI Fabric] keyboard dispatch failed", exception);
            return false;
        }
    }

    public static boolean mouseButton(int sdlButton, int rawAction) {
        try {
            int button = SdlKeyMapper.fromSdlMouseButton(sdlButton);
            int action = rawAction == InputConstants.RELEASE ? KeyCodes.ACTION_RELEASE : KeyCodes.ACTION_PRESS;
            return io.github.kltyton.kltytonui.client.Client.handleMouseButton(button, action);
        } catch (Throwable exception) {
            KltytonUI.LOGGER.error("[KUI Fabric] mouse button dispatch failed", exception);
            return false;
        }
    }

    public static boolean mouseScroll(double delta) {
        try {
            return io.github.kltyton.kltytonui.client.Client.handleMouseScroll(delta);
        } catch (Throwable exception) {
            KltytonUI.LOGGER.error("[KUI Fabric] mouse scroll dispatch failed", exception);
            return false;
        }
    }
}
