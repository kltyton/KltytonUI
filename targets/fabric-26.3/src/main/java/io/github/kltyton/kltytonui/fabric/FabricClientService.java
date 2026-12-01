package io.github.kltyton.kltytonui.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.kltyton.kltytonui.client.Client;
import io.github.kltyton.kltytonui.layout.Position;
import io.github.kltyton.kltytonui.layout.Size;
import io.github.kltyton.kltytonui.screen.KltytonScreen;
import io.github.kltyton.kltytonui.spi.KuiClientService;
import io.github.kltyton.kltytonui.style.Text;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.net.URI;
import java.nio.file.Path;
import java.util.Map;
import java.util.HashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class FabricClientService implements KuiClientService {
    public static final FabricClientService INSTANCE = new FabricClientService();

    @Override
    public void executeOnClientThread(Runnable action) {
        Minecraft.getInstance().execute(action);
    }

    @Override
    public Map<String, String> readLocalStorage(Path file) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        Map<String, String> values = new HashMap<>();
        for (String key : tag.keySet()) values.put(key, tag.getString(key).orElse(""));
        return values;
    }

    @Override
    public void writeLocalStorage(Path file, Map<String, String> values) throws IOException {
        CompoundTag tag = new CompoundTag();
        values.forEach(tag::putString);
        NbtIo.writeCompressed(tag, file);
    }

    private FabricClientService() { }

    public Size getWindowSize() { return Client.getWindowSize(); }
    public Position getMousePosition() { return Client.getMousePosition(); }
    public Position getMousePositionDirectly() { return Client.getMousePositionDirectly(); }
    public double getWindowWidth() { return Minecraft.getInstance().getWindow().getWidth(); }
    public double getWindowHeight() { return Minecraft.getInstance().getWindow().getHeight(); }
    public int getScaledWidth() { return Minecraft.getInstance().getWindow().getGuiScaledWidth(); }
    public int getScaledHeight() { return Minecraft.getInstance().getWindow().getGuiScaledHeight(); }
    public int getDefaultFontWidth(String text, boolean bold, boolean oblique, double strokeWidth) { return Client.getDefaultFontWidth(text, bold, oblique, strokeWidth); }
    public void drawDefaultFont(PoseStack poseStack, Text text, String content, Position position) { Client.drawDefaultFont(poseStack, text, content, position); }
    public boolean isKeyPressed(String keyName) { return Client.isKeyPressed(keyName); }
    public boolean isMouseGrabbed() { return Minecraft.getInstance().mouseHandler.isMouseGrabbed(); }
    public Position getMousePositionForWorldInteraction() { return Client.getMousePositionForWorldInteraction(); }
    public void openScreen(String templatePath) { Minecraft.getInstance().gui.setScreen(new KltytonScreen(templatePath)); }
    public void closeScreen() { Minecraft.getInstance().gui.setScreen(null); }
    public Path getGameDirectory() { return FabricLoader.getInstance().getGameDir(); }
    public Path getConfigDirectory() { return FabricLoader.getInstance().getConfigDir(); }
    public boolean isProduction() { return !FabricLoader.getInstance().isDevelopmentEnvironment(); }
    public void addScanPackage(String basePackage) { FabricReflectionUtils.addScanPackage(basePackage); }
    public void addScanPackages(String... basePackages) { FabricReflectionUtils.addScanPackages(basePackages); }
    public void scanAnnotationClasses(Class<? extends Annotation> annotationClass, Predicate<Map<String, Object>> predicate, Consumer<Class<?>> consumer, Runnable onFinished) { FabricReflectionUtils.findAnnotationClasses(annotationClass, predicate, consumer, onFinished); }
    public void openUri(URI uri) {
        if (uri == null) return;
        try {
            if (!org.lwjgl.sdl.SDLMisc.SDL_OpenURL(uri.toString())
                    && java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(uri);
            }
        } catch (Throwable ignored) {
        }
    }
    public void openFile(File file) {
        if (file == null) return;
        try {
            if (!org.lwjgl.sdl.SDLMisc.SDL_OpenURL(file.toURI().toString())
                    && java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().open(file);
            }
        } catch (Throwable ignored) {
        }
    }
    public long getWindowHandle() { return Minecraft.getInstance().getWindow().handle(); }
    public Vec3 getCameraPosition() { return cameraState().pos; }
    public Vector3f getCameraLookVector() { return new Vector3f(0.0F, 0.0F, -1.0F).rotate(cameraState().orientation); }

    private static CameraRenderState cameraState() {
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        CameraRenderState state = new CameraRenderState();
        camera.extractRenderState(state, net.minecraft.client.DeltaTracker.ZERO);
        return state;
    }
}
