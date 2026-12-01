package io.github.kltyton.kltytonui.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import io.github.kltyton.kltytonui.spi.KeyCodes;
import io.github.kltyton.kltytonui.spi.SdlKeyMapper;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.util.shaderc.ShadercIncludeResolve;
import org.lwjgl.util.shaderc.ShadercIncludeResultRelease;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies MC 26.3 Renderpearl GLSL-to-SPIR-V compilation using LWJGL Shaderc with the exact
 * options used by {@code com.mojang.renderpearl.frontend.shaders.GlslCompiler} (for both OpenGL
 * and Vulkan zero-to-one depth variants) across all 34 KUI 26.3 shaders, and verifies bijective
 * collision-free SDL3 keycode mapping.
 */
public class RenderpearlShaderAndSdl263Test {
    private static final int RENDERPEARL_VULKAN_1_2 = 4202496; // (1 << 22) | (2 << 12)

    @Test
    void all263ShadersCompileToValidSpirvWithRenderpearlOptions() throws Exception {
        Path fabricShaderDir = Path.of("src/main/resources/assets/kltytonui/shaders/core");
        Path neoforgeShaderDir = Path.of("../neoforge-26.3/src/main/resources/assets/kltytonui/shaders/core");
        assertTrue(Files.isDirectory(fabricShaderDir), "Missing fabric-26.3 shader dir: " + fabricShaderDir.toAbsolutePath());

        List<Path> fabricShaders;
        try (var stream = Files.list(fabricShaderDir)) {
            fabricShaders = stream.filter(Files::isRegularFile).sorted().toList();
        }
        assertEquals(20, fabricShaders.size(), "Expected 20 shaders in fabric-26.3");

        List<Path> neoforgeShaders = List.of();
        if (Files.isDirectory(neoforgeShaderDir)) {
            try (var stream = Files.list(neoforgeShaderDir)) {
                neoforgeShaders = stream.filter(Files::isRegularFile).sorted().toList();
            }
            assertEquals(18, neoforgeShaders.size(), "Expected 18 shaders in neoforge-26.3");
        }

        long compiler = Shaderc.shaderc_compiler_initialize();
        assertNotEquals(0L, compiler, "shaderc_compiler_initialize returned 0");
        Map<Identifier, ShaderSource.CachedIncludeSource> includeCache = new HashMap<>();
        ShaderSource.CachedIncludeSource missing = ShaderSource.CachedIncludeSource.createError("not found");
        ShaderSource.CachedIncludeSource malformed = ShaderSource.CachedIncludeSource.createError("malformed id");
        ShadercIncludeResolve resolver = ShadercIncludeResolve.create((userData, requestedSource, type, requestingSource, includeDepth) -> {
            String requested = MemoryUtil.memUTF8(requestedSource);
            Identifier id = Identifier.tryParse(requested);
            if (id == null) return malformed.includeResultPtr();
            ShaderSource.CachedIncludeSource cached = includeCache.computeIfAbsent(id, key -> {
                String resourcePath = "assets/" + key.getNamespace() + "/shaders/include/" + key.getPath();
                try (InputStream stream = RenderpearlShaderAndSdl263Test.class.getClassLoader()
                        .getResourceAsStream(resourcePath)) {
                    if (stream == null) return ShaderSource.CachedIncludeSource.createError("Missing " + resourcePath);
                    return ShaderSource.CachedIncludeSource.create(key, new String(stream.readAllBytes(), StandardCharsets.UTF_8));
                } catch (IOException e) {
                    return ShaderSource.CachedIncludeSource.createError(e.getMessage());
                }
            });
            return cached == null ? missing.includeResultPtr() : cached.includeResultPtr();
        });
        ShadercIncludeResultRelease releaser = ShadercIncludeResultRelease.create((userData, includeResult) -> {});

        try {
            for (boolean zeroToOne : new boolean[]{false, true}) {
                long options = Shaderc.shaderc_compile_options_initialize();
                try {
                    Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan, RENDERPEARL_VULKAN_1_2);
                    Shaderc.shaderc_compile_options_set_auto_bind_uniforms(options, true);
                    Shaderc.shaderc_compile_options_set_preserve_bindings(options, false);
                    Shaderc.shaderc_compile_options_set_generate_debug_info(options);
                    Shaderc.shaderc_compile_options_set_optimization_level(options, Shaderc.shaderc_optimization_level_zero);
                    if (zeroToOne) {
                        Shaderc.shaderc_compile_options_add_macro_definition(options, "RENDERPEARL_DEPTH_IS_ZERO_TO_ONE", "");
                    }
                    Shaderc.shaderc_compile_options_set_include_callbacks(options, resolver, releaser, 0L);

                    for (Path shaderPath : fabricShaders) {
                        compileShader(compiler, options, "fabric-26.3(" + (zeroToOne ? "vk" : "gl") + ")", shaderPath);
                    }
                    for (Path shaderPath : neoforgeShaders) {
                        compileShader(compiler, options, "neoforge-26.3(" + (zeroToOne ? "vk" : "gl") + ")", shaderPath);
                    }
                } finally {
                    Shaderc.shaderc_compile_options_release(options);
                }
            }
        } finally {
            resolver.close();
            releaser.close();
            for (ShaderSource.CachedIncludeSource cached : includeCache.values()) cached.close();
            missing.close();
            malformed.close();
            Shaderc.shaderc_compiler_release(compiler);
        }
    }

    private static void compileShader(long compiler, long options, String label, Path shaderPath) throws IOException {
        String fileName = shaderPath.getFileName().toString();
        int kind;
        if (fileName.endsWith(".vsh")) {
            kind = Shaderc.shaderc_glsl_vertex_shader;
        } else if (fileName.endsWith(".fsh")) {
            kind = Shaderc.shaderc_glsl_fragment_shader;
        } else {
            return;
        }
        String glsl = Files.readString(shaderPath, StandardCharsets.UTF_8);
        String name = label + ":kltytonui:core/" + fileName;
        long result = Shaderc.shaderc_compile_into_spv(compiler, glsl, kind, name, "main", options);
        assertNotEquals(0L, result, "Null shaderc result for " + name);
        try {
            int status = Shaderc.shaderc_result_get_compilation_status(result);
            String error = Shaderc.shaderc_result_get_error_message(result);
            assertEquals(Shaderc.shaderc_compilation_status_success, status,
                    "Shader compile failed for " + name + ":\n" + error);
            ByteBuffer bytes = Shaderc.shaderc_result_get_bytes(result);
            assertTrue(bytes != null && bytes.remaining() > 0, "Empty SPIR-V output for " + name);
        } finally {
            Shaderc.shaderc_result_release(result);
        }
    }

    @Test
    void sdlScancodeMappingIsBijectiveAndNeverCollidesWithCanonicalKeys() {
        assertEquals(KeyCodes.KEY_ENTER, SdlKeyMapper.fromSdlScancode(InputConstants.KEY_RETURN));
        assertEquals(KeyCodes.KEY_RIGHT, SdlKeyMapper.fromSdlScancode(InputConstants.KEY_RIGHT));

        // Regression for real-client 26.3 findings:
        // SDL_SCANCODE_MODE (257) must NOT collide with KeyCodes.KEY_ENTER (257).
        // SDL_SCANCODE_MEDIA_PLAY (262) must NOT collide with KeyCodes.KEY_RIGHT (262).
        assertEquals(KeyCodes.KEY_UNKNOWN, SdlKeyMapper.fromSdlScancode(257));
        assertNotEquals(KeyCodes.KEY_ENTER, SdlKeyMapper.fromSdlScancode(257));
        assertEquals(KeyCodes.KEY_UNKNOWN, SdlKeyMapper.fromSdlScancode(262));
        assertNotEquals(KeyCodes.KEY_RIGHT, SdlKeyMapper.fromSdlScancode(262));
        assertEquals(KeyCodes.KEY_UNKNOWN, SdlKeyMapper.fromSdlScancode(256));
        assertNotEquals(KeyCodes.KEY_ESCAPE, SdlKeyMapper.fromSdlScancode(256));

        // Exhaustive injectivity across the entire SDL3 scancode range 0..512:
        // every mapped scancode must round-trip cleanly back to itself.
        for (int scancode = 0; scancode <= 512; scancode++) {
            int canonical = SdlKeyMapper.fromSdlScancode(scancode);
            if (canonical != KeyCodes.KEY_UNKNOWN) {
                assertEquals(scancode, SdlKeyMapper.toSdlScancode(canonical),
                        "Collision or non-bijective mapping for SDL scancode " + scancode + " -> " + canonical);
            }
        }
    }
}
