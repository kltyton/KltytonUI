package io.github.kltyton.kltytonui.client.gui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import io.github.kltyton.kltytonui.KltytonUI;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import org.jspecify.annotations.Nullable;

/** Composites a native GPU scene into one GUI rectangle after its surrounding UI. */
@EventBusSubscriber(modid = KltytonUI.MODID, value = Dist.CLIENT)
public final class KuiNativeViewport {
    @FunctionalInterface
    public interface Draw {
        /** Complete all passes, returning false without drawing while a replacement frame is unready. */
        boolean render(RenderTarget target, int width, int height);
    }

    @SubscribeEvent
    public static void register(RegisterPictureInPictureRenderersEvent event) {
        event.register(State.class, Renderer::new);
    }

    public static void submit(GuiGraphicsExtractor graphics, int x, int y, int width, int height, Draw draw) {
        if (width <= 0 || height <= 0) return;
        graphics.submitPictureInPictureRenderState(new State(x, y, x + width, y + height,
                graphics.peekScissorStack(), draw));
    }

    public record State(int x0, int y0, int x1, int y1, @Nullable ScreenRectangle scissorArea, Draw draw)
            implements PictureInPictureRenderState {
        @Override public float scale() { return 1; }
        @Override public @Nullable ScreenRectangle bounds() {
            return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
        }
    }

    private static final class Renderer extends PictureInPictureRenderer<State> {
        private TextureTarget target;
        private boolean populated;

        @Override public Class<State> getRenderStateClass() { return State.class; }
        @Override protected String getTextureLabel() { return "KUI native viewport"; }

        @Override
        public void prepare(State state, GuiRenderState guiRenderState,
                            FeatureRenderDispatcher featureRenderDispatcher, int guiScale) {
            int width = Math.max(1, (state.x1() - state.x0()) * Math.max(1, guiScale));
            int height = Math.max(1, (state.y1() - state.y0()) * Math.max(1, guiScale));
            if (target == null || target.width != width || target.height != height) {
                if (target != null) target.destroyBuffers();
                target = new TextureTarget("KUI native viewport", width, height,
                        GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
                populated = false;
            }
            if (state.draw().render(target, state.x1() - state.x0(), state.y1() - state.y0())) {
                populated = true;
            }
            if (populated) {
                blitTexture(state, guiRenderState);
            }
        }

        @Override protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
        }

        @Override protected void blitTexture(State state, GuiRenderState guiRenderState) {
            if (!populated || target == null) return;
            guiRenderState.addBlitToCurrentLayer(new BlitRenderState(
                    RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
                    TextureSetup.singleTexture(target.getColorTextureView(),
                            RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
                    state.pose(), state.x0(), state.y0(), state.x1(), state.y1(),
                    0.0F, 1.0F, 1.0F, 0.0F, -1, state.scissorArea(), null));
        }

        @Override public void close() {
            if (target != null) {
                target.destroyBuffers();
                target = null;
            }
            super.close();
        }
    }

    private KuiNativeViewport() { }
}
