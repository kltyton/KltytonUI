package io.github.kltyton.kltytonui.dom;

import io.github.kltyton.kltytonui.element.Svg;
import io.github.kltyton.kltytonui.layout.Box;
import io.github.kltyton.kltytonui.layout.Position;
import io.github.kltyton.kltytonui.layout.Size;
import io.github.kltyton.kltytonui.layout.Layout;
import io.github.kltyton.kltytonui.style.*;
import io.github.kltyton.kltytonui.render.Rect;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import io.github.kltyton.kltytonui.style.Style;
import io.github.kltyton.kltytonui.render.Drawer;
import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.init.Element;
import io.github.kltyton.kltytonui.init.Node;
import io.github.kltyton.kltytonui.style.Animation;
import io.github.kltyton.kltytonui.style.Background;
import io.github.kltyton.kltytonui.style.Filter;
import io.github.kltyton.kltytonui.style.Interaction;
import io.github.kltyton.kltytonui.style.Text;
import io.github.kltyton.kltytonui.style.Transform;
import io.github.kltyton.kltytonui.render.CssBlendMode;

public class RenderElement {
    private final Element element;
    private String rootFontMemoDeclaration;
    private double rootFontMemoWidth;
    private double rootFontMemoHeight;
    private Double rootFontMemoValue;
    private boolean rootFontMemoValid;

    public synchronized boolean hasRootFontMemo(String declaration, double width, double height) {
        return rootFontMemoValid && Objects.equals(rootFontMemoDeclaration, declaration)
                && rootFontMemoWidth == width && rootFontMemoHeight == height;
    }

    public synchronized Double getRootFontMemoValue() { return rootFontMemoValue; }

    public synchronized void setRootFontMemo(String declaration, double width, double height, Double value) {
        rootFontMemoDeclaration = declaration;
        rootFontMemoWidth = width;
        rootFontMemoHeight = height;
        rootFontMemoValue = value;
        rootFontMemoValid = true;
    }
    public Cache<Element[]> route = new Cache<>() {
        @Override
        public void expandClear() {
            clearCommittedLayout();
            element.children.forEach(e -> e.getRenderer().route.clear());
        }
    };
    public Cache<List<Transform>> transform = new Cache<>() {
        @Override
        public void expandClear() {
            clearCommittedWorldTransform();
            element.children.forEach(e -> e.getRenderer().transform.clear());
        }
    };
    public Cache<Float> opacity = new Cache<>() {
        @Override
        public void expandClear() {
            element.children.forEach(e -> e.getRenderer().opacity.clear());
        }
    };
    public Cache<Style> computedStyle = new Cache<>();
    public Cache<Text> naturalText = new Cache<>() {
        private long layoutDependency;
        private long textDependency;
        private long fontRevision;
        private double rootFontSize;

        @Override public Text get() {
            if (value != null && (layoutDependency != element.getRenderer().layoutDependency()
                    || textDependency != element.getRenderer().textDependency()
                    || fontRevision != io.github.kltyton.kltytonui.resource.Font.getMetricsRevision()
                    || rootFontSize != Size.getRootFontSize(element.document))) value = null;
            return value;
        }
        @Override public void set(Text value) {
            this.value = value;
            layoutDependency = element.getRenderer().layoutDependency();
            textDependency = element.getRenderer().textDependency();
            fontRevision = io.github.kltyton.kltytonui.resource.Font.getMetricsRevision();
            rootFontSize = Size.getRootFontSize(element.document);
        }
        @Override public void expandClear() {
            element.children.forEach(child -> child.getRenderer().naturalText.clear());
        }
    };
    public Cache<Text> text = new Cache<>() {
        @Override
        public void expandClear() {
            naturalText.clear();
            element.children.forEach(e -> e.getRenderer().text.clear());
        }
    };
    public Cache<Text.WrappedTextCache> wrappedText = new Cache<>() {
        @Override
        public void expandClear() {
            element.children.forEach(e -> e.getRenderer().wrappedText.clear());
        }
    };
    public Cache<Size> size = new Cache<>() {
        private long dependency = Long.MIN_VALUE;

        @Override
        public Size get() {
            if (value == null) return null;
            if (dependency != usedSizeDependency()) {
                value = null;
                // 本元素的已用尺寸作废，意味着它以"包含块"身份提供给子项的那个尺寸也变了。
                // 网格轨道、百分比、文本换行的子项位置都建立在它之上，而子项的 position
                // 缓存不带依赖戳（它只靠显式 clear），这里不主动清就会让子项停在旧轨道上
                // ——页面表现为个别卡片错位且不自愈。向上不传播：祖先的尺寸不由本元素决定。
                invalidateChildrenPositions(element);
                return null;
            }
            return value;
        }

        @Override
        public void set(Size value) {
            this.value = value;
            this.dependency = usedSizeDependency();
        }

        @Override
        public void expandClear() {
            clearCommittedLayout();
        }
    };
    public Cache<Box> box = new Cache<>() {
        @Override
        public void expandClear() {
            clearCommittedLayout();
        }
    };
    public Cache<Position> position = new Cache<>() {
        private long dependency;

        @Override
        public Position get() {
            if (value != null && dependency != usedSizeDependency()) {
                value = null;
                clearCommittedLayout();
            }
            return value;
        }

        @Override
        public void set(Position value) {
            this.value = value;
            dependency = usedSizeDependency();
        }

        @Override
        public void expandClear() {
            clearCommittedLayout();
            element.children.forEach(e -> e.getRenderer().position.clear());
        }
    };
    public Cache<Background> background = new Cache<>();
    public Cache<String> cursor = new Cache<>() {
        @Override
        public void expandClear() {
            element.children.forEach(e -> e.getRenderer().cursor.clear());
        }
    };
    public Cache<Filter.FilterState> filter = new Cache<>();
    public Cache<Filter.FilterState> backdropFilter = new Cache<>();
    public Cache<java.util.List<io.github.kltyton.kltytonui.style.MaskImage.ResolvedLayer>> maskLayers = new Cache<>();
    /**
     * Flex.of 的按元素缓存。不做主动失效：Flex.of 每次用五个关键字与当前
     * computed style 逐值校验，关键字相同则内容必然相同（Flex 构造后不可变）。
     */
    public io.github.kltyton.kltytonui.layout.Flex flexCache = null;
    public io.github.kltyton.kltytonui.layout.Grid gridCache = null;
    // resolveOwnExplicitContentHeight 的按 layoutDependency 验证的记忆：结果恒 >= 0
    // 或 null，NaN 表示"结果为 null"，memoDep 不等表示无记忆。高度解析沿祖先链
    // 递归，逐层装箱 Double（JFR 归因约 107MB）；记忆把整条链摊成每层一次。
    public double explicitHeightMemoValue = Double.NaN;
    public long explicitHeightMemoDep = Long.MIN_VALUE;
    private Rect committedRect = null;
    private boolean committedFixedPosition;
    private boolean committedOutOfFlow;
    private Matrix4f committedWorldTransform = null;
    private long styleVersion = 1L;
    private long textVersion = 1L;
    private long textContentVersion = 1L;
    private long layoutVersion = 1L;
    private long scrollVersion = 1L;
    private long transformVersion = 1L;
    private long committedRectDependency = Long.MIN_VALUE;
    private long committedTransformDependency = Long.MIN_VALUE;
    // 提交时刻的 scroll-free 依赖（不含任何 scrollVersion）。滚动平移快速路径用它判定
    // “committed 几何只有滚动分量过期”——成立则整体平移即可，否则退回完整重建。
    private long committedRectScrollFreeDependency = Long.MIN_VALUE;
    private long committedTransformScrollFreeDependency = Long.MIN_VALUE;

