package io.github.kltyton.kltytonui.layout;

import io.github.kltyton.kltytonui.style.*;

import io.github.kltyton.kltytonui.element.AbstractText;
import io.github.kltyton.kltytonui.element.Img;
import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.init.Element;
import io.github.kltyton.kltytonui.parser.CSS;
import io.github.kltyton.kltytonui.style.Style;
import io.github.kltyton.kltytonui.spi.KuiServices;
import io.github.kltyton.kltytonui.resource.Font;

import java.awt.*;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.List;
import io.github.kltyton.kltytonui.init.Node;
import io.github.kltyton.kltytonui.dom.TextNode;
import io.github.kltyton.kltytonui.style.Text;
import io.github.kltyton.kltytonui.viewport.KltytonViewport;

public record Size(double width, double height) {
    public static final double DEFAULT_LINE_HEIGHT = 16;
    public static final Size ZERO = new Size(0, 0);
    private static final ThreadLocal<Set<Element>> RESOLVING = ThreadLocal.withInitial(HashSet::new);
    private static final ThreadLocal<Integer> NATURAL_MEASURE_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Map<Element, Double>> NATURAL_CONTENT_WIDTHS = ThreadLocal.withInitial(
            java.util.IdentityHashMap::new
    );
    private static final ThreadLocal<Set<Element>> INTRINSIC_WIDTH_OWNERS =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
    private static final ThreadLocal<Element> ACTIVE_INTRINSIC_WIDTH_OWNER = new ThreadLocal<>();
    // 长度解析/求值的唯一实现来源已搬到 CssLength：本类只做委托，
    // 保证新类型与旧 API 行为等价（同一份代码路径）。
    private static volatile Size viewportOverride;
    private static volatile Double rootFontOverride;

    public Size add(Size size) {
        return new Size(width + size.width, height + size.height);
    }

    public static Size getWindowSize() {
        Size override = viewportOverride;
        if (override != null) return override;
        Document context = Document.getContextDocument();
        if (context != null && context.isActive()) {
            io.github.kltyton.kltytonui.viewport.KltytonViewport viewport = context.getViewport();
            return new Size(viewport.layoutWidth(), viewport.layoutHeight());
        }
        String widthOverride = System.getProperty("kui.test.viewport.width");
        String heightOverride = System.getProperty("kui.test.viewport.height");
        if (widthOverride != null || heightOverride != null) {
            Double parsedWidth = parseNumber(widthOverride);
            Double parsedHeight = parseNumber(heightOverride);
            double width = parsedWidth == null ? 1920 : parsedWidth;
            double height = parsedHeight == null ? 1080 : parsedHeight;
            return new Size(width, height);
        }
        try {
            return KuiServices.client().getWindowSize();
        } catch (NoClassDefFoundError | Exception ignored) {
            return new Size(1920, 1080);
        }
    }

    /**
     * Returns the deterministic viewport used when no Minecraft client window exists.
     * Unlike {@link #getWindowSize()}, this deliberately ignores the active document
     * context so one headless document cannot leak its viewport into another test.
     */
    public static Size getHeadlessWindowSize() {
        Size override = viewportOverride;
        if (override != null) return override;

        String widthOverride = System.getProperty("kui.test.viewport.width");
        String heightOverride = System.getProperty("kui.test.viewport.height");
        if (widthOverride != null || heightOverride != null) {
            Double parsedWidth = parseNumber(widthOverride);
            Double parsedHeight = parseNumber(heightOverride);
            return new Size(parsedWidth == null ? 1920 : parsedWidth,
                    parsedHeight == null ? 1080 : parsedHeight);
        }
        return new Size(1920, 1080);
    }

    public static double getWindowWidth() {
        Size override = viewportOverride;
        if (override != null) {
            return override.width;
        }
        Document context = Document.getContextDocument();
        if (context != null && context.isActive()) {
            return context.getViewport().layoutWidth();
        }
        String widthOverride = System.getProperty("kui.test.viewport.width");
        if (widthOverride != null) {
            Double parsedWidth = parseNumber(widthOverride);
            return parsedWidth == null ? 1920 : parsedWidth;
        }
        try {
            return KuiServices.client().getWindowSize().width();
        } catch (NoClassDefFoundError | Exception ignored) {
            return 1920;
        }
    }

    public static double getWindowHeight() {
        Size override = viewportOverride;
        if (override != null) {
            return override.height;
        }
        Document context = Document.getContextDocument();
        if (context != null && context.isActive()) {
            return context.getViewport().layoutHeight();
        }
        String heightOverride = System.getProperty("kui.test.viewport.height");
        if (heightOverride != null) {
            Double parsedHeight = parseNumber(heightOverride);
            return parsedHeight == null ? 1080 : parsedHeight;
        }
        try {
            return KuiServices.client().getWindowSize().height();
        } catch (NoClassDefFoundError | Exception ignored) {
            return 1080;
        }
    }

    public static void setViewportOverride(double width, double height) {
        viewportOverride = new Size(Math.max(0, width), Math.max(0, height));
    }

    public static void clearViewportOverride() {
        viewportOverride = null;
    }

    public static void setRootFontOverride(Double rootFontSize) {
        if (rootFontSize == null || rootFontSize <= 0) {
            rootFontOverride = null;
            return;
        }
        rootFontOverride = rootFontSize;
    }

    public static void clearRootFontOverride() {
        rootFontOverride = null;
    }

    public static int parse(String str) {
        if (str == null || str.isBlank()) return -1;
        Double number = parseNumber(str);
        if (number == null) return -1;
        return (int) Math.round(number);
    }

    public static Double parseNumber(String str) {
        return CssLength.parseNumber(str);
    }

    public static boolean isPercent(String value) {
        return CssLength.isPercent(value);
    }

    public static double resolveLength(String value, double percentBasis, double fallback) {
        return CssLength.parse(value).resolveOr(fallback, percentBasis);
    }

    public static double resolveLength(String value, double percentBasis, double fallback, Element element) {
        return CssLength.parse(value).resolveOr(fallback, percentBasis, element);
    }

    public static Double tryResolveLength(String value, double percentBasis) {
        return CssLength.parse(value).resolve(percentBasis);
    }

    public static Double tryResolveLength(String value, double percentBasis, double emBasis) {
        return CssLength.parse(value).resolve(percentBasis, emBasis);
    }

    public static Double tryResolveLength(String value, double percentBasis, Element element) {
        return CssLength.parse(value).resolve(percentBasis, element);
    }

    public static Double tryResolveLength(String value, double percentBasis, double emBasis, Element element) {
        return CssLength.parse(value).resolve(percentBasis, emBasis, element);
    }

    public static Size of(Element element) {
        Size cache = element.getRenderer().size.get();
        if (cache != null) return cache;

        boolean ownMeasureScope = !LayoutMeasureCache.isActive();
        if (ownMeasureScope) LayoutMeasureCache.begin();
        try {
            Set<Element> resolving = RESOLVING.get();
            boolean firstVisit = resolving.add(element);
            try {
                return computeSize(element, firstVisit);
            } finally {
                if (firstVisit) {
                    resolving.remove(element);
                    if (resolving.isEmpty()) RESOLVING.remove();
                }
            }
        } finally {
            if (ownMeasureScope) LayoutMeasureCache.end();
        }
    }

    public static Size natural(Element element) {
        Double contextWidth = getNaturalMeasurementWidthContext(element);
        return measureNatural(element, LayoutMeasureCache.SIZE_NATURAL,
                contextWidth == null ? Double.NaN : contextWidth);
    }

    public static Size naturalAtContentWidth(Element element, double contentWidth) {
        if (element == null) return ZERO;
        double constrainedWidth = Math.max(0, contentWidth);
        Map<Element, Double> constraints = NATURAL_CONTENT_WIDTHS.get();
        boolean hadPrevious = constraints.containsKey(element);
        Double previous = constraints.put(element, constrainedWidth);
        try {
            return measureNatural(element, LayoutMeasureCache.SIZE_NATURAL_CONSTRAINED, constrainedWidth);
        } finally {
            if (hadPrevious) constraints.put(element, previous);
            else constraints.remove(element);
            if (constraints.isEmpty()) NATURAL_CONTENT_WIDTHS.remove();
        }
    }

    private static final ThreadLocal<Integer> MIN_CONTENT_DEPTH = ThreadLocal.withInitial(() -> 0);

    public static boolean isMinContentMeasurementContext() {
        return MIN_CONTENT_DEPTH.get() > 0;
    }

    public static Size minContent(Element element) {
        int depth = MIN_CONTENT_DEPTH.get();
        MIN_CONTENT_DEPTH.set(depth + 1);
        try {
            return measureNatural(element, LayoutMeasureCache.SIZE_NATURAL, Double.NaN);
        } finally {
            if (depth == 0) MIN_CONTENT_DEPTH.remove();
            else MIN_CONTENT_DEPTH.set(depth);
        }
    }

