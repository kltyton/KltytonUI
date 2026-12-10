package io.github.kltyton.kltytonui.render;

import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.render.Drawer;
import io.github.kltyton.kltytonui.init.Element;
import io.github.kltyton.kltytonui.spi.KuiRenderService;
import io.github.kltyton.kltytonui.spi.KuiServices;
import io.github.kltyton.kltytonui.spi.MeshBuilder;
import io.github.kltyton.kltytonui.webapi.TestDocumentFactory;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldPaintDepthTest {
    @Test
    void flatWorldModeUsesTranslateZOnlyForPaintOrdering() {
        assertEquals(12.5f, WorldPaintDepth.effectiveTranslateZ(12.5), 0.0001f);

        WorldPaintDepth.pushFlatTransforms(true);
        try {
            assertEquals(0.0f, WorldPaintDepth.effectiveTranslateZ(12.5), 0.0001f);
            assertEquals(0.0f, WorldPaintDepth.effectiveTranslateZ(-8.0), 0.0001f);
        } finally {
            WorldPaintDepth.popFlatTransforms();
        }

        assertEquals(12.5f, WorldPaintDepth.effectiveTranslateZ(12.5), 0.0001f);
    }

    @Test
    void nestedFlatWorldScopesRestoreTheirParentMode() {
        WorldPaintDepth.pushFlatTransforms(true);
        try {
            WorldPaintDepth.pushFlatTransforms(false);
            try {
                assertEquals(3.0f, WorldPaintDepth.effectiveTranslateZ(3.0), 0.0001f);
            } finally {
                WorldPaintDepth.popFlatTransforms();
            }
            assertEquals(0.0f, WorldPaintDepth.effectiveTranslateZ(3.0), 0.0001f);
        } finally {
            WorldPaintDepth.popFlatTransforms();
        }
    }

    @Test
    void flatWorldModeRejectsCommittedThreeDimensionalTransforms() {
        assertTrue(WorldPaintDepth.canReuseCommittedTransforms());
        WorldPaintDepth.pushFlatTransforms(true);
        try {
            assertFalse(WorldPaintDepth.canReuseCommittedTransforms());
        } finally {
            WorldPaintDepth.popFlatTransforms();
        }
        assertTrue(WorldPaintDepth.canReuseCommittedTransforms());
    }

    @Test
    void onlyVisibleRenderNodesAdvanceWorldPaintDepth() {
        float depth = WorldPaintDepth.advance(0.0f, 0.25f, false);
        assertEquals(0.0f, depth, 0.0001f);
        depth = WorldPaintDepth.advance(depth, 0.25f, true);
        assertEquals(0.25f, depth, 0.0001f);
        depth = WorldPaintDepth.advance(depth, 0.25f, false);
        assertEquals(0.25f, depth, 0.0001f);
        depth = WorldPaintDepth.advance(depth, 0.25f, true);
        assertEquals(0.5f, depth, 0.0001f);
    }

    @Test
    void maskControlNodesDoNotConsumePaintDepth() {
        Document document = TestDocumentFactory.createDocument();
        Element clipped = element(document, "overflow:hidden;width:20px;height:20px;");
        clipped.setTextContent("content");
        document.body.appendChild(clipped);

        List<RenderNode> paint = Drawer.createPaintList(document.body);
        assertTrue(paint.stream().anyMatch(node -> node instanceof RenderNode.ElementPhaseNode phase
                && phase.target() == clipped && node.advancesPaintDepth()));
        List<RenderNode> maskControls = paint.stream()
                .filter(node -> node instanceof RenderNode.MaskPushNode
                        || node instanceof RenderNode.MaskPopNode)
                .toList();
        assertEquals(2, maskControls.size());
        assertTrue(maskControls.stream().noneMatch(RenderNode::advancesPaintDepth));
    }

    @Test
    void translateZOrdersFlatWorldChildrenWithoutEscapingTheirParent() {
        Document document = TestDocumentFactory.createDocument();
        Element container = element(document, "position:relative;z-index:-10;width:100px;height:100px;");
        Element buttonLayer = element(document, "position:absolute;transform:translateZ(10px);");
        Element button = element(document, "position:relative;transform:translateZ(0.5px);");
        Element textLayer = element(document, "position:relative;");
        document.body.appendChild(container);
        container.appendChild(buttonLayer);
        buttonLayer.appendChild(button);
        container.appendChild(textLayer);

        List<RenderNode> paint = Drawer.createPaintList(document.body);
        int containerBody = bodyIndex(paint, container);
        int textBody = bodyIndex(paint, textLayer);
        int buttonLayerBody = bodyIndex(paint, buttonLayer);
        int buttonBody = bodyIndex(paint, button);

        assertTrue(containerBody >= 0);
        assertTrue(containerBody < textBody, "the parent background/body must stay behind its children");
        assertTrue(textBody < buttonLayerBody, "translateZ must affect paint order inside the flat context");
        assertTrue(buttonLayerBody < buttonBody, "a descendant must remain inside its parent's paint interval");
    }

    @Test
    void resolveOffsetAndPlaceholderKeepFlatNodeDepthEqualToFixedModalLayer() throws Exception {
        Class<?> poseStackClass = Class.forName("com.mojang.blaze3d.vertex.PoseStack");
        Method poseOf = PoseMatrices.class.getMethod("of", poseStackClass);
        Method resolveOffset = Base.class.getMethod("resolveOffset", poseStackClass);
        Method m32 = Class.forName("org.joml.Matrix4f").getMethod("m32");

        Object flatPose = poseStackClass.getConstructor().newInstance();
        translatePose(poseStackClass, flatPose, 0.0f, 0.0f, 1.005f);
        resolveOffset.invoke(null, flatPose);
        assertEquals(1.005f, (float) m32.invoke(poseOf.invoke(null, flatPose)), 0.0001f,
                "Base.resolveOffset must not push flat 2D draws ahead of later z-index / fixed nodes");

        List<Float> placeholderDepths = new ArrayList<>();
        KuiRenderService previous = KuiServices.render();
        KuiRenderService recording = (KuiRenderService) Proxy.newProxyInstance(
                KuiRenderService.class.getClassLoader(),
                new Class<?>[]{KuiRenderService.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "beginMesh" -> {
                            return MeshBuilder.of(new Object());
                        }
                        case "emitVertex" -> {
                            placeholderDepths.add((float) m32.invoke(args[1]));
                            return null;
                        }
                        default -> {
                            Class<?> type = method.getReturnType();
                            if (type == boolean.class) return false;
                            if (type == int.class) return 0;
                            if (type == float.class) return 0.0f;
                            return null;
                        }
                    }
                }
        );

        KuiServices.setRender(recording);
        try {
            Method drawPlaceholder = ImageDrawer.class.getDeclaredMethod(
                    "drawPlaceholder", poseStackClass, float.class, float.class, float.class, float.class);
            drawPlaceholder.setAccessible(true);
            Object imgPose = poseStackClass.getConstructor().newInstance();
            translatePose(poseStackClass, imgPose, 0.0f, 0.0f, 1.005f);
            drawPlaceholder.invoke(null, imgPose, 0.0f, 0.0f, 64.0f, 64.0f);

            assertFalse(placeholderDepths.isEmpty(), "placeholder must emit vertices");
            for (float z : placeholderDepths) {
                assertEquals(1.005f, z, 0.0001f,
                        "placeholder rect must stay at the enclosing RenderNode depth (never closer than fixed z-index modals)");
            }
            assertEquals(1.005f, (float) m32.invoke(poseOf.invoke(null, imgPose)), 0.0001f,
                    "placeholder draw must not mutate PoseStack Z");
        } finally {
            Graph.endBatch();
            KuiServices.setRender(previous);
        }
    }

    private static void translatePose(Class<?> poseStackClass, Object poseStack, float x, float y, float z)
            throws ReflectiveOperationException {
        try {
            poseStackClass.getMethod("translate", float.class, float.class, float.class).invoke(poseStack, x, y, z);
        } catch (NoSuchMethodException legacyDoubleSignature) {
            poseStackClass.getMethod("translate", double.class, double.class, double.class)
                    .invoke(poseStack, (double) x, (double) y, (double) z);
        }
    }

    private static Element element(Document document, String style) {
        Element element = new Element(document, "div");
        element.setAttribute("style", style);
        return element;
    }

    private static int bodyIndex(List<RenderNode> paint, Element target) {
        for (int i = 0; i < paint.size(); i++) {
            if (paint.get(i) instanceof RenderNode.ElementPhaseNode node
                    && node.target() == target
                    && node.phase() == Base.RenderPhase.BODY) {
                return i;
            }
        }
        return -1;
    }
}
