package io.github.kltyton.kltytonui.fabric;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Optional;

public final class PipelineRegistry {
    private static final BindGroupLayout FILTER_PARAMS_LAYOUT = BindGroupLayout.builder()
            .withUniform("FilterParams", UniformType.UNIFORM_BUFFER).build();
    private static volatile RenderPipeline filterPipeline;
    private static volatile RenderPipeline filterBlurPipeline;
    private static volatile RenderPipeline filterBlendPipeline;
    private static volatile RenderPipeline filterCopyPipeline;
    private static volatile RenderPipeline clipLayerPipeline;
    private static volatile RenderPipeline filterMaskPipeline;
    private static volatile RenderPipeline filterMaskLumPipeline;
    private static volatile RenderPipeline filterMaskIntersectPipeline;
    private static volatile RenderPipeline filterMaskSubtractPipeline;
    private static volatile RenderPipeline filterMaskExcludePipeline;

    private PipelineRegistry() {
    }

    public static void registerPipelines() {
        getFilter();
        getFilterBlur();
        getFilterBlend();
        getFilterCopy();
        getClipLayer();
        getFilterMask();
        getFilterMaskLum();
        getFilterMaskIntersect();
        getFilterMaskSubtract();
        getFilterMaskExclude();
    }

    private static RenderPipeline.Builder baseBuilder() {
        return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS);
    }

    public static RenderPipeline getFilter() {
        RenderPipeline p = filterPipeline;
        if (p == null) {
            p = buildFilter(false);
            filterPipeline = p;
        }
        return p;
    }

    public static RenderPipeline getFilterBlur() {
        RenderPipeline p = filterBlurPipeline;
        if (p == null) {
            p = buildFilter(true);
            filterBlurPipeline = p;
        }
        return p;
    }

    public static RenderPipeline getFilterBlend() {
        RenderPipeline p = filterBlendPipeline;
        if (p == null) {
            p = buildBlend();
            filterBlendPipeline = p;
        }
        return p;
    }

    public static RenderPipeline getFilterCopy() {
        RenderPipeline p = filterCopyPipeline;
        if (p == null) {
            p = buildCopy();
            filterCopyPipeline = p;
        }
        return p;
    }

    public static RenderPipeline getClipLayer() {
        RenderPipeline p = clipLayerPipeline;
        if (p == null) {
            p = buildClipLayer();
            clipLayerPipeline = p;
        }
        return p;
    }

    private static RenderPipeline buildClipLayer() {
        Identifier shader = Identifier.fromNamespaceAndPath("kltytonui", "core/clip_layer");
        return baseBuilder()
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/clip_layer"))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
                .withVertexBinding(0, DefaultVertexFormat.POSITION).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true))
                .withColorTargetState(colorTarget(Optional.empty()))
                .withCull(false)
                .build();
    }

    private static RenderPipeline buildFilter(boolean blur) {
        Identifier shader = Identifier.fromNamespaceAndPath("kltytonui", "core/" + (blur ? "filter_blur" : "filter"));
        RenderPipeline.Builder builder = baseBuilder()
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui",
                        "pipeline/" + (blur ? "filter_blur" : "filter")))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withBindGroupLayout(FILTER_PARAMS_LAYOUT);
        if (!blur) builder.withBindGroupLayout(BindGroupLayouts.SAMPLER1);
        return builder
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(Optional.empty())
                .withColorTargetState(colorTarget(
                        blur ? Optional.empty() : Optional.of(BlendFunction.TRANSLUCENT)))
                .withCull(false)
                .build();
    }

    private static RenderPipeline buildBlend() {
        Identifier shader = Identifier.fromNamespaceAndPath("kltytonui", "core/filter_blend");
        return baseBuilder()
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/filter_blend"))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
                .withBindGroupLayout(FILTER_PARAMS_LAYOUT)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(Optional.empty())
                .withColorTargetState(colorTarget(Optional.empty()))
                .withCull(false)
                .build();
    }

    private static RenderPipeline buildCopy() {
        Identifier shader = Identifier.fromNamespaceAndPath("kltytonui", "core/filter_copy");
        return baseBuilder()
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/filter_copy"))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(Optional.empty())
                .withColorTargetState(colorTarget(Optional.empty()))
                .withCull(false)
                .build();
    }

    public static RenderPipeline getFilterMask() {
        RenderPipeline p = filterMaskPipeline;
        if (p == null) {
            p = buildMask();
            filterMaskPipeline = p;
        }
        return p;
    }

    private static RenderPipeline buildMask() {
        Identifier shader = Identifier.fromNamespaceAndPath("kltytonui", "core/filter_mask");
        return baseBuilder()
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/filter_mask"))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(Optional.empty())
                .withColorTargetState(colorTarget(
                        Optional.of(new BlendFunction(BlendFactor.ZERO, BlendFactor.SRC_ALPHA))))
                .withCull(false)
                .build();
    }

    public static RenderPipeline getFilterMaskLum() {
        RenderPipeline p = filterMaskLumPipeline;
        if (p == null) {
            p = buildMaskLum();
            filterMaskLumPipeline = p;
        }
        return p;
    }

    private static RenderPipeline buildMaskLum() {
        Identifier shader = Identifier.fromNamespaceAndPath("kltytonui", "core/filter_mask_lum");
        return baseBuilder()
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/filter_mask_lum"))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(Optional.empty())
                .withColorTargetState(colorTarget(
                        Optional.of(new BlendFunction(BlendFactor.ZERO, BlendFactor.SRC_ALPHA))))
                .withCull(false)
                .build();
    }

    public static RenderPipeline getFilterMaskIntersect() {
        RenderPipeline p = filterMaskIntersectPipeline;
        if (p == null) {
            p = buildMaskMerge("filter_mask_intersect",
                    new BlendFunction(BlendFactor.DST_ALPHA, BlendFactor.ZERO));
            filterMaskIntersectPipeline = p;
        }
        return p;
    }

    public static RenderPipeline getFilterMaskSubtract() {
        RenderPipeline p = filterMaskSubtractPipeline;
        if (p == null) {
            p = buildMaskMerge("filter_mask_subtract",
                    new BlendFunction(BlendFactor.ONE_MINUS_DST_ALPHA, BlendFactor.ZERO));
            filterMaskSubtractPipeline = p;
        }
        return p;
    }

    public static RenderPipeline getFilterMaskExclude() {
        RenderPipeline p = filterMaskExcludePipeline;
        if (p == null) {
            p = buildMaskMerge("filter_mask_exclude",
                    new BlendFunction(BlendFactor.ONE_MINUS_DST_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA));
            filterMaskExcludePipeline = p;
        }
        return p;
    }

    private static RenderPipeline buildMaskMerge(String name, BlendFunction blend) {
        Identifier shader = Identifier.fromNamespaceAndPath("kltytonui", "core/filter_copy");
        return baseBuilder()
                .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/" + name))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(Optional.empty())
                .withColorTargetState(colorTarget(Optional.of(blend)))
                .withCull(false)
                .build();
    }

    private static ColorTargetState colorTarget(Optional<BlendFunction> blend) {
        return new ColorTargetState(blend, GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL);
    }
}
