package io.github.kltyton.kltytonui.webapi;

import io.github.kltyton.kltytonui.api.KuiDiagnostics;
import io.github.kltyton.kltytonui.api.compat.KuiExternalModelProviderRegistry;
import io.github.kltyton.kltytonui.api.compat.KuiInteractiveHudBridge;
import io.github.kltyton.kltytonui.api.compat.KuiSocketAttachmentRegistry;
import io.github.kltyton.kltytonui.api.compat.KuiSocketTransform;
import io.github.kltyton.kltytonui.api.compat.KuiViewportOverlayRegistry;
import io.github.kltyton.kltytonui.element.Img;
import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.init.Element;
import io.github.kltyton.kltytonui.layout.Size;
import io.github.kltyton.kltytonui.model.ModelSpec;
import io.github.kltyton.kltytonui.parser.HTML;
import io.github.kltyton.kltytonui.script.neon.NeonPageRuntime;
import io.github.kltyton.kltytonui.script.neon.host.NeonSecurityPolicy;
import io.github.kltyton.kltytonui.spi.KuiModelRenderRequest;
import io.github.kltyton.kltytonui.spi.KuiModelRenderService;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contract tests for P0 KUI roadmap invariants:
 * U14 (NeonJS realm lifecycle cleanup), U15 (NeonJS host security sandbox),
 * C15/C16/U38 (unified diagnostics & capability discovery), and U27/U33-U36
 * (zero-hard-dependency ecosystem compat registries).
 */
public class KuiP0ArchitectureContractTest {

