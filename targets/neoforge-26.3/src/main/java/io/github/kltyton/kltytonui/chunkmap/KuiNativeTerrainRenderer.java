package io.github.kltyton.kltytonui.chunkmap;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/** Basic GPU chunk renderer: caller supplies projection, layers and target attachments. */
public final class KuiNativeTerrainRenderer implements AutoCloseable {
    /** chunkMask selects the caller's 2x2 local 16x16 chunks; projection and mesh ownership stay with the caller. */
    public record Draw(GpuMesh mesh, Matrix4f modelView, int chunkMask, float skyLightFactor) { }

    private static final VertexFormat FORMAT = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT).addAttribute("Color", GpuFormat.RGBA8_UNORM)
            .addAttribute("UV0", GpuFormat.RG32_FLOAT).addAttribute("UV2", GpuFormat.RG16_SINT)
            .addAttribute("Normal", GpuFormat.RGBA8_SNORM).build();
    private static final BindGroupLayout PARAMETERS = BindGroupLayout.builder()
            .withUniform("MapParams", UniformType.UNIFORM_BUFFER).build();
    private static final RenderPipeline OPAQUE = pipeline(false), TRANSPARENT = pipeline(true);

    private final ProjectionMatrixBuffer projectionBuffer = new ProjectionMatrixBuffer("KUI map projection");
    private final DynamicGpuDataStorageMapped<Parameters> parameters = new DynamicGpuDataStorageMapped<>(
            "KUI map parameters", 16, GpuBuffer.USAGE_UNIFORM, 1024);
    private final AtomicBoolean closed = new AtomicBoolean();

    public KuiNativeTerrainRenderer() { requireClientThread(); }

    private static RenderPipeline pipeline(boolean transparent) {
        var shader = Identifier.fromNamespaceAndPath("kltytonui", "core/native_map");
        return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withBindGroupLayout(PARAMETERS)
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui", transparent ? "native_map_transparent" : "native_map_opaque"))
                .withVertexShader(shader).withFragmentShader(shader).withVertexBinding(0, FORMAT)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(true)
                .withDepthStencilState(DepthStencilState.DEFAULT)
                .withColorTargetState(new ColorTargetState(transparent ? Optional.of(BlendFunction.TRANSLUCENT) : Optional.empty(),
                        GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL)).build();
    }

    /** Copies the CPU mesh into a device buffer; the input mesh stays caller-owned. */
    public GpuMesh upload(KuiNativeMesh mesh) {
        requireClientThread();
        ByteBuffer vertices = mesh.vertices();
        long bytes = vertices.remaining();
        GpuBuffer buffer = bytes == 0 ? null : RenderSystem.getDevice().createBuffer(() -> "KUI terrain vertices",
                GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, vertices);
        return new GpuMesh(buffer, mesh.opaque().count(), mesh.translucent().start(), mesh.translucent().count(),
                bytes, mesh.minY(), mesh.maxY());
    }

    public void drawOpaque(RenderTarget target, Matrix4f projection, boolean perspective, List<Draw> draws) {
        drawMeshes(target, projection, perspective, draws, false);
    }

    public void drawTransparent(RenderTarget target, Matrix4f projection, boolean perspective, List<Draw> draws) {
        drawMeshes(target, projection, perspective, draws, true);
    }

    private void drawMeshes(RenderTarget target, Matrix4f projection, boolean perspective, List<Draw> draws, boolean transparent) {
        if (closed.get()) return;
        requireClientThread();
        parameters.endFrame();
        var previousProjection = RenderSystem.getProjectionMatrixBuffer();
        var previousType = RenderSystem.getProjectionType();
        RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection),
                perspective ? ProjectionType.PERSPECTIVE : ProjectionType.ORTHOGRAPHIC);
        var atlas = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "KUI native terrain", target.getColorTextureView(), Optional.<Vector4fc>empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(transparent ? TRANSPARENT : OPAQUE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("Sampler0", atlas.getTextureView(), atlas.getSampler());
            for (Draw draw : draws) {
                GpuMesh mesh = draw.mesh();
                int count = transparent ? mesh.translucentCount : mesh.opaqueCount;
                if (count == 0) continue;
                var transform = RenderSystem.getDynamicUniforms().writeTransform(draw.modelView(),
                        new Vector4f(1, 1, 1, 1), new Vector3f(), new Matrix4f());
                var params = parameters.writeData(new Parameters(draw.chunkMask(), draw.skyLightFactor()));
                pass.setUniform("DynamicTransforms", transform);
                pass.setUniform("MapParams", params);
                pass.setVertexBuffer(0, mesh.vertices.slice());
                pass.draw(count, 1, transparent ? mesh.translucentStart : 0, 0);
            }
        } finally {
            RenderSystem.setProjectionMatrix(previousProjection, previousType);
        }
    }

    private static void requireClientThread() {
        if (!Minecraft.getInstance().isSameThread()) throw new IllegalStateException("KUI terrain rendering must run on the client thread");
    }

    @Override public void close() {
        if (!closed.compareAndSet(false, true)) return;
        projectionBuffer.close();
        parameters.close();
    }

    private record Parameters(float mask, float brightness) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override public void write(ByteBuffer buffer) { buffer.putFloat(mask).putFloat(brightness).putFloat(0).putFloat(0); }
    }

    /** Caller-owned GPU mesh; release its native resources with close(). */
    public static final class GpuMesh implements AutoCloseable {
        private final GpuBuffer vertices;
        private final int opaqueCount, translucentStart, translucentCount;
        private final long bytes;
        private final float minY, maxY;
        private boolean deleted;

        private GpuMesh(GpuBuffer vertices, int opaqueCount, int translucentStart, int translucentCount,
                        long bytes, float minY, float maxY) {
            this.vertices = vertices; this.opaqueCount = opaqueCount; this.translucentStart = translucentStart;
            this.translucentCount = translucentCount; this.bytes = bytes; this.minY = minY; this.maxY = maxY;
        }

        public long bytes() { return bytes; }
        public float minY() { return minY; }
        public float maxY() { return maxY; }
        public int opaqueCount() { return opaqueCount; }
        public int translucentCount() { return translucentCount; }

        @Override public void close() {
            if (deleted) return;
            deleted = true;
            if (vertices != null) vertices.close();
        }
    }
}
