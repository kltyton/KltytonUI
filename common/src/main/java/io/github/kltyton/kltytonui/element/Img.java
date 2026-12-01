package io.github.kltyton.kltytonui.element;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.kltyton.kltytonui.task.AbstractAsyncHandler;
import io.github.kltyton.kltytonui.canvas.BrowserImage;
import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.init.Element;
import io.github.kltyton.kltytonui.event.Event;
import io.github.kltyton.kltytonui.layout.Size;
import io.github.kltyton.kltytonui.loader.Loader;
import io.github.kltyton.kltytonui.registry.annotation.ElementRegister;
import io.github.kltyton.kltytonui.render.Base;
import io.github.kltyton.kltytonui.render.Drawer;
import io.github.kltyton.kltytonui.render.ImageDrawer;
import io.github.kltyton.kltytonui.render.Rect;
import io.github.kltyton.kltytonui.resource.async.image.ImageAsyncHandler;
import io.github.kltyton.kltytonui.resource.async.image.ImageHandle;
import io.github.kltyton.kltytonui.style.Style;

import java.util.Locale;

@ElementRegister(Img.TAG_NAME)
public class Img extends Element {
    public static final String TAG_NAME = "IMG";
    private ResourceState resourceState = ResourceState.IDLE;
    private String observedResolvedSrc = "";

    public Img(Document document) {
        super(document, TAG_NAME);
    }

    /**
     * Maps HTML {@code width}/{@code height} presentational attributes onto {@code style}
     * below author stylesheets and inline declarations in the cascade (HTML §15.3.4).
     */
    public static void applyPresentationAttributes(Element element, Style style) {
        if (element == null || style == null) return;
        if (!(element instanceof Img) && !TAG_NAME.equalsIgnoreCase(element.tagName)) return;
        String widthCss = parseHtmlDimensionAttribute(element.getAttribute("width"));
        if (widthCss != null) style.update("width", widthCss);
        String heightCss = parseHtmlDimensionAttribute(element.getAttribute("height"));
        if (heightCss != null) style.update("height", heightCss);
    }

    /**
     * Returns the HTML {@code width / height} aspect-ratio presentational hint when both
     * attributes are positive non-percentage pixel values, or {@code null} otherwise.
     */
    public Double getHtmlAspectRatio() {
        Double width = parseHtmlPixelDimension(getAttribute("width"));
        Double height = parseHtmlPixelDimension(getAttribute("height"));
        if (width == null || height == null || !(width > 0.0d) || !(height > 0.0d)) return null;
        return width / height;
    }

    public int getWidth() {
        Size rendered = getRenderer() == null ? null : getRenderer().size.get();
        if (rendered != null && Double.isFinite(rendered.width())) {
            return Math.max(0, (int) Math.round(rendered.width()));
        }
        Double attr = parseHtmlPixelDimension(getAttribute("width"));
        if (attr != null) return Math.max(0, (int) Math.round(attr));
        return getNaturalWidth();
    }

    public void setWidth(int width) {
        setAttribute("width", Integer.toString(Math.max(0, width)));
    }

    public int getHeight() {
        Size rendered = getRenderer() == null ? null : getRenderer().size.get();
        if (rendered != null && Double.isFinite(rendered.height())) {
            return Math.max(0, (int) Math.round(rendered.height()));
        }
        Double attr = parseHtmlPixelDimension(getAttribute("height"));
        if (attr != null) return Math.max(0, (int) Math.round(attr));
        return getNaturalHeight();
    }

    public void setHeight(int height) {
        setAttribute("height", Integer.toString(Math.max(0, height)));
    }

    @Override
    public void setAttribute(String name, String value) {
        super.setAttribute(name, value);
        if ("width".equalsIgnoreCase(name) || "height".equalsIgnoreCase(name)) {
            onDimensionAttributeChanged();
        }
    }

    @Override
    public void removeAttribute(String name) {
        super.removeAttribute(name);
        if ("width".equalsIgnoreCase(name) || "height".equalsIgnoreCase(name)) {
            onDimensionAttributeChanged();
        }
    }

    private void onDimensionAttributeChanged() {
        invalidateStyle();
        if (document != null) {
            document.markDirty(this, Drawer.RELAYOUT | Drawer.REPAINT | Drawer.HITTEST);
        }
    }

