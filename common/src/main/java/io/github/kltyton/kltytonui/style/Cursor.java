package io.github.kltyton.kltytonui.style;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.init.Element;
import io.github.kltyton.kltytonui.spi.KeyCodes;
import io.github.kltyton.kltytonui.spi.KuiServices;
import io.github.kltyton.kltytonui.spi.PlatformWindowBridge;
import io.github.kltyton.kltytonui.loader.Loader;
import io.github.kltyton.kltytonui.layout.Position;
import io.github.kltyton.kltytonui.render.Base;
import io.github.kltyton.kltytonui.render.DocumentLayerOrder;
import io.github.kltyton.kltytonui.render.ImageDrawer;
import io.github.kltyton.kltytonui.resource.Image;
import io.github.kltyton.kltytonui.resource.async.image.ImageAsyncHandler;
import io.github.kltyton.kltytonui.resource.async.image.ImageHandle;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import io.github.kltyton.kltytonui.task.AbstractAsyncHandler;
import io.github.kltyton.kltytonui.parser.CSS;

public class Cursor {
    private static CursorUrlSpec pseudoCursorSpec = null;

    public static void init() {
        PlatformWindowBridge.initCursors();
    }

    public static void applyCssCursor(String cssValue) {
        applyCssCursor(null, cssValue);
    }

    /**
     * 应用 CSS 光标。
     * <p>
     * 支持：
     * <ul>
     *   <li>标准关键字（default/pointer/text/...）</li>
     *   <li>cursor: url("...") [hotspotX hotspotY]</li>
     * </ul>
     * url 资源使用 ImageDrawer 渲染伪光标。
     */
    public static void applyCssCursor(String contextPath, String cssValue) {
        init();

        CursorUrlSpec urlSpec = parseUrlCursor(contextPath, cssValue);
        if (urlSpec != null) {
            ImageHandle handle = ImageAsyncHandler.INSTANCE.request(urlSpec.path());
            if (handle != null
                    && handle.state() == io.github.kltyton.kltytonui.task.AbstractAsyncHandler.AsyncState.READY
                    && handle.texture() != null) {
                enablePseudoCursor(urlSpec);
            } else {
                // 图片未就绪时回退默认箭头，避免暂时无光标。
                disablePseudoCursor();
                PlatformWindowBridge.setStandardCursor(KeyCodes.StandardCursor.ARROW);
            }
            return;
        }

        disablePseudoCursor();
        PlatformWindowBridge.setStandardCursor(mapCssToStandardCursor(cssValue));
    }

    public static void resetToDefault() {
        applyCssCursor("default");
    }

    public static void refreshFromDocuments() {
        refreshFromDocuments(KuiServices.client().getMousePositionDirectly());
    }

    public static void refreshFromDocuments(Position mousePosition) {
        if (mousePosition == null) {
            resetToDefault();
            return;
        }

        List<Document> documents = DocumentLayerOrder.frontToBack(Document.getAll());
        for (Document document : documents) {
            if (document.inWorld || document.isManuallyRendered()) continue;

            Element target = document.hitTest(document.screenToDocumentPosition(mousePosition));
            if (target == null || target == document.body) continue;

            applyCssCursor(document.getPath(), resolveCssCursor(target, document.screenToDocumentPosition(mousePosition)));
            return;
        }
        resetToDefault();
    }

    private static String resolveCssCursor(Element target, Position mousePosition) {
        if (target instanceof io.github.kltyton.kltytonui.element.TextArea textArea
                && textArea.isResizeHandleAt(mousePosition)) {
            return textArea.getResizeCursor();
        }
        String cached = target.getRenderer().cursor.get();
        if (cached != null) return cached;

        for (Element element = target; element != null; element = element.parentElement) {
            String value = element.getComputedStyle().cursor;
            if (value == null) continue;
            value = value.trim();
            if (!value.isEmpty() && !value.equalsIgnoreCase("unset") && !value.equalsIgnoreCase("auto")) {
                target.getRenderer().cursor.set(value);
                return value;
            }
        }
        // 无显式 cursor（auto）：浏览器对可选中文本默认显示 I 形文本光标；
        // 控件（按钮/下拉）UA 光标为箭头，即使文字可选中也不切 I 形。
        String fallback = isTextCursorTarget(target, mousePosition) ? "text" : "default";
        target.getRenderer().cursor.set(fallback);
        return fallback;
    }

    /** 悬停处是否应按文本光标（I 形）处理：输入控件，或命中点落在可选文本的行盒上。 */
    private static boolean isTextCursorTarget(Element target, Position mousePosition) {
        if (target == null || mousePosition == null) return false;
        if (target instanceof io.github.kltyton.kltytonui.element.AbstractText) return true;
        String tag = target.tagName == null ? "" : target.tagName.trim().toUpperCase(Locale.ROOT);
        // 浏览器对 button/select/option 的 UA 光标是箭头（即使文字可选中）
        if ("BUTTON".equals(tag) || "SELECT".equals(tag) || "OPTION".equals(tag)) return false;
        // 不再是“属于含文本容器就 I 形”，而是鼠标必须真正落在单元的可选文本行盒上，
        // 空区域/内边距/边框处退回箭头，与浏览器一致。
        Element unit = io.github.kltyton.kltytonui.behavior.SelectionUnits.resolveUnit(target);
        return unit != null
                && io.github.kltyton.kltytonui.behavior.TextSelection.isPositionOverSelectableText(unit, mousePosition.x, mousePosition.y);
    }

