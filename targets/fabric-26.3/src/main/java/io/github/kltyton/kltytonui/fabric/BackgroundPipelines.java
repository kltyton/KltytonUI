package io.github.kltyton.kltytonui.fabric;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class BackgroundPipelines {
    private static final BindGroupLayout BACKGROUND_PARAMS = BindGroupLayout.builder()
            .withUniform("BackgroundParams", UniformType.UNIFORM_BUFFER).build();
    private static final Map<RenderPipeline, RenderPipeline> PIPELINES = new IdentityHashMap<>();
    private static RenderPipeline texturePipeline;

    static RenderPipeline texture() {
        RenderPipeline pipeline = texturePipeline;
        if (pipeline == null) {
            pipeline = copy(PipelineRegistry.getFilterCopy())
                    .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/screen_texture"))
                    .withDepthStencilState(Optional.empty())
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
                    .build();
            texturePipeline = pipeline;
        }
        return pipeline;
    }

    static RenderPipeline shader() {
        return adapt(PipelineRegistry.getFilterCopy());
    }

    static RenderPipeline adapt(RenderPipeline source) {
        return PIPELINES.computeIfAbsent(source, pipeline -> {
            RenderPipeline.Builder builder = copy(pipeline)
                    .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/background_" + PIPELINES.size()))
                    .withVertexShader(Identifier.fromNamespaceAndPath("kltytonui", "core/background"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("kltytonui", "core/background"));
            var uniforms = BindGroupLayout.flattenUniforms(pipeline.getBindGroupLayouts());
            if (uniforms.stream().noneMatch(u -> "Sampler0".equals(u.name()))) {
                builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
            }
            if (uniforms.stream().noneMatch(u -> "BackgroundParams".equals(u.name()))) {
                builder.withBindGroupLayout(BACKGROUND_PARAMS);
            }
            return builder.build();
        });
    }

    private static RenderPipeline.Builder copy(RenderPipeline pipeline) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withPolygonMode(pipeline.getPolygonMode())
                .withCull(pipeline.isCull())
                .withPrimitiveTopology(pipeline.getPrimitiveTopology())
                .withDepthStencilState(Optional.ofNullable(pipeline.getDepthStencilState()));
        Map<ShaderType, Identifier> shaders = pipeline.getShaders();
        Identifier vertex = shaders.get(ShaderType.VERTEX);
        if (vertex != null) builder.withVertexShader(vertex);
        Identifier fragment = shaders.get(ShaderType.FRAGMENT);
        if (fragment != null) builder.withFragmentShader(fragment);
        for (BindGroupLayout layout : pipeline.getBindGroupLayouts()) {
            builder.withBindGroupLayout(layout);
        }
        List<ColorTargetState> colorTargets = pipeline.getColorTargetStates();
        for (int i = 0; i < colorTargets.size(); i++) {
            ColorTargetState target = colorTargets.get(i);
            if (target == null) {
                builder.withUnusedColorTargetState(i);
            } else {
                builder.withColorTargetState(i, target);
            }
        }
        List<VertexFormat> bindings = pipeline.getVertexFormatBindings();
        for (int i = 0; i < bindings.size(); i++) {
            VertexFormat binding = bindings.get(i);
            if (binding != null) {
                builder.withVertexBinding(i, binding);
            }
        }
        return builder;
    }
}
