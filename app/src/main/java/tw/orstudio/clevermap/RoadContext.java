package tw.orstudio.clevermap;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** Road-context flags carried by source provider records. Unknown remains explicit. */
public enum RoadContext {
    UNKNOWN,
    UPPER,   // AEA
    LOWER,   // AEB
    FREEWAY, // AFW
    SURFACE, // AKF
    FAST_LANE, // ALF
    SLOW_LANE; // ALS

    /** Returns one or more known contexts, or UNKNOWN only when no known flags exist. */
    public static Set<RoadContext> of(RouteMatcher.Camera camera) {
        if (camera == null || !camera.source().startsWith("aegis:")) return Set.of(UNKNOWN);
        String flags = camera.providerFlags() == null ? "" : camera.providerFlags();
        Set<String> set = new HashSet<>();
        for(String flag:flags.split(";"))set.add(flag.strip());
        EnumSet<RoadContext> result = EnumSet.noneOf(RoadContext.class);
        if (set.contains("AEA")) result.add(UPPER);
        if (set.contains("AEB")) result.add(LOWER);
        if (set.contains("AFW")) result.add(FREEWAY);
        if (set.contains("AKF")) result.add(SURFACE);
        if (set.contains("ALF")) result.add(FAST_LANE);
        if (set.contains("ALS")) result.add(SLOW_LANE);
        if (result.isEmpty()) return Set.of(UNKNOWN);
        return java.util.Collections.unmodifiableSet(result);
    }

    /** Same supplied area is required for deduplication; missing dimensions are not guessed. */
    public static boolean compatible(RouteMatcher.Camera a, RouteMatcher.Camera b) {
        Set<RoadContext> left = of(a);
        Set<RoadContext> right = of(b);
        return !conflicting(a) && !conflicting(b) && left.equals(right);
    }

    public static boolean conflicting(RouteMatcher.Camera camera) {
        Set<RoadContext> set=of(camera);
        return set.contains(UPPER)&&set.contains(LOWER) || set.contains(FAST_LANE)&&set.contains(SLOW_LANE);
    }

    public static boolean known(RouteMatcher.Camera camera) {
        return !of(camera).contains(UNKNOWN);
    }
}
