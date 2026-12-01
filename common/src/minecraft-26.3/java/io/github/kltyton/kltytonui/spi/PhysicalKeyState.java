package io.github.kltyton.kltytonui.spi;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLMouse;

import java.nio.FloatBuffer;

/**
 * Reads a binding's physical state directly from MC 26.3 / SDL3 without going
 * through {@code KeyMapping.isDown()}.
 */
public final class PhysicalKeyState {
    private PhysicalKeyState() {
    }

    public static boolean isDown(InputConstants.Key key) {
        if (key == null || key.equals(InputConstants.UNKNOWN)) return false;
        if (key.getType() == InputConstants.Type.MOUSE) {
            int button = key.getValue();
            if (button <= 0 || button > 31) return false;
            try {
                int mask = SDLMouse.SDL_GetMouseState((FloatBuffer) null, (FloatBuffer) null);
                return (mask & (1 << (button - 1))) != 0;
            } catch (Throwable ignored) {
                return false;
            }
        }
        if (key.getType() == InputConstants.Type.KEYBOARD) {
            int scancode = key.getValue();
            return scancode > 0 && InputConstants.isKeyDown(scancode);
        }
        return false;
    }
}
