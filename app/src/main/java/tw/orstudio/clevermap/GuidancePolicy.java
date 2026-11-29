package tw.orstudio.clevermap;

/** Never classify an unknown native prompt as safe to delay. */
final class GuidancePolicy {
    static boolean mayAppend(String pendingKind,double secondsToTurn,double alarmSeconds) {
        if(pendingKind==null)return true;
        return SetHolder.NON_URGENT.contains(pendingKind) && Double.isFinite(secondsToTurn)
                && Double.isFinite(alarmSeconds) && secondsToTurn>alarmSeconds+2;
    }
    private static final class SetHolder {static final java.util.Set<String> NON_URGENT=java.util.Set.of("PREPARE","SUCCESS");}
}