    static Size unconstrainedNatural(Element element, boolean minimum) {
        Map<Element, Double> previous = NATURAL_CONTENT_WIDTHS.get();
        NATURAL_CONTENT_WIDTHS.remove();
        try {
            return minimum ? minContent(element) : natural(element);
        } finally {
            if (previous.isEmpty()) NATURAL_CONTENT_WIDTHS.remove();
            else NATURAL_CONTENT_WIDTHS.set(previous);
        }
    }

    private static Size measureNatural(Element element, int cacheMode, double availableWidth) {
        if (element == null) return ZERO;
        boolean ownMeasureScope = !LayoutMeasureCache.isActive();
        if (ownMeasureScope) LayoutMeasureCache.begin();
        try {
            int depth = NATURAL_MEASURE_DEPTH.get();
            NATURAL_MEASURE_DEPTH.set(depth + 1);
            Set<Element> intrinsicOwners = INTRINSIC_WIDTH_OWNERS.get();
            Style measuredStyle = element.getComputedStyle();
            boolean intrinsicOwner = (isIntrinsicWidthKeyword(measuredStyle.width)
                    || isAutoWidthPositionedContainer(element, measuredStyle)
                    && !(isInsetSet(measuredStyle.left) && isInsetSet(measuredStyle.right)))
                    && intrinsicOwners.add(element);
            Element previousIntrinsicOwner = ACTIVE_INTRINSIC_WIDTH_OWNER.get();
            if (intrinsicOwner) ACTIVE_INTRINSIC_WIDTH_OWNER.set(element);
            try {
                Size cached = LayoutMeasureCache.getSize(cacheMode, element, availableWidth, Double.NaN, true);
                if (cached != null) return cached;
                Set<Element> resolving = RESOLVING.get();
                boolean firstVisit = resolving.add(element);
                try {
                    boolean naturalCacheMiss = cacheMode == LayoutMeasureCache.SIZE_NATURAL
                            && Double.isNaN(availableWidth) && NATURAL_CONTENT_WIDTHS.get().isEmpty();
                    Size result = computeSize(element, false, naturalCacheMiss);
                    LayoutMeasureCache.putSize(cacheMode, element, availableWidth, Double.NaN, true, result);
                    return result;
                } finally {
                    if (firstVisit) {
                        resolving.remove(element);
                        if (resolving.isEmpty()) RESOLVING.remove();
                    }
                }
            } finally {
                if (intrinsicOwner) {
                    if (previousIntrinsicOwner == null) ACTIVE_INTRINSIC_WIDTH_OWNER.remove();
                    else ACTIVE_INTRINSIC_WIDTH_OWNER.set(previousIntrinsicOwner);
                }
                if (intrinsicOwner) intrinsicOwners.remove(element);
                if (intrinsicOwners.isEmpty()) INTRINSIC_WIDTH_OWNERS.remove();
                int next = NATURAL_MEASURE_DEPTH.get() - 1;
                if (next <= 0) NATURAL_MEASURE_DEPTH.remove();
                else NATURAL_MEASURE_DEPTH.set(next);
            }
        } finally {
            if (ownMeasureScope) LayoutMeasureCache.end();
        }
    }

    public static boolean isNaturalMeasurementContext() {
        return NATURAL_MEASURE_DEPTH.get() > 0;
    }

    public static boolean hasNaturalWidthConstraint(Element element) {
        if (element == null) return false;
        Map<Element, Double> constraints = NATURAL_CONTENT_WIDTHS.get();
        if (constraints.isEmpty()) return false;
        Element current = element;
        while (current != null) {
            if (constraints.containsKey(current)) return true;
            current = current.parentElement;
        }
        return false;
    }

    public static Double getNaturalContentWidthConstraint(Element element) {
        if (element == null) return null;
        return NATURAL_CONTENT_WIDTHS.get().get(element);
    }

    static Double getNaturalMeasurementWidthContext(Element element) {
        Map<Element, Double> constraints = NATURAL_CONTENT_WIDTHS.get();
        if (constraints.isEmpty()) return null;
        Element current = element;
        while (current != null) {
            Double width = constraints.get(current);
            if (width != null) return width;
            current = current.parentElement;
        }
        return null;
    }

    static Element getIntrinsicWidthOwnerContext() {
        return ACTIVE_INTRINSIC_WIDTH_OWNER.get();
    }

    public static boolean isResolving(Element element) {
        return element != null && RESOLVING.get().contains(element);
    }

    /** Resolves natural cross-axis constraints without reading the parent's auto content size. */
    static Double resolveNaturalCrossWidth(Element element) {
        Box box = Box.of(element);
        Size used = element.getRenderer().size.get();
        if (used != null) return Math.max(0, used.width() - box.getBorderHorizontal()
                - box.getPaddingHorizontal() - element.getVerticalScrollbarGutter());
        Style style = element.getComputedStyle();
        double horizontalBox = box.getBorderHorizontal() + box.getPaddingHorizontal();
        double verticalBox = box.getBorderVertical() + box.getPaddingVertical();
        boolean fixed = "fixed".equals(style.position);
        boolean positioned = fixed || "absolute".equals(style.position);
        Double positionedWidth = positioned ? getContainingBlockPaddingBoxWidth(element) : null;
        if (positioned && positionedWidth == null) positionedWidth = getExplicitContainingBlockPaddingBoxWidth(element);
        double parentWidth = fixed ? getWindowWidth()
                : positionedWidth != null ? positionedWidth : getScaleWidth(element);
        Element parent = element.parentElement;
        Element autoInlineAncestor = findAutoInlineWidthAncestor(element);
        boolean intrinsicPercentage = style.widthLength().isPercent()
                && getNaturalMeasurementWidthContext(element) == null
                && (parent != null && !hasDefiniteAutoResolvedWidthInternal(parent)
                || hasIntrinsicWidthOwnerAncestor(element)
                || autoInlineAncestor != null && (autoInlineAncestor.getRenderer().size.get() == null
                || isResolving(autoInlineAncestor)));
        Double declaredWidth = intrinsicPercentage ? null : style.widthLength().resolve(parentWidth, element);
        boolean widthAuto = declaredWidth == null;
        Double contentWidth = null;
        if (element instanceof io.github.kltyton.kltytonui.element.Canvas canvas) contentWidth = canvas.getIntrinsicSize().width();
        else if (element instanceof Img image) contentWidth = (double) image.getNaturalWidth();
        else if (element instanceof io.github.kltyton.kltytonui.element.Iframe iframe) contentWidth = iframe.getIntrinsicSize().width();
        else if (element instanceof io.github.kltyton.kltytonui.element.Select select) contentWidth = select.getIntrinsicSize().width();
        if (positioned && widthAuto && !hasIntrinsicSize(element)
                && isInsetSet(style.left) && isInsetSet(style.right)) {
            contentWidth = Math.max(0, parentWidth - resolveLength(style.left, parentWidth, 0)
                    - resolveLength(style.right, parentWidth, 0) - horizontalBox);
        }
        if (widthAuto && shouldFillAvailableBlockWidth(element, style) && !isIntrinsicWidthKeyword(style.width)
                && !shouldUseContentBasedAutoWidthInNaturalFlexMeasurement(element, false)
                && !shouldUseContentBasedAutoWidthForWrappedFlex(element)) {
            contentWidth = Math.max(0, parentWidth - box.getMarginHorizontal() - horizontalBox);
        }
        Double ownConstraint = NATURAL_CONTENT_WIDTHS.get().get(element);
        if (!widthAuto) {
            contentWidth = Math.max(0, style.isBorderBox() ? declaredWidth - horizontalBox : declaredWidth);
        } else if (ownConstraint != null) {
            contentWidth = Math.max(0, ownConstraint);
        }
        boolean parentFlex = parent != null && Layout.isInFlow(style)
                && Layout.isFlexDisplay(parent.getComputedStyle().display);
        if (parentFlex && Flex.of(parent).flexDirection.contains("column") && !Flex.flexWraps(Flex.of(parent))
                && Flex.shouldStretchCrossAxis(element, parent)) {
            Double parentCrossWidth = resolveNaturalCrossWidth(parent);
            if (parentCrossWidth != null) {
                contentWidth = Math.max(0, parentCrossWidth - box.getMarginHorizontal() - horizontalBox);
            }
        }
        Double ratio = parseAspectRatio(style.aspectRatio);
        if (ratio == null && element instanceof Img image) {
            if (image.getNaturalWidth() > 0 && image.getNaturalHeight() > 0) {
                ratio = (double) image.getNaturalWidth() / image.getNaturalHeight();
            } else {
                ratio = image.getHtmlAspectRatio();
            }
        }
        if (widthAuto && ratio != null && ratio > 0) {
            Double parentHeight = positioned ? getContainingBlockPaddingBoxHeight(element)
                    : getCachedContainingBlockContentHeight(element);
            if (parentHeight == null) parentHeight = positioned
                    ? getExplicitContainingBlockPaddingBoxHeight(element) : getExplicitContainingBlockHeight(element);
            if (fixed) parentHeight = getWindowHeight();
            double heightBasis = parentHeight == null ? 0 : parentHeight;
            Double declaredHeight = style.heightLength().resolve(heightBasis, element);
            Double contentHeight = declaredHeight == null || style.heightLength().isPercent() && parentHeight == null
                    ? null : Math.max(0, style.isBorderBox() ? declaredHeight - verticalBox : declaredHeight);
            if (parentFlex && Flex.of(parent).flexDirection.contains("row") && !Flex.flexWraps(Flex.of(parent))
                    && Flex.shouldStretchCrossAxis(element, parent) && parentHeight != null) {
                contentHeight = Math.max(0, parentHeight - parent.getHorizontalScrollbarGutter()
                        - box.getMarginVertical() - verticalBox);
            }
            if (contentHeight != null) {
                double constrainedHeight = clampContentExtent(contentHeight, verticalBox, style,
                        false, heightBasis, parentHeight != null, element);
                contentWidth = aspectWidthFromHeight(constrainedHeight, ratio, style.isBorderBox(), horizontalBox, verticalBox);
            } else if (declaredHeight != null && style.heightLength().isPercent() && parentHeight == null) {
                return null;
            }
        }
        if (contentWidth == null) return null;
        boolean allowPercent = getIntrinsicWidthOwnerContext() != element && !hasIntrinsicWidthOwnerAncestor(element)
                || ownConstraint != null;
        return Math.max(0, clampContentExtent(contentWidth, horizontalBox, style, true,
                parentWidth, allowPercent, element) - element.getVerticalScrollbarGutter());
    }

