package io.github.kltyton.kltytonui.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;

/**
 * Tracks the active {@link RenderTarget} that KUI's Renderpearl passes draw into
 * (main window, PIP target, or offscreen filter/cache FBO).
 */
public final class OutputTargets {
    private static RenderTarget current;

    private OutputTargets() {
    }

    public static void setCurrent(RenderTarget target) {
        current = target;
    }

    /** Returns the logical override, including null for the dynamically resolved main target. */
    public static RenderTarget rawCurrentTarget() {
        return current;
    }

    public static RenderTarget currentTarget() {
        RenderTarget target = current;
        if (target != null) return target;
        try {
            return Minecraft.getInstance().gameRenderer.mainRenderTarget();
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }
}
