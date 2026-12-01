package io.github.kltyton.kltytonui.spi;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.util.EnumMap;
import java.util.Map;

/**
 * Windowing and cursor bridge for GLFW-backed Minecraft versions (1.18.2 through 26.2).
 *
 * <p>Minecraft 26.3+ replaces this class via {@code common/src/minecraft-26.3/java}
 * with an SDL3 + Blaze3D implementation so shared code never imports GLFW.</p>
 */
public final class PlatformWindowBridge {
    private static final int GLFW_RESIZE_NWSE_CURSOR = 0x00036007;
    private static final Map<KeyCodes.StandardCursor, Long> STANDARD = new EnumMap<>(KeyCodes.StandardCursor.class);
    private static boolean initialized = false;
    private static long currentHandle = 0L;
    private static boolean systemCursorHidden = false;

    private PlatformWindowBridge() {
    }

    public static void initCursors() {
        if (initialized) return;
        initialized = true;
        put(KeyCodes.StandardCursor.ARROW, GLFW.GLFW_ARROW_CURSOR);
        put(KeyCodes.StandardCursor.IBEAM, GLFW.GLFW_IBEAM_CURSOR);
        put(KeyCodes.StandardCursor.CROSSHAIR, GLFW.GLFW_CROSSHAIR_CURSOR);
        put(KeyCodes.StandardCursor.POINTER, GLFW.GLFW_HAND_CURSOR);
        put(KeyCodes.StandardCursor.RESIZE_EW, GLFW.GLFW_HRESIZE_CURSOR);
        put(KeyCodes.StandardCursor.RESIZE_NS, GLFW.GLFW_VRESIZE_CURSOR);
        put(KeyCodes.StandardCursor.RESIZE_NWSE, GLFW_RESIZE_NWSE_CURSOR);
    }

    private static void put(KeyCodes.StandardCursor cursor, int shape) {
        long handle = 0L;
        try {
            handle = GLFW.glfwCreateStandardCursor(shape);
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
        long window = KuiServices.client().getWindowHandle();
        if (window == 0L) return;

        GLFW.glfwSetCursor(window, handle);
    }

    public static void setSystemCursorHidden(boolean hidden) {
        if (systemCursorHidden == hidden) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return;
        long window = KuiServices.client().getWindowHandle();
        if (window == 0L) return;

        GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, hidden ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
        systemCursorHidden = hidden;
    }

    public static String getKeyName(int keyCode, int scanCode) {
        try {
            return GLFW.glfwGetKeyName(keyCode, scanCode);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static int[] resolveMonitorPhysicalSize(Window window) {
        if (window == null || KuiServices.client().getWindowHandle() == 0L) return null;
        try {
            long monitor = GLFW.glfwGetWindowMonitor(KuiServices.client().getWindowHandle());
            if (monitor == 0L) {
                monitor = GLFW.glfwGetPrimaryMonitor();
            }
            if (monitor == 0L) return null;
            GLFWVidMode mode = GLFW.glfwGetVideoMode(monitor);
            return mode == null ? null : new int[]{mode.width(), mode.height()};
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static double resolveWindowContentScale(Window window) {
        if (window == null || KuiServices.client().getWindowHandle() == 0L) return 1.0d;
        float[] xScale = new float[1];
        float[] yScale = new float[1];
        try {
            GLFW.glfwGetWindowContentScale(KuiServices.client().getWindowHandle(), xScale, yScale);
            double scale = Math.max(xScale[0], yScale[0]);
            return scale > 0 && Double.isFinite(scale) ? scale : 1.0d;
        } catch (Throwable ignored) {
            return 1.0d;
        }
    }

    public static String openFileDialog(String title, String pattern, String description, boolean multiple) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8(pattern)).flip();
            return TinyFileDialogs.tinyfd_openFileDialog(title, "", filters, description, multiple);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
