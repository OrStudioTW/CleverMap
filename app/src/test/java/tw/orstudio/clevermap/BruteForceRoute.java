package tw.orstudio.clevermap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static tw.orstudio.clevermap.RouteMatcher.*;

/** Geometry-only candidate matching. Does not establish lane or road-level identity. */
final class BruteForceRoute {
    private static final double METERS_PER_DEGREE = 111195.08;
    public static List<Hit> match(List<Point> route, List<Camera> cameras, double tolerance,
                                  boolean filterDirection) {
        if (route.size() < 2 || tolerance <= 0 || !Double.isFinite(tolerance))
            throw new IllegalArgumentException("Invalid route/tolerance");
        double[] distances = new double[route.size()];
        for (int i = 1; i < route.size(); i++)
            distances[i] = distances[i - 1] + distance(route.get(i - 1), route.get(i));
        List<Hit> hits = new ArrayList<>();
        for (Camera camera : cameras) {
            Hit occurrence = null;
            for (int i = 1; i < route.size(); i++) {
                Point a = route.get(i - 1), b = route.get(i), p = camera.point();
                double latitudeScale = METERS_PER_DEGREE;
                double longitudeScale = METERS_PER_DEGREE * Math.cos(Math.toRadians(p.latitude()));
                double dx = (b.longitude() - a.longitude()) * longitudeScale;
                double dy = (b.latitude() - a.latitude()) * latitudeScale;
                double px = (p.longitude() - a.longitude()) * longitudeScale;
                double py = (p.latitude() - a.latitude()) * latitudeScale;
                if (px < Math.min(0, dx) - tolerance || px > Math.max(0, dx) + tolerance
                        || py < Math.min(0, dy) - tolerance || py > Math.max(0, dy) + tolerance)
                    continue;
                double squared = dx * dx + dy * dy;
                if (squared < 0.01) continue;
                double t = Math.max(0, Math.min(1, (px * dx + py * dy) / squared));
                double lateral = Math.hypot(px - t * dx, py - t * dy);
                if (lateral > tolerance) continue;
                double heading = (Math.toDegrees(Math.atan2(dx, dy)) + 360) % 360;
                if (filterDirection && !directionAccepts(camera.direction(), heading)) continue;
                double along = distances[i - 1] + t * (distances[i] - distances[i - 1]);
                Hit candidate = new Hit(camera, along, lateral);
                if (occurrence != null && along - occurrence.fromStartMeters() > 120) {
                    hits.add(occurrence);
                    occurrence = null;
                }
                if (occurrence == null || lateral < occurrence.lateralMeters()) occurrence = candidate;
            }
            if (occurrence != null) hits.add(occurrence);
        }
        hits.sort(Comparator.comparingDouble(Hit::fromStartMeters).thenComparing(h -> h.camera().id()));
        return List.copyOf(hits);
    }

    public static double distance(Point a, Point b) {
        double x = (b.longitude() - a.longitude()) * Math.cos(Math.toRadians((a.latitude() + b.latitude()) / 2));
        return Math.hypot(x, b.latitude() - a.latitude()) * METERS_PER_DEGREE;
    }

    public static double[] cumulative(List<Point> route) {
        double[] result = new double[route.size()];
        for (int i = 1; i < route.size(); i++) result[i] = result[i - 1] + distance(route.get(i - 1), route.get(i));
        return result;
    }

    /** Monotonic fallback for step anchors when the native vertex offset is not usable. */
    public static double position(List<Point> route, Point point, double minimum, double tolerance) {
        List<Hit> matches = match(route, List.of(new Camera("step", point, "", "", 0)), tolerance, false);
        return matches.stream().filter(hit -> hit.fromStartMeters() >= minimum - 1)
                .min(Comparator.comparingDouble(Hit::lateralMeters).thenComparingDouble(Hit::fromStartMeters))
                .map(Hit::fromStartMeters).orElse(Double.NaN);
    }

    static boolean directionAccepts(String raw, double heading) {
        String direction = raw.replace(" ", "").replace("往", "向");
        if (direction.contains("雙向")) {
            if (direction.contains("南北") || direction.contains("北南"))
                return near(heading, 0) || near(heading, 180);
            if (direction.contains("東西") || direction.contains("西東"))
                return near(heading, 90) || near(heading, 270);
            return true;
        }
        String[] patterns = {"南向北", "西向東", "北向南", "東向西"};
        for (int i = 0; i < patterns.length; i++)
            if (direction.contains(patterns[i])) return near(heading, i * 90);
        if (direction.matches("[北東南西]向")) return near(heading, "北東南西".indexOf(direction.charAt(0)) * 90);
        // Unknown descriptions remain candidates, explicitly marked by the UI.
        return true;
    }

    private static boolean near(double actual, double expected) {
        double delta = Math.abs(actual - expected) % 360;
        return Math.min(delta, 360 - delta) <= 65;
    }
}
