package io.github.kltyton.kltytonui.spi;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLKeycode;

/**
 * Translates between Minecraft 26.3 SDL3 input codes ({@link InputConstants}
 * scancodes, 1-based SDL mouse buttons, {@link SDLKeycode} modifier masks) and
 * KUI's canonical {@link KeyCodes}.
 */
public final class SdlKeyMapper {
    private SdlKeyMapper() {
    }

    public static int fromSdlScancode(int scancode) {
        if (scancode >= InputConstants.KEY_A && scancode <= InputConstants.KEY_Z) {
            return KeyCodes.KEY_A + (scancode - InputConstants.KEY_A);
        }
        if (scancode >= InputConstants.KEY_1 && scancode <= InputConstants.KEY_9) {
            return KeyCodes.KEY_1 + (scancode - InputConstants.KEY_1);
        }
        if (scancode >= InputConstants.KEY_F1 && scancode <= InputConstants.KEY_F12) {
            return KeyCodes.KEY_F1 + (scancode - InputConstants.KEY_F1);
        }
        if (scancode >= InputConstants.KEY_F13 && scancode <= InputConstants.KEY_F24) {
            return KeyCodes.KEY_F13 + (scancode - InputConstants.KEY_F13);
        }
        if (scancode >= InputConstants.KEY_NUMPAD1 && scancode <= InputConstants.KEY_NUMPAD9) {
            return KeyCodes.KEY_KP_1 + (scancode - InputConstants.KEY_NUMPAD1);
        }
        return switch (scancode) {
            case InputConstants.KEY_0 -> KeyCodes.KEY_0;
            case InputConstants.KEY_NUMPAD0 -> KeyCodes.KEY_KP_0;
            case InputConstants.KEY_NUMPADCOMMA -> KeyCodes.KEY_KP_DECIMAL;
            case InputConstants.KEY_RETURN -> KeyCodes.KEY_ENTER;
            case InputConstants.KEY_ESCAPE -> KeyCodes.KEY_ESCAPE;
            case InputConstants.KEY_BACKSPACE -> KeyCodes.KEY_BACKSPACE;
            case InputConstants.KEY_TAB -> KeyCodes.KEY_TAB;
            case InputConstants.KEY_SPACE -> KeyCodes.KEY_SPACE;
            case InputConstants.KEY_MINUS -> KeyCodes.KEY_MINUS;
            case InputConstants.KEY_EQUALS -> KeyCodes.KEY_EQUAL;
            case InputConstants.KEY_LBRACKET -> KeyCodes.KEY_LEFT_BRACKET;
            case InputConstants.KEY_RBRACKET -> KeyCodes.KEY_RIGHT_BRACKET;
            case InputConstants.KEY_BACKSLASH -> KeyCodes.KEY_BACKSLASH;
            case InputConstants.KEY_SEMICOLON -> KeyCodes.KEY_SEMICOLON;
            case InputConstants.KEY_APOSTROPHE -> KeyCodes.KEY_APOSTROPHE;
            case InputConstants.KEY_GRAVE -> KeyCodes.KEY_GRAVE_ACCENT;
            case InputConstants.KEY_COMMA -> KeyCodes.KEY_COMMA;
            case InputConstants.KEY_PERIOD -> KeyCodes.KEY_PERIOD;
            case InputConstants.KEY_SLASH -> KeyCodes.KEY_SLASH;
            case InputConstants.KEY_CAPSLOCK -> KeyCodes.KEY_CAPS_LOCK;
            case InputConstants.KEY_SCROLLLOCK -> KeyCodes.KEY_SCROLL_LOCK;
            case InputConstants.KEY_NUMLOCK -> KeyCodes.KEY_NUM_LOCK;
            case InputConstants.KEY_PRINTSCREEN -> KeyCodes.KEY_PRINT_SCREEN;
            case InputConstants.KEY_PAUSE -> KeyCodes.KEY_PAUSE;
            case InputConstants.KEY_INSERT -> KeyCodes.KEY_INSERT;
            case InputConstants.KEY_HOME -> KeyCodes.KEY_HOME;
            case InputConstants.KEY_PAGEUP -> KeyCodes.KEY_PAGE_UP;
            case InputConstants.KEY_DELETE -> KeyCodes.KEY_DELETE;
            case InputConstants.KEY_END -> KeyCodes.KEY_END;
            case InputConstants.KEY_PAGEDOWN -> KeyCodes.KEY_PAGE_DOWN;
            case InputConstants.KEY_RIGHT -> KeyCodes.KEY_RIGHT;
            case InputConstants.KEY_LEFT -> KeyCodes.KEY_LEFT;
            case InputConstants.KEY_DOWN -> KeyCodes.KEY_DOWN;
            case InputConstants.KEY_UP -> KeyCodes.KEY_UP;
            case InputConstants.KEY_MULTIPLY -> KeyCodes.KEY_KP_MULTIPLY;
            case InputConstants.KEY_ADD -> KeyCodes.KEY_KP_ADD;
            case InputConstants.KEY_NUMPADENTER -> KeyCodes.KEY_KP_ENTER;
            case InputConstants.KEY_NUMPADEQUALS -> KeyCodes.KEY_KP_EQUAL;
            case InputConstants.KEY_LCONTROL -> KeyCodes.KEY_LEFT_CONTROL;
            case InputConstants.KEY_LSHIFT -> KeyCodes.KEY_LEFT_SHIFT;
            case InputConstants.KEY_LALT -> KeyCodes.KEY_LEFT_ALT;
            case InputConstants.KEY_LGUI -> KeyCodes.KEY_LEFT_SUPER;
            case InputConstants.KEY_RCONTROL -> KeyCodes.KEY_RIGHT_CONTROL;
            case InputConstants.KEY_RSHIFT -> KeyCodes.KEY_RIGHT_SHIFT;
            case InputConstants.KEY_RALT -> KeyCodes.KEY_RIGHT_ALT;
            case InputConstants.KEY_RGUI -> KeyCodes.KEY_RIGHT_SUPER;
            // Never pass raw SDL scancodes into the canonical GLFW keyCode space:
            // SDL scancodes such as MODE (257) and MEDIA_PLAY (262) numerically collide
            // with KeyCodes.KEY_ENTER (257) and KeyCodes.KEY_RIGHT (262).
            default -> KeyCodes.KEY_UNKNOWN;
        };
    }

