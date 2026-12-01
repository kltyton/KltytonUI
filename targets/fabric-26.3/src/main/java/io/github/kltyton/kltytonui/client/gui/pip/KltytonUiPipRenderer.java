package io.github.kltyton.kltytonui.client.gui.pip;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import io.github.kltyton.kltytonui.dev.resource.ResourcePreviewDialog;
import io.github.kltyton.kltytonui.fabric.RenderService;
import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.render.Base;
import io.github.kltyton.kltytonui.render.DocumentLayerOrder;
import io.github.kltyton.kltytonui.render.Mask;
import io.github.kltyton.kltytonui.render.OutputTargets;
import io.github.kltyton.kltytonui.render.RenderNode;
import io.github.kltyton.kltytonui.style.Cursor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix4f;
import org.jspecify.annotations.NonNull;

/**
 * Renders KUI documents into a copyable Renderpearl target (color + depth both
 * supporting COPY_SRC/COPY_DST/TEXTURE_BINDING for Fabric clip layers), then
 * composites it into Minecraft 26.3's {@link GuiRenderState}.
 */
public final class KltytonUiPipRenderer extends PictureInPictureRenderer<KltytonUiPipRenderState> {
    private static final float MIN_PIP_DEPTH_RANGE = 1024.0F;
    private static final int CLIP_TEXTURE_USAGE = GpuTexture.USAGE_COPY_SRC
            | GpuTexture.USAGE_COPY_DST
            | GpuTexture.USAGE_RENDER_ATTACHMENT
            | GpuTexture.USAGE_TEXTURE_BINDING;

    private PipRenderTarget pipTarget;

    @Override
    public @NonNull Class<KltytonUiPipRenderState> getRenderStateClass() {
        return KltytonUiPipRenderState.class;
    }

    private void ensureTarget(int width, int height) {
        if (pipTarget != null && pipTarget.width == width && pipTarget.height == height) {
            return;
        }
        closeTarget();
        pipTarget = new PipRenderTarget(width, height);
    }

    private void closeTarget() {
        if (pipTarget != null) {
            pipTarget.destroyBuffers();
            pipTarget = null;
        }
    }

    @Override
    public void prepare(KltytonUiPipRenderState renderState, GuiRenderState guiRenderState,
                        FeatureRenderDispatcher featureRenderDispatcher, int guiScale) {
        int scale = Math.max(1, guiScale);
        int width = Math.max(1, (renderState.x1() - renderState.x0()) * scale);
        int height = Math.max(1, (renderState.y1() - renderState.y0()) * scale);
        ensureTarget(width, height);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.clearColorAndDepthTextures(pipTarget.getColorTexture(), GuiRenderer.CLEAR_COLOR,
                pipTarget.getDepthTexture(), 0.0);

        RenderTarget previousOutput = OutputTargets.rawCurrentTarget();
        OutputTargets.setCurrent(pipTarget);
        var previousProjection = RenderSystem.getProjectionMatrixBuffer();
        var previousProjectionType = RenderSystem.getProjectionType();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            modelView.identity();
            int guiWidth = Math.max(1, renderState.x1() - renderState.x0());
            int guiHeight = Math.max(1, renderState.y1() - renderState.y0());
            float depthRange = Math.max(
                    MIN_PIP_DEPTH_RANGE,
                    Base.getFlatOverlayZ() + Base.getGuiItemDecorationZ() + 1.0F
            );
            Projection guiProjection = new Projection();
            guiProjection.setupOrtho(-depthRange, depthRange, guiWidth, guiHeight, true);
            RenderService.INSTANCE.setProjectionMatrix(guiProjection.getMatrix(new Matrix4f()));

            PoseStack guiPose = new PoseStack();
            if (renderState.mode() == KltytonUiPipRenderState.Mode.UI) {
                Mask.resetDepth();
                for (Document document : DocumentLayerOrder.backToFront(Document.getAll())) {
                    if (document == null || document.inWorld || document.isManuallyRendered()) continue;
                    Base.drawOverlayDocument(guiPose, document);
                    ResourcePreviewDialog.draw(guiPose, document);
                }
                Mask.resetDepth();
                guiPose.pushPose();
                guiPose.translate(0.0F, 0.0F, Base.getFlatOverlayZ());
                try {
                    for (KltytonUiPipRenderState.FloatingItem item : renderState.floatingItems().items()) {
                        RenderNode.ItemNode.positioned(
                                item::stack,
                                item.x(),
                                item.y(),
                                1.0D,
                                232,
                                true,
                                item.overlayText(),
                                item.decorationOffsetY(),
                                false
                        ).render(guiPose);
                    }
                } finally {
                    guiPose.popPose();
                }
                Mask.resetDepth();
            } else if (renderState.mode() == KltytonUiPipRenderState.Mode.CURSOR) {
                Cursor.drawPseudoCursor(guiPose);
            }
        } finally {
            try {
                RenderService.INSTANCE.endFrame();
            } finally {
                modelView.popMatrix();
                if (previousProjection != null && previousProjectionType != null) {
                    RenderSystem.setProjectionMatrix(previousProjection, previousProjectionType);
                }
                OutputTargets.setCurrent(previousOutput);
            }
        }

        blitTexture(renderState, guiRenderState);
    }

    @Override
    protected void blitTexture(KltytonUiPipRenderState renderState, GuiRenderState guiRenderState) {
        if (pipTarget == null) return;
        guiRenderState.addBlitToCurrentLayer(new BlitRenderState(
                RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
                TextureSetup.singleTexture(pipTarget.getColorTextureView(),
                        RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
                renderState.pose(),
                renderState.x0(),
                renderState.y0(),
                renderState.x1(),
                renderState.y1(),
                0.0F,
                1.0F,
                1.0F,
                0.0F,
                -1,
                renderState.scissorArea(),
                null
        ));
    }

    @Override
    protected void renderToTexture(KltytonUiPipRenderState renderState, @NonNull PoseStack poseStack,
                                   SubmitNodeCollector submitNodeCollector) {
    }

    @Override
    public void close() {
        closeTarget();
        super.close();
    }

    @Override
    protected @NonNull String getTextureLabel() {
        return "kltytonui";
    }

    private static final class PipRenderTarget extends RenderTarget {
        PipRenderTarget(int width, int height) {
            super("kltytonui_pip", GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
            this.width = width;
            this.height = height;
            var device = RenderSystem.getDevice();
            this.colorTexture = device.createTexture(() -> "kltytonui_pip_color",
                    CLIP_TEXTURE_USAGE, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
            this.colorTextureView = device.createTextureView(this.colorTexture);
            this.depthTexture = device.createTexture(() -> "kltytonui_pip_depth",
                    CLIP_TEXTURE_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
            this.depthTextureView = device.createTextureView(this.depthTexture);
        }
    }
}
