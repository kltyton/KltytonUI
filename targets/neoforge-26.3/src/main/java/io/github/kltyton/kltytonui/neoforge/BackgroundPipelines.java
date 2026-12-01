package io.github.kltyton.kltytonui.neoforge;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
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
            pipeline = PipelineRegistry.getFilterCopy().toBuilder()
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
            RenderPipeline.Builder builder = pipeline.toBuilder()
                    .withLocation(Identifier.fromNamespaceAndPath("kltytonui", "pipeline/background_" + PIPELINES.size()))
                    .withVertexShader(Identifier.fromNamespaceAndPath("kltytonui", "core/background"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("kltytonui", "core/background"));
            List<ColorTargetState> colorTargets = pipeline.getColorTargetStates();
            for (int i = 0; i < colorTargets.size(); i++) {
                ColorTargetState colorTarget = colorTargets.get(i);
                if (colorTarget == null) {
                    builder.withUnusedColorTargetState(i);
                } else {
                    builder.withColorTargetState(i, colorTarget);
                }
            }
            List<BindGroupLayout> layouts = pipeline.getBindGroupLayouts();
            var uniforms = BindGroupLayout.flattenUniforms(layouts);
            if (uniforms.stream().noneMatch(u -> "Sampler0".equals(u.name()))) {
                builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
            }
            if (uniforms.stream().noneMatch(u -> "BackgroundParams".equals(u.name()))) {
                builder.withBindGroupLayout(BACKGROUND_PARAMS);
            }
            return builder.build();
        });
    }
}
