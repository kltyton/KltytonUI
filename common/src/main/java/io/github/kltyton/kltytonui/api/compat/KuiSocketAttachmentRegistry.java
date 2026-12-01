package io.github.kltyton.kltytonui.api.compat;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Zero-hard-dependency registry for resolving entity bone/socket/locator world transforms (C11/U27).
 *
 * <p>External animation and skeleton runtimes (e.g. AnimCue, KBR Lite, PALMore) can register
 * providers so {@link io.github.kltyton.kltytonui.world.WorldWindow} panels can attach to live
 * sockets without compile-time coupling.</p>
 */
public final class KuiSocketAttachmentRegistry {
    @FunctionalInterface
    public interface Provider {
        /**
         * Resolves the world-space transform for {@code (entityId, socketName)} at {@code partialTick}.
         *
         * @return an immutable {@link KuiSocketTransform}, or {@code null} if this provider does not own the socket
         */
        KuiSocketTransform resolve(int entityId, String socketName, float partialTick);
    }

    private record Entry(String id, int priority, Provider provider) {}

    private static final Comparator<Entry> BY_PRIORITY_DESC =
            Comparator.comparingInt(Entry::priority).reversed().thenComparing(Entry::id);
    private static final CopyOnWriteArrayList<Entry> PROVIDERS = new CopyOnWriteArrayList<>();

    private KuiSocketAttachmentRegistry() {
    }

    public static void registerProvider(String id, int priority, Provider provider) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(provider, "provider");
        if (id.isBlank()) throw new IllegalArgumentException("Provider id must not be blank");
        PROVIDERS.removeIf(entry -> entry.id().equals(id));
        PROVIDERS.add(new Entry(id, priority, provider));
        PROVIDERS.sort(BY_PRIORITY_DESC);
    }

    public static boolean unregisterProvider(String id) {
        if (id == null) return false;
        return PROVIDERS.removeIf(entry -> entry.id().equals(id));
    }

    public static KuiSocketTransform resolve(int entityId, String socketName, float partialTick) {
        if (socketName == null || socketName.isBlank()) return null;
        for (Entry entry : PROVIDERS) {
            KuiSocketTransform transform = entry.provider().resolve(entityId, socketName, partialTick);
            if (transform != null) return transform;
        }
        return null;
    }

    public static List<String> registeredProviderIds() {
        return Collections.unmodifiableList(PROVIDERS.stream().map(Entry::id).toList());
    }
}