    private static Size computeSize(Element element, boolean allowFlexAdjustments) {
        return computeSize(element, allowFlexAdjustments, false);
    }

    private static Size computeSize(Element element, boolean allowFlexAdjustments, boolean naturalCacheMiss) {
        boolean intrinsicMeasurement = isNaturalMeasurementContext();
        Size cache = intrinsicMeasurement ? null : element.getRenderer().size.get();
        if (cache != null) return cache;
        if (intrinsicMeasurement && !allowFlexAdjustments && !naturalCacheMiss) {
            Size naturalCache = getNaturalMeasurementCache(element);
            if (naturalCache != null) return naturalCache;
        }

        Style style = element.getComputedStyle();

        if ("none".equals(style.display)) {
            return ZERO;
        }

        Size assignedSize = intrinsicMeasurement ? null : Layout.resolveAssignedSize(element);
        if (assignedSize != null) {
            element.getRenderer().size.set(assignedSize);
            return assignedSize;
        }

        boolean isText = element instanceof AbstractText
                || ((!element.innerText.isEmpty() || hasDirectTextNodeChildren(element)) && element.getRenderChildren().isEmpty());
        Size contentSize;
        if (element instanceof io.github.kltyton.kltytonui.element.Canvas canvas) {
            contentSize = canvas.getIntrinsicSize();
        } else if (element instanceof Img image) {
            contentSize = new Size(image.getNaturalWidth(), image.getNaturalHeight());
        } else if (element instanceof io.github.kltyton.kltytonui.element.Iframe iframe) {
            contentSize = iframe.getIntrinsicSize();
        } else if (element instanceof io.github.kltyton.kltytonui.element.Select select) {
            contentSize = select.getIntrinsicSize();
        } else {
            contentSize = isText ? getTextSize(element) : getContentSize(element);
        }
        if (isText && element instanceof AbstractText textControl
                && !textControl.isMultiline() && usesNormalLineHeight(element)) {
            Text text = Text.of(element);
            contentSize = new Size(contentSize.width(), Math.round(Text.calculateLineHeight(text.fontSize, "normal")));
        }
        Box box = Box.of(element);
        double horizontalBox = box.getBorderHorizontal() + box.getPaddingHorizontal();
        double verticalBox = box.getBorderVertical() + box.getPaddingVertical();

        boolean borderBox = style.isBorderBox();
        // CSS 2.1 §10.3.1/§10.6.1: width/height do not apply to non-replaced in-flow
        // inline boxes. The same exemption covers min/max-width/height ("do not apply
        // to non-replaced inline elements"), and aspect-ratio does not apply to inline
        // boxes either (CSS Sizing 4: "all elements except inline boxes and internal
        // ruby or table boxes"), so all six are neutralised to auto together.
        // Inline-blocks remain sized boxes and keep the normal sizing path.
        boolean unsizedInline = "inline".equalsIgnoreCase(style.display)
                && Layout.isInFlow(style)
                && !isReplacedInline(element)
                && element.parentElement != null
                && !Layout.isFlexDisplay(element.parentElement.getComputedStyle().display)
                && !Layout.isGridDisplay(element.parentElement.getComputedStyle().display);
        CssLength widthLength = unsizedInline || (intrinsicMeasurement && "table-cell".equals(style.display))
                ? CssLength.parse("auto") : style.widthLength();
        CssLength heightLength = unsizedInline ? CssLength.parse("auto") : style.heightLength();
        boolean fixedPositioned = "fixed".equals(style.position);
        boolean absolutePositioned = "absolute".equals(style.position) || fixedPositioned;
        double contentWidth = contentSize.width;
        double contentHeight = contentSize.height;
        Double cachedParentWidth = absolutePositioned ? getContainingBlockPaddingBoxWidth(element) : null;
        Double explicitParentWidth = absolutePositioned ? getExplicitContainingBlockPaddingBoxWidth(element) : null;
        Double cachedParentHeight = absolutePositioned
                ? getContainingBlockPaddingBoxHeight(element)
                : getCachedContainingBlockContentHeight(element);
        Double explicitParentHeight = absolutePositioned
                ? getExplicitContainingBlockPaddingBoxHeight(element)
                : getExplicitContainingBlockHeight(element);
        if (fixedPositioned) {
            cachedParentWidth = Double.valueOf(Math.max(0, getWindowWidth()));
            explicitParentWidth = cachedParentWidth;
            cachedParentHeight = Double.valueOf(Math.max(0, getWindowHeight()));
            explicitParentHeight = cachedParentHeight;
        }
        Double definiteParentWidth = cachedParentWidth != null ? cachedParentWidth : explicitParentWidth;
        double parentWidth = absolutePositioned && definiteParentWidth != null ? definiteParentWidth : getScaleWidth(element);
        Double definiteParentHeight = cachedParentHeight != null ? cachedParentHeight : explicitParentHeight;
        double parentHeight = definiteParentHeight != null ? definiteParentHeight : 0;
        Element autoInlineWidthAncestor = findAutoInlineWidthAncestor(element);
        boolean indefiniteAutoInlinePercentage = isPercent(style.width)
                && autoInlineWidthAncestor != null
                && (autoInlineWidthAncestor.getRenderer().size.get() == null
                || isResolving(autoInlineWidthAncestor));
        boolean percentWidthIndefinite = intrinsicMeasurement
                && widthLength.dependsOnPercentage()
                && getNaturalMeasurementWidthContext(element) == null
                && element.parentElement != null
                && (element.parentElement.getComputedStyle().isGridDisplay()
                || !hasDefiniteAutoResolvedWidthInternal(element.parentElement));
        boolean intrinsicPercentageContribution = widthLength.isPercent()
                && getNaturalMeasurementWidthContext(element) == null
                && (percentWidthIndefinite || indefiniteAutoInlinePercentage
                || intrinsicMeasurement && hasIntrinsicWidthOwnerAncestor(element));
        boolean unsetWidth = intrinsicPercentageContribution
                || widthLength.resolve(parentWidth, element) == null;
        boolean unsetHeight = heightLength.resolve(parentHeight, element) == null;
        boolean intrinsicWidthKeyword = "fit-content".equalsIgnoreCase(style.width)
                || "max-content".equalsIgnoreCase(style.width)
                || "min-content".equalsIgnoreCase(style.width);
        Size intrinsicKeywordSize = null;
        if (intrinsicWidthKeyword && !intrinsicMeasurement) {
            intrinsicKeywordSize = natural(element);
            contentWidth = Math.max(0, intrinsicKeywordSize.width() - horizontalBox);
            if (heightLength.resolve(parentHeight, element) == null) {
                contentHeight = Math.max(0, intrinsicKeywordSize.height() - verticalBox);
            }
        }
        boolean widthDefinite = !unsetWidth;
        boolean flexMainSizeAssigned = false;
        boolean flexCrossHeightStretched = false;
        Double naturalWidthConstraint = NATURAL_CONTENT_WIDTHS.get().get(element);
        boolean hasLeft = isInsetSet(style.left);
        boolean hasRight = isInsetSet(style.right);
        boolean hasTop = isInsetSet(style.top);
        boolean hasBottom = isInsetSet(style.bottom);
        boolean insetResolvedHeight = false;

        if (!intrinsicMeasurement && absolutePositioned && unsetWidth
                && !hasIntrinsicSize(element) && !(hasLeft && hasRight)) {
            // Percentage children contribute intrinsically before this containing block
            // gets its used width; resolving them against the viewport would expand a popup.
            Size preferred = natural(element);
            double left = hasLeft ? resolveLength(style.left, parentWidth, 0) : 0;
            double right = hasRight ? resolveLength(style.right, parentWidth, 0) : 0;
            double available = Math.max(0, parentWidth - left - right - box.getMarginHorizontal() - horizontalBox);
            contentWidth = Math.min(Math.max(0, preferred.width() - horizontalBox), available);
            if (unsetHeight) contentHeight = Math.max(0, preferred.height() - verticalBox);
        }

        if (absolutePositioned && unsetWidth && !hasIntrinsicSize(element) && hasLeft && hasRight) {
            double left = resolveLength(style.left, parentWidth, 0);
            double right = resolveLength(style.right, parentWidth, 0);
            contentWidth = Math.max(0, parentWidth - left - right - horizontalBox);
        }
        if (absolutePositioned && unsetWidth && !(hasLeft && hasRight)
                && isText && !(element instanceof AbstractText) && !intrinsicMeasurement) {
            Text text = Text.of(element);
            double available = parentWidth - horizontalBox - box.getMarginHorizontal();
            if (hasLeft) available -= resolveLength(style.left, parentWidth, 0);
            if (hasRight) available -= resolveLength(style.right, parentWidth, 0);
            double preferred = Text.wrap(text, 0).width();
            double minimum = preferred;
            if (Text.allowsSoftWrap(text.whiteSpace)) {
                minimum = 0;
                java.text.BreakIterator breaks = java.text.BreakIterator.getLineInstance(Locale.ROOT);
                breaks.setText(text.content);
                int start = breaks.first();
                for (int end = breaks.next(); end != java.text.BreakIterator.DONE; start = end, end = breaks.next()) {
                    minimum = Math.max(minimum, Text.measureLine(text, text.content.substring(start, end).stripTrailing()));
                }
            }
            contentWidth = Math.min(preferred, Math.max(minimum, available));
            if (unsetHeight) contentHeight = Text.wrap(text, contentWidth).height(text.lineHeight);
        }
        if (absolutePositioned && unsetHeight && !hasIntrinsicSize(element)
                && hasTop && hasBottom && definiteParentHeight != null) {
            double top = resolveLength(style.top, parentHeight, 0);
            double bottom = resolveLength(style.bottom, parentHeight, 0);
            contentHeight = Math.max(0, parentHeight - top - bottom - verticalBox);
            insetResolvedHeight = true;
        }

        if (unsetWidth && shouldFillAvailableBlockWidth(element, style)
                && !intrinsicWidthKeyword
                && !shouldUseContentBasedAutoWidthInNaturalFlexMeasurement(element, allowFlexAdjustments)
                && !shouldUseContentBasedAutoWidthForWrappedFlex(element)) {
            double availableOuterWidth = Math.max(0, parentWidth - box.getMarginHorizontal());
            contentWidth = Math.max(0, availableOuterWidth - horizontalBox);
            widthDefinite = true;
        }

        if (!unsetWidth) {
            double resolved = widthLength.resolveOr(contentWidth, parentWidth, element);
            contentWidth = borderBox ? Math.max(0, resolved - horizontalBox) : Math.max(0, resolved);
        } else {
            if (naturalWidthConstraint != null) {
                contentWidth = Math.max(0, naturalWidthConstraint);
                widthDefinite = true;
            }
        }
        if (!unsetHeight && (!heightLength.isPercent() || definiteParentHeight != null)) {
            double resolved = heightLength.resolveOr(contentHeight, parentHeight, element);
            double specifiedHeight = borderBox ? Math.max(0, resolved - verticalBox) : Math.max(0, resolved);
            contentHeight = "table-cell".equals(style.display)
                    ? Math.max(contentHeight, specifiedHeight) : specifiedHeight;
        }

        Double aspectRatio = parseAspectRatio(style.aspectRatio);
        if (aspectRatio == null && element instanceof Img image) {
            if (image.getNaturalWidth() > 0 && image.getNaturalHeight() > 0) {
                aspectRatio = (double) image.getNaturalWidth() / image.getNaturalHeight();
            } else {
                aspectRatio = image.getHtmlAspectRatio();
            }
        }
        if (aspectRatio != null && aspectRatio > 0) {
            if (widthDefinite && unsetHeight) {
                contentHeight = aspectHeightFromWidth(contentWidth, aspectRatio, borderBox, horizontalBox, verticalBox);
            } else if (unsetWidth && !unsetHeight) {
                contentWidth = aspectWidthFromHeight(contentHeight, aspectRatio, borderBox, horizontalBox, verticalBox);
            }
        }

        Double flexParentHeight = definiteParentHeight;
        Element flexParent = element.parentElement;
        if (flexParentHeight == null && unsetWidth && unsetHeight
                && flexParent != null && isResolving(flexParent)) {
            double intermediateBoxHeight = 0;
            Element currentParent = flexParent;
            while (currentParent != null) {
                Element outerParent = currentParent.parentElement;
                boolean currentParentRow = Layout.isFlexDisplay(currentParent.getComputedStyle().display)
                        && Flex.of(currentParent).flexDirection.contains("row");
                boolean outerParentRow = outerParent != null
                        && Layout.isFlexDisplay(outerParent.getComputedStyle().display)
                        && Flex.of(outerParent).flexDirection.contains("row");
                boolean shouldStretch = outerParent != null
                        && Flex.shouldStretchCrossAxis(currentParent, outerParent);
                if (outerParent == null
                        || !currentParentRow || !outerParentRow || !shouldStretch) {
                    break;
                }

                Box currentParentBox = Box.of(currentParent);
                intermediateBoxHeight += currentParentBox.getMarginVertical()
                        + currentParentBox.getBorderVertical()
                        + currentParentBox.getPaddingVertical();
                Box outerParentBox = Box.of(outerParent);
                Size outerUsedSize = outerParent.getRenderer().size.get();
                Double outerInnerHeight = outerUsedSize == null
                        ? null : outerParentBox.innerSize().height();
                if (outerInnerHeight == null) {
                    Style outerStyle = outerParent.getComputedStyle();
                    Double resolvedHeight = tryResolveLength(
                            outerStyle.height, getScaleHeight(outerParent));
                    if (resolvedHeight != null) {
                        double resolvedInnerHeight = resolvedHeight;
                        if (Box.BOX_SIZING_BORDER_BOX.equals(Box.normalizeBoxSizing(outerStyle.boxSizing))) {
                            resolvedInnerHeight -= outerParentBox.getBorderVertical()
                                    + outerParentBox.getPaddingVertical();
                        }
                        outerInnerHeight = Math.max(0, resolvedInnerHeight);
                    }
                }
                if (outerInnerHeight != null) {
                    flexParentHeight = Math.max(0, outerInnerHeight - intermediateBoxHeight);
                    break;
                }
                currentParent = outerParent;
            }
        }

        double unassignedContentWidth = contentWidth;
        Flex.ItemUsedSize flexItemSize = Flex.resolveItemUsedSize(element, box,
                contentWidth, contentHeight, unsetWidth, unsetHeight,
                horizontalBox, verticalBox, flexParentHeight, allowFlexAdjustments);
        contentWidth = flexItemSize.contentWidth();
        contentHeight = flexItemSize.contentHeight();
        boolean flexMainWidthChanged = Math.abs(contentWidth - unassignedContentWidth) > 0.0001d;
        Double flexGrow = parseNumber(style.flexGrow);
        if (intrinsicWidthKeyword && intrinsicKeywordSize != null
                && (flexGrow == null || flexGrow <= 0.0d)) {
            contentWidth = Math.min(contentWidth,
                    Math.max(0, intrinsicKeywordSize.width() - horizontalBox));
        }
        flexMainSizeAssigned = flexItemSize.mainSizeAssigned();
        flexCrossHeightStretched = flexItemSize.crossSizeStretched();

        if (!intrinsicMeasurement && !flexMainSizeAssigned && flexCrossHeightStretched && unsetWidth
                && Layout.isFlexDisplay(style.display)) {
            Flex ownFlex = Flex.of(element);
            if (ownFlex.flexDirection.contains("row") && ownFlex.flexWrap.is("nowrap")) {
                double provisionalContentWidth = contentWidth;
                element.getRenderer().size.set(new Size(
                        contentWidth + horizontalBox, contentHeight + verticalBox));
                try {
                    contentWidth = Flex.computeUsedSingleRowMainSize(element);
                } finally {
                    element.getRenderer().size.clear();
                }
                if (Math.abs(contentWidth - provisionalContentWidth) > 0.0001d
                        && element.parentElement != null) {
                    element.parentElement.getRenderer().invalidateLayoutVersion();
                }
            }
        }

        boolean parentAssignsColumnMainSize = element.parentElement != null
                && Layout.isInFlow(style)
                && Layout.isFlexDisplay(element.parentElement.getComputedStyle().display)
                && Flex.of(element.parentElement).flexDirection.contains("column");
        // An aspect-ratio item in a column flex container takes its width from the container's
        // cross axis, which makes the used height definite through the ratio.
        if (aspectRatio != null && aspectRatio > 0 && parentAssignsColumnMainSize
                && unsetHeight && !flexMainSizeAssigned) {
            contentHeight = aspectHeightFromWidth(contentWidth, aspectRatio, borderBox, horizontalBox, verticalBox);
        }
        if (unsetHeight && !insetResolvedHeight && !flexMainWidthChanged && !flexCrossHeightStretched
                && !parentAssignsColumnMainSize
                && (!intrinsicMeasurement || naturalWidthConstraint != null)
                && !(element instanceof AbstractText)
                && Layout.isFlexDisplay(style.display)) {
            Flex ownFlex = Flex.of(element);
            if (ownFlex.flexDirection.contains("row")) {
                contentHeight = Flex.computeRowCrossSizeAtMainSize(element, contentWidth);
            }
        }

        boolean allowWidthPercentResolution = !intrinsicMeasurement
                || getIntrinsicWidthOwnerContext() != element && !hasIntrinsicWidthOwnerAncestor(element)
                || naturalWidthConstraint != null;
        double constrainedContentWidth = unsizedInline ? Math.max(0, contentWidth) : clampContentExtent(contentWidth, horizontalBox,
                style, true, parentWidth, allowWidthPercentResolution, element);
        double constrainedContentHeight = unsizedInline ? Math.max(0, contentHeight)
                : clampContentExtent(contentHeight, verticalBox, style, false, parentHeight, definiteParentHeight != null, element);
        if (!unsizedInline && aspectRatio != null && aspectRatio > 0) {
            if (flexCrossHeightStretched && unsetWidth && unsetHeight) {
                constrainedContentWidth = aspectWidthFromHeight(
                        constrainedContentHeight, aspectRatio, borderBox, horizontalBox, verticalBox);
                constrainedContentWidth = clampContentExtent(constrainedContentWidth, horizontalBox,
                        style, true, parentWidth, allowWidthPercentResolution, element);
            } else if (widthDefinite && unsetHeight) {
                constrainedContentHeight = aspectHeightFromWidth(
                        constrainedContentWidth, aspectRatio, borderBox, horizontalBox, verticalBox);
                constrainedContentHeight = clampContentExtent(constrainedContentHeight, verticalBox, style, false, parentHeight, definiteParentHeight != null, element);
            } else if (unsetWidth && !unsetHeight) {
                constrainedContentWidth = aspectWidthFromHeight(
                        constrainedContentHeight, aspectRatio, borderBox, horizontalBox, verticalBox);
                constrainedContentWidth = clampContentExtent(constrainedContentWidth, horizontalBox,
                        style, true, parentWidth, allowWidthPercentResolution, element);
            }
        }
        contentWidth = constrainedContentWidth;
        contentHeight = constrainedContentHeight;
        if (unsetHeight && !insetResolvedHeight && !flexMainSizeAssigned && !flexCrossHeightStretched
                && !(aspectRatio != null && aspectRatio > 0 && (widthDefinite || parentAssignsColumnMainSize))
                && (!intrinsicMeasurement || naturalWidthConstraint != null)
                && !(element instanceof AbstractText)
                && Layout.isFlexDisplay(style.display)) {
            Flex ownFlex = Flex.of(element);
            if (ownFlex.flexDirection.contains("column")) {
                double columnMainHeight = Flex.computeColumnMainSizeAtCrossSize(element, contentWidth);
                contentHeight = unsizedInline ? Math.max(0, columnMainHeight)
                        : clampContentExtent(columnMainHeight, verticalBox, style, false,
                                parentHeight, definiteParentHeight != null, element);
            }
        }
        Size tableContent = Layout.constrainedContentSize(element, contentWidth);
        if (tableContent != null) {
            contentWidth = tableContent.width();
            contentHeight = Math.max(tableContent.height(), unsetHeight
                    ? clampContentExtent(tableContent.height(), verticalBox, style, false,
                            parentHeight, definiteParentHeight != null, element) : contentHeight);
        }
        if (absolutePositioned && unsetWidth && !(hasLeft && hasRight) && unsetHeight
                && !insetResolvedHeight && isText && !(element instanceof AbstractText) && !intrinsicMeasurement) {
            Text text = Text.of(element);
            contentHeight = clampContentExtent(Text.wrap(text, contentWidth).height(text.lineHeight), verticalBox,
                    style, false, parentHeight, definiteParentHeight != null, element);
        }

        double totalWidth = contentWidth + horizontalBox;
        double totalHeight = contentHeight + verticalBox;

        Size resultSize = new Size(totalWidth, totalHeight);
        if (!intrinsicMeasurement) {
            element.getRenderer().size.set(resultSize);
        }
        return resultSize;
    }