    public RenderElement(Element element) {
        this.element = element;
    }

    public Rect getCommittedRect() {
        return committedRect;
    }

    public Rect getCommittedRectIfValid() {
        return hasCommittedRect(rectDependency(element.document)) ? committedRect : null;
    }

    public Matrix4f getCommittedWorldTransform() {
        return committedWorldTransform;
    }

    public Matrix4f getCommittedWorldTransformIfValid() {
        return hasCommittedWorldTransform(transformDependency(element.document)) ? committedWorldTransform : null;
    }

    public boolean hasCommittedRect(long dependency) {
        return committedRect != null && committedRectDependency == dependency;
    }

    public boolean hasCommittedWorldTransform(long dependency) {
        return committedWorldTransform != null && committedTransformDependency == dependency;
    }

    public void commitRect(Rect rect, long dependency) {
        committedRect = rect;
        String position = element.getComputedStyle().position;
        committedFixedPosition = "fixed".equals(position);
        committedOutOfFlow = committedFixedPosition || "absolute".equals(position);
        committedRectDependency = dependency;
        committedRectScrollFreeDependency = rectDependencyExcludingScroll(element.document);
    }

    public boolean wasFixedAtLayoutCommit() {
        return committedFixedPosition;
    }

    public boolean wasOutOfFlowAtLayoutCommit() {
        return committedOutOfFlow;
    }

    public void commitWorldTransform(Matrix4f worldTransform, long dependency) {
        committedWorldTransform = worldTransform;
        committedTransformDependency = dependency;
        committedTransformScrollFreeDependency = transformDependencyExcludingScroll(element.document);
    }

