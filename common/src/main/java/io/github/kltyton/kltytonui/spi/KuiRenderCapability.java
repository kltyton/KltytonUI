package io.github.kltyton.kltytonui.spi;

import java.util.Locale;

/**
 * Read-only capability descriptor of the active KUI graphics backend.
 *
 * <p>Aligned with ecosystem capability discovery (C16) and Renderpearl / Vulkan
 * compatibility checks (U02/U03).</p>
 */
public record KuiRenderCapability(
        String backendName,
        String driverInfo,
        boolean vulkanSafe,
        boolean renderpearlNative,
        boolean stencilSupported,
        boolean clipLayersUsed,
        boolean zeroToOneDepth
) {
    public KuiRenderCapability {
        backendName = backendName == null || backendName.isBlank() ? "OpenGL" : backendName;
        driverInfo = driverInfo == null ? "" : driverInfo;
    }

    public boolean isVulkan() {
        return backendName.toLowerCase(Locale.ROOT).contains("vulkan");
    }

    public boolean isOpenGl() {
        return backendName.toLowerCase(Locale.ROOT).contains("opengl");
    }
}
