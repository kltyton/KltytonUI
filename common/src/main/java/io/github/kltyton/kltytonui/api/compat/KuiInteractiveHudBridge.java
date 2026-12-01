package io.github.kltyton.kltytonui.api.compat;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Zero-hard-dependency lock-free HUD state &amp; client input-intent bridge (U35).
 *
 * <p>Designed for server-authoritative interaction runtimes (e.g. AnimCue QTE / multi-actor scenes):
 * external runtimes publish immutable snapshots for KUI views to read lock-free, while KUI emits
 * client {@link InputIntent} requests without claiming gameplay authority.</p>
 */
public final class KuiInteractiveHudBridge {
    public record SceneHudSnapshot(
            String channelId,
            String sceneId,
            String phase,
            int participantCount,
            float normalizedProgress,
            String promptKey,
            long updatedTick,
            Map<String, Object> attributes
    ) {
        public SceneHudSnapshot {
            channelId = channelId == null ? "" : channelId;
            sceneId = sceneId == null ? "" : sceneId;
            phase = phase == null ? "" : phase;
            promptKey = promptKey == null ? "" : promptKey;
            normalizedProgress = Float.isFinite(normalizedProgress)
                    ? Math.max(0.0f, Math.min(1.0f, normalizedProgress))
                    : 0.0f;
            attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
        }
    }

    public record InputIntent(
            String channelId,
            String sceneId,
            String actionId,
            long clientTimeMs,
            Map<String, Object> payload
    ) {
        public InputIntent {
            channelId = channelId == null ? "" : channelId;
            sceneId = sceneId == null ? "" : sceneId;
            actionId = actionId == null ? "" : actionId;
            payload = payload == null ? Map.of() : Map.copyOf(payload);
        }
    }

    private static final ConcurrentHashMap<String, SceneHudSnapshot> SNAPSHOTS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, CopyOnWriteArrayList<Consumer<InputIntent>>> HANDLERS =
            new ConcurrentHashMap<>();

    private KuiInteractiveHudBridge() {
    }

    public static void publishSnapshot(SceneHudSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot.channelId().isBlank()) throw new IllegalArgumentException("channelId must not be blank");
        SNAPSHOTS.put(snapshot.channelId(), snapshot);
    }

    public static SceneHudSnapshot latestSnapshot(String channelId) {
        return channelId == null ? null : SNAPSHOTS.get(channelId);
    }

    public static void clearSnapshot(String channelId) {
        if (channelId != null) SNAPSHOTS.remove(channelId);
    }

    public static Map<String, SceneHudSnapshot> snapshots() {
        return Collections.unmodifiableMap(SNAPSHOTS);
    }

    public static void registerInputIntentHandler(String channelId, Consumer<InputIntent> handler) {
        Objects.requireNonNull(channelId, "channelId");
        Objects.requireNonNull(handler, "handler");
        if (channelId.isBlank()) throw new IllegalArgumentException("channelId must not be blank");
        HANDLERS.computeIfAbsent(channelId, ignored -> new CopyOnWriteArrayList<>()).add(handler);
    }

    public static void unregisterInputIntentHandler(String channelId, Consumer<InputIntent> handler) {
        if (channelId == null || handler == null) return;
        CopyOnWriteArrayList<Consumer<InputIntent>> list = HANDLERS.get(channelId);
        if (list != null) {
            list.remove(handler);
        }
    }

    public static boolean emitInputIntent(InputIntent intent) {
        Objects.requireNonNull(intent, "intent");
        CopyOnWriteArrayList<Consumer<InputIntent>> list = HANDLERS.get(intent.channelId());
        if (list == null || list.isEmpty()) return false;
        for (Consumer<InputIntent> handler : list) {
            handler.accept(intent);
        }
        return true;
    }
}
