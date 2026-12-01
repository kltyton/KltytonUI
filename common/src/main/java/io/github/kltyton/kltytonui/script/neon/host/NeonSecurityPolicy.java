package io.github.kltyton.kltytonui.script.neon.host;

import io.github.kltyton.kltytonui.script.host.HideFromScript;

import java.lang.reflect.Member;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Strict default-deny host interop security policy for NeonJS page scripts (U15).
 *
 * <p>Uses an explicit allowlist of safe KUI browser-surface types and safe JDK value,
 * math, time, and collection types. Any class not explicitly allowlisted (including
 * third-party libraries, Minecraft/loader internals, I/O, networking, reflection,
 * processes, and sandbox-management internals) is denied by default.</p>
 */
public final class NeonSecurityPolicy {
    private static final String UNRESTRICTED_PROP = "kltytonui.script.unrestricted";
    private static final String ALLOWED_PACKAGES_PROP = "kltytonui.script.allowedPackages";

    /**
     * Packages that scripts must NEVER access even when extra allow-list entries are configured,
     * preventing scripts from disabling the sandbox or reaching privileged engine/loader bridges.
     */
    private static final String[] ALWAYS_BLOCKED_PREFIXES = {
            "dev.mooner.neonjs.",
            "io.github.kltyton.kltytonui.script.",
            "io.github.kltyton.kltytonui.spi.",
            "io.github.kltyton.kltytonui.loader.",
            "io.github.kltyton.kltytonui.webview.",
            "io.github.kltyton.kltytonui.dev.",
            "io.github.kltyton.kltytonui.network.",
            "io.github.kltyton.kltytonui.container."
    };

    private static final Set<String> ALLOWED_EXACT_CLASSES = Set.of(
            // KUI page facade & safe pure-data utilities
            "io.github.kltyton.kltytonui.KltytonUI",
            "io.github.kltyton.kltytonui.util.BrowserLocation",
            "io.github.kltyton.kltytonui.util.DataUri",
            "io.github.kltyton.kltytonui.util.HtmlSerializer",
            "io.github.kltyton.kltytonui.util.LocalStorage",
            "io.github.kltyton.kltytonui.util.MathUtil",
            "io.github.kltyton.kltytonui.util.SimpleJsonParser",
            "io.github.kltyton.kltytonui.util.Storage",
            "io.github.kltyton.kltytonui.util.TextMetrics",
            // Safe java.lang value, string, math, and exception types
            "java.lang.Object",
            "java.lang.Void",
            "java.lang.Record",
            "java.lang.Boolean",
            "java.lang.Byte",
            "java.lang.Short",
            "java.lang.Integer",
            "java.lang.Long",
            "java.lang.Float",
            "java.lang.Double",
            "java.lang.Character",
            "java.lang.Number",
            "java.lang.String",
            "java.lang.StringBuilder",
            "java.lang.StringBuffer",
            "java.lang.CharSequence",
            "java.lang.Comparable",
            "java.lang.Iterable",
            "java.lang.Enum",
            "java.lang.Math",
            "java.lang.StrictMath",
            "java.lang.Throwable",
            "java.lang.Exception",
            "java.lang.RuntimeException",
            "java.lang.IllegalArgumentException",
            "java.lang.IllegalStateException",
            "java.lang.NullPointerException",
            "java.lang.IndexOutOfBoundsException",
            "java.lang.UnsupportedOperationException",
            "java.lang.ArithmeticException",
            "java.lang.NumberFormatException",
            // Safe java.math types
            "java.math.BigDecimal",
            "java.math.BigInteger",
            "java.math.MathContext",
            "java.math.RoundingMode",
            // Safe java.util value & collection types (no ServiceLoader/Properties/Scanner/Timer/prefs/zip)
            "java.util.Collection",
            "java.util.Collections",
            "java.util.Arrays",
            "java.util.List",
            "java.util.ArrayList",
            "java.util.LinkedList",
            "java.util.Map",
            "java.util.Map$Entry",
            "java.util.HashMap",
            "java.util.LinkedHashMap",
            "java.util.TreeMap",
            "java.util.Set",
            "java.util.HashSet",
            "java.util.LinkedHashSet",
            "java.util.TreeSet",
            "java.util.EnumSet",
            "java.util.EnumMap",
            "java.util.ArrayDeque",
            "java.util.Deque",
            "java.util.Queue",
            "java.util.Iterator",
            "java.util.ListIterator",
            "java.util.Spliterator",
            "java.util.AbstractCollection",
            "java.util.AbstractList",
            "java.util.AbstractSequentialList",
            "java.util.AbstractMap",
            "java.util.AbstractSet",
            "java.util.Optional",
            "java.util.OptionalInt",
            "java.util.OptionalLong",
            "java.util.OptionalDouble",
            "java.util.UUID",
            "java.util.Locale",
            "java.util.Objects",
            "java.util.Comparator",
            "java.util.Date",
            "java.util.Base64",
            "java.util.Base64$Encoder",
            "java.util.Base64$Decoder",
            "java.util.BitSet",
            "java.util.Random",
            "java.util.StringTokenizer",
            "java.util.concurrent.ConcurrentHashMap",
            "java.util.concurrent.CopyOnWriteArrayList",
            "java.util.concurrent.CopyOnWriteArraySet",
            // Safe java.time types
            "java.time.Instant",
            "java.time.LocalDate",
            "java.time.LocalTime",
            "java.time.LocalDateTime",
            "java.time.ZonedDateTime",
            "java.time.OffsetDateTime",
            "java.time.Duration",
            "java.time.Period",
            "java.time.ZoneId",
            "java.time.ZoneOffset",
            "java.time.DayOfWeek",
            "java.time.Month",
            "java.time.Year",
            "java.time.YearMonth",
            "java.time.format.DateTimeFormatter"
    );