    public static int toSdlScancode(int canonicalKey) {
        if (canonicalKey >= KeyCodes.KEY_A && canonicalKey <= KeyCodes.KEY_Z) {
            return InputConstants.KEY_A + (canonicalKey - KeyCodes.KEY_A);
        }
        if (canonicalKey >= KeyCodes.KEY_1 && canonicalKey <= KeyCodes.KEY_9) {
            return InputConstants.KEY_1 + (canonicalKey - KeyCodes.KEY_1);
        }
        if (canonicalKey >= KeyCodes.KEY_F1 && canonicalKey <= KeyCodes.KEY_F12) {
            return InputConstants.KEY_F1 + (canonicalKey - KeyCodes.KEY_F1);
        }
        if (canonicalKey >= KeyCodes.KEY_F13 && canonicalKey <= KeyCodes.KEY_F24) {
            return InputConstants.KEY_F13 + (canonicalKey - KeyCodes.KEY_F13);
        }
        if (canonicalKey >= KeyCodes.KEY_KP_1 && canonicalKey <= KeyCodes.KEY_KP_9) {
            return InputConstants.KEY_NUMPAD1 + (canonicalKey - KeyCodes.KEY_KP_1);
        }
        return switch (canonicalKey) {
            case KeyCodes.KEY_0 -> InputConstants.KEY_0;
            case KeyCodes.KEY_KP_0 -> InputConstants.KEY_NUMPAD0;
            case KeyCodes.KEY_KP_DECIMAL -> InputConstants.KEY_NUMPADCOMMA;
            case KeyCodes.KEY_ENTER -> InputConstants.KEY_RETURN;
            case KeyCodes.KEY_ESCAPE -> InputConstants.KEY_ESCAPE;
            case KeyCodes.KEY_BACKSPACE -> InputConstants.KEY_BACKSPACE;
            case KeyCodes.KEY_TAB -> InputConstants.KEY_TAB;
            case KeyCodes.KEY_SPACE -> InputConstants.KEY_SPACE;
            case KeyCodes.KEY_MINUS -> InputConstants.KEY_MINUS;
            case KeyCodes.KEY_EQUAL -> InputConstants.KEY_EQUALS;
            case KeyCodes.KEY_LEFT_BRACKET -> InputConstants.KEY_LBRACKET;
            case KeyCodes.KEY_RIGHT_BRACKET -> InputConstants.KEY_RBRACKET;
            case KeyCodes.KEY_BACKSLASH -> InputConstants.KEY_BACKSLASH;
            case KeyCodes.KEY_SEMICOLON -> InputConstants.KEY_SEMICOLON;
            case KeyCodes.KEY_APOSTROPHE -> InputConstants.KEY_APOSTROPHE;
            case KeyCodes.KEY_GRAVE_ACCENT -> InputConstants.KEY_GRAVE;
            case KeyCodes.KEY_COMMA -> InputConstants.KEY_COMMA;
            case KeyCodes.KEY_PERIOD -> InputConstants.KEY_PERIOD;
            case KeyCodes.KEY_SLASH -> InputConstants.KEY_SLASH;
            case KeyCodes.KEY_CAPS_LOCK -> InputConstants.KEY_CAPSLOCK;
            case KeyCodes.KEY_SCROLL_LOCK -> InputConstants.KEY_SCROLLLOCK;
            case KeyCodes.KEY_NUM_LOCK -> InputConstants.KEY_NUMLOCK;
            case KeyCodes.KEY_PRINT_SCREEN -> InputConstants.KEY_PRINTSCREEN;
            case KeyCodes.KEY_PAUSE -> InputConstants.KEY_PAUSE;
            case KeyCodes.KEY_INSERT -> InputConstants.KEY_INSERT;
            case KeyCodes.KEY_HOME -> InputConstants.KEY_HOME;
            case KeyCodes.KEY_PAGE_UP -> InputConstants.KEY_PAGEUP;
            case KeyCodes.KEY_DELETE -> InputConstants.KEY_DELETE;
            case KeyCodes.KEY_END -> InputConstants.KEY_END;
            case KeyCodes.KEY_PAGE_DOWN -> InputConstants.KEY_PAGEDOWN;
            case KeyCodes.KEY_RIGHT -> InputConstants.KEY_RIGHT;
            case KeyCodes.KEY_LEFT -> InputConstants.KEY_LEFT;
            case KeyCodes.KEY_DOWN -> InputConstants.KEY_DOWN;
            case KeyCodes.KEY_UP -> InputConstants.KEY_UP;
            case KeyCodes.KEY_KP_MULTIPLY -> InputConstants.KEY_MULTIPLY;
            case KeyCodes.KEY_KP_ADD -> InputConstants.KEY_ADD;
            case KeyCodes.KEY_KP_ENTER -> InputConstants.KEY_NUMPADENTER;
            case KeyCodes.KEY_KP_EQUAL -> InputConstants.KEY_NUMPADEQUALS;
            case KeyCodes.KEY_LEFT_CONTROL -> InputConstants.KEY_LCONTROL;
            case KeyCodes.KEY_LEFT_SHIFT -> InputConstants.KEY_LSHIFT;
            case KeyCodes.KEY_LEFT_ALT -> InputConstants.KEY_LALT;
            case KeyCodes.KEY_LEFT_SUPER -> InputConstants.KEY_LGUI;
            case KeyCodes.KEY_RIGHT_CONTROL -> InputConstants.KEY_RCONTROL;
            case KeyCodes.KEY_RIGHT_SHIFT -> InputConstants.KEY_RSHIFT;
            case KeyCodes.KEY_RIGHT_ALT -> InputConstants.KEY_RALT;
            case KeyCodes.KEY_RIGHT_SUPER -> InputConstants.KEY_RGUI;
            default -> -1;
        };
    }

