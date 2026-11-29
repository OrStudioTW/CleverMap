package tw.orstudio.clevermap;

import java.util.List;

/** Finds the same guided-route publication when the host adds one trailing context argument. */
final class GuidedContract {
    private GuidedContract() {}

    static DexGraph.Ref find(DexGraph target, String owner, String route, String first, String second) {
        if (owner == null || route == null || first == null || second == null) return null;
        DexGraph.Type type = target.types.get(owner);
        if (type == null) return null;
        String prefix = "(" + route + first + second + "Z";
        List<DexGraph.Member> matches = type.methods().stream().filter(m -> {
            String signature = m.ref().type();
            if ((m.flags() & 8) != 0 || !signature.startsWith(prefix) || !signature.endsWith(")Z")) return false;
            String extra = signature.substring(prefix.length(), signature.length() - 2);
            if (!extra.matches("L[^;]+;")) return false;
            return m.refs().contains(new DexGraph.Ref('S', "", "AggregatedNavigationStateGenerator.publishGuidedNavStateInternal", ""))
                    && m.refs().contains(new DexGraph.Ref('S', "", "AggregatedNavigationStateGenerator.generateGuidanceUpdateEvent", ""))
                    && m.refs().contains(new DexGraph.Ref('S', "", "AggregatedNavigationStateGenerator.updateRoutesUnderGuidance", ""));
        }).collect(java.util.stream.Collectors.toList());
        return matches.size() == 1 ? matches.get(0).ref() : null;
    }
}
