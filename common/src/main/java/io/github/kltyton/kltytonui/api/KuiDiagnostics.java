package io.github.kltyton.kltytonui.api;

import io.github.kltyton.kltytonui.api.compat.KuiExternalModelProviderRegistry;
import io.github.kltyton.kltytonui.dom.DocumentRegistry;
import io.github.kltyton.kltytonui.render.RenderBatchStats;
import io.github.kltyton.kltytonui.script.neon.NeonPageRuntime;
import io.github.kltyton.kltytonui.script.neon.host.NeonSecurityPolicy;
import io.github.kltyton.kltytonui.spi.KuiRenderCapability;
import io.github.kltyton.kltytonui.spi.KuiServices;
import io.github.kltyton.kltytonui.world.WorldWindow;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Unified read-only diagnostics and capability discovery entry point for KltytonUI (C15/C16/U38).
 *
 * <p>Mirrors the ecosystem diagnostics pattern ({@code LumenFxDiagnostics}, {@code InteractiveScenes.diagnostics})
 * so external libraries, profilers, and DevTools can inspect runtime state without reflection.</p>
 */
public final class KuiDiagnostics {
    public static final String CAP_DIAGNOSTICS = "kltytonui:diagnostics";
    public static final String CAP_WORLD_WINDOW = "kltytonui:world_window";
    public static final String CAP_MODEL_PREVIEW = "kltytonui:model_preview";
    public static final String CAP_NEON_SANDBOX = "kltytonui:neon_sandbox";
    public static final String CAP_RENDERPEARL = "kltytonui:renderpearl";
    public static final String CAP_VULKAN_SAFE = "kltytonui:vulkan_safe";
    public static final String CAP_STENCIL_CLIP = "kltytonui:stencil_clip";
    public static final String CAP_CLIP_LAYERS = "kltytonui:clip_layers";
    public static final String CAP_ZERO_TO_ONE_DEPTH = "kltytonui:zero_to_one_depth";
    public static final String CAP_COMPAT_MODEL_PROVIDERS = "kltytonui:compat_model_providers";
    public static final String CAP_COMPAT_SOCKET_ATTACHMENTS = "kltytonui:compat_socket_attachments";
    public static final String CAP_COMPAT_VIEWPORT_OVERLAYS = "kltytonui:compat_viewport_overlays";
    public static final String CAP_COMPAT_INTERACTIVE_HUD = "kltytonui:compat_interactive_hud";

    public record Snapshot(
            String backendName,
            String driverInfo,
            boolean vulkanSafe,
            boolean renderpearlNative,
            boolean stencilSupported,
            boolean clipLayersUsed,
            boolean zeroToOneDepth,
            int activeDocuments,
            int activeWorldWindows,
            int activeScriptRealms,
            int lastGraphFlushes,
            int lastImageFlushes,
            int lastSharedFlushes,
            int lastItemDraws,
            long lastItemNanos,
            int lastFullLayoutCommits,
            int lastTransformCommits,
            int lastRasterTasks,
            long lastRasterNanos,
            int fontAtlasPages,
            int fontAtlasUsedPercent,
            int fontCacheEntries,
            boolean fontAtlasExhausted,
            long blankTexts,
            boolean scriptSandboxEnabled
    ) {
    }

    private KuiDiagnostics() {
    }

    public static Snapshot snapshot() {
        KuiRenderCapability cap = safeCapabilities();
        int activeDocs = 0;
        for (var doc : DocumentRegistry.getAll()) {
            if (doc != null && !doc.isDisposed()) activeDocs++;
        }
        return new Snapshot(
                cap.backendName(),
                cap.driverInfo(),
                cap.vulkanSafe(),
                cap.renderpearlNative(),
                cap.stencilSupported(),
                cap.clipLayersUsed(),
                cap.zeroToOneDepth(),
                activeDocs,
                WorldWindow.windows.size(),
                NeonPageRuntime.activeRuntimeCount(),
                RenderBatchStats.lastGraphFlushes(),
                RenderBatchStats.lastImageFlushes(),
                RenderBatchStats.lastSharedFlushes(),
                RenderBatchStats.lastItemDraws(),
                RenderBatchStats.lastItemNanos(),
                RenderBatchStats.lastFullCommits(),
                RenderBatchStats.lastTransformCommits(),
                RenderBatchStats.lastRasterTasks(),
                RenderBatchStats.lastRasterNanos(),
                RenderBatchStats.atlasPages(),
                RenderBatchStats.atlasUsedPercent(),
                RenderBatchStats.cacheEntries(),
                RenderBatchStats.atlasExhausted(),
                RenderBatchStats.blankTexts(),
                !NeonSecurityPolicy.isUnrestricted()
        );
    }

    public static Set<String> capabilities() {
        KuiRenderCapability cap = safeCapabilities();
        Set<String> caps = new LinkedHashSet<>();
        caps.add(CAP_DIAGNOSTICS);
        caps.add(CAP_WORLD_WINDOW);
        caps.add(CAP_MODEL_PREVIEW);
        caps.add(CAP_COMPAT_SOCKET_ATTACHMENTS);
        caps.add(CAP_COMPAT_VIEWPORT_OVERLAYS);
        caps.add(CAP_COMPAT_INTERACTIVE_HUD);
        if (!NeonSecurityPolicy.isUnrestricted()) caps.add(CAP_NEON_SANDBOX);
        if (cap.renderpearlNative()) caps.add(CAP_RENDERPEARL);
        if (cap.vulkanSafe()) caps.add(CAP_VULKAN_SAFE);
        if (cap.stencilSupported()) caps.add(CAP_STENCIL_CLIP);
        if (cap.clipLayersUsed()) caps.add(CAP_CLIP_LAYERS);
        if (cap.zeroToOneDepth()) caps.add(CAP_ZERO_TO_ONE_DEPTH);
        if (KuiExternalModelProviderRegistry.hasProviders()) caps.add(CAP_COMPAT_MODEL_PROVIDERS);
        return Collections.unmodifiableSet(caps);
    }

    public static boolean hasCapability(String capabilityId) {
        return capabilityId != null && capabilities().contains(capabilityId);
    }

    private static KuiRenderCapability safeCapabilities() {
        try {
            KuiRenderCapability cap = KuiServices.render().capabilities();
            return cap != null ? cap : new KuiRenderCapability("OpenGL", "", false, false, true, false, false);
        } catch (Throwable ignored) {
            return new KuiRenderCapability("Headless", "", true, false, false, false, false);
        }
    }
}
