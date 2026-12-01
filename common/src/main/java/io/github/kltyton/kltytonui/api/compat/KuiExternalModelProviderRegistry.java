package io.github.kltyton.kltytonui.api.compat;

import io.github.kltyton.kltytonui.model.ModelSpec;
import io.github.kltyton.kltytonui.spi.KuiModelRenderService;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Zero-hard-dependency registry for external {@code <model>} preview providers (U33/U36).
 *
 * <p>Allows runtimes such as KBR Lite (Bedrock models) or PALMore (custom player poses)
 * to supply {@link KuiModelRenderService.Preview} instances for custom {@code type} attributes
 * or override matching specs by priority without introducing hard dependencies on KUI.</p>
 */
public final class KuiExternalModelProviderRegistry {
    @FunctionalInterface
    public interface Provider {
        /**
         * Creates a preview for {@code spec}, or returns {@code null} to let the next provider
         * or built-in KUI model renderer handle it.
         */
        KuiModelRenderService.Preview create(ModelSpec spec);
    }

    private record Entry(String id, String modelType, int priority, Provider provider) {}

    private static final Comparator<Entry> BY_PRIORITY_DESC =
            Comparator.comparingInt(Entry::priority).reversed().thenComparing(Entry::id);
    private static final CopyOnWriteArrayList<Entry> PROVIDERS = new CopyOnWriteArrayList<>();

    private KuiExternalModelProviderRegistry() {
    }

    /**
     * Registers a provider for a specific normalized {@code modelType} (or {@code "*"} for wildcard).
     */
    public static void registerProvider(String id, String modelType, int priority, Provider provider) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(provider, "provider");
        if (id.isBlank()) throw new IllegalArgumentException("Provider id must not be blank");
        String normalizedType = modelType == null || modelType.isBlank()
                ? "*"
                : modelType.trim().toLowerCase(Locale.ROOT);
        PROVIDERS.removeIf(entry -> entry.id().equals(id));
        PROVIDERS.add(new Entry(id, normalizedType, priority, provider));
        PROVIDERS.sort(BY_PRIORITY_DESC);
    }

    public static boolean unregisterProvider(String id) {
        if (id == null) return false;
        return PROVIDERS.removeIf(entry -> entry.id().equals(id));
    }

    public static KuiModelRenderService.Preview create(ModelSpec spec) {
        if (spec == null || PROVIDERS.isEmpty()) return null;
        String specType = spec.type();
        for (Entry entry : PROVIDERS) {
            if (!"*".equals(entry.modelType()) && !entry.modelType().equals(specType)) continue;
            KuiModelRenderService.Preview preview = entry.provider().create(spec);
            if (preview != null) return preview;
        }
        return null;
    }

    public static boolean hasProviders() {
        return !PROVIDERS.isEmpty();
    }

    public static List<String> registeredProviderIds() {
        return Collections.unmodifiableList(PROVIDERS.stream().map(Entry::id).toList());
    }
}