    /**
     * committed rect 是否只差滚动分量没有同步：scroll-free 依赖未变，
     * 说明自提交以来只有 route 上的 scrollVersion 变了，整体平移即可恢复有效。
     */
    public boolean hasScrollStableCommittedRect() {
        return committedRect != null
                && committedRectScrollFreeDependency == rectDependencyExcludingScroll(element.document);
    }

    public boolean hasScrollStableCommittedWorldTransform() {
        return committedWorldTransform != null
                && committedTransformScrollFreeDependency == transformDependencyExcludingScroll(element.document);
    }

    public void invalidateLayoutVersion() {
        layoutVersion++;
    }

    public void invalidateLayoutAncestors() {
        for (Element current = element; current != null; current = current.parentElement) {
            RenderElement renderer = current.getRenderer();
            renderer.invalidateLayoutVersion();
            renderer.size.value = null;
            renderer.box.value = null;
            renderer.position.value = null;
            renderer.clearCommittedLayout();
            // Out-of-flow boxes cannot change their ancestors' intrinsic size.
            // Do not resolve styles while a DOM subtree is still being constructed.
            Style style = renderer.computedStyle.get();
            if (style != null && ("absolute".equals(style.position) || "fixed".equals(style.position))) break;
        }
    }

    /**
     * Version of all geometry inputs that can affect this element's used size.
     * Layout caches use this stamp instead of requiring every mutation path to
     * know which cache table must be cleared.
     */
    public long layoutDependency() {
        return usedSizeDependency();
    }

    /**
     * Version of this layout owner's text content and inherited text styling.
     * Text runs are stored inside normal/flex layout results, so their cache
     * dependency must be separate from geometry and hit-test dependencies.
     */
    public long textDependency() {
        long value = mix(17L, textContentVersion);
        for (Element routeElement : element.getRouteArray()) {
            value = mix(value, routeElement.getRenderer().textVersion);
        }
        return value;
    }

    private long usedSizeDependency() {
        long value = 17L;
        if (element.document != null) value = mix(value, element.document.getViewportVersion());
        Element[] route = element.getRouteArray();
        for (int i = 0; i < route.length; i++) {
            RenderElement renderer = route[i].getRenderer();
            value = mix(value, renderer.layoutVersion);
            if (i == 0) continue;
            Size ancestorSize = renderer.size.value;
            if (ancestorSize != null) {
                value = mix(value, Double.doubleToLongBits(ancestorSize.width()));
                value = mix(value, Double.doubleToLongBits(ancestorSize.height()));
            }
        }
        return value;
    }

    /** Clears one node; callers traversing a subtree must not recursively clear it again. */
    public void clearLocalLayoutCaches() {
        layoutVersion++;
        text.value = null;
        wrappedText.value = null;
        size.value = null;
        box.value = null;
        position.value = null;
        clearCommittedLayout();
    }

    public void invalidateLayoutSubtree() {
        ArrayDeque<Element> stack = new ArrayDeque<>();
        stack.push(element);
        while (!stack.isEmpty()) {
            Element current = stack.pop();
            RenderElement renderer = current.getRenderer();
            renderer.layoutVersion++;
            renderer.size.value = null;
            renderer.box.value = null;
            renderer.position.value = null;
            renderer.text.value = null;
            renderer.wrappedText.value = null;
            renderer.transform.value = null;
            renderer.clearCommittedLayout();
            for (Element child : current.getExistingLayoutChildren()) {
                stack.push(child);
            }
        }
    }

    public void invalidateStyleVersion() {
        styleVersion++;
    }

    public void invalidateTextVersion() {
        textVersion++;
    }

    public void invalidateTextContentVersion() {
        textContentVersion++;
    }

    public void invalidateScrollVersion() {
        scrollVersion++;
    }

    public long getScrollVersion() {
        return scrollVersion;
    }

    public void invalidateTransformVersion() {
        transformVersion++;
    }

    public long rectDependency(Document document) {
        return dependency(document, false, true, null);
    }

    public long transformDependency(Document document) {
        return dependency(document, true, true, null);
    }

    /** 与 {@link #rectDependency} 相同，但不混入 route 上任何 scrollVersion。 */
    public long rectDependencyExcludingScroll(Document document) {
        return dependency(document, false, false, null);
    }

    /** 与 {@link #transformDependency} 相同，但不混入 route 上任何 scrollVersion。 */
    public long transformDependencyExcludingScroll(Document document) {
        return dependency(document, true, false, null);
    }

    /**
     * 校验已提交矩形是否精确对应本帧滚动步进前的状态：若任一祖先存在尚未提交的滚动跳变
     * （例如直接改写 scrollTop/滚动条拖拽未先提交），依赖戳必然失配，迫使回退到完整重建。
     */
    public boolean hasCommittedRectMatchingScrollVersions(
            Document document,
            java.util.IdentityHashMap<Element, Long> expectedScrollVersions
    ) {
        return committedRect != null
                && committedRectDependency == dependency(document, false, true, expectedScrollVersions);
    }

