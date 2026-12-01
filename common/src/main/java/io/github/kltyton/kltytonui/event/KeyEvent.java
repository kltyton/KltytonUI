package io.github.kltyton.kltytonui.event;

import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.init.Element;
import io.github.kltyton.kltytonui.event.Event;
import io.github.kltyton.kltytonui.render.Operation;
import io.github.kltyton.kltytonui.spi.KeyCodes;
import io.github.kltyton.kltytonui.spi.PlatformWindowBridge;

public class KeyEvent extends Event {
    public enum Source {
        INPUT_EVENT,
        SCREEN_EVENT
    }

    public final int keyCode;
    public final int scanCode;
    public final int modifiers;
    public final String key;
    public final String code;
    public final boolean repeat;
    public final Source source;
    public boolean altKey;
    public boolean shiftKey;
    public boolean controlKey;

    /** 浏览器名称别名：JS 里 e.ctrlKey 访问 controlKey。 */
    public boolean getCtrlKey() {
        return controlKey;
    }
    public boolean metaKey;

    public KeyEvent(Element target, String type, int keyCode, int scanCode, int modifiers, boolean repeat, Source source) {
        super(target, type, true);
        cancelable = true;
        this.keyCode = keyCode;
        this.scanCode = scanCode;
        this.modifiers = modifiers;
        this.repeat = repeat;
        this.key = resolveKey(keyCode, scanCode);
        this.code = resolveCode(keyCode);
        this.source = source == null ? Source.INPUT_EVENT : source;
        this.altKey = ((modifiers & KeyCodes.MOD_ALT) != 0)
                || isModifierPressed("key.keyboard.left.alt")
                || isModifierPressed("key.keyboard.right.alt");
        this.shiftKey = ((modifiers & KeyCodes.MOD_SHIFT) != 0)
                || isModifierPressed("key.keyboard.left.shift")
                || isModifierPressed("key.keyboard.right.shift");
        this.controlKey = ((modifiers & KeyCodes.MOD_CONTROL) != 0)
                || isModifierPressed("key.keyboard.left.control")
                || isModifierPressed("key.keyboard.right.control");
        this.metaKey = ((modifiers & KeyCodes.MOD_SUPER) != 0)
                || isModifierPressed("key.keyboard.left.win")
                || isModifierPressed("key.keyboard.right.win");
    }

    public static KeyEvent triggerEvent(Document document, String type, int keyCode, int scanCode, int modifiers, boolean repeat, Source source) {
        if (document == null) return null;
        Element target = document.getFocusedElement();
        if (target == null) target = document.getPressedElement();
        if (target == null) target = document.body;
        if (target == null) return null;
        KeyEvent event = new KeyEvent(target, type, keyCode, scanCode, modifiers, repeat, source);
        event.setTrusted(true);
        Event.tiggerEvent(event);
        return event;
    }

    public static KeyEvent triggerEvent(Document document, String type, int keyCode, boolean repeat) {
        return triggerEvent(document, type, keyCode, 0, 0, repeat, Source.INPUT_EVENT);
    }

    private static String resolveKey(int keyCode, int scanCode) {
        return switch (keyCode) {
            case KeyCodes.KEY_ENTER -> "Enter";
            case KeyCodes.KEY_ESCAPE -> "Escape";
            case KeyCodes.KEY_BACKSPACE -> "Backspace";
            case KeyCodes.KEY_TAB -> "Tab";
            case KeyCodes.KEY_SPACE -> " ";
            case KeyCodes.KEY_LEFT -> "ArrowLeft";
            case KeyCodes.KEY_RIGHT -> "ArrowRight";
            case KeyCodes.KEY_UP -> "ArrowUp";
            case KeyCodes.KEY_DOWN -> "ArrowDown";
            case KeyCodes.KEY_DELETE -> "Delete";
            case KeyCodes.KEY_HOME -> "Home";
            case KeyCodes.KEY_END -> "End";
            case KeyCodes.KEY_PAGE_UP -> "PageUp";
            case KeyCodes.KEY_PAGE_DOWN -> "PageDown";
            case KeyCodes.KEY_LEFT_SHIFT, KeyCodes.KEY_RIGHT_SHIFT -> "Shift";
            case KeyCodes.KEY_LEFT_CONTROL, KeyCodes.KEY_RIGHT_CONTROL -> "Control";
            case KeyCodes.KEY_LEFT_ALT, KeyCodes.KEY_RIGHT_ALT -> "Alt";
            case KeyCodes.KEY_LEFT_SUPER, KeyCodes.KEY_RIGHT_SUPER -> "Meta";
            default -> {
                String keyName = PlatformWindowBridge.getKeyName(keyCode, scanCode);
                if (keyName == null || keyName.isBlank()) yield "Unidentified";
                yield keyName.length() == 1 ? keyName.toLowerCase() : keyName;
            }
        };
    }

