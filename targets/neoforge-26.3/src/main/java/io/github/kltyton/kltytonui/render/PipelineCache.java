package io.github.kltyton.kltytonui.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.stencil.StencilOperation;
import net.neoforged.neoforge.client.stencil.StencilPerFaceTest;
import net.neoforged.neoforge.client.stencil.StencilTest;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class PipelineCache {
    private static final Map<Key, RenderType> TYPES = new ConcurrentHashMap<>();

    private PipelineCache() {
    }

    public static RenderType renderType(VertexFormat format, PrimitiveTopology mode,
                                        boolean depthTest, int depthFunc, boolean depthMask,
                                        boolean blend, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha,
                                        boolean cull, boolean polygonOffset, float biasScale, float biasUnits,
                                        int colorWriteMask,
                                        boolean stencilEnabled, int stencilFunc, int stencilRef,
                                        int stencilReadMask, int stencilWriteMask,
                                        int stencilSfail, int stencilDpfail, int stencilDppass) {
        Key key = new Key(format, mode, depthTest, depthFunc, depthMask, blend,
                srcRgb, dstRgb, srcAlpha, dstAlpha, cull, polygonOffset, biasScale, biasUnits,
                colorWriteMask, stencilEnabled, stencilFunc, stencilRef, stencilReadMask, stencilWriteMask,
                stencilSfail, stencilDpfail, stencilDppass);
        return TYPES.computeIfAbsent(key, PipelineCache::build);
    }

    private static RenderType build(Key key) {
        Identifier shader = shaderFor(key.format());
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/mesh_" + Integer.toHexString(key.hashCode())))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withVertexBinding(0, key.format())
                .withPrimitiveTopology(key.mode())
                .withColorTargetState(new ColorTargetState(
                        key.blend() ? Optional.of(blendFunction(key)) : Optional.empty(),
                        GpuFormat.RGBA8_UNORM,
                        key.colorWriteMask()))
                .withCull(key.cull());

        if (key.format() == DefaultVertexFormat.POSITION_TEX) {
            builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
        }

        if (key.depthTest() || key.polygonOffset() || key.stencilEnabled()) {
            StencilTest stencilTest = null;
            if (key.stencilEnabled()) {
                StencilPerFaceTest face = new StencilPerFaceTest(
                        stencilOp(key.stencilSfail()),
                        stencilOp(key.stencilDpfail()),
                        stencilOp(key.stencilDppass()),
                        compareOp(key.stencilFunc()));
                stencilTest = new StencilTest(face, key.stencilReadMask(), key.stencilWriteMask(), key.stencilRef());
            }
            builder.withDepthStencilState(new DepthStencilState(
                    key.depthTest() ? compareOp(key.depthFunc()) : CompareOp.ALWAYS_PASS,
                    key.depthMask(),
                    key.polygonOffset() ? key.biasScale() : 0.0f,
                    key.polygonOffset() ? key.biasUnits() : 0.0f,
                    stencilTest));
        } else {
            builder.withDepthStencilState(Optional.empty());
        }

        RenderPipeline pipeline = builder.build();
        return RenderType.create(
                "kltytonui_mesh_" + Integer.toHexString(key.hashCode()),
                RenderSetup.builder(pipeline)
                        .createRenderSetup());
    }

    private static Identifier shaderFor(VertexFormat format) {
        if (format == DefaultVertexFormat.POSITION) {
            return Identifier.fromNamespaceAndPath("kltytonui", "core/position");
        }
        if (format == DefaultVertexFormat.POSITION_TEX) {
            return Identifier.withDefaultNamespace("core/position_tex");
        }
        return Identifier.withDefaultNamespace("core/gui");
    }

    private static CompareOp compareOp(int func) {
        return switch (func) {
            case 512 -> CompareOp.NEVER_PASS;
            case 513 -> CompareOp.GREATER_THAN;
            case 514 -> CompareOp.EQUAL;
            case 516 -> CompareOp.LESS_THAN;
            case 517 -> CompareOp.NOT_EQUAL;
            case 518 -> CompareOp.LESS_THAN_OR_EQUAL;
            case 519 -> CompareOp.ALWAYS_PASS;
            default -> CompareOp.GREATER_THAN_OR_EQUAL;
        };
    }

    private static StencilOperation stencilOp(int op) {
        return switch (op) {
            case 0 -> StencilOperation.ZERO;
            case 7681 -> StencilOperation.REPLACE;
            case 7682 -> StencilOperation.INCR;
            case 7683 -> StencilOperation.DECR;
            case 5386 -> StencilOperation.INVERT;
            case 34055 -> StencilOperation.INCR_WRAP;
            case 34056 -> StencilOperation.DECR_WRAP;
            default -> StencilOperation.KEEP;
        };
    }

    private static BlendFunction blendFunction(Key key) {
        return new BlendFunction(sourceFactor(key.srcRgb()), destinationFactor(key.dstRgb()),
                sourceFactor(key.srcAlpha()), destinationFactor(key.dstAlpha()));
    }

    private static BlendFactor sourceFactor(int value) {
        return switch (value) {
            case 0 -> BlendFactor.ZERO;
            case 1 -> BlendFactor.ONE;
            case 768 -> BlendFactor.SRC_COLOR;
            case 769 -> BlendFactor.ONE_MINUS_SRC_COLOR;
            case 770 -> BlendFactor.SRC_ALPHA;
            case 771 -> BlendFactor.ONE_MINUS_SRC_ALPHA;
            case 772 -> BlendFactor.DST_ALPHA;
            case 773 -> BlendFactor.ONE_MINUS_DST_ALPHA;
            case 774 -> BlendFactor.DST_COLOR;
            case 775 -> BlendFactor.ONE_MINUS_DST_COLOR;
            default -> BlendFactor.SRC_ALPHA;
        };
    }

    private static BlendFactor destinationFactor(int value) {
        return switch (value) {
            case 0 -> BlendFactor.ZERO;
            case 1 -> BlendFactor.ONE;
            case 768 -> BlendFactor.SRC_COLOR;
            case 769 -> BlendFactor.ONE_MINUS_SRC_COLOR;
            case 770 -> BlendFactor.SRC_ALPHA;
            case 771 -> BlendFactor.ONE_MINUS_SRC_ALPHA;
            case 772 -> BlendFactor.DST_ALPHA;
            case 773 -> BlendFactor.ONE_MINUS_DST_ALPHA;
            case 774 -> BlendFactor.DST_COLOR;
            case 775 -> BlendFactor.ONE_MINUS_DST_COLOR;
            default -> BlendFactor.ONE_MINUS_SRC_ALPHA;
        };
    }

    private record Key(VertexFormat format, PrimitiveTopology mode, boolean depthTest, int depthFunc,
                       boolean depthMask, boolean blend, int srcRgb, int dstRgb, int srcAlpha,
                       int dstAlpha, boolean cull, boolean polygonOffset, float biasScale, float biasUnits,
                       int colorWriteMask, boolean stencilEnabled, int stencilFunc, int stencilRef,
                       int stencilReadMask, int stencilWriteMask,
                       int stencilSfail, int stencilDpfail, int stencilDppass) {
    }
}