    public boolean hasCommittedWorldTransformMatchingScrollVersions(
            Document document,
            java.util.IdentityHashMap<Element, Long> expectedScrollVersions
    ) {
        return committedWorldTransform != null
                && committedTransformDependency == dependency(document, true, true, expectedScrollVersions);
    }

    private long dependency(
            Document document,
            boolean includeTransform,
            boolean includeScroll,
            java.util.IdentityHashMap<Element, Long> scrollVersionOverrides
    ) {
        long value = 17L;
        if (document != null) {
            value = mix(value, document.getViewportVersion());
        }
        Element[] route = element.getRouteArray();
        for (int i = 0; i < route.length; i++) {
            RenderElement renderer = route[i].getRenderer();
            if (!includeTransform && route[i] == element) {
                value = mix(value, renderer.styleVersion);
            }
            value = mix(value, renderer.layoutVersion);
            if (includeScroll) {
                Long overrideVersion = scrollVersionOverrides == null ? null : scrollVersionOverrides.get(route[i]);
                value = mix(value, overrideVersion != null ? overrideVersion : renderer.scrollVersion);
            }
            if (includeTransform) {
                value = mix(value, renderer.transformVersion);
            }
            // 祖先的**已用尺寸**同样是本元素几何的输入：网格轨道、百分比、文本换行都
            // 取决于它。它变了却不一定会有人 bump layoutVersion（例如祖先在同一次布局里
            // 被重新分配了宽度），只混计数器就会让已提交的 rect 被误判为"仍然有效"，
            // 于是元素停在旧轨道上——页面表现为个别卡片错位且不自愈。
            // 这里与 usedSizeDependency()（布局缓存用的戳）保持一致的输入集合。
            if (i > 0) {
                Size ancestorSize = renderer.size.value;
                if (ancestorSize != null) {
                    value = mix(value, Double.doubleToLongBits(ancestorSize.width()));
                    value = mix(value, Double.doubleToLongBits(ancestorSize.height()));
                }
            }
        }
        return value;
    }

    private static long mix(long value, long version) {
        return (value * 0x9E3779B185EBCA87L) ^ version;
    }

    /** Invalidates layout while retaining the last presented box for input and transitions. */
    public void clearCommittedLayout() {
        committedWorldTransform = null;
        committedRectDependency = Long.MIN_VALUE;
        committedTransformDependency = Long.MIN_VALUE;
        committedRectScrollFreeDependency = Long.MIN_VALUE;
        committedTransformScrollFreeDependency = Long.MIN_VALUE;
    }

    public void clearCommittedWorldTransform() {
        committedWorldTransform = null;
        committedTransformDependency = Long.MIN_VALUE;
        committedTransformScrollFreeDependency = Long.MIN_VALUE;
    }

    /** Clears visual box parsing without invalidating the unchanged hit-test geometry. */
    public void clearVisualBoxCache() {
        box.value = null;
    }

    public void clearCommittedLayoutSubtree() {
        clearCommittedLayout();
        for (Element child : element.children) {
            child.getRenderer().clearCommittedLayoutSubtree();
        }
    }

    public void clearCommittedWorldTransformSubtree() {
        clearCommittedWorldTransform();
        for (Element child : element.children) {
            child.getRenderer().clearCommittedWorldTransformSubtree();
        }
    }

    public static class Cache<T> {
        T value = null;

        public T get() {
            return value;
        }

        public void set(T value) {
            this.value = value;
        }

        public void clear() {
            value = null;
            expandClear();
        }

        public void expandClear() {
        }
    }

    /** Clears assigned child positions when a parent's used size changes during measurement. */
    static void invalidateChildrenPositions(Element element) {
        if (element == null) return;
        List<Element> children = element.children;
        for (int i = 0; i < children.size(); i++) {
            Element child = children.get(i);
            if (child == null) continue;
            RenderElement childRenderer = child.getRenderer();
            childRenderer.position.clear();
            childRenderer.clearCommittedLayout();
        }
    }

    private static final Set<String> LAYOUT_PROPS = Set.of(
            "boxSizing",
            "margin", "marginTop", "marginBottom", "marginLeft", "marginRight",
            "flexDirection", "flexWrap", "alignContent", "justifyContent", "alignItems", "order",
            "gridTemplateColumns", "gridTemplateRows", "gridTemplateAreas",
            "gridAutoRows", "gridAutoColumns", "gridAutoFlow",
            "gridRowStart", "gridRowEnd", "gridColumnStart", "gridColumnEnd", "gridArea",
            "gap", "rowGap", "columnGap",
            "scrollbarWidth",
            "justifyItems",
            "gridRow", "gridColumn", "justifySelf", "alignSelf", "position", "display"
    );