    private static String resolveCode(int keyCode) {
        return switch (keyCode) {
            case KeyCodes.KEY_A -> "KeyA";
            case KeyCodes.KEY_B -> "KeyB";
            case KeyCodes.KEY_C -> "KeyC";
            case KeyCodes.KEY_D -> "KeyD";
            case KeyCodes.KEY_E -> "KeyE";
            case KeyCodes.KEY_F -> "KeyF";
            case KeyCodes.KEY_G -> "KeyG";
            case KeyCodes.KEY_H -> "KeyH";
            case KeyCodes.KEY_I -> "KeyI";
            case KeyCodes.KEY_J -> "KeyJ";
            case KeyCodes.KEY_K -> "KeyK";
            case KeyCodes.KEY_L -> "KeyL";
            case KeyCodes.KEY_M -> "KeyM";
            case KeyCodes.KEY_N -> "KeyN";
            case KeyCodes.KEY_O -> "KeyO";
            case KeyCodes.KEY_P -> "KeyP";
            case KeyCodes.KEY_Q -> "KeyQ";
            case KeyCodes.KEY_R -> "KeyR";
            case KeyCodes.KEY_S -> "KeyS";
            case KeyCodes.KEY_T -> "KeyT";
            case KeyCodes.KEY_U -> "KeyU";
            case KeyCodes.KEY_V -> "KeyV";
            case KeyCodes.KEY_W -> "KeyW";
            case KeyCodes.KEY_X -> "KeyX";
            case KeyCodes.KEY_Y -> "KeyY";
            case KeyCodes.KEY_Z -> "KeyZ";
            case KeyCodes.KEY_0 -> "Digit0";
            case KeyCodes.KEY_1 -> "Digit1";
            case KeyCodes.KEY_2 -> "Digit2";
            case KeyCodes.KEY_3 -> "Digit3";
            case KeyCodes.KEY_4 -> "Digit4";
            case KeyCodes.KEY_5 -> "Digit5";
            case KeyCodes.KEY_6 -> "Digit6";
            case KeyCodes.KEY_7 -> "Digit7";
            case KeyCodes.KEY_8 -> "Digit8";
            case KeyCodes.KEY_9 -> "Digit9";
            case KeyCodes.KEY_ENTER -> "Enter";
            case KeyCodes.KEY_ESCAPE -> "Escape";
            case KeyCodes.KEY_BACKSPACE -> "Backspace";
            case KeyCodes.KEY_TAB -> "Tab";
            case KeyCodes.KEY_SPACE -> "Space";
            case KeyCodes.KEY_LEFT -> "ArrowLeft";
            case KeyCodes.KEY_RIGHT -> "ArrowRight";
            case KeyCodes.KEY_UP -> "ArrowUp";
            case KeyCodes.KEY_DOWN -> "ArrowDown";
            case KeyCodes.KEY_DELETE -> "Delete";
            case KeyCodes.KEY_LEFT_SHIFT -> "ShiftLeft";
            case KeyCodes.KEY_RIGHT_SHIFT -> "ShiftRight";
            case KeyCodes.KEY_LEFT_CONTROL -> "ControlLeft";
            case KeyCodes.KEY_RIGHT_CONTROL -> "ControlRight";
            case KeyCodes.KEY_LEFT_ALT -> "AltLeft";
            case KeyCodes.KEY_RIGHT_ALT -> "AltRight";
            case KeyCodes.KEY_LEFT_SUPER -> "MetaLeft";
            case KeyCodes.KEY_RIGHT_SUPER -> "MetaRight";
            default -> "Unidentified";
        };
    }

    private static boolean isModifierPressed(String key) {
        try {
            return Operation.isKeyPressed(key);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public KeyEvent clone() {
        KeyEvent copy = new KeyEvent(target instanceof Element element ? element : null, type, keyCode, scanCode, modifiers, repeat, source);
        copyTo(copy);
        copy.altKey = altKey;
        copy.shiftKey = shiftKey;
        copy.controlKey = controlKey;
        copy.metaKey = metaKey;
        return copy;
    }
}