    private static double aspectHeightFromWidth(double contentWidth, double ratio, boolean borderBox,
                                                double horizontalBox, double verticalBox) {
        double ratioWidth = borderBox ? contentWidth + horizontalBox : contentWidth;
        double ratioHeight = ratioWidth / ratio;
        return Math.max(0, borderBox ? ratioHeight - verticalBox : ratioHeight);
    }

    private static double aspectWidthFromHeight(double contentHeight, double ratio, boolean borderBox,
                                                double horizontalBox, double verticalBox) {
        double ratioHeight = borderBox ? contentHeight + verticalBox : contentHeight;
        double ratioWidth = ratioHeight * ratio;
        return Math.max(0, borderBox ? ratioWidth - horizontalBox : ratioWidth);
    }

    public static double clampContentExtent(double contentExtent, double boxExtent,
                                              Style style, boolean horizontal, double percentBasis,
                                              boolean allowPercentResolution) {
        return clampContentExtent(contentExtent, boxExtent, style, horizontal, percentBasis, allowPercentResolution, null);
    }

    public static double clampContentExtent(double contentExtent, double boxExtent,
                                              Style style, boolean horizontal, double percentBasis,
                                              boolean allowPercentResolution, Element element) {
        double result = contentExtent;
        CssLength minValue = horizontal ? style.minWidthLength() : style.minHeightLength();
        CssLength maxValue = horizontal ? style.maxWidthLength() : style.maxHeightLength();
        String minText = horizontal ? style.minWidth : style.minHeight;
        String maxText = horizontal ? style.maxWidth : style.maxHeight;
        double constraintEdges = style.isBorderBox() ? boxExtent : 0;
        // CSS2.1 §10.4/§10.7：min/max 冲突时 min 胜出——先钳 max 再钳 min。
        Double maxTotal = allowPercentResolution || maxText == null || !maxText.contains("%") ? maxValue.resolve(percentBasis, element) : null;
        if (maxTotal != null) {
            result = Math.min(result, Math.max(0, maxTotal - constraintEdges));
        }
        Double minTotal = allowPercentResolution || minText == null || !minText.contains("%") ? minValue.resolve(percentBasis, element) : null;
        if (minTotal != null) {
            result = Math.max(result, Math.max(0, minTotal - constraintEdges));
        }
        return Math.max(0, result);
    }