    private static final Set<String> OUT_OF_FLOW_GEOMETRY_PROPS = Set.of(
            "width", "height", "top", "bottom", "left", "right"
    );

    private static final Set<String> PADDING_PROPS = Set.of(
            "padding", "paddingTop", "paddingBottom", "paddingLeft", "paddingRight"
    );

    // border 单独处理：ShorthandParser.applyBorderColor 会把 border-color 改写进
    // borderTop/Right/Bottom/Left 字符串，颜色/线型变化不影响几何，不该触发 RELAYOUT。
    private static final Set<String> BORDER_PROPS = Set.of(
            "border", "borderTop", "borderBottom", "borderLeft", "borderRight"
    );

    private static final Set<String> VISUAL_BOX_PROPS = Set.of(
            "color", "visibility", "opacity", "dynamicRangeLimit", "mixBlendMode", "isolation",
            "fill", "fillOpacity", "fillRule", "stroke", "strokeWidth", "strokeOpacity",
            "strokeLinecap", "strokeLinejoin", "shapeRendering", "imageRendering",
            "borderRadius",
            "boxShadow",
            "backgroundColor", "backgroundImage", "backgroundRepeat", "backgroundSize", "backgroundPosition",
            "borderImage", "borderImageSource", "borderImageSlice", "borderImageWidth", "borderImageOutset", "borderImageRepeat",
            "outline", "outlineWidth", "outlineStyle", "outlineColor", "outlineOffset",
            "scrollbarColor"
    );

    private static final Set<String> BACKGROUND_PROPS = Set.of(
            "backgroundColor", "backgroundImage", "backgroundRepeat", "backgroundSize", "backgroundPosition"
    );
    private static final Set<String> CURSOR_PROPS = Set.of("cursor");
    private static final Set<String> HIT_TEST_PROPS = Set.of("visibility", "pointerEvents", "backfaceVisibility");

    private static final Set<String> TRANSFORM_PROPS = Set.of(
            "transform", "transformOrigin", "transformStyle", "perspective", "perspectiveOrigin"
    );

    private static final Set<String> TEXT_LAYOUT_PROPS = Set.of(
            "fontSize", "lineHeight", "fontFamily", "fontWeight", "fontStyle", "textStroke",
            "direction", "letterSpacing", "textAlign", "verticalAlign", "textIndent", "whiteSpace", "wordBreak", "textOverflow",
            "lineClamp", "textTransform"
    );

    private static final Set<String> STRUCTURAL_PROPS = Set.of(
            "clipPath", "filter", "backdropFilter", "mixBlendMode", "isolation", "overflow", "overflowX", "overflowY", "maskImage"
    );

    private static final Set<String> MASK_PROPS = Set.of(
            "maskImage", "maskMode", "maskRepeat", "maskPosition", "maskSize",
            "maskClip", "maskOrigin", "maskComposite"
    );

    public static void observeStyle(Element element, Style origin, Style current) {
        observeStyleMask(element, origin, current);
    }

    /**
     * 与 {@link #observeStyle} 相同，但把算出来的脏位返回给调用方，并按既有语义
     * 把元素标脏。伪元素宿主需要知道"这次变化到不到影响布局"来决定要不要连带失效
     * 自己的布局子树，所以要把脏位拿出来看。
     */
    public static int observeStyleMask(Element element, Style origin, Style current) {
        return observeStyleMask(element, origin, current, false);
    }

