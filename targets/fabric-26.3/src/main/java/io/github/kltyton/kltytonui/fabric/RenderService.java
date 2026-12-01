package io.github.kltyton.kltytonui.fabric;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import io.github.kltyton.kltytonui.render.Base;
import io.github.kltyton.kltytonui.render.OutputTargets;
import io.github.kltyton.kltytonui.render.PipelineCache;
import io.github.kltyton.kltytonui.render.RenderBatchStats;
import io.github.kltyton.kltytonui.spi.FboHandle;
import io.github.kltyton.kltytonui.spi.KuiRenderCapability;
import io.github.kltyton.kltytonui.spi.KuiRenderService;
import io.github.kltyton.kltytonui.spi.MeshBuilder;
import io.github.kltyton.kltytonui.spi.MeshFormat;
import io.github.kltyton.kltytonui.spi.MeshMode;
import io.github.kltyton.kltytonui.spi.RenderHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Fabric 26.3 Renderpearl-native render bridge (OpenGL &amp; Vulkan safe, clip-layer backed).
 */
public final class RenderService implements KuiRenderService {
    public static final RenderService INSTANCE = new RenderService();
    private static final int GL_LEQUAL = 515;
    private static final int GL_ONE = 1;
    private static final int GL_SRC_ALPHA = 770;
    private static final int GL_ONE_MINUS_SRC_ALPHA = 771;
    private static final int CLIP_TEXTURE_USAGE = GpuTexture.USAGE_COPY_SRC
            | GpuTexture.USAGE_COPY_DST
            | GpuTexture.USAGE_RENDER_ATTACHMENT
            | GpuTexture.USAGE_TEXTURE_BINDING;

    private static final int FILTER_UNIFORM_SIZE = new Std140SizeCalculator()
            .putVec4().putVec4().putVec4().putVec4().putVec4()
            .putVec4().putVec4().putVec4().putVec4()
            .get();

    private final Matrix4f projection = new Matrix4f();
    private ProjectionMatrixBuffer projectionBuffer;

    private boolean depthTest;
    private int depthFunc = GL_LEQUAL;
    private boolean depthMask = true;
    private boolean blend;
    private int srcRgb = GL_SRC_ALPHA;
    private int dstRgb = GL_ONE_MINUS_SRC_ALPHA;
    private int srcAlpha = GL_ONE;
    private int dstAlpha = GL_ONE_MINUS_SRC_ALPHA;
    private boolean cull;
    private boolean polygonOffset;
    private float biasScale;
    private float biasUnits;
    private int colorWriteMask = 0xF;

    private RenderPipeline currentShader;
    private final GpuTextureView[] samplers = new GpuTextureView[8];
    private GpuBuffer meshVertexBuffer;
    private long meshVertexCapacity;
    private DynamicGpuDataStorageMapped<FilterUniformData> filterUniformStorage;
    private final io.github.kltyton.kltytonui.render.BackgroundUniforms backgroundUniforms = new io.github.kltyton.kltytonui.render.BackgroundUniforms();
    private DynamicGpuDataStorageMapped<BackgroundUniformData> backgroundUniformStorage;
    private final ByteBufferBuilder meshByteBuffer = new ByteBufferBuilder(786432);

    private float brightness = 1.0f;
    private float contrast = 1.0f;
    private float saturate = 1.0f;
    private float sepia;
    private float grayscale;
    private float invert;
    private float hueRotate;
    private float opacity = 1.0f;
    private float forceAlpha;
    private float clipEnabled;
    private float dynamicRangeLimit = 1.0f;
    private float radius;
    private float shadowOffsetX;
    private float shadowOffsetY;
    private float uvPerGuiX = 1.0f;
    private float uvPerGuiY = 1.0f;
    private float guiWidth;
    private float guiHeight;
    private float inputWidth;
    private float inputHeight;
    private float shadowColorR;
    private float shadowColorG;
    private float shadowColorB;
    private float shadowColorA;
    private float clipX;
    private float clipY;
    private float clipWidth;
    private float clipHeight;
    private float clipRadiusTopLeft;
    private float clipRadiusTopRight;
    private float clipRadiusBottomRight;
    private float clipRadiusBottomLeft;
    private float directionX;
    private float directionY;
    private float blendMode;

    private RenderService() {
    }