    private static boolean isInsetSet(String value) {
        if (value == null || value.isBlank()) return false;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return !"unset".equals(normalized) && !"auto".equals(normalized);
    }

    public static Size getTextSize(Element element) {
        Text text = Text.of(element);
        return Text.measureSize(element, text);
    }

    private static boolean hasDirectTextNodeChildren(Element element) {
        if (element == null) return false;
        // 索引循环：该判定在自然测量路径逐帧高频调用，for-each 的迭代器分配
        // 在 JFR 里累计约 22MB。
        // 纯空白文本节点（white-space 折叠模式下会在行首/行尾被移除）不算文本内容，
        // 否则只含换行缩进的容器会被测成一行高。
        List<io.github.kltyton.kltytonui.init.Node> children = element.getRenderChildNodes();
        Boolean preLike = null;
        for (int i = 0; i < children.size(); i++) {
            if (!(children.get(i) instanceof io.github.kltyton.kltytonui.dom.TextNode textNode)) continue;
            String content = textNode.getTextContent();
            if (content.isEmpty()) continue;
            if (preLike == null) {
                String whiteSpace = Text.getWhiteSpace(element);
                preLike = "pre".equals(whiteSpace) || "pre-wrap".equals(whiteSpace) || "break-spaces".equals(whiteSpace);
            }
            if (preLike || !content.isBlank()) return true;
        }
        return false;
    }

    public static Size getContentSize(Element element) {
        return Layout.computeContentSize(element);
    }

    public static Size box(Element element) {
        return Box.of(element).size();
    }