    private static final String[] ALLOWED_PREFIXES = {
            // Safe KUI browser/DOM/rendering surface packages
            "io.github.kltyton.kltytonui.init.",
            "io.github.kltyton.kltytonui.element.",
            "io.github.kltyton.kltytonui.dom.",
            "io.github.kltyton.kltytonui.event.",
            "io.github.kltyton.kltytonui.style.",
            "io.github.kltyton.kltytonui.canvas.",
            "io.github.kltyton.kltytonui.behavior.",
            "io.github.kltyton.kltytonui.layout.",
            "io.github.kltyton.kltytonui.form.",
            "io.github.kltyton.kltytonui.media.",
            "io.github.kltyton.kltytonui.viewport.",
            "io.github.kltyton.kltytonui.world.",
            "io.github.kltyton.kltytonui.api.",
            "io.github.kltyton.kltytonui.webapi.",
            // Safe JDK functional, stream, regex, and standard collection inner classes
            "java.util.function.",
            "java.util.stream.",
            "java.util.regex.",
            "java.util.ImmutableCollections$",
            "java.util.Collections$",
            "java.util.Arrays$",
            "java.util.AbstractList$",
            "java.util.AbstractMap$",
            "java.util.ArrayList$",
            "java.util.HashMap$",
            "java.util.LinkedHashMap$",
            "java.util.TreeMap$",
            "java.util.concurrent.ConcurrentHashMap$",
            "java.util.concurrent.CopyOnWriteArrayList$"
    };

    private static final Set<String> BLOCKED_OBJECT_OR_CLASS_MEMBERS = Set.of(
            "getClass",
            "getClassLoader",
            "forName",
            "getDeclaredField",
            "getDeclaredFields",
            "getField",
            "getFields",
            "getDeclaredMethod",
            "getDeclaredMethods",
            "getMethod",
            "getMethods",
            "getDeclaredConstructor",
            "getDeclaredConstructors",
            "getConstructor",
            "getConstructors",
            "newInstance",
            "getModule"
    );

    private static final CopyOnWriteArraySet<String> EXTRA_ALLOWED_PREFIXES = new CopyOnWriteArraySet<>();
    private static final CopyOnWriteArraySet<String> EXTRA_DENIED_PREFIXES = new CopyOnWriteArraySet<>();
    private static volatile boolean unrestricted = Boolean.getBoolean(UNRESTRICTED_PROP);

    static {
        String configured = System.getProperty(ALLOWED_PACKAGES_PROP, "");
        if (!configured.isBlank()) {
            for (String token : configured.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) EXTRA_ALLOWED_PREFIXES.add(trimmed);
            }
        }
    }

    private NeonSecurityPolicy() {
    }

    @HideFromScript
    public static boolean isUnrestricted() {
        return unrestricted;
    }

    @HideFromScript
    public static void setUnrestricted(boolean value) {
        unrestricted = value;
    }

    @HideFromScript
    public static void allowPackagePrefix(String prefix) {
        if (prefix != null && !prefix.isBlank()) {
            EXTRA_ALLOWED_PREFIXES.add(prefix.trim());
        }
    }

    @HideFromScript
    public static void clearExtraAllowList() {
        EXTRA_ALLOWED_PREFIXES.clear();
    }

    @HideFromScript
    public static void denyPackagePrefix(String prefix) {
        if (prefix != null && !prefix.isBlank()) {
            EXTRA_DENIED_PREFIXES.add(prefix.trim());
        }
    }

    public static boolean isClassAllowed(String className) {
        if (className == null || className.isBlank()) return false;
        String name = className.trim();
        String lower = name.toLowerCase(Locale.ROOT);
        for (String protectedPrefix : ALWAYS_BLOCKED_PREFIXES) {
            if (lower.startsWith(protectedPrefix)) return false;
        }
        for (String denied : EXTRA_DENIED_PREFIXES) {
            if (name.startsWith(denied)) return false;
        }
        if (unrestricted) return true;
        if (ALLOWED_EXACT_CLASSES.contains(name)) return true;
        for (String prefix : ALLOWED_PREFIXES) {
            if (name.startsWith(prefix)) return true;
        }
        for (String allowed : EXTRA_ALLOWED_PREFIXES) {
            if (name.equals(allowed) || name.startsWith(allowed)) return true;
        }
        // Strict default-deny: any class outside the explicit allowlist is blocked.
        return false;
    }

    public static boolean isClassAccessible(Class<?> type) {
        if (type == null) return false;
        Class<?> current = type;
        while (current.isArray()) {
            current = current.getComponentType();
        }
        if (current.isPrimitive()) return true;
        if (ClassLoader.class.isAssignableFrom(current)) return false;
        return isClassAllowed(current.getName());
    }

    public static boolean isMemberAllowed(Member member) {
        if (member == null) return false;
        Class<?> owner = member.getDeclaringClass();
        if (owner == null) return false;
        if (owner == NeonSecurityPolicy.class) return false;
        String ownerLower = owner.getName().toLowerCase(Locale.ROOT);
        for (String protectedPrefix : ALWAYS_BLOCKED_PREFIXES) {
            if (ownerLower.startsWith(protectedPrefix)) return false;
        }
        if (unrestricted) return true;
        String memberName = member.getName();
        if (owner == Object.class && "getClass".equals(memberName)) {
            return false;
        }
        if (owner == Class.class && BLOCKED_OBJECT_OR_CLASS_MEMBERS.contains(memberName)) {
            return false;
        }
        if (ClassLoader.class.isAssignableFrom(owner)) {
            return false;
        }
        return isClassAccessible(owner);
    }
}