    /**
     * Converts Minecraft 26.3 SDL mouse button indices (1=left, 2=middle, 3=right)
     * into KUI's canonical indices (0=left, 1=right, 2=middle).
     */
    public static int fromSdlMouseButton(int sdlButton) {
        return switch (sdlButton) {
            case InputConstants.MOUSE_BUTTON_LEFT -> KeyCodes.MOUSE_BUTTON_LEFT;
            case InputConstants.MOUSE_BUTTON_RIGHT -> KeyCodes.MOUSE_BUTTON_RIGHT;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> KeyCodes.MOUSE_BUTTON_MIDDLE;
            default -> sdlButton > 3 ? sdlButton - 1 : sdlButton;
        };
    }

    /**
     * Converts SDL3 {@code SDL_Keymod} bitflags into KUI's canonical modifier bits.
     */
    public static int fromSdlModifiers(int sdlModifiers) {
        int mods = 0;
        if ((sdlModifiers & SDLKeycode.SDL_KMOD_SHIFT) != 0) mods |= KeyCodes.MOD_SHIFT;
        if ((sdlModifiers & SDLKeycode.SDL_KMOD_CTRL) != 0) mods |= KeyCodes.MOD_CONTROL;
        if ((sdlModifiers & SDLKeycode.SDL_KMOD_ALT) != 0) mods |= KeyCodes.MOD_ALT;
        if ((sdlModifiers & SDLKeycode.SDL_KMOD_GUI) != 0) mods |= KeyCodes.MOD_SUPER;
        return mods;
    }
}