    /** Flushes and draws the pseudo cursor. Loaders call this from their GUI render pass. */
    public static void drawPseudoCursor(PoseStack poseStack) {
        if (poseStack == null || pseudoCursorSpec == null) return;

        ImageHandle handle = ImageAsyncHandler.INSTANCE.request(pseudoCursorSpec.path());
        if (handle == null || handle.state() != io.github.kltyton.kltytonui.task.AbstractAsyncHandler.AsyncState.READY) return;

        Image.ITexture texture = handle.texture();
        if (texture == null || texture.getKey() == null) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return;

        double guiScale = mc.getWindow().getGuiScale();
        if (guiScale <= 0) guiScale = 1.0;

        float width = (float) (texture.getWidth() / guiScale);
        float height = (float) (texture.getHeight() / guiScale);
        if (width <= 0 || height <= 0) return;

        int hotspotX = pseudoCursorSpec.hotspotX() >= 0 ? pseudoCursorSpec.hotspotX() : texture.getHotspotX();
        int hotspotY = pseudoCursorSpec.hotspotY() >= 0 ? pseudoCursorSpec.hotspotY() : texture.getHotspotY();
        float drawHotspotX = (float) (hotspotX / guiScale);
        float drawHotspotY = (float) (hotspotY / guiScale);

        Position mouse = KuiServices.client().getMousePositionDirectly();
        if (mouse == null) mouse = KuiServices.client().getMousePosition();
        float drawX = (float) mouse.x - drawHotspotX;
        float drawY = (float) mouse.y - drawHotspotY;

        Base.commitDraws();
        ImageDrawer.drawOverlay(poseStack, KuiServices.resources().locationOf(texture.getKey()), drawX, drawY, width, height, false);
        ImageDrawer.flushBatch();
    }

    private static void enablePseudoCursor(CursorUrlSpec spec) {
        pseudoCursorSpec = spec;
        setSystemCursorHidden(true);
    }

    private static void disablePseudoCursor() {
        pseudoCursorSpec = null;
        setSystemCursorHidden(false);
    }

    private static void setSystemCursorHidden(boolean hidden) {
        PlatformWindowBridge.setSystemCursorHidden(hidden);
    }

    private static KeyCodes.StandardCursor mapCssToStandardCursor(String v) {
        if (v == null) return KeyCodes.StandardCursor.ARROW;
        v = v.trim().toLowerCase(Locale.ROOT);

        return switch (v) {
            case "auto", "default" -> KeyCodes.StandardCursor.ARROW;
            case "pointer" -> KeyCodes.StandardCursor.POINTER;
            case "text" -> KeyCodes.StandardCursor.IBEAM;
            case "crosshair" -> KeyCodes.StandardCursor.CROSSHAIR;
            case "ew-resize" -> KeyCodes.StandardCursor.RESIZE_EW;
            case "ns-resize" -> KeyCodes.StandardCursor.RESIZE_NS;
            case "se-resize", "nwse-resize" -> KeyCodes.StandardCursor.RESIZE_NWSE;
            default -> KeyCodes.StandardCursor.ARROW;
        };
    }

    /**
     * 解析 cursor: url("...") [x y]
     */
    private static CursorUrlSpec parseUrlCursor(String contextPath, String cssValue) {
        if (cssValue == null) return null;
        String v = cssValue.trim();
        if (v.isEmpty()) return null;

        int start = v.toLowerCase(Locale.ROOT).indexOf("url(");
        if (start < 0) return null;
        int end = v.indexOf(')', start + 4);
        if (end < 0) return null;

        String raw = v.substring(start + 4, end).replace("\"", "").replace("'", "").trim();
        if (raw.isEmpty()) return null;
        String resolved = contextPath == null ? raw : Loader.resolve(contextPath, raw);

        int hotspotX = -1;
        int hotspotY = -1;
        String tail = v.substring(end + 1).trim();
        if (!tail.isEmpty()) {
            // 允许 "url(...) 6 0"，多余 token 忽略
            String[] parts = tail.split("\\s+");
            if (parts.length >= 2) {
                try {
                    hotspotX = Integer.parseInt(parts[0]);
                    hotspotY = Integer.parseInt(parts[1]);
                } catch (NumberFormatException ignored) {
                }
            }
        }

        return new CursorUrlSpec(resolved, hotspotX, hotspotY);
    }

    private record CursorUrlSpec(String path, int hotspotX, int hotspotY) {
    }
}