    @Override
    public void setProjectionMatrix(Matrix4f matrix) {
        projection.set(matrix);
        if (projectionBuffer == null) projectionBuffer = new ProjectionMatrixBuffer("kltytonui");
        RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(matrix), ProjectionType.ORTHOGRAPHIC);
    }

    @Override
    public Matrix4f getProjectionMatrix() {
        return new Matrix4f(projection);
    }

    @Override public void enableDepthTest() { depthTest = true; }
    @Override public void disableDepthTest() { depthTest = false; }
    @Override public void setDepthFunc(int func) { depthFunc = func; }
    @Override public void setDepthMask(boolean write) { depthMask = write; }
    @Override public boolean isDepthTestEnabled() { return depthTest; }
    @Override public boolean isDepthMaskEnabled() { return depthMask; }
    @Override public void enableBlend() { blend = true; }

    @Override
    public void setBlendFunc(int srcFactor, int dstFactor) {
        srcRgb = srcFactor;
        dstRgb = dstFactor;
        srcAlpha = GL_ONE;
        dstAlpha = GL_ONE_MINUS_SRC_ALPHA;
    }

    @Override
    public void setBlendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        this.srcRgb = srcRgb;
        this.dstRgb = dstRgb;
        this.srcAlpha = srcAlpha;
        this.dstAlpha = dstAlpha;
    }

    @Override public void disableBlend() { blend = false; }
    @Override public void enableCull() { cull = true; }
    @Override public void disableCull() { cull = false; }
    @Override public boolean isCullEnabled() { return cull; }
    @Override public void enablePolygonOffset() { polygonOffset = true; }
    @Override public void disablePolygonOffset() { polygonOffset = false; }
    @Override public void polygonOffset(float factor, float units) { biasScale = factor; biasUnits = units; }

    @Override public void enableScissorTest() { }

    @Override
    public void scissorBox(int x, int y, int width, int height) {
        RenderSystem.enableScissorForRenderTypeDraws(x, y, width, height);
    }

    @Override public void disableScissorTest() { RenderSystem.disableScissorForRenderTypeDraws(); }

    @Override
    public int currentRenderTargetHeight() {
        RenderTarget target = OutputTargets.currentTarget();
        return target == null ? 0 : target.height;
    }

    @Override public void enableStencilTest() { }
    @Override public void disableStencilTest() { }
    @Override public void setStencilMask(int mask) { }
    @Override public void setStencilFunc(int func, int ref, int mask) { }
    @Override public void setStencilOp(int sfail, int dpfail, int dppass) { }
    @Override public void clearStencilBuffer() { }

    @Override
    public void clearDepthBuffer() {
        RenderTarget target = OutputTargets.currentTarget();
        GpuTexture depthTexture = target != null && target.hasDepth() ? target.getDepthTexture() : null;
        if (depthTexture != null) {
            RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(depthTexture, 0.0);
        }
    }

    @Override
    public void setColorMask(boolean red, boolean green, boolean blue, boolean alpha) {
        colorWriteMask = (red ? 1 : 0) | (green ? 2 : 0) | (blue ? 4 : 0) | (alpha ? 8 : 0);
    }

    @Override
    public boolean isOnRenderThread() {
        try {
            return RenderSystem.isOnRenderThread();
        } catch (RuntimeException | LinkageError ignored) {
            return true;
        }
    }

    @Override
    public void recordRenderCall(Runnable task) {
        if (isOnRenderThread()) {
            task.run();
            return;
        }
        Minecraft.getInstance().execute(task);
    }

    @Override
    public String getGLVersionString() {
        try {
            GpuDevice device = RenderSystem.tryGetDevice();
            if (device != null) {
                DeviceInfo info = device.getDeviceInfo();
                if (info != null) {
                    return info.backendName() + " " + info.driverInfo();
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        return null;
    }

    @Override
    public KuiRenderCapability capabilities() {
        try {
            GpuDevice device = RenderSystem.tryGetDevice();
            if (device != null) {
                DeviceInfo info = device.getDeviceInfo();
                if (info != null) {
                    return new KuiRenderCapability(
                            info.backendName(),
                            info.driverInfo(),
                            true,
                            true,
                            supportsStencil(),
                            usesClipLayers(),
                            info.isZZeroToOne()
                    );
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        return new KuiRenderCapability("Renderpearl", "", true, true, supportsStencil(), usesClipLayers(), false);
    }

    @Override
    public boolean supportsStencil() {
        return false;
    }

    @Override
    public void flushSharedBuffers() {
        RenderSystem.getDevice().createCommandEncoder().submit();
        RenderBatchStats.recordSharedFlush();
    }

    @Override
    public void setShader(Object shader) {
        currentShader = (RenderPipeline) shader;
    }

    @Override public void setPositionColorShader() { currentShader = null; }
    @Override public void setShaderColor(float a, float r, float g, float b) { }
    @Override public Object getFilterShader() { return PipelineRegistry.getFilter(); }
    @Override public Object getFilterBlurShader() { return PipelineRegistry.getFilterBlur(); }
    @Override public Object getFilterBlendShader() { return PipelineRegistry.getFilterBlend(); }
    @Override public Object getFilterMaskShader(boolean luminance) {
        return luminance ? PipelineRegistry.getFilterMaskLum() : PipelineRegistry.getFilterMask();
    }
    @Override public Object getFilterMaskMergeShader(MaskCompositeOp op) {
        return switch (op) {
            case INTERSECT -> PipelineRegistry.getFilterMaskIntersect();
            case SUBTRACT -> PipelineRegistry.getFilterMaskSubtract();
            case EXCLUDE -> PipelineRegistry.getFilterMaskExclude();
        };
    }

    @Override public Object getBackgroundShader() { return BackgroundPipelines.shader(); }

    @Override
    public RenderStateScope pushBackgroundTarget(FboHandle target) {
        RenderTarget previousTarget = OutputTargets.rawCurrentTarget();
        RenderStateScope state = pushFilterRenderState();
        ScissorState scissor = RenderSystem.getScissorStateForRenderTypeDraws();
        boolean clipped = scissor.enabled();
        int x = scissor.x(), y = scissor.y(), w = scissor.width(), h = scissor.height();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        if (target != null) bindWrite(target, true);
        disableScissorTest();
        return () -> {
            OutputTargets.setCurrent(previousTarget);
            modelView.popMatrix();
            if (clipped) RenderSystem.enableScissorForRenderTypeDraws(x, y, w, h);
            else RenderSystem.disableScissorForRenderTypeDraws();
            if (state != null) state.close();
        };
    }

    @Override
    public void setShaderUniformFloat(String name, float value) {
        switch (name) {
            case "Brightness" -> brightness = value;
            case "Contrast" -> contrast = value;
            case "Saturate" -> saturate = value;
            case "Sepia" -> sepia = value;
            case "Grayscale" -> grayscale = value;
            case "Invert" -> invert = value;
            case "HueRotate" -> hueRotate = value;
            case "Opacity" -> opacity = value;
            case "ForceAlpha" -> forceAlpha = value;
            case "ClipEnabled" -> clipEnabled = value;
            case "DynamicRangeLimit" -> dynamicRangeLimit = value;
            case "Radius" -> radius = value;
            case "BlendMode" -> blendMode = value;
            default -> { }
        }
    }

    @Override
    public void setShaderUniform2f(String name, float a, float b) {
        switch (name) {
            case "ShadowOffset" -> { shadowOffsetX = a; shadowOffsetY = b; }
            case "UvPerGuiPixel" -> { uvPerGuiX = a; uvPerGuiY = b; }
            case "GuiSize" -> { guiWidth = a; guiHeight = b; }
            case "InSize" -> { inputWidth = a; inputHeight = b; }
            case "Direction" -> { directionX = a; directionY = b; }
            default -> { }
        }
    }

    @Override public void setShaderUniform3f(String name, float a, float b, float c) { }

    @Override
    public void setShaderUniform4f(String name, float a, float b, float c, float d) {
        if (backgroundUniforms.set(name, a, b, c, d)) return;
        switch (name) {
            case "ShadowColor" -> {
                shadowColorR = a; shadowColorG = b; shadowColorB = c; shadowColorA = d;
            }
            case "ClipRect" -> {
                clipX = a; clipY = b; clipWidth = c; clipHeight = d;
            }
            case "ClipRadii" -> {
                clipRadiusTopLeft = a; clipRadiusTopRight = b;
                clipRadiusBottomRight = c; clipRadiusBottomLeft = d;
            }
            default -> { }
        }
    }

    @Override public void setShaderUniformI(String name, int value) { }

    @Override
    public MeshBuilder beginMesh(MeshMode mode, MeshFormat format) {
        VertexFormat vertexFormat = format == MeshFormat.POSITION
                ? DefaultVertexFormat.POSITION
                : format == MeshFormat.POSITION_TEX
                ? DefaultVertexFormat.POSITION_TEX
                : DefaultVertexFormat.POSITION_COLOR;
        PrimitiveTopology vertexMode = mode == MeshMode.QUADS
                ? PrimitiveTopology.QUADS
                : PrimitiveTopology.TRIANGLES;
        return MeshBuilder.of(new BufferBuilder(meshByteBuffer, vertexMode, vertexFormat));
    }

    @Override
    public void emitVertex(Object mesh, Matrix4f mat, float x, float y, float z,
                           int r, int g, int b, int a) {
        Vector3f pos = Base.projectPosition(mat, x, y, z, new Vector3f());
        ((BufferBuilder) mesh).addVertex(pos.x, pos.y, pos.z).setColor(r, g, b, a);
    }

    @Override
    public void emitVertexUV(Object mesh, Matrix4f mat, float x, float y, float z, float u, float v) {
        Vector3f pos = Base.projectPosition(mat, x, y, z, new Vector3f());
        ((BufferBuilder) mesh).addVertex(pos.x, pos.y, pos.z).setUv(u, v);
    }

    @Override
    public void submitMesh(Object mesh) {
        BufferBuilder buffer = (BufferBuilder) mesh;
        MeshData meshData;
        try {
            meshData = buffer.build();
        } catch (IllegalStateException ignored) {
            return;
        }
        if (meshData == null) return;
        try {
            if (currentShader != null) {
                drawWithPass(currentShader, meshData);
            } else {
                MeshData.DrawState state = meshData.drawState();
                RenderType type = PipelineCache.renderType(
                        state.format(), state.primitiveTopology(), depthTest, depthFunc, depthMask, blend,
                        srcRgb, dstRgb, srcAlpha, dstAlpha, cull, polygonOffset, biasScale, biasUnits,
                        colorWriteMask);
                drawPrepared(type, meshData);
            }
        } finally {
            meshData.close();
        }
    }

    private GpuBuffer uploadVertices(MeshData meshData) {
        GpuDevice device = RenderSystem.getDevice();
        long needed = meshData.vertexBuffer().remaining();
        if (meshVertexBuffer == null || meshVertexCapacity < needed) {
            if (meshVertexBuffer != null) meshVertexBuffer.close();
            meshVertexBuffer = device.createBuffer(() -> "kltytonui_mesh",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, needed);
            meshVertexCapacity = needed;
        }
        device.createCommandEncoder().writeToBuffer(meshVertexBuffer.slice(0L, needed), meshData.vertexBuffer());
        return meshVertexBuffer;
    }

    private void drawPrepared(RenderType type, MeshData meshData) {
        RenderTarget target = OutputTargets.currentTarget();
        if (target == null) return;
        GpuTextureView colorView = target.getColorTextureView();
        if (colorView == null) return;
        GpuTextureView depthView = target.hasDepth() ? target.getDepthTextureView() : null;

        PreparedRenderType nativeType = type.prepare();
        ScissorState scissor = boundedScissor(nativeType.scissorState(),
                colorView.texture().getWidth(0), colorView.texture().getHeight(0));
        if (scissor == null) return;

        MeshData.DrawState state = meshData.drawState();
        GpuBuffer vertices = uploadVertices(meshData);
        AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(state.primitiveTopology());
        GpuBuffer indexBuffer = indices.getBuffer(state.indexCount());

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                nativeType::name, colorView, Optional.empty(), depthView, OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(nativeType.pipeline()));
            if (scissor.enabled()) {
                pass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
            }
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", nativeType.dynamicTransforms());
            for (PreparedRenderType.Texture tex : nativeType.textures()) {
                pass.setUniform(tex.name(), tex.textureView(), tex.sampler());
            }
            pass.setVertexBuffer(0, vertices.slice());
            pass.setIndexBuffer(indexBuffer, indices.type());
            pass.drawIndexed(state.indexCount(), 1, 0, 0, 0);
        }
    }

    public void drawNativeText(Font font, FormattedCharSequence text, PoseStack poseStack,
                               float x, float y, int color, boolean shadow, int light) {
        Font.PreparedText prepared = font.prepareText(text, x, y, color, shadow, false, 0);
        class GlyphBatches implements Font.GlyphVisitor {
            private RenderType type;
            private BufferBuilder buffer;

            @Override
            public void acceptRenderable(TextRenderable glyph) {
                RenderType next = glyph.renderType(Font.DisplayMode.NORMAL);
                if (buffer == null || type != next) {
                    flush();
                    type = next;
                    buffer = new BufferBuilder(meshByteBuffer, next.primitiveTopology(), next.format());
                }
                glyph.render(poseStack.last().pose(), buffer, light, false);
            }

            void flush() {
                if (buffer == null) return;
                MeshData meshData = buffer.build();
                buffer = null;
                if (meshData == null) return;
                try {
                    drawPrepared(type, meshData);
                } finally {
                    meshData.close();
                }
            }
        }
        GlyphBatches batches = new GlyphBatches();
        prepared.visit(batches);
        batches.flush();
    }

    public void dispatchNativeFeatures(SubmitNodeStorage nodes) {
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget logicalTarget = OutputTargets.currentTarget();
        if (logicalTarget == null) return;
        GpuTextureView colorView = logicalTarget.getColorTextureView();
        if (colorView == null) return;
        GpuTextureView depthView = logicalTarget.hasDepth() ? logicalTarget.getDepthTextureView() : null;

        ScissorState previousScissor = new ScissorState(RenderSystem.getScissorStateForRenderTypeDraws());
        ScissorState scissor = boundedScissor(previousScissor,
                colorView.texture().getWidth(0), colorView.texture().getHeight(0));
        if (scissor == null) return;

        try {
            if (scissor.enabled()) {
                RenderSystem.enableScissorForRenderTypeDraws(
                        scissor.x(), scissor.y(), scissor.width(), scissor.height());
            }
            try (FeatureRenderDispatcher.PreparedFrame frame = minecraft.gameRenderer.featureRenderDispatcher().prepareFrame(nodes);
                 RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                         () -> "kltytonui_native_features", colorView, Optional.empty(), depthView, OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(pass);
                if (scissor.enabled()) {
                    pass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
                }
                FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            }
        } finally {
            if (previousScissor.enabled()) {
                RenderSystem.enableScissorForRenderTypeDraws(previousScissor.x(), previousScissor.y(),
                        previousScissor.width(), previousScissor.height());
            } else {
                RenderSystem.disableScissorForRenderTypeDraws();
            }
        }
    }

    private static ScissorState boundedScissor(ScissorState source, int width, int height) {
        ScissorState bounded = new ScissorState(source);
        if (!source.enabled()) return bounded;
        int x0 = (int) Math.max(0L, source.x());
        int y0 = (int) Math.max(0L, source.y());
        int x1 = (int) Math.min((long) width, (long) source.x() + source.width());
        int y1 = (int) Math.min((long) height, (long) source.y() + source.height());
        if (x1 <= x0 || y1 <= y0) return null;
        bounded.enable(x0, y0, x1 - x0, y1 - y0);
        return bounded;
    }

    private void drawWithPass(RenderPipeline pipeline, MeshData meshData) {
        boolean backgroundPipeline = currentShader == BackgroundPipelines.shader();
        if (backgroundPipeline) {
            MeshData.DrawState draw = meshData.drawState();
            pipeline = BackgroundPipelines.adapt(PipelineCache.renderType(
                    draw.format(), draw.primitiveTopology(), depthTest, depthFunc, depthMask, blend,
                    srcRgb, dstRgb, srcAlpha, dstAlpha, cull, polygonOffset, biasScale, biasUnits,
                    colorWriteMask).pipeline());
        }
        boolean clipPipeline = pipeline == PipelineRegistry.getClipLayer();
        boolean filterPipeline = pipeline == PipelineRegistry.getFilter()
                || pipeline == PipelineRegistry.getFilterBlur()
                || pipeline == PipelineRegistry.getFilterBlend();
        boolean compositePipeline = pipeline == PipelineRegistry.getFilter()
                || pipeline == PipelineRegistry.getFilterBlend()
                || clipPipeline;
        RenderTarget output = OutputTargets.currentTarget();
        if (output == null) return;
        GpuTextureView colorView = output.getColorTextureView();
        GpuTextureView depthView = output.hasDepth() ? output.getDepthTextureView() : null;
        if (colorView == null) return;

        GpuDevice device = RenderSystem.getDevice();
        GpuBuffer vertices = uploadVertices(meshData);
        GpuBufferSlice uniforms = backgroundPipeline ? updateBackgroundUniforms()
                : filterPipeline ? updateFilterUniforms() : null;
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
                RenderSystem.getModelViewMatrixCopy(),
                new Vector4f(1, 1, 1, 1), new Vector3f(), new Matrix4f());
        ScissorState scissor = boundedScissor(RenderSystem.getScissorStateForRenderTypeDraws(),
                colorView.texture().getWidth(0), colorView.texture().getHeight(0));
        if (scissor == null) return;

        try (RenderPass pass = device.createCommandEncoder().createRenderPass(
                () -> clipPipeline ? "kltytonui_clip_layer" : "kltytonui_filter",
                colorView, Optional.empty(), depthView, OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            if (uniforms != null) pass.setUniform(backgroundPipeline ? "BackgroundParams" : "FilterParams", uniforms);
            if (scissor.enabled()) {
                pass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
            }
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            FilterMode samplerFilter = clipPipeline ? FilterMode.NEAREST : FilterMode.LINEAR;
            if (samplers[0] != null) {
                pass.setUniform("Sampler0", samplers[0],
                        RenderSystem.getSamplerCache().getClampToEdge(samplerFilter));
            }
            if (compositePipeline && samplers[1] != null) {
                pass.setUniform("Sampler1", samplers[1],
                        RenderSystem.getSamplerCache().getClampToEdge(samplerFilter));
            }
            pass.setVertexBuffer(0, vertices.slice());
            MeshData.DrawState state = meshData.drawState();
            AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(state.primitiveTopology());
            pass.setIndexBuffer(indices.getBuffer(state.indexCount()), indices.type());
            pass.drawIndexed(state.indexCount(), 1, 0, 0, 0);
        }
    }

    private GpuBufferSlice updateBackgroundUniforms() {
        if (backgroundUniformStorage == null) {
            backgroundUniformStorage = new DynamicGpuDataStorageMapped<>(
                    "kltytonui_background_uniforms",
                    io.github.kltyton.kltytonui.render.BackgroundUniforms.VECTOR_COUNT * 16,
                    GpuBuffer.USAGE_UNIFORM,
                    16);
        }
        return backgroundUniformStorage.writeData(new BackgroundUniformData(backgroundUniforms.snapshot()));
    }

    private record BackgroundUniformData(float[] values)
            implements DynamicGpuDataStorage.DynamicGpuData {
        @Override public void write(ByteBuffer buffer) {
            for (float value : values) buffer.putFloat(value);
        }

        @Override public boolean equals(Object other) {
            return this == other || other instanceof BackgroundUniformData data
                    && java.util.Arrays.equals(values, data.values);
        }

        @Override public int hashCode() {
            return java.util.Arrays.hashCode(values);
        }
    }

    private GpuBufferSlice updateFilterUniforms() {
        if (filterUniformStorage == null) {
            filterUniformStorage = new DynamicGpuDataStorageMapped<>(
                    "kltytonui_filter_uniforms", FILTER_UNIFORM_SIZE, GpuBuffer.USAGE_UNIFORM, 16);
        }
        return filterUniformStorage.writeData(new FilterUniformData(
                brightness, grayscale, invert, hueRotate,
                opacity, forceAlpha, clipEnabled, radius, blendMode,
                shadowOffsetX, shadowOffsetY, uvPerGuiX, uvPerGuiY,
                guiWidth, guiHeight, inputWidth, inputHeight,
                shadowColorR, shadowColorG, shadowColorB, shadowColorA,
                clipX, clipY, clipWidth, clipHeight,
                clipRadiusTopLeft, clipRadiusTopRight,
                clipRadiusBottomRight, clipRadiusBottomLeft,
                directionX, directionY, contrast, saturate, sepia,
                dynamicRangeLimit,
                currentShader == PipelineRegistry.getFilterBlend()));
    }

    private record FilterUniformData(
            float brightness, float grayscale, float invert, float hueRotate,
            float opacity, float forceAlpha, float clipEnabled,
            float radius, float blendMode,
            float shadowOffsetX, float shadowOffsetY, float uvPerGuiX, float uvPerGuiY,
            float guiWidth, float guiHeight, float inputWidth, float inputHeight,
            float shadowColorR, float shadowColorG, float shadowColorB, float shadowColorA,
            float clipX, float clipY, float clipWidth, float clipHeight,
            float clipRadiusTopLeft, float clipRadiusTopRight,
            float clipRadiusBottomRight, float clipRadiusBottomLeft,
            float directionX, float directionY,
            float contrast, float saturate, float sepia, float dynamicRangeLimit,
            boolean blendPipeline) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override
        public void write(ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer)
                    .putVec4(brightness, grayscale, invert, hueRotate)
                    .putVec4(opacity, forceAlpha, clipEnabled,
                            blendPipeline ? blendMode : radius)
                    .putVec4(shadowOffsetX, shadowOffsetY, uvPerGuiX, uvPerGuiY)
                    .putVec4(guiWidth, guiHeight, inputWidth, inputHeight)
                    .putVec4(shadowColorR, shadowColorG, shadowColorB, shadowColorA)
                    .putVec4(clipX, clipY, clipWidth, clipHeight)
                    .putVec4(clipRadiusTopLeft, clipRadiusTopRight,
                            clipRadiusBottomRight, clipRadiusBottomLeft)
                    .putVec4(directionX, directionY, 0.0f, 0.0f)
                    .putVec4(contrast, saturate, sepia, dynamicRangeLimit)
                    .get();
        }
    }

    @Override
    public Object beginTextureBatch(RenderHandle render) {
        RenderType type = render.as();
        return new TextureBatchHandle(new BufferBuilder(meshByteBuffer, type.primitiveTopology(), type.format()), type);
    }

    @Override
    public void emitTextureQuad(Object batch, Matrix4f mat, float x, float y, float width, float height,
                                float u0, float v0, float u1, float v1) {
        emitTextureQuad(batch, mat, x, y, width, height, u0, v0, u1, v1, 0xFFFFFFFF);
    }

    @Override
    public void emitTextureQuad(Object batch, Matrix4f mat, float x, float y, float width, float height,
                                float u0, float v0, float u1, float v1, int colorArgb) {
        TextureBatchHandle handle = (TextureBatchHandle) batch;
        VertexConsumer consumer = handle.buffer();
        int a = (colorArgb >>> 24) & 0xFF;
        int r = (colorArgb >>> 16) & 0xFF;
        int g = (colorArgb >>> 8) & 0xFF;
        int b = colorArgb & 0xFF;
        Vector3f position = new Vector3f();
        consumer.addVertex(Base.projectPosition(mat, x, y + height, 0, position))
                .setColor(r, g, b, a).setUv(u0, v1);
        consumer.addVertex(Base.projectPosition(mat, x + width, y + height, 0, position))
                .setColor(r, g, b, a).setUv(u1, v1);
        consumer.addVertex(Base.projectPosition(mat, x + width, y, 0, position))
                .setColor(r, g, b, a).setUv(u1, v0);
        consumer.addVertex(Base.projectPosition(mat, x, y, 0, position))
                .setColor(r, g, b, a).setUv(u0, v0);
    }

    @Override
    public void flushTextureBatch(Object batch, RenderHandle render) {
        TextureBatchHandle handle = (TextureBatchHandle) batch;
        MeshData meshData = handle.buffer().build();
        if (meshData == null) return;
        try {
            drawPrepared(handle.renderType(), meshData);
        } finally {
            meshData.close();
        }
    }

    @Override
    public FboHandle createOffscreenTarget(int width, int height, boolean useDepth) {
        CopyableOffscreenTarget target = new CopyableOffscreenTarget("kltytonui_filter", width, height, useDepth);
        return FboHandle.of(target, width, height);
    }

    @Override
    public FboHandle getMainRenderTarget() {
        RenderTarget target = OutputTargets.currentTarget();
        if (target == null) {
            target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        }
        return FboHandle.of(target, target.width, target.height);
    }

    @Override public void enableStencil(FboHandle target) { }

    @Override
    public void destroyBuffers(FboHandle target) {
        RenderTarget renderTarget = target.as();
        renderTarget.destroyBuffers();
    }

    @Override
    public void clear(FboHandle target, float r, float g, float b, float a) {
        RenderTarget renderTarget = target.as();
        GpuTexture color = renderTarget.getColorTexture();
        if (color == null) return;
        Vector4f colorValue = new Vector4f(r, g, b, a);
        GpuTexture depth = renderTarget.getDepthTexture();
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        if (depth != null) {
            encoder.clearColorAndDepthTextures(color, colorValue, depth, 0.0);
        } else {
            encoder.clearColorTexture(color, colorValue);
        }
    }

    @Override
    public void bindWrite(FboHandle target, boolean setViewport) {
        OutputTargets.setCurrent(target.as());
    }

    @Override
    public void bindColorTexture(FboHandle target, int unit) {
        if (unit < 0 || unit >= samplers.length) return;
        RenderTarget renderTarget = target.as();
        samplers[unit] = renderTarget.getColorTextureView();
    }

    @Override
    public void drawOffscreenTexture(Matrix4f matrix, FboHandle target, float width, float height) {
        RenderStateScope state = pushFilterRenderState();
        try {
            bindColorTexture(target, 0);
            setShader(BackgroundPipelines.texture());
            enableBlend();
            setBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            MeshBuilder mesh = beginMesh(MeshMode.QUADS, MeshFormat.POSITION_TEX);
            mesh.vertexUV(matrix, 0, height, 0, 0, 1);
            mesh.vertexUV(matrix, width, height, 0, 1, 1);
            mesh.vertexUV(matrix, width, 0, 0, 1, 0);
            mesh.vertexUV(matrix, 0, 0, 0, 0, 0);
            mesh.submit();
        } finally {
            if (state != null) state.close();
        }
    }

    @Override
    public RenderStateScope pushFilterRenderState() {
        return new PipelineFilterState();
    }

    public void endFrame() {
        if (filterUniformStorage != null) filterUniformStorage.endFrame();
        if (backgroundUniformStorage != null) backgroundUniformStorage.endFrame();
    }

    private final class PipelineFilterState implements RenderStateScope {
        private final boolean previousDepthTest = depthTest;
        private final int previousDepthFunc = depthFunc;
        private final boolean previousDepthMask = depthMask;
        private final boolean previousBlend = blend;
        private final int previousSrcRgb = srcRgb;
        private final int previousDstRgb = dstRgb;
        private final int previousSrcAlpha = srcAlpha;
        private final int previousDstAlpha = dstAlpha;
        private final boolean previousCull = cull;
        private final RenderPipeline previousShader = currentShader;
        private final GpuTextureView previousSampler0 = samplers[0];
        private final GpuTextureView previousSampler1 = samplers[1];
        private final float previousBlendMode = blendMode;
        private boolean closed;

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            depthTest = previousDepthTest;
            depthFunc = previousDepthFunc;
            depthMask = previousDepthMask;
            blend = previousBlend;
            srcRgb = previousSrcRgb;
            dstRgb = previousDstRgb;
            srcAlpha = previousSrcAlpha;
            dstAlpha = previousDstAlpha;
            cull = previousCull;
            currentShader = previousShader;
            samplers[0] = previousSampler0;
            samplers[1] = previousSampler1;
            blendMode = previousBlendMode;
        }
    }

    // ------------------------------------------------------------------
    // Clip layers (depth-preserving rounded/polygon clips)
    // ------------------------------------------------------------------

    @Override
    public boolean usesClipLayers() {
        return true;
    }

    @Override
    public int clipTargetWidth(FboHandle target) {
        RenderTarget renderTarget = target == null ? null : target.as();
        GpuTextureView view = renderTarget == null ? null : renderTarget.getColorTextureView();
        return view != null ? view.texture().getWidth(0) : (target == null ? 0 : target.width);
    }

    @Override
    public int clipTargetHeight(FboHandle target) {
        RenderTarget renderTarget = target == null ? null : target.as();
        GpuTextureView view = renderTarget == null ? null : renderTarget.getColorTextureView();
        return view != null ? view.texture().getHeight(0) : (target == null ? 0 : target.height);
    }

    @Override
    public void copyClipSource(FboHandle source, FboHandle destination) {
        if (source == null || destination == null) {
            throw new IllegalArgumentException("Clip copy requires both a source and a destination target");
        }
        RenderTarget sourceTarget = source.as();
        RenderTarget destinationTarget = destination.as();
        GpuTexture sourceColor = sourceTarget.getColorTexture();
        GpuTexture sourceDepth = sourceTarget.getDepthTexture();
        GpuTexture destinationColor = destinationTarget.getColorTexture();
        GpuTexture destinationDepth = destinationTarget.getDepthTexture();
        if (sourceColor == null || destinationColor == null) {
            throw new IllegalStateException("Clip source/destination missing color attachment");
        }
        if (sourceDepth == null || destinationDepth == null) {
            throw new IllegalStateException("Clip source/destination missing depth attachment");
        }
        int width = sourceColor.getWidth(0);
        int height = sourceColor.getHeight(0);
        if (width <= 0 || height <= 0) {
            throw new IllegalStateException("Clip source has invalid dimensions: " + width + "x" + height);
        }
        blitFramebuffer(source, destination, 0, 0, width, height);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                sourceDepth, destinationDepth, 0, 0, 0, 0, 0, width, height);
    }

    @Override
    public RenderStateScope beginClipComposite(FboHandle content) {
        if (content == null) {
            throw new IllegalArgumentException("Clip composite requires a content target");
        }
        RenderTarget target = content.as();
        GpuTextureView contentColorView = target.getColorTextureView();
        GpuTextureView contentDepthView = target.getDepthTextureView();
        if (contentColorView == null || contentDepthView == null) {
            throw new IllegalStateException("Clip composite content requires both color and depth attachments");
        }
        RenderStateScope scope = pushFilterRenderState();
        try {
            currentShader = PipelineRegistry.getClipLayer();
            samplers[0] = contentColorView;
            samplers[1] = contentDepthView;
            return scope;
        } catch (RuntimeException | Error failure) {
            scope.close();
            throw failure;
        }
    }

    @Override
    public void blitFramebuffer(FboHandle source, FboHandle target,
                                int srcX0, int srcY0, int srcX1, int srcY1) {
        RenderTarget src = source.as();
        RenderTarget dst = target.as();
        GpuTextureView sourceView = src.getColorTextureView();
        GpuTexture sourceTexture = sourceView == null ? null : sourceView.texture();
        GpuTexture destinationTexture = dst.getColorTexture();
        if (sourceView == null || sourceTexture == null || destinationTexture == null) return;

        int sourceWidth = sourceTexture.getWidth(0);
        int sourceHeight = sourceTexture.getHeight(0);
        int destinationWidth = destinationTexture.getWidth(0);
        int destinationHeight = destinationTexture.getHeight(0);
        int boundedSrcX0 = Math.max(0, Math.min(srcX0, sourceWidth));
        int boundedSrcY0 = Math.max(0, Math.min(srcY0, sourceHeight));
        int boundedSrcX1 = Math.max(boundedSrcX0, Math.min(srcX1, sourceWidth));
        int boundedSrcY1 = Math.max(boundedSrcY0, Math.min(srcY1, sourceHeight));
        int copyW = boundedSrcX1 - boundedSrcX0;
        int copyH = boundedSrcY1 - boundedSrcY0;
        if (copyW <= 0 || copyH <= 0 || destinationWidth <= 0 || destinationHeight <= 0) return;

        boolean canCopy = (sourceTexture.usage() & GpuTexture.USAGE_COPY_SRC) != 0
                && (destinationTexture.usage() & GpuTexture.USAGE_COPY_DST) != 0
                && copyW == destinationWidth
                && copyH == destinationHeight;
        if (canCopy) {
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                    sourceTexture, destinationTexture, boundedSrcX0, boundedSrcY0, 0,
                    0, 0, copyW, copyH);
            return;
        }

        drawTextureRegion(sourceView, sourceTexture, dst,
                boundedSrcX0, boundedSrcY0, boundedSrcX1, boundedSrcY1);
    }

    private void drawTextureRegion(GpuTextureView sourceView, GpuTexture sourceTexture,
                                   RenderTarget destination, int sourceX0, int sourceY0,
                                   int sourceX1, int sourceY1) {
        GpuTexture destinationTexture = destination.getColorTexture();
        if (sourceView == null || sourceTexture == null || destinationTexture == null) return;

        RenderTarget previousTarget = OutputTargets.rawCurrentTarget();
        RenderPipeline previousShader = currentShader;
        GpuTextureView previousSampler0 = samplers[0];
        GpuTextureView previousSampler1 = samplers[1];
        Matrix4f previousProjection = new Matrix4f(projection);
        ScissorState previousScissor = new ScissorState(RenderSystem.getScissorStateForRenderTypeDraws());
        var modelView = RenderSystem.getModelViewStack();

        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(destinationTexture, new Vector4f(0.0f));
        OutputTargets.setCurrent(destination);
        currentShader = PipelineRegistry.getFilterCopy();
        samplers[0] = sourceView;

        boolean modelViewPushed = false;
        try {
            RenderSystem.disableScissorForRenderTypeDraws();
            setProjectionMatrix(new Matrix4f().setOrtho(
                    0, destination.width, destination.height, 0, -1000, 1000));
            modelView.pushMatrix();
            modelView.identity();
            modelViewPushed = true;

            float textureWidth = Math.max(1.0f, sourceTexture.getWidth(0));
            float textureHeight = Math.max(1.0f, sourceTexture.getHeight(0));
            float u0 = sourceX0 / textureWidth;
            float u1 = sourceX1 / textureWidth;
            float v0 = sourceY0 / textureHeight;
            float v1 = sourceY1 / textureHeight;
            MeshBuilder mesh = beginMesh(MeshMode.QUADS, MeshFormat.POSITION_TEX);
            Matrix4f identity = new Matrix4f();
            mesh.vertexUV(identity, 0, destination.height, 0, u0, v0);
            mesh.vertexUV(identity, destination.width, destination.height, 0, u1, v0);
            mesh.vertexUV(identity, destination.width, 0, 0, u1, v1);
            mesh.vertexUV(identity, 0, 0, 0, u0, v1);
            mesh.submit();
        } finally {
            if (modelViewPushed) modelView.popMatrix();
            if (previousScissor.enabled()) {
                RenderSystem.enableScissorForRenderTypeDraws(
                        previousScissor.x(), previousScissor.y(),
                        previousScissor.width(), previousScissor.height());
            } else {
                RenderSystem.disableScissorForRenderTypeDraws();
            }
            setProjectionMatrix(previousProjection);
            currentShader = previousShader;
            samplers[0] = previousSampler0;
            samplers[1] = previousSampler1;
            OutputTargets.setCurrent(previousTarget);
        }
    }

    @Override
    public boolean currentTargetHasStencil() {
        return false;
    }

    @Override
    public Object createDynamicTexture(String name, Object nativeImage, boolean linear) {
        return new DynamicTexture(() -> name, (NativeImage) nativeImage);
    }

    @Override
    public void uploadTextureRegion(Object texture, Object nativeImage, int x, int y,
                                    int width, int height, boolean linear) {
        DynamicTexture dynamicTexture = (DynamicTexture) texture;
        NativeImage image = (NativeImage) nativeImage;
        if (x == 0 && y == 0 && width == image.getWidth() && height == image.getHeight()) {
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(
                    dynamicTexture.getTexture(), image.getPixelBytes(), 0, 0, x, y, width, height);
            return;
        }

        int pixelCount = Math.multiplyExact(width, height);
        ByteBuffer region = MemoryUtil.memAlloc(Math.multiplyExact(pixelCount, Integer.BYTES))
                .order(ByteOrder.LITTLE_ENDIAN);
        try {
            IntBuffer source = image.getPixelBytes().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            IntBuffer destination = region.asIntBuffer();
            for (int row = 0; row < height; row++) {
                int sourceOffset = (y + row) * image.getWidth() + x;
                source.clear();
                source.position(sourceOffset);
                source.limit(sourceOffset + width);
                destination.put(source);
            }
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(
                    dynamicTexture.getTexture(), region, 0, 0, x, y, width, height);
        } finally {
            MemoryUtil.memFree(region);
        }
    }

    @Override
    public boolean uploadTexturePixels(Object texture, ByteBuffer pixels, int byteOffset,
                                       int x, int y, int width, int height) {
        if (pixels == null || !pixels.isDirect() || byteOffset < 0 || x < 0 || y < 0 || width <= 0 || height <= 0) return false;
        DynamicTexture dynamicTexture = (DynamicTexture) texture;
        NativeImage image = dynamicTexture.getPixels();
        if (image == null || image.isClosed() || image.format() != NativeImage.Format.RGBA) return false;
        GpuTexture gpuTexture = dynamicTexture.getTexture();
        if (gpuTexture == null) return false;

        int imageWidth = image.getWidth();
        int imageHeight = image.getHeight();
        if (x > imageWidth - width || y > imageHeight - height) return false;
        long sourceBytesLong = (long) width * height * 4L;
        long imageBytesLong = (long) imageWidth * imageHeight * 4L;
        if (sourceBytesLong > Integer.MAX_VALUE || imageBytesLong > Integer.MAX_VALUE
                || byteOffset > pixels.limit() - sourceBytesLong) return false;
        int sourceBytes = (int) sourceBytesLong;
        int rowBytes = width * 4;

        ByteBuffer source = pixels.duplicate();
        source.position(byteOffset).limit(byteOffset + sourceBytes);
        ByteBuffer upload = source.slice();
        ByteBuffer imagePixels = image.getPixelBytes().duplicate();
        ByteBuffer imageSource = upload.duplicate();
        for (int row = 0; row < height; row++) {
            int sourceOffset = row * rowBytes;
            int destinationOffset = ((y + row) * imageWidth + x) * 4;
            imageSource.clear();
            imageSource.position(sourceOffset).limit(sourceOffset + rowBytes);
            imagePixels.clear();
            imagePixels.position(destinationOffset).limit(destinationOffset + rowBytes);
            imagePixels.put(imageSource);
        }

        RenderSystem.getDevice().createCommandEncoder().writeToTexture(
                gpuTexture, upload, 0, 0, x, y, width, height);
        return true;
    }

    @Override public void closeTexture(Object texture) { ((DynamicTexture) texture).close(); }

    @Override
    public void registerTexture(Object texture, Object location) {
        Minecraft.getInstance().getTextureManager().register((Identifier) location, (AbstractTexture) texture);
    }

    @Override
    public void releaseTexture(Object location) {
        Minecraft.getInstance().getTextureManager().release((Identifier) location);
    }

    @Override public void setImagePixel(Object nativeImage, int x, int y, int pixel) {
        ((NativeImage) nativeImage).setPixelABGR(x, y, pixel);
    }

    @Override
    public void writeImagePixels(Object nativeImage, int x, int y, int width, int height, int[] abgrPixels) {
        NativeImage image = (NativeImage) nativeImage;
        IntBuffer pixels = image.getPixelBytes().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        int index = 0;
        for (int row = 0; row < height; row++) {
            pixels.position((y + row) * image.getWidth() + x);
            pixels.put(abgrPixels, index, width);
            index += width;
        }
    }

    private record TextureBatchHandle(BufferBuilder buffer, RenderType renderType) { }

    private static final class CopyableOffscreenTarget extends RenderTarget {
        CopyableOffscreenTarget(String label, int width, int height, boolean useDepth) {
            super(label, GpuFormat.RGBA8_UNORM, useDepth ? GpuFormat.D32_FLOAT : null);
            this.width = width;
            this.height = height;
            var device = RenderSystem.getDevice();
            this.colorTexture = device.createTexture(() -> label + "_color",
                    CLIP_TEXTURE_USAGE, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
            this.colorTextureView = device.createTextureView(this.colorTexture);
            if (useDepth) {
                this.depthTexture = device.createTexture(() -> label + "_depth",
                        CLIP_TEXTURE_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
                this.depthTextureView = device.createTextureView(this.depthTexture);
            }
        }
    }
}