    public static double getScaleWidth(Element element) {
        if (element == null) return getWindowWidth();

        Map<Element, Double> constraints = NATURAL_CONTENT_WIDTHS.get();
        Element[] route = element.getRouteArray();
        int startIndex = route.length - 1;
        double scaleWidth = getWindowWidth();
        if (!constraints.isEmpty()) {
            for (int i = 0; i < route.length; i++) {
                Double constrainedWidth = constraints.get(route[i]);
                if (constrainedWidth != null) {
                    scaleWidth = Math.max(0, constrainedWidth);
                    if (i <= 1) return scaleWidth;
                    startIndex = i - 1;
                    break;
                }
            }
        }
        if (startIndex == route.length - 1) {
            Set<Element> intrinsicOwners = INTRINSIC_WIDTH_OWNERS.get();
            for (Element current : route) {
                if (intrinsicOwners.contains(current)) {
                    // An unconstrained intrinsic-size owner has no definite containing
                    // width. Ignore any stale committed used width while collecting
                    // max-content contributions from its descendants.
                    return Math.max(0, getWindowWidth());
                }
            }
        }

        // The recursive implementation recalculated the entire ancestor chain
        // once for tryResolveLength() and again for resolveLength(). The route
        // is already cached by the renderer, so resolve ancestors once from
        // the root while retaining the nearest usable containing block.
        double nearestScaleWidth = scaleWidth;
        boolean underNaturalConstraint = isNaturalMeasurementContext() && startIndex < route.length - 1;
        for (int index = startIndex; index > 0; index--) {
            Element current = route[index];
            Size cachedSize = underNaturalConstraint ? null : current.getRenderer().size.get();
            boolean hasUsableSize = false;
            if (cachedSize != null) {
                scaleWidth = Box.of(current).innerSize().width();
                hasUsableSize = true;
            }

            if (!hasUsableSize) {
                Style currentStyle = current.getRawComputedStyle();
                double containingWidth = scaleWidth;
                Double resolved = currentStyle.widthLength().resolve(scaleWidth, current);
                if (resolved != null) {
                    double resolvedWidth = resolved;
                    if (currentStyle.isBorderBox()) {
                        Box currentBox = Box.of(current);
                        resolvedWidth -= currentBox.getBorderHorizontal() + currentBox.getPaddingHorizontal();
                    }
                    scaleWidth = Math.max(0, resolvedWidth);
                    hasUsableSize = true;
                } else {
                    // width:auto 且这一层还没有可用的已用尺寸：它是撑满上层的块，它的内容盒要在
                    // 上层内容盒基础上再让出它自己的 padding/border。否则更近的子级会按上层内容盒
                    // 排版——实测 .detail-cover 因此在部分 pass 按 383.33 而不是 351.33 算宽，
                    // 16:9 高度多出 18px，整张详情卡可见地偏高。
                    Box currentBox = Box.of(current);
                    scaleWidth = Math.max(0, scaleWidth
                            - currentBox.getBorderHorizontal() - currentBox.getPaddingHorizontal());
                    hasUsableSize = true;
                }
                scaleWidth = clampScaleWidth(current, currentStyle, scaleWidth, containingWidth);
            }

            if (hasUsableSize) nearestScaleWidth = scaleWidth;
        }
        return nearestScaleWidth;
    }

    /** Whether changing descendant text can affect this containing width. */
    public static boolean hasContentIndependentWidth(Element element) {
        for (Element current = element; current != null; current = current.parentElement) {
            Style style = current.getComputedStyle();
            Element parent = current.parentElement;
            Style parentStyle = parent == null ? null : parent.getComputedStyle();
            boolean columnCrossAllocation = false;
            if (parentStyle != null && Layout.isFlexDisplay(parentStyle.display)) {
                Flex flex = Flex.of(parent);
                columnCrossAllocation = flex.flexDirection.contains("column") && flex.flexWrap.is("nowrap")
                        && style.widthLength().resolve(1, current) != null;
                if (!columnCrossAllocation) return false;
            }
            if (!style.width.contains("%") && style.widthLength().resolve(0, current) != null) return true;
            if (isIntrinsicWidthKeyword(style.width) || !Layout.isInFlow(style)) return false;
            if (parent == null) return current.document != null && current == current.document.documentElement;
            if (Layout.isGridDisplay(parentStyle.display)) {
                if (!Grid.hasContentIndependentWidthAllocation(current)) return false;
            } else if (!columnCrossAllocation) {
                if (!"block".equals(parentStyle.display)
                        || !("block".equals(style.display) || "flex".equals(style.display) || "grid".equals(style.display))) return false;
            }
        }
        return false;
    }

    /**
     * CSS 2.1 §10.4：已用宽度受 min-/max-width 钳制。{@link #getScaleWidth} 在这里推导的是"祖先
     * 自身还没有可用的已用尺寸时"的包含块宽度；不钳制的话 {@code width:100%;max-width:1240px} 的
     * 祖先贡献的是未钳制的百分数（1458.43−40 = 1418.43，而不是 1200），于是同一次 pass 里量出来的
     * 子级宽了 218px，带 aspect-ratio 的内容（16:9 的 .detail-cover）跟着算高 ~70px，
     * `.container` 的已用高度因此在 821.05 与 750.22 之间摇摆。
     */
    private static double clampScaleWidth(Element element, Style style, double contentWidth, double containingWidth) {
        double result = contentWidth;
        Box box = Box.of(element);
        boolean borderBox = style.isBorderBox();
        double boxExtent = box.getBorderHorizontal() + box.getPaddingHorizontal();
        CssLength maxLength = style.maxWidthLength();
        Double maxValue = maxLength.numberValue();
        if (maxValue != null && (!maxLength.isPercent() || containingWidth > 0)) {
            double max = maxLength.resolveOr(maxValue, containingWidth, element);
            result = Math.min(result, Math.max(0, borderBox ? max - boxExtent : max));
        }
        CssLength minLength = style.minWidthLength();
        Double minValue = minLength.numberValue();
        if (minValue != null && (!minLength.isPercent() || containingWidth > 0)) {
            double min = minLength.resolveOr(minValue, containingWidth, element);
            result = Math.max(result, Math.max(0, borderBox ? min - boxExtent : min));
        }
        return Math.max(0, result);
    }

    private static Size getNaturalMeasurementCache(Element element) {
        Map<Element, Double> constraints = NATURAL_CONTENT_WIDTHS.get();
        Double availableWidth = getNaturalMeasurementWidthContext(element);
        int cacheMode = constraints.containsKey(element)
                ? LayoutMeasureCache.SIZE_NATURAL_CONSTRAINED
                : LayoutMeasureCache.SIZE_NATURAL;
        return LayoutMeasureCache.getSize(
                cacheMode,
                element,
                availableWidth == null ? Double.NaN : availableWidth,
                Double.NaN,
                true
        );
    }

    public static double getScaleHeight(Element element) {
        if (element == null) return getWindowHeight();

        // Resolve from the root towards the nearest ancestor so percentage
        // heights use the same containing-block chain without recursive calls.
        Element[] route = element.getRouteArray();
        double scaleHeight = getWindowHeight();
        double nearestScaleHeight = scaleHeight;
        for (int index = route.length - 1; index > 0; index--) {
            Element current = route[index];
            Size cachedSize = current.getRenderer().size.get();
            boolean hasUsableSize = false;
            if (cachedSize != null) {
                scaleHeight = Box.of(current).innerSize().height();
                hasUsableSize = true;
            }
            if (!hasUsableSize) {
                Style currentStyle = current.getRawComputedStyle();
                Double resolved = currentStyle.heightLength().resolve(scaleHeight, current);
                if (resolved != null) {
                    double resolvedHeight = resolved;
                    if (currentStyle.isBorderBox()) {
                        Box currentBox = Box.of(current);
                        resolvedHeight -= currentBox.getBorderVertical() + currentBox.getPaddingVertical();
                    }
                    scaleHeight = Math.max(0, resolvedHeight);
                    hasUsableSize = true;
                }
            }

            if (hasUsableSize) nearestScaleHeight = scaleHeight;
        }
        return nearestScaleHeight;
    }

    public static Double getExplicitContainingBlockHeight(Element element) {
        Element parent = element.parentElement;
        if (parent == null) return Math.max(0, getWindowHeight());

        Double parentOwnHeight = resolveOwnExplicitContentHeight(parent);
        if (parentOwnHeight == null) return null;
        return Math.max(0, parentOwnHeight);
    }

    private static boolean usesNormalLineHeight(Element element) {
        if (element == null) return true;
        for (Element current : element.getRouteArray()) {
            String lineHeight = current.getComputedStyle().lineHeight;
            if (lineHeight == null || lineHeight.isBlank() || "unset".equalsIgnoreCase(lineHeight)) continue;
            return "normal".equalsIgnoreCase(lineHeight);
        }
        return true;
    }