    public static int observeStyleMask(Element element, Style origin, Style current,
                                       boolean deferOutOfFlowPseudoLayout) {
        int dirtyMask = 0;

        Predicate<Set<String>> check = set -> {
            for (String s : set) {
                String oVal = origin.get(s);
                String cVal = current.get(s);
                if (oVal == null && cVal == null) continue;
                if (oVal == null || !oVal.equals(cVal)) {
                    return true;
                }
            }
            return false;
        };

        RenderElement renderer = element.getRenderer();
        Svg.invalidatePaintIfChanged(element, origin, current);

        for (String prop : STRUCTURAL_PROPS) {
            String oVal = origin.get(prop);
            String cVal = current.get(prop);
            boolean had = oVal != null && !oVal.equals("none") && !oVal.isEmpty();
            boolean has = cVal != null && !cVal.equals("none") && !cVal.isEmpty();

            // overflow 只有从可见变为裁剪，或从裁剪变回可见时，才需要重建 MaskNode。
            if (prop.equals("overflow") || prop.equals("overflowX") || prop.equals("overflowY")) {
                had = origin.clipsOverflow();
                has = current.clipsOverflow();
            }

            if (had != has) {
                dirtyMask |= Drawer.REORDER; // 结构改变，需要重建绘制队列
                break;
            }
        }

        boolean originFilterEnabled = !Filter.isDisabled(origin.filter, origin.opacity);
        boolean currentFilterEnabled = !Filter.isDisabled(current.filter, current.opacity);
        if (originFilterEnabled != currentFilterEnabled) {
            // filter/opacity 离屏合成开关变化时，必须重建 Push/Pop 节点
            dirtyMask |= Drawer.REORDER;
        }

        boolean originBlend = CssBlendMode.parse(origin.mixBlendMode) != CssBlendMode.Mode.NORMAL;
        boolean currentBlend = CssBlendMode.parse(current.mixBlendMode) != CssBlendMode.Mode.NORMAL;
        if (originBlend != currentBlend) dirtyMask |= Drawer.REORDER;
        boolean originIsolation = origin.isolation != null && origin.isolation.equalsIgnoreCase("isolate");
        boolean currentIsolation = current.isolation != null && current.isolation.equalsIgnoreCase("isolate");
        if (originIsolation != currentIsolation) dirtyMask |= Drawer.REORDER;
        boolean originRange = DynamicRangeLimit.isActive(origin.dynamicRangeLimit);
        boolean currentRange = DynamicRangeLimit.isActive(current.dynamicRangeLimit);
        if (originRange != currentRange) dirtyMask |= Drawer.REORDER;
        if (!Objects.equals(origin.dynamicRangeLimit, current.dynamicRangeLimit)) dirtyMask |= Drawer.REPAINT;

        boolean transformChanged = check.test(TRANSFORM_PROPS);
        if (transformChanged) {
            renderer.transform.clear();
            renderer.invalidateTransformVersion();
            dirtyMask |= Drawer.REPAINT | Drawer.COMMIT_LAYOUT | Drawer.HITTEST;
            boolean transformStackingChanged = Transform.createsStackingContext(origin.transform)
                    != Transform.createsStackingContext(current.transform)
                    || Math.abs(Transform.getTranslateZ(origin.transform) - Transform.getTranslateZ(current.transform)) > 0.0001;
            boolean preserve3dChanged = !Objects.equals(origin.transformStyle, current.transformStyle)
                    && isPreserve3d(origin.transformStyle) != isPreserve3d(current.transformStyle);
            boolean perspectiveChanged = !Objects.equals(origin.perspective, current.perspective)
                    && hasPerspective(origin.perspective) != hasPerspective(current.perspective);
            if (transformStackingChanged || preserve3dChanged || perspectiveChanged) {
                dirtyMask |= Drawer.REORDER;
            }
        }

        if (!origin.opacity.equals(current.opacity)) {
            renderer.opacity.clear();
            renderer.filter.clear();
            dirtyMask |= Drawer.REPAINT;
        }

        if (!origin.filter.equals(current.filter)) {
            renderer.filter.clear();
            dirtyMask |= Drawer.REPAINT;
        }

        if (!origin.backdropFilter.equals(current.backdropFilter)) {
            renderer.backdropFilter.clear();
            dirtyMask |= Drawer.REPAINT;
        }

        if (check.test(MASK_PROPS)) {
            renderer.maskLayers.clear();
            dirtyMask |= Drawer.REPAINT;
        }

        boolean textChanged = check.test(Style.getTextProp());
        if (textChanged) {
            renderer.text.clear();
            renderer.wrappedText.clear();
            // A flow result may be cached by an ancestor while this element's
            // inherited color/font is changing. Bump the route dependency so
            // that the ancestor rebuilds its stored TextRunLayout objects.
            element.forEachRoute(routeElement -> routeElement.getRenderer().invalidateTextVersion());
            dirtyMask |= Drawer.REPAINT;

            if (check.test(TEXT_LAYOUT_PROPS)) {
                // 字体大小行高变化触发重排
                renderer.invalidateLayoutAncestors();
                renderer.box.clear();
                if ((origin.isInFlow() || current.isInFlow()) && element.parentElement != null) {
                    element.parentElement.getRenderer().size.clear();
                    element.parentElement.children.forEach(sibling -> sibling.getRenderer().position.clear());
                } else renderer.position.clear();

                dirtyMask |= Drawer.RELAYOUT;
            }
        }

        boolean paddingChanged = check.test(PADDING_PROPS);
        boolean borderChanged = check.test(BORDER_PROPS);
        boolean borderGeometryChanged = borderChanged && borderGeometryChanged(origin, current);
        boolean flowLayoutChanged = check.test(LAYOUT_PROPS);
        boolean geometryChanged = check.test(OUT_OF_FLOW_GEOMETRY_PROPS);
        boolean outOfFlow = isOutOfFlowStyle(element, origin) && isOutOfFlowStyle(element, current);
        boolean localGeometryChanged = outOfFlow
                && (geometryChanged || flowLayoutChanged || paddingChanged || borderGeometryChanged);
        boolean layoutChanged = flowLayoutChanged || geometryChanged;
        boolean localFlowChange = !outOfFlow && (paddingChanged || borderGeometryChanged || layoutChanged)
                && preservesNormalFlowContribution(element, origin, current);

        if ((paddingChanged || borderGeometryChanged) && !localFlowChange && !outOfFlow) {
            element.forEachRoute(e -> e.getRenderer().size.clear());
            element.forEachRoute(e -> e.getRenderer().box.clear());
            if (element.parentElement != null) {
                element.parentElement.getRenderer().size.clear();
                element.parentElement.children.forEach(sibling -> sibling.getRenderer().position.clear());
            } else renderer.position.clear();

            dirtyMask |= Drawer.RELAYOUT;
        }

        if (borderChanged && !borderGeometryChanged) {
            // 纯 border 颜色/线型变化：几何不变，只重解析 Box 视觉字段并重绘。
            // 避免 hover 切换 border-color 时整棵子树 full relayout。
            renderer.clearVisualBoxCache();
            renderer.invalidateStyleVersion();
            dirtyMask |= Drawer.REPAINT;
        }

        if (localGeometryChanged || localFlowChange) {
            if (localFlowChange) element.parentElement.getRenderer().invalidateTextContentVersion();
            renderer.size.clear();
            renderer.box.clear();
            renderer.position.clear();
            dirtyMask |= Drawer.COMMIT_LAYOUT | Drawer.REPAINT | Drawer.HITTEST;
        } else if (layoutChanged) {
            renderer.invalidateLayoutAncestors();
            element.forEachRoute(e -> e.getRenderer().size.clear());
            renderer.box.clear();
            if ((origin.isInFlow() || current.isInFlow()) && element.parentElement != null) {
                element.parentElement.getRenderer().size.clear();
                element.parentElement.children.forEach(sibling -> sibling.getRenderer().position.clear());
            } else renderer.position.clear();

            dirtyMask |= Drawer.RELAYOUT | Drawer.COMMIT_LAYOUT;
        }

        if (paddingChanged || borderGeometryChanged || layoutChanged) {
            renderer.invalidateLayoutSubtree();
        }

        if (!Objects.equals(origin.position, current.position) && element.parentElement != null) {
            element.parentElement.getRenderer().invalidateLayoutAncestors();
        }

        if (!origin.display.equals(current.display)) {
            dirtyMask |= Drawer.REORDER;
        }

        if (!origin.zIndex.equals(current.zIndex)) {
            dirtyMask |= Drawer.REORDER;
        }

        if (check.test(BACKGROUND_PROPS)) {
            renderer.background.clear();
            renderer.invalidateStyleVersion();
            dirtyMask |= Drawer.REPAINT;
        }

        if (!Objects.equals(origin.color, current.color)) {
            renderer.background.clear();
            renderer.maskLayers.clear();
            dirtyMask |= Drawer.REPAINT;
        }

        if (check.test(VISUAL_BOX_PROPS)) {
            renderer.clearVisualBoxCache();
            renderer.invalidateStyleVersion();
            dirtyMask |= Drawer.REPAINT;
        }

        if (check.test(CURSOR_PROPS)) {
            renderer.cursor.clear();
        }

        if (check.test(HIT_TEST_PROPS)) {
            dirtyMask |= Drawer.HITTEST;
        }
        if (!Objects.equals(origin.backfaceVisibility, current.backfaceVisibility)) {
            dirtyMask |= Drawer.REPAINT;
        }

        if (!origin.animation.equals(current.animation)) {
            Animation.stop(element);
            renderer.transform.clear();
            renderer.invalidateTransformVersion();
            renderer.filter.clear();
            dirtyMask |= Drawer.REPAINT;
        }

        if (!origin.zIndex.equals(current.zIndex)) {
            dirtyMask |= Drawer.REORDER;
        }

        int committedDirtyMask = deferOutOfFlowPseudoLayout
                ? dirtyMask & ~Drawer.RELAYOUT : dirtyMask;
        if (committedDirtyMask != 0 && element.document != null) {
            element.document.markDirty(element, committedDirtyMask);
        }
        return dirtyMask;
    }