    @Test
    void neonSecurityPolicyBlocksDangerousJvmClassesWhileAllowingSafeHostClasses() {
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.lang.Runtime"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.lang.ProcessBuilder"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.lang.System"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.nio.file.Files"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.io.File"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.net.URL"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.lang.reflect.Method"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("org.lwjgl.opengl.GL11"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("io.github.kltyton.kltytonui.script.neon.host.NeonSecurityPolicy"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("io.github.kltyton.kltytonui.script.neon.NeonEngine"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("dev.mooner.neonjs.HostAccess"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("io.github.kltyton.kltytonui.spi.PlatformWindowBridge"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("io.github.kltyton.kltytonui.spi.KuiServices"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("io.github.kltyton.kltytonui.loader.Loader"));
        // Strict default-deny: arbitrary third-party / uncategorized classes must also be blocked.
        assertFalse(NeonSecurityPolicy.isClassAllowed("com.google.gson.Gson"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("org.slf4j.LoggerFactory"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.util.Properties"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.util.Scanner"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("java.util.ServiceLoader"));
        assertFalse(NeonSecurityPolicy.isClassAllowed("net.minecraft.server.MinecraftServer"));
        assertTrue(NeonSecurityPolicy.isClassAllowed("io.github.kltyton.kltytonui.webapi.NeonHostObjectTest$HostFields"));
        assertTrue(NeonSecurityPolicy.isClassAllowed("java.util.ArrayList"));

        TestDocumentFactory.withNeonDocument(document -> {
            NeonPageRuntime.eval("""
                    var blockedRuntime = false;
                    try {
                        Java.type('java.lang.Runtime');
                    } catch (err) {
                        blockedRuntime = true;
                    }
                    var blockedFiles = false;
                    try {
                        Java.type('java.nio.file.Files');
                    } catch (err) {
                        blockedFiles = true;
                    }
                    var blockedPolicy = false;
                    try {
                        Java.type('io.github.kltyton.kltytonui.script.neon.host.NeonSecurityPolicy').setUnrestricted(true);
                    } catch (err) {
                        blockedPolicy = true;
                    }
                    var blockedHostAccess = false;
                    try {
                        Java.type('dev.mooner.neonjs.HostAccess');
                    } catch (err) {
                        blockedHostAccess = true;
                    }
                    var blockedBridge = false;
                    try {
                        Java.type('io.github.kltyton.kltytonui.spi.PlatformWindowBridge');
                    } catch (err) {
                        blockedBridge = true;
                    }
                    var blockedThirdParty = false;
                    try {
                        Java.type('com.google.gson.Gson');
                    } catch (err) {
                        blockedThirdParty = true;
                    }
                    var blockedGetClass = (typeof document.getClass === 'undefined');
                    var safeHost = new (Java.type('io.github.kltyton.kltytonui.webapi.NeonHostObjectTest$HostFields'))();
                    document.body.setAttribute('data-sec',
                        blockedRuntime + '|' + blockedFiles + '|' + blockedPolicy + '|'
                        + blockedHostAccess + '|' + blockedBridge + '|' + blockedThirdParty + '|'
                        + blockedGetClass + '|' + safeHost.value);
                    """, null, "security-policy-test");
            assertEquals("true|true|true|true|true|true|true|7", document.body.getAttribute("data-sec"));
            assertFalse(NeonSecurityPolicy.isUnrestricted());
        });
    }

    @Test
    void repeatedNeonDocumentCreationAndReleaseDoesNotLeakActiveRuntimes() {
        int before = NeonPageRuntime.activeRuntimeCount();
        for (int i = 0; i < 8; i++) {
            final int iteration = i;
            TestDocumentFactory.withNeonDocument(document -> {
                NeonPageRuntime.eval(
                        "document.body.addEventListener('click', function() { return " + iteration + "; });"
                                + "document.body.setAttribute('data-iter', String(" + iteration + "));",
                        null,
                        "realm-leak-test-" + iteration
                );
                assertEquals(String.valueOf(iteration), document.body.getAttribute("data-iter"));
            });
        }
        assertEquals(before, NeonPageRuntime.activeRuntimeCount());
    }

    @Test
    void diagnosticsSnapshotAndCapabilitiesReflectRuntimeState() {
        KuiDiagnostics.Snapshot snapshot = KuiDiagnostics.snapshot();
        assertNotNull(snapshot.backendName());
        assertTrue(snapshot.scriptSandboxEnabled());
        assertTrue(KuiDiagnostics.hasCapability(KuiDiagnostics.CAP_DIAGNOSTICS));
        assertTrue(KuiDiagnostics.hasCapability(KuiDiagnostics.CAP_NEON_SANDBOX));
        assertTrue(KuiDiagnostics.hasCapability(KuiDiagnostics.CAP_COMPAT_SOCKET_ATTACHMENTS));
        assertTrue(KuiDiagnostics.hasCapability(KuiDiagnostics.CAP_COMPAT_VIEWPORT_OVERLAYS));
        assertTrue(KuiDiagnostics.hasCapability(KuiDiagnostics.CAP_COMPAT_INTERACTIVE_HUD));
    }

    @Test
    void ecosystemCompatRegistriesSupportPriorityOrderingAndCleanUnregister() {
        String socketProviderLow = "test:socket_low";
        String socketProviderHigh = "test:socket_high";
        try {
            KuiSocketAttachmentRegistry.registerProvider(socketProviderLow, 10,
                    (entityId, socket, pt) -> KuiSocketTransform.of(1, 2, 3, 0, 0, 0, 1));
            KuiSocketAttachmentRegistry.registerProvider(socketProviderHigh, 100,
                    (entityId, socket, pt) -> "right_hand".equals(socket)
                            ? KuiSocketTransform.of(4, 5, 6, 0, 0, 0, 2)
                            : null);

            KuiSocketTransform hit = KuiSocketAttachmentRegistry.resolve(42, "right_hand", 0.5f);
            assertNotNull(hit);
            assertEquals(4.0d, hit.posX(), 1e-6);
            assertEquals(1.0f, hit.rotW(), 1e-6f);

            KuiSocketTransform fallback = KuiSocketAttachmentRegistry.resolve(42, "head", 0.5f);
            assertNotNull(fallback);
            assertEquals(1.0d, fallback.posX(), 1e-6);
        } finally {
            KuiSocketAttachmentRegistry.unregisterProvider(socketProviderLow);
            KuiSocketAttachmentRegistry.unregisterProvider(socketProviderHigh);
        }

        String modelProviderId = "test:kbr_model";
        try {
            AtomicInteger closed = new AtomicInteger();
            KuiExternalModelProviderRegistry.registerProvider(modelProviderId, "bedrock", 50, spec -> new KuiModelRenderService.Preview() {
                @Override public void render(KuiModelRenderRequest request) {}
                @Override public void close() { closed.incrementAndGet(); }
            });
            assertTrue(KuiDiagnostics.hasCapability(KuiDiagnostics.CAP_COMPAT_MODEL_PROVIDERS));
            KuiModelRenderService.Preview preview = KuiExternalModelProviderRegistry.create(
                    ModelSpec.parse("bedrock", "demo:sword", null, null, null, null));
            assertNotNull(preview);
            preview.close();
            assertEquals(1, closed.get());
            assertNull(KuiExternalModelProviderRegistry.create(
                    ModelSpec.parse("item", "minecraft:apple", null, null, null, null)));
        } finally {
            KuiExternalModelProviderRegistry.unregisterProvider(modelProviderId);
        }

        String overlayId = "test:lumenfx_overlay";
        try {
            AtomicReference<String> seenViewport = new AtomicReference<>();
            KuiViewportOverlayRegistry.registerOverlay(overlayId, 20, frame -> seenViewport.set(frame.viewportId()));
            KuiViewportOverlayRegistry.renderOverlays(new KuiViewportOverlayRegistry.ViewportFrame(
                    "character_preview", 512, 512, 0.5f, null, null, null, Map.of("hdr", true)));
            assertEquals("character_preview", seenViewport.get());
        } finally {
            KuiViewportOverlayRegistry.unregisterOverlay(overlayId);
        }

        String channel = "test:animcue_qte";
        AtomicReference<String> receivedAction = new AtomicReference<>();
        java.util.function.Consumer<KuiInteractiveHudBridge.InputIntent> handler =
                intent -> receivedAction.set(intent.actionId());
        try {
            KuiInteractiveHudBridge.publishSnapshot(new KuiInteractiveHudBridge.SceneHudSnapshot(
                    channel, "animcue:duel", "qte_prompt", 2, 0.75f, "key.jump", 120L, Map.of("windowMs", 400)));
            KuiInteractiveHudBridge.SceneHudSnapshot latest = KuiInteractiveHudBridge.latestSnapshot(channel);
            assertNotNull(latest);
            assertEquals("animcue:duel", latest.sceneId());
            assertEquals(0.75f, latest.normalizedProgress(), 1e-6f);

            KuiInteractiveHudBridge.registerInputIntentHandler(channel, handler);
            assertTrue(KuiInteractiveHudBridge.emitInputIntent(new KuiInteractiveHudBridge.InputIntent(
                    channel, "animcue:duel", "parry", 12345L, Map.of())));
            assertEquals("parry", receivedAction.get());
        } finally {
            KuiInteractiveHudBridge.unregisterInputIntentHandler(channel, handler);
            KuiInteractiveHudBridge.clearSnapshot(channel);
        }
    }

    @Test
    void imgMapsHtmlWidthAndHeightAttributesBelowAuthorCss() {
        Element.register(Img.TAG_NAME, (owner, tag) -> new Img(owner));
        Size.setViewportOverride(800, 600);
        String path = "test://img-html-dimensions";
        HTML.putTemple(path, """
                <html><head><style>
                #parent { width: 200px; height: 200px; }
                </style></head><body>
                <div id="parent">
                    <img id="attrOnly" width="64" height="32" />
                    <img id="cssOverride" width="64" height="32" style="width: 128px; height: 48px;" />
                    <img id="ratioAuto" width="64" height="32" style="width: 128px; height: auto;" />
                    <img id="percentAttr" width="50%" height="24" />
                    <img id="invalidAttr" width="-10" height="abc" />
                </div>
                </body></html>
                """);
        Document document = Document.create(path);
        try {
            document.commitStyleRecalc();
            document.commitRenderState();

            Img attrOnly = (Img) document.getElementById("attrOnly");
            Img cssOverride = (Img) document.getElementById("cssOverride");
            Img ratioAuto = (Img) document.getElementById("ratioAuto");
            Img percentAttr = (Img) document.getElementById("percentAttr");
            Img invalidAttr = (Img) document.getElementById("invalidAttr");

            assertNotNull(attrOnly);
            assertEquals("64px", attrOnly.getComputedStyle().width);
            assertEquals("32px", attrOnly.getComputedStyle().height);
            assertEquals(64.0d, attrOnly.getBoundingClientRect().width, 0.5d);
            assertEquals(32.0d, attrOnly.getBoundingClientRect().height, 0.5d);
            assertEquals(64, attrOnly.getWidth());
            assertEquals(32, attrOnly.getHeight());

            assertEquals(128.0d, cssOverride.getBoundingClientRect().width, 0.5d);
            assertEquals(48.0d, cssOverride.getBoundingClientRect().height, 0.5d);

            assertEquals(128.0d, ratioAuto.getBoundingClientRect().width, 0.5d);
            assertEquals(64.0d, ratioAuto.getBoundingClientRect().height, 0.5d);

            assertEquals(100.0d, percentAttr.getBoundingClientRect().width, 0.5d);
            assertEquals(24.0d, percentAttr.getBoundingClientRect().height, 0.5d);

            assertEquals("auto", invalidAttr.getComputedStyle().width);
            assertEquals("auto", invalidAttr.getComputedStyle().height);

            // Runtime attribute mutations and DOM setters must invalidate and relayout.
            attrOnly.setWidth(96);
            attrOnly.setAttribute("height", "40");
            document.commitStyleRecalc();
            document.commitRenderState();
            assertEquals(96.0d, attrOnly.getBoundingClientRect().width, 0.5d);
            assertEquals(40.0d, attrOnly.getBoundingClientRect().height, 0.5d);

            attrOnly.removeAttribute("width");
            document.commitStyleRecalc();
            assertEquals("auto", attrOnly.getComputedStyle().width);
        } finally {
            document.remove();
            Size.clearViewportOverride();
        }
    }
}