    /**
     * CSS2 §10.1：absolute 的百分比尺寸相对最近 positioned 祖先的 padding box。
     * 按轴参数化的核心：explicit 时用显式内容尺寸 + padding，否则用盒尺寸 - 边框。
     */
    private static Double containingBlockPaddingBoxExtent(Element element, boolean horizontal, boolean explicit) {
        Element cb = Position.findContainingBlock(element);
        if (cb == null) {
            Size viewport = Position.viewportContainingBlockSize(element);
            return Math.max(0, horizontal ? viewport.width() : viewport.height());
        }
        Box cbBox = Box.of(cb);
        Layout.ContainingArea gridArea = Layout.containingArea(element, cb);
        if (gridArea != null) return horizontal ? gridArea.width() : gridArea.height();
        if (explicit) {
            Double content = horizontal ? resolveOwnExplicitContentWidth(cb) : resolveOwnExplicitContentHeight(cb);
            if (content == null) return null;
            return Math.max(0, content + (horizontal ? cbBox.getPaddingHorizontal() : cbBox.getPaddingVertical()));
        }
        Size cbSize = cb.getRenderer().size.get();
        if (cbSize == null) {
            if (isResolving(cb)) return null;
            cbSize = Size.of(cb);
        }
        return Math.max(0, horizontal
                ? cbSize.width() - cbBox.getBorderHorizontal()
                : cbSize.height() - cbBox.getBorderVertical());
    }

    public static Double getContainingBlockPaddingBoxHeight(Element element) {
        return containingBlockPaddingBoxExtent(element, false, false);
    }

    private static Double getCachedContainingBlockContentHeight(Element element) {
        Element parent = element == null ? null : element.parentElement;
        if (parent == null) return Math.max(0, getWindowHeight());
        Size parentSize = parent.getRenderer().size.get();
        if (parentSize == null) return null;
        Box parentBox = Box.of(parent);
        return Math.max(0, parentSize.height() - parentBox.getBorderVertical() - parentBox.getPaddingVertical());
    }

    public static Double getContainingBlockPaddingBoxWidth(Element element) {
        return containingBlockPaddingBoxExtent(element, true, false);
    }

    /**
     * 样式/动画阶段使用的非强制变体：containing block 尺寸已缓存时直接返回，
     * 尚未布局过时返回 null，绝不触发 {@link #of} 的整树布局计算。
     */
    public static Double getCachedContainingBlockPaddingBoxHeight(Element element) {
        return cachedContainingBlockPaddingBoxExtent(element, false);
    }

    public static Double getCachedContainingBlockPaddingBoxWidth(Element element) {
        return cachedContainingBlockPaddingBoxExtent(element, true);
    }

    private static Double cachedContainingBlockPaddingBoxExtent(Element element, boolean horizontal) {
        Element cb = Position.findContainingBlock(element);
        if (cb == null) {
            Size viewport = Position.viewportContainingBlockSize(element);
            return Math.max(0, horizontal ? viewport.width() : viewport.height());
        }
        Size cbSize = cb.getRenderer().size.get();
        if (cbSize == null) return null;
        Box cbBox = Box.of(cb);
        return Math.max(0, horizontal
                ? cbSize.width() - cbBox.getBorderHorizontal()
                : cbSize.height() - cbBox.getBorderVertical());
    }

    private static Double getExplicitContainingBlockPaddingBoxWidth(Element element) {
        return containingBlockPaddingBoxExtent(element, true, true);
    }

    private static Double getExplicitContainingBlockPaddingBoxHeight(Element element) {
        return containingBlockPaddingBoxExtent(element, false, true);
    }

    private static Double resolveOwnExplicitContentHeight(Element element) {
        if (element == null) return null;
        io.github.kltyton.kltytonui.dom.RenderElement renderer = element.getRenderer();
        long memoDep = renderer.layoutDependency();
        if (renderer.explicitHeightMemoDep == memoDep) {
            double memo = renderer.explicitHeightMemoValue;
            return Double.isNaN(memo) ? null : memo;
        }
        Double result = resolveOwnExplicitContentHeightUncached(element);
        renderer.explicitHeightMemoDep = memoDep;
        renderer.explicitHeightMemoValue = result == null ? Double.NaN : result;
        return result;
    }

    private static Double resolveOwnExplicitContentHeightUncached(Element element) {
        Style style = element.getRawComputedStyle();

        Double containingBlockHeight = element.parentElement == null
                ? Double.valueOf(Math.max(0, getWindowHeight()))
                : getExplicitContainingBlockHeight(element);

        CssLength heightLength = style.heightLength();
        Double resolvedHeight = heightLength.resolve(containingBlockHeight == null ? 0 : containingBlockHeight, element);
        if (resolvedHeight != null) {
            if (!heightLength.isPercent() || containingBlockHeight != null) {
                double contentHeight = resolvedHeight;
                Box box = Box.of(element);
                if (style.isBorderBox()) {
                    contentHeight -= box.getBorderVertical() + box.getPaddingVertical();
                }
                double parentHeight = containingBlockHeight == null ? 0 : containingBlockHeight;
                return clampContentExtent(contentHeight, box.getBorderVertical() + box.getPaddingVertical(),
                        style, false, parentHeight, containingBlockHeight != null, element);
            }
        }

        Double aspectRatio = parseAspectRatio(style.aspectRatio);
        if (aspectRatio != null && aspectRatio > 0) {
            Double widthBasis = resolveOwnExplicitContentWidth(element);
            if (widthBasis != null) {
                return Math.max(0, widthBasis / aspectRatio);
            }
        }
        return null;
    }

    private static Double resolveOwnExplicitContentWidth(Element element) {
        if (element == null) return null;
        Style style = element.getRawComputedStyle();
        Double containingBlockWidth = element.parentElement == null ? getWindowWidth() : getScaleWidth(element);
        CssLength widthLength = style.widthLength();
        Double resolvedWidth = widthLength.resolve(containingBlockWidth == null ? 0 : containingBlockWidth, element);
        if (resolvedWidth != null) {
            if (!widthLength.isPercent() || containingBlockWidth != null) {
                Box box = Box.of(element);
                double horizontalBox = box.getBorderHorizontal() + box.getPaddingHorizontal();
                double parentWidth = element.parentElement == null ? getWindowWidth() : getScaleWidth(element);
                double contentWidth = style.isBorderBox() ? Math.max(0, resolvedWidth - horizontalBox) : resolvedWidth;
                return clampContentExtent(contentWidth, horizontalBox, style, true, parentWidth, true, element);
            }
        }
        return null;
    }

    /**
     * 有确定固有尺寸的替换元素——正是 {@link #computeSize} 里那几个自己提供 contentSize 的类。
     *
     * <p>CSS 2.1 §10.3.4 与 §10.3.8：这类元素的 {@code width/height:auto} 取固有尺寸，
     * 既不撑满包含块，也不被 left/right（或 inset）拉伸。浏览器里的 {@code <iframe>} 正是
     * 如此：不加宽度就是 300×150，写 {@code inset:0} 也不会被撑开。</p>
     */
    static boolean hasIntrinsicSize(Element element) {
        return element instanceof io.github.kltyton.kltytonui.element.Canvas
                || element instanceof io.github.kltyton.kltytonui.element.Iframe
                || element instanceof io.github.kltyton.kltytonui.element.Select;
    }

    private static boolean isReplacedInline(Element element) {
        if (element instanceof AbstractText || hasIntrinsicSize(element)) return true;
        return Layout.isReplacedElement(element);
    }

    /** Public form of {@link #shouldFillAvailableBlockWidth} for the flex layout. */
    public static boolean fillsAvailableBlockWidth(Element element) {
        return element != null && shouldFillAvailableBlockWidth(element, element.getComputedStyle());
    }

    /**
     * CSS 2.1 §10.3.7/§10.3.8：绝对/固定定位、且该轴两侧 inset 都是数值时，{@code auto} 尺寸由包含块
     * 解析出来，是**确定值**——{@code position:fixed; inset:0} 的宽度就是视口宽。
     *
     * <p>{@link #fillsAvailableBlockWidth} 回答的是"块级在流内撑满父级"，对这类元素返回 false；
     * 只拿它判断"容器是不是内容自适应"会把明明有剩余空间的容器当成收缩包裹，
     * {@code justify-content} 于是不生效（实测 {@code position:fixed;inset:0;display:flex;
     * justify-content:center} 里的子项贴在内容盒左边而不是居中）。</p>
     */
    public static boolean hasInsetResolvedSize(Element element, boolean horizontal) {
        if (element == null) return false;
        Style style = element.getComputedStyle();
        String position = style.position == null ? "static" : style.position.trim().toLowerCase(Locale.ROOT);
        if (!"absolute".equals(position) && !"fixed".equals(position)) return false;
        return isInsetSet(horizontal ? style.left : style.top)
                && isInsetSet(horizontal ? style.right : style.bottom);
    }

