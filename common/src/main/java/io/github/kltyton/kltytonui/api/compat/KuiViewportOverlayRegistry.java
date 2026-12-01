package io.github.kltyton.kltytonui.api.compat;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Zero-hard-dependency 3D viewport overlay SPI (U34).
 *
 * <p>Allows optional GPU VFX runtimes (such as LumenFX via {@code VfxViewportRenderer}) to render
 * into a KUI offscreen viewport pass while keeping strict module and license isolation. Matrices
 * are passed as column-major 16-float arrays so callers need no shared math library types.</p>
 */
public final class KuiViewportOverlayRegistry {
    private static final float[] IDENTITY_4X4 = {
            1, 0, 0, 0,
            0, 1, 0, 0,
            0, 0, 1, 0,
            0, 0, 0, 1
    };

    public record ViewportFrame(
            String viewportId,
            int width,
            int height,
            float partialTick,
            float[] viewMatrix16,
            float[] projectionMatrix16,
            Object renderTargetHandle,
            Map<String, Object> metadata
    ) {
        public ViewportFrame {
            viewportId = viewportId == null ? "" : viewportId;
            viewMatrix16 = viewMatrix16 != null && viewMatrix16.length == 16
                    ? Arrays.copyOf(viewMatrix16, 16)
                    : Arrays.copyOf(IDENTITY_4X4, 16);
            projectionMatrix16 = projectionMatrix16 != null && projectionMatrix16.length == 16
                    ? Arrays.copyOf(projectionMatrix16, 16)
                    : Arrays.copyOf(IDENTITY_4X4, 16);
            metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
        }

        @Override
        public float[] viewMatrix16() {
            return Arrays.copyOf(viewMatrix16, 16);
        }

        @Override
        public float[] projectionMatrix16() {
            return Arrays.copyOf(projectionMatrix16, 16);
        }
    }

    @FunctionalInterface
    public interface OverlayRenderer {
        void render(ViewportFrame frame);
    }

    private record Entry(String id, int priority, OverlayRenderer renderer) {}

    private static final Comparator<Entry> BY_PRIORITY_DESC =
            Comparator.comparingInt(Entry::priority).reversed().thenComparing(Entry::id);
    private static final CopyOnWriteArrayList<Entry> RENDERERS = new CopyOnWriteArrayList<>();

    private KuiViewportOverlayRegistry() {
    }

    public static void registerOverlay(String id, int priority, OverlayRenderer renderer) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(renderer, "renderer");
        if (id.isBlank()) throw new IllegalArgumentException("Overlay id must not be blank");
        RENDERERS.removeIf(entry -> entry.id().equals(id));
        RENDERERS.add(new Entry(id, priority, renderer));
        RENDERERS.sort(BY_PRIORITY_DESC);
    }

    public static boolean unregisterOverlay(String id) {
        if (id == null) return false;
        return RENDERERS.removeIf(entry -> entry.id().equals(id));
    }

    public static void renderOverlays(ViewportFrame frame) {
        if (frame == null || RENDERERS.isEmpty()) return;
        for (Entry entry : RENDERERS) {
            entry.renderer().render(frame);
        }
    }

    public static List<String> registeredOverlayIds() {
        return Collections.unmodifiableList(RENDERERS.stream().map(Entry::id).toList());
    }
}
