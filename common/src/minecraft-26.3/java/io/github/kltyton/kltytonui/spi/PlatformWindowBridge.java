package io.github.kltyton.kltytonui.spi;

import com.mojang.blaze3d.platform.VideoMode;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Pointer;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Windowing, cursor, and native file-dialog bridge for SDL3-backed Minecraft 26.3+.
 */
public final class PlatformWindowBridge {
    private static final Map<KeyCodes.StandardCursor, Long> STANDARD = new EnumMap<>(KeyCodes.StandardCursor.class);
    private static boolean initialized = false;
    private static long currentHandle = 0L;
    private static boolean systemCursorHidden = false;

    private PlatformWindowBridge() {
    }

    public static void initCursors() {
        if (initialized) return;
        initialized = true;
        put(KeyCodes.StandardCursor.ARROW, SDLMouse.SDL_SYSTEM_CURSOR_DEFAULT);
        put(KeyCodes.StandardCursor.IBEAM, SDLMouse.SDL_SYSTEM_CURSOR_TEXT);
        put(KeyCodes.StandardCursor.CROSSHAIR, SDLMouse.SDL_SYSTEM_CURSOR_CROSSHAIR);
        put(KeyCodes.StandardCursor.POINTER, SDLMouse.SDL_SYSTEM_CURSOR_POINTER);
        put(KeyCodes.StandardCursor.RESIZE_EW, SDLMouse.SDL_SYSTEM_CURSOR_EW_RESIZE);
        put(KeyCodes.StandardCursor.RESIZE_NS, SDLMouse.SDL_SYSTEM_CURSOR_NS_RESIZE);
        put(KeyCodes.StandardCursor.RESIZE_NWSE, SDLMouse.SDL_SYSTEM_CURSOR_NWSE_RESIZE);
    }

    private static void put(KeyCodes.StandardCursor cursor, int sdlSystemCursor) {
        long handle = 0L;
        try {
            handle = SDLMouse.SDL_CreateSystemCursor(sdlSystemCursor);
        } catch (Throwable ignored) {
        }
        STANDARD.put(cursor, handle);
    }

    public static void setStandardCursor(KeyCodes.StandardCursor cursor) {
        initCursors();
        long handle = STANDARD.getOrDefault(cursor, STANDARD.getOrDefault(KeyCodes.StandardCursor.ARROW, 0L));
        if (handle == 0L || handle == currentHandle) return;
        currentHandle = handle;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return;
        try {
            SDLMouse.SDL_SetCursor(handle);
        } catch (Throwable ignored) {
        }
    }

    public static void setSystemCursorHidden(boolean hidden) {
        if (systemCursorHidden == hidden) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return;
        try {
            if (hidden) {
                SDLMouse.SDL_HideCursor();
            } else {
                SDLMouse.SDL_ShowCursor();
            }
            systemCursorHidden = hidden;
        } catch (Throwable ignored) {
        }
    }

    public static String getKeyName(int keyCode, int scanCode) {
        try {
            int sdlScancode = SdlKeyMapper.toSdlScancode(keyCode);
            if (sdlScancode > 0) {
                int sdlKey = SDLKeyboard.SDL_GetKeyFromScancode(sdlScancode, (short) 0, false);
                if (sdlKey != 0) {
                    String name = SDLKeyboard.SDL_GetKeyName(sdlKey);
                    if (name != null && !name.isBlank()) return name;
                }
            }
            if (scanCode > 0) {
                String name = SDLKeyboard.SDL_GetKeyName(scanCode);
                if (name != null && !name.isBlank()) return name;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static int[] resolveMonitorPhysicalSize(Window window) {
        if (window == null) return null;
        try {
            VideoMode mode = window.getActiveVideoMode();
            if (mode != null && mode.getWidth() > 0 && mode.getHeight() > 0) {
                return new int[]{mode.getWidth(), mode.getHeight()};
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static double resolveWindowContentScale(Window window) {
        if (window == null) return 1.0d;
        try {
            float density = window.getPixelDensity();
            return density > 0.0f && Float.isFinite(density) ? density : 1.0d;
        } catch (Throwable ignored) {
            return 1.0d;
        }
    }

    /**
     * Opens the native OS file picker via SDL3's {@link SDLDialog#SDL_ShowOpenFileDialog}
     * (works even when Minecraft sets {@code java.awt.headless=true}).
     */
    public static String openFileDialog(String title, String pattern, String description, boolean multiple) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        SDL_DialogFileCallback callback = SDL_DialogFileCallback.create((userdata, filelist, filter) -> {
            try {
                if (filelist != 0L) {
                    StringBuilder sb = new StringBuilder();
                    long offset = 0L;
                    while (true) {
                        long ptr = MemoryUtil.memGetAddress(filelist + offset);
                        if (ptr == 0L) break;
                        String path = MemoryUtil.memUTF8Safe(ptr);
                        if (path != null && !path.isBlank()) {
                            if (sb.length() > 0) sb.append(';');
                            sb.append(path);
                        }
                        offset += Pointer.POINTER_SIZE;
                    }
                    if (sb.length() > 0) {
                        result.set(sb.toString());
                    }
                }
            } finally {
                latch.countDown();
            }
        });
        try (MemoryStack stack = MemoryStack.stackPush()) {
            String sdlPattern = normalizeSdlFilterPattern(pattern);
            SDL_DialogFileFilter.Buffer filters = null;
            if (sdlPattern != null) {
                filters = SDL_DialogFileFilter.malloc(1, stack);
                String filterName = (description == null || description.isBlank()) ? "Files" : description;
                filters.get(0).set(stack.UTF8(filterName), stack.UTF8(sdlPattern));
            }
            // Pass window = 0L (unowned) so the OS dialog does not deadlock waiting on
            // the Minecraft render thread's window message queue while we pump events.
            SDLDialog.SDL_ShowOpenFileDialog(callback, 0L, 0L, filters, (CharSequence) null, multiple);
            while (!latch.await(16L, TimeUnit.MILLISECONDS)) {
                try {
                    SDLEvents.SDL_PumpEvents();
                } catch (Throwable ignored) {
                }
            }
            return result.get();
        } catch (Throwable ignored) {
            return openAwtFallbackDialog(title, multiple);
        } finally {
            callback.free();
        }
    }

    private static String normalizeSdlFilterPattern(String pattern) {
        if (pattern == null) return null;
        String trimmed = pattern.trim();
        if (trimmed.isEmpty() || "*".equals(trimmed) || "*.*".equals(trimmed)) return null;
        if (trimmed.startsWith("*.")) trimmed = trimmed.substring(2);
        else if (trimmed.startsWith(".")) trimmed = trimmed.substring(1);
        return trimmed.isEmpty() || "*".equals(trimmed) ? null : trimmed;
    }

    private static String openAwtFallbackDialog(String title, boolean multiple) {
        try {
            if (java.awt.GraphicsEnvironment.isHeadless()) return null;
            java.awt.FileDialog dialog = new java.awt.FileDialog((java.awt.Frame) null, title, java.awt.FileDialog.LOAD);
            dialog.setMultipleMode(multiple);
            dialog.setVisible(true);
            java.io.File[] files = dialog.getFiles();
            dialog.dispose();
            if (files == null || files.length == 0) return null;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < files.length; i++) {
                if (i > 0) sb.append(';');
                sb.append(files[i].getAbsolutePath());
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