    private static boolean shouldFillAvailableBlockWidth(Element element, Style style) {
        if (element == null || style == null) return false;
        if (element.parentElement == null) return true;
        if (isNaturalMeasurementContext() && hasIntrinsicWidthOwnerAncestor(element)
                && !hasNaturalWidthConstraint(element)) return false;
        if (!Layout.isInFlow(style)) return false;
        // CSS 2.1 §10.3.4：块级替换元素的 width:auto 取固有宽度，不撑满包含块。
        // 浏览器里 <iframe style="display:block"> 不加宽度就是 300px 宽，这里对齐它。
        if (hasIntrinsicSize(element)) return false;
        String position = style.position == null ? "static" : style.position.trim().toLowerCase(Locale.ROOT);
        if ("absolute".equals(position) || "fixed".equals(position)) {
            return false;
        }
        Element parent = element.parentElement;
        if (parent != null) {
            Style parentStyle = parent.getRawComputedStyle();
            if (parentStyle.isFlexDisplay()) return false;
            if (isAutoWidthPositionedContainer(parent, parentStyle)) {
                // An auto-width positioned container is first measured from the
                // intrinsic contributions of its children. During that pass the
                // children must remain content-sized. Once the container has a
                // used width, normal block children resolve width:auto against it.
                return parent.getRenderer().size.get() != null && !isResolving(parent);
            }
        }
        String display = style.display == null ? "" : style.display.trim().toLowerCase(Locale.ROOT);
        if (Table.isStructure(display) || "table-cell".equals(display)) return false;
        if ("inline".equals(display)
                || "inline-block".equals(display)
                || "inline-flex".equals(display)
                || "inline-grid".equals(display)) {
            return false;
        }
        return !Layout.isFlexDisplay(element.parentElement.getComputedStyle().display);
    }

    private static boolean isAutoWidthPositionedContainer(Element element, Style style) {
        if (element == null || style == null) return false;
        String position = style.position == null ? "static" : style.position.trim().toLowerCase(Locale.ROOT);
        if (!"absolute".equals(position) && !"fixed".equals(position)) return false;
        return style.widthLength().resolve(getScaleWidth(element), element) == null;
    }

    public static boolean hasDefiniteAutoResolvedWidth(Element element) {
        return hasDefiniteAutoResolvedWidthInternal(element);
    }

    /**
     * 行向 flex 容器是否已经能把主轴尺寸分给子项。
     *
     * <p>{@link #hasDefiniteAutoResolvedWidth} 只覆盖"显式宽度 / 块级撑满 / 列向拉伸"三种情况，
     * 行向 flex 里 {@code width:auto} 的容器不在其中——它的宽度由外层 flex 行分配，同样是确定的。
     * 少了这一条，这种容器里 {@code flex:1 1 auto} 的子项永远拿不到分配值，停在内容宽：
     * rewind_screen 的 .tree-head 宽 232，里面的 .tree-title 却是 0 宽。</p>
     */
    public static boolean hasDefiniteMainSizeForFlexItems(Element parent) {
        if (parent == null) return false;
        if (hasDefiniteAutoResolvedWidthInternal(parent)) return true;
        if (isNaturalMeasurementContext()) return false;
        Size used = parent.getRenderer().size.get();
        return used != null;
    }

    private static boolean shouldUseContentBasedAutoWidthInNaturalFlexMeasurement(Element element, boolean allowFlexAdjustments) {
        if (element == null || allowFlexAdjustments || !isNaturalMeasurementContext()) return false;
        Element current = element;
        while (current != null) {
            Element parent = current.parentElement;
            if (parent == null) {
                return false;
            }
            if (Layout.isFlexDisplay(parent.getComputedStyle().display) && Flex.of(parent).flexDirection.contains("row")) {
                return true;
            }
            current = parent;
        }
        return false;
    }

    private static boolean hasIntrinsicWidthOwnerAncestor(Element element) {
        Set<Element> owners = INTRINSIC_WIDTH_OWNERS.get();
        for (Element current = element == null ? null : element.parentElement;
             current != null;
             current = current.parentElement) {
            if (owners.contains(current)) return true;
            String width = current.getComputedStyle().width;
            if (!isPercent(width) && tryResolveLength(width, 0) != null) return false;
        }
        return false;
    }

    private static Element findAutoInlineWidthAncestor(Element element) {
        for (Element current = element == null ? null : element.parentElement;
             current != null;
             current = current.parentElement) {
            Style style = current.getComputedStyle();
            String display = style.display == null ? "" : style.display.trim().toLowerCase(Locale.ROOT);
            if ("inline".equals(display) || "inline-block".equals(display)
                    || "inline-flex".equals(display) || "inline-grid".equals(display)) {
                return tryResolveLength(style.width, getWindowWidth()) == null ? current : null;
            }
            if (!"contents".equals(display)) return null;
        }
        return null;
    }

    static boolean isIntrinsicWidthKeyword(String value) {
        if (value == null) return false;
        return "fit-content".equalsIgnoreCase(value)
                || "max-content".equalsIgnoreCase(value)
                || "min-content".equalsIgnoreCase(value);
    }

    private static boolean shouldUseContentBasedAutoWidthForWrappedFlex(Element element) {
        if (element == null) return false;
        Style style = element.getComputedStyle();
        return "inline-flex".equalsIgnoreCase(style.display) && Flex.of(element).flexDirection.contains("row")
                && Flex.flexWraps(Flex.of(element))
                && !style.widthLength().hasNumber();
    }

    private static boolean hasDefiniteAutoResolvedWidthInternal(Element element) {
        if (element == null) return false;
        if (resolveOwnExplicitContentWidth(element) != null) return true;
        if (element.parentElement == null) return true;

        Element parent = element.parentElement;
        if (!Layout.isFlexDisplay(parent.getComputedStyle().display)
                && shouldFillAvailableBlockWidth(element, element.getComputedStyle())) {
            return true;
        }

        if (Layout.isFlexDisplay(parent.getComputedStyle().display)) {
            Flex parentFlex = Flex.of(parent);
            if (parentFlex.flexDirection.contains("column") && Flex.shouldStretchCrossAxis(element, parent)) {
                return true;
            }
        }

        return false;
    }

    public static double lerp(double current, double target) {
        return current + (target - current) * 0.2;
    }

    public static double getRootFontSize() {
        return getRootFontSize(Document.getContextDocument());
    }

    public static double getRootFontSize(Document preferredDocument) {
        if (preferredDocument != null) {
            Double parsed = resolveDocumentRootFontSize(preferredDocument);
            if (parsed != null && parsed > 0) {
                return parsed;
            }
            return Text.DEFAULT_FONT_SIZE;
        }
        Double override = rootFontOverride;
        if (override != null && override > 0) {
            return override;
        }
        for (Document document : Document.getAll()) {
            if (document == null || !document.isActive()) continue;
            Double parsed = resolveDocumentRootFontSize(document);
            if (parsed != null && parsed > 0) {
                return parsed;
            }
        }
        return 16d;
    }

    private static Double resolveDocumentRootFontSize(Document document) {
        if (document == null || document.documentElement == null) return null;
        double defaultFontSize = Text.DEFAULT_FONT_SIZE;
        document.documentElement.getComputedStyle();
        String fontSize = document.documentElement.getInlineStylePropertyValue("font-size");
        if (fontSize == null || fontSize.isBlank() || fontSize.equals("unset")) {
            CSS.Declaration declared = document.documentElement.cssCache.get("font-size");
            fontSize = declared == null ? null : declared.value();
        }
        if (fontSize == null || fontSize.equals("unset")) {
            CSS.Declaration declared = document.documentElement.cssCache.get("fontSize");
            fontSize = declared == null ? null : declared.value();
        }
        var memo = document.documentElement.getRenderer();
        double width = getWindowWidth();
        double height = getWindowHeight();
        if (memo.hasRootFontMemo(fontSize, width, height)) return memo.getRootFontMemoValue();
        Double resolved = tryResolveLength(fontSize, defaultFontSize, defaultFontSize);
        memo.setRootFontMemo(fontSize, width, height, resolved);
        return resolved;
    }

    static Double parseAspectRatio(String raw) {
        return CssLength.parseAspectRatio(raw);
    }

    private static final Canvas METRICS_CANVAS = new Canvas();

    public static double measureText(Element element, String text) {
        if (text == null || text.isEmpty()) return 0;
        Text base = Text.of(element);
        Text measuring = new Text();
        measuring.fontSize = base.fontSize;
        measuring.fontWeight = base.fontWeight;
        measuring.oblique = base.oblique;
        measuring.strokeWidth = base.strokeWidth;
        measuring.strokeColor = base.strokeColor;
        measuring.color = base.color;
        measuring.fontFamily = base.usesDefaultFont() ? "unset" : base.fontFamily;
        measuring.lineHeight = base.lineHeight;
        measuring.direction = base.direction;
        measuring.textAlign = base.textAlign;
        measuring.verticalAlign = base.verticalAlign;
        measuring.whiteSpace = base.whiteSpace;
        measuring.wordBreak = base.wordBreak;
        measuring.hyphenBreak = base.hyphenBreak;
        measuring.textIndent = 0;
        measuring.letterSpacing = base.letterSpacing;
        measuring.content = text;
        return Text.measureText(measuring);
    }
}