    private static String parseHtmlDimensionAttribute(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) return null;
        boolean percent = trimmed.endsWith("%");
        String numeric = percent ? trimmed.substring(0, trimmed.length() - 1).trim()
                : trimmed.endsWith("px") ? trimmed.substring(0, trimmed.length() - 2).trim()
                : trimmed;
        if (numeric.isEmpty()) return null;
        try {
            double value = Double.parseDouble(numeric);
            if (!Double.isFinite(value) || value < 0.0d) return null;
            return formatDimension(value) + (percent ? "%" : "px");
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Double parseHtmlPixelDimension(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty() || trimmed.endsWith("%")) return null;
        String numeric = trimmed.endsWith("px") ? trimmed.substring(0, trimmed.length() - 2).trim() : trimmed;
        if (numeric.isEmpty()) return null;
        try {
            double value = Double.parseDouble(numeric);
            return Double.isFinite(value) && value >= 0.0d ? value : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String formatDimension(double value) {
        long rounded = Math.round(value);
        if (Math.abs(value - rounded) < 1.0e-9d) {
            return Long.toString(rounded);
        }
        return Double.toString(value);
    }

    public String getCurrentSrc() {
        String src = getAttribute("src");
        if (src == null || src.isBlank() || document == null) return "";
        return Loader.resolve(document.getPath(), src);
    }

    public int getNaturalWidth() {
        BrowserImage.SvgSource source = svgSource();
        if (source != null) return source.intrinsicWidth();
        ImageHandle handle = resolveCurrentHandle();
        if (handle == null || handle.state() != AbstractAsyncHandler.AsyncState.READY || handle.texture() == null) return 0;
        return handle.texture().getWidth();
    }

    public int getNaturalHeight() {
        BrowserImage.SvgSource source = svgSource();
        if (source != null) return source.intrinsicHeight();
        ImageHandle handle = resolveCurrentHandle();
        if (handle == null || handle.state() != AbstractAsyncHandler.AsyncState.READY || handle.texture() == null) return 0;
        return handle.texture().getHeight();
    }

    public boolean isComplete() {
        String currentSrc = getCurrentSrc();
        if (currentSrc.isBlank()) return true;
        if (BrowserImage.isSvgDataUri(currentSrc)) {
            return BrowserImage.svgSourceForDataUri(currentSrc) != null || resourceState == ResourceState.FAILED;
        }
        ImageHandle handle = resolveCurrentHandle();
        if (handle == null) return false;
        AbstractAsyncHandler.AsyncState handleState = handle.state();
        return handleState == AbstractAsyncHandler.AsyncState.READY || handleState == AbstractAsyncHandler.AsyncState.FAILED;
    }

    @Override
    public void tick() {
        super.tick();
        String src = getAttribute("src");
        if (src == null || src.isBlank()) {
            resetResourceObservation();
            return;
        }

        String resolvedSrc = Loader.resolve(document.getPath(), src);
        if (!resolvedSrc.equals(observedResolvedSrc)) {
            observedResolvedSrc = resolvedSrc;
            resourceState = ResourceState.IDLE;
        }

        if (BrowserImage.isSvgDataUri(resolvedSrc)) {
            updateInlineSvgResourceState(resolvedSrc);
            return;
        }
        updateResourceState(resolvedSrc, ImageAsyncHandler.INSTANCE.request(resolvedSrc, this, false));
    }

    @Override
    public void drawPhase(PoseStack poseStack, Base.RenderPhase phase) {
        Rect rectRenderer = Rect.of(this);
        switch (phase) {
            case SHADOW -> rectRenderer.drawShadow(poseStack);
            case BODY -> {
                rectRenderer.drawBody(poseStack);
                ImageDrawer.draw(poseStack, this, rectRenderer);
            }
            case BORDER -> rectRenderer.drawBorder(poseStack);
        }
    }

    private void updateResourceState(String resolvedSrc, ImageHandle handle) {
        if (resolvedSrc == null || resolvedSrc.isBlank() || handle == null) return;
        AbstractAsyncHandler.AsyncState handleState = handle.state();
        if (handleState == AbstractAsyncHandler.AsyncState.READY) {
            if (resourceState != ResourceState.LOADED) {
                resourceState = ResourceState.LOADED;
                dispatchResourceEvent("load");
            }
            return;
        }
        if (handleState == AbstractAsyncHandler.AsyncState.FAILED) {
            if (resourceState != ResourceState.FAILED) {
                resourceState = ResourceState.FAILED;
                dispatchResourceEvent("error");
            }
            return;
        }
        resourceState = ResourceState.LOADING;
    }

    private void updateInlineSvgResourceState(String resolvedSrc) {
        if (BrowserImage.svgSourceForDataUri(resolvedSrc) != null) {
            if (resourceState != ResourceState.LOADED) {
                resourceState = ResourceState.LOADED;
                dispatchResourceEvent("load");
            }
        } else if (resourceState != ResourceState.FAILED) {
            resourceState = ResourceState.FAILED;
            dispatchResourceEvent("error");
        }
    }

    private void dispatchResourceEvent(String type) {
        Event event = new Event(this, type, null, false);
        event.bubbles = false;
        Event.tiggerEvent(event);
    }

    public void testUpdateResourceState(String resolvedSrc, ImageHandle handle) {
        updateResourceState(resolvedSrc, handle);
    }

    public void testResetResourceObservation() {
        resetResourceObservation();
    }

    protected ImageHandle resolveCurrentHandle() {
        String currentSrc = getCurrentSrc();
        if (currentSrc.isBlank()) return null;
        if (BrowserImage.isSvgDataUri(currentSrc)) return null;
        return ImageAsyncHandler.INSTANCE.request(currentSrc, this, false);
    }

    private BrowserImage.SvgSource svgSource() {
        String currentSrc = getCurrentSrc();
        return BrowserImage.isSvgDataUri(currentSrc)
                ? BrowserImage.svgSourceForDataUri(currentSrc)
                : null;
    }

    private void resetResourceObservation() {
        observedResolvedSrc = "";
        resourceState = ResourceState.IDLE;
    }

    private enum ResourceState {
        IDLE,
        LOADING,
        LOADED,
        FAILED
    }
}
