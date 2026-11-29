package tw.orstudio.clevermap;

import java.util.*;

/** Places camera candidates before the next confirmed maneuver boundary, preserving host rows. */
public final class StepPlacement {
    public record Boundary(int row, double meters) {}
    public record Placement(int row, RouteMatcher.Hit hit, boolean anchored) {}

    public static List<Placement> place(List<Boundary> boundaries, List<RouteMatcher.Hit> hits, double progress) {
        List<Boundary> ordered = new ArrayList<>();
        double previous = Math.max(0, progress - 15);
        int row = -1;
        for (Boundary boundary : boundaries) {
            if (boundary.row < row || !Double.isFinite(boundary.meters) || boundary.meters < previous - 1) continue;
            ordered.add(boundary); previous = boundary.meters; row = boundary.row;
        }
        List<Placement> result = new ArrayList<>();
        double[] ends = new double[ordered.size()];
        for (int i = 0; i < ends.length; i++) ends[i] = Math.max(i == 0 ? 0 : ends[i - 1], ordered.get(i).meters);
        for (RouteMatcher.Hit hit : hits) {
            if (hit.fromStartMeters() < progress - 15) continue;
            int low = 0, high = ends.length;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (ends[middle] < hit.fromStartMeters()) low = middle + 1;
                else high = middle;
            }
            Boundary next = low == ends.length ? null : ordered.get(low);
            result.add(new Placement(next == null ? 0 : next.row, hit, next != null));
        }
        result.sort(Comparator.comparingInt(Placement::row).thenComparingDouble(p -> p.hit.fromStartMeters()));
        return List.copyOf(result);
    }

}