    private static final Set<String> FLOW_CONTRIBUTION_PROPS = Set.of(
            "width", "minWidth", "maxWidth", "margin", "marginBottom", "marginLeft", "marginRight",
            "padding", "paddingTop", "paddingLeft", "paddingRight", "top", "bottom", "left", "right",
            "overflow", "overflowX", "overflowY", "aspectRatio"
    );

    private static boolean preservesNormalFlowContribution(Element element, Style origin, Style current) {
        Element parent = element.parentElement;
        Rect previous = element.getRenderer().getCommittedRect();
        if (parent == null || previous == null || parent.getRenderer().getCommittedRect() == null
                || parent.getRenderer().size.get() == null || parent.hasDirtyFlag(Drawer.RELAYOUT | Drawer.REORDER)
                || element.hasDirtyFlag(Drawer.RELAYOUT)
                || !"flex".equals(origin.display) || !"flex".equals(current.display)
                || !origin.isBorderBox() || !current.isBorderBox()
                || !Layout.isInFlow(origin) || !Layout.isInFlow(current)
                || origin.clipsOverflow() || current.clipsOverflow()) return false;
        if (!"block".equals(parent.getComputedStyle().display)) return false;
        for (String property : LAYOUT_PROPS) {
            if (!"marginTop".equals(property) && !Objects.equals(origin.get(property), current.get(property))) return false;
        }
        for (String property : TEXT_LAYOUT_PROPS) {
            if (!Objects.equals(origin.get(property), current.get(property))) return false;
        }
        for (String property : FLOW_CONTRIBUTION_PROPS) {
            if (!Objects.equals(origin.get(property), current.get(property))) return false;
        }
        if (borderGeometryChanged(origin, current)) return false;
        for (Element child : parent.getRenderChildren()) {
            Style childStyle = child.getComputedStyle();
            if (child != element && !"none".equals(childStyle.display) && Layout.isInFlow(childStyle)) return false;
        }
        if (!parent.innerText.isEmpty()) return false;
        for (Node child : parent.getRenderChildNodes()) {
            if (child instanceof TextNode text && !text.getTextContent().isEmpty()) return false;
        }
        Box before = Box.fromStyle(element, origin);
        Box after = Box.fromStyle(element, current);
        double beforeHeight = definiteBorderBoxHeight(origin, before);
        double afterHeight = definiteBorderBoxHeight(current, after);
        return equalExtent(beforeHeight, previous.getElementSize().height())
                && equalExtent(beforeHeight + before.getMarginVertical(), afterHeight + after.getMarginVertical())
                && equalExtent(beforeHeight - before.getBorderVertical() - before.getPaddingVertical(),
                        afterHeight - after.getBorderVertical() - after.getPaddingVertical())
                && equalExtent(before.getMarginHorizontal(), after.getMarginHorizontal())
                && equalExtent(before.getMarginBottom(), after.getMarginBottom())
                && equalExtent(before.getBorderHorizontal() + before.getPaddingHorizontal(),
                        after.getBorderHorizontal() + after.getPaddingHorizontal());
    }

    private static double definiteBorderBoxHeight(Style style, Box box) {
        if (style.height.contains("%") || style.minHeight.contains("%") || style.maxHeight.contains("%")) return Double.NaN;
        Double height = Size.tryResolveLength(style.height, 0);
        if (height == null) return Double.NaN;
        double edges = box.getBorderVertical() + box.getPaddingVertical();
        return Size.clampContentExtent(Math.max(0, height - edges), edges,
                style, false, 0, false, box.element) + edges;
    }

    private static boolean equalExtent(double first, double second) {
        return Double.isFinite(first) && Double.isFinite(second) && Math.abs(first - second) < 0.000001;
    }

    /** Compares border width and style independently of its paint color. */
    private static boolean borderGeometryChanged(Style origin, Style current) {
        for (String prop : BORDER_PROPS) {
            String oVal = origin.get(prop);
            String cVal = current.get(prop);
            if (oVal == null && cVal == null) continue;
            if (oVal != null && oVal.equals(cVal)) continue;
            Box.SideBorder oSide = Box.parseSideBorder(oVal);
            Box.SideBorder cSide = Box.parseSideBorder(cVal);
            if (oSide.size() != cSide.size() || !oSide.type().equals(cSide.type())) return true;
        }
        return false;
    }

    private static boolean isOutOfFlow(String position) {
        return "absolute".equalsIgnoreCase(position) || "fixed".equalsIgnoreCase(position);
    }

    private static boolean isOutOfFlowStyle(Element element, Style style) {
        if (!style.position.isBlank()) return isOutOfFlow(style.position);
        // Inline declaration snapshots omit positioning supplied by matched CSS.
        var declaration = element.cssCache.get("position");
        return declaration != null && isOutOfFlow(declaration.value());
    }

    private static boolean isPreserve3d(String value) {
        return value != null && "preserve-3d".equalsIgnoreCase(value.trim());
    }

    private static boolean hasPerspective(String value) {
        return value != null && !value.isBlank() && !"none".equalsIgnoreCase(value.trim());
    }
}
