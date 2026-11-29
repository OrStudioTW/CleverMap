package tw.orstudio.clevermap;

import java.io.File;
import java.util.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;

/** Research-only, identifier-independent probes of unchanged public APKs. No runtime hooks. */
class ProbeRouteFeasibility {
    private static int checks;
    private static DexGraph source, target;
    private static SymbolResolver resolver;
    private static final Map<String, Method> raw = new HashMap<>();
    private static void check(boolean condition, String label) {
        if (!condition) throw new IllegalStateException("FAIL " + label);
        checks++; System.out.println("PASS " + label);
    }
    private static List<DexGraph.Ref> refs(DexGraph.Member method, char kind) {
        return method.refs().stream().filter(r -> r.kind() == kind).distinct().toList();
    }
    private static String type(String name) {
        String actual = resolver.types.get("L" + name + ";");
        if (actual == null) throw new IllegalStateException("Unresolved research type " + name);
        return actual;
    }
    private static DexGraph.Member method(String owner, String name) {
        var list = source.types.get("L" + owner + ";").methods().stream().filter(m -> m.ref().name().equals(name)).toList();
        if (list.size() != 1) throw new IllegalStateException("Ambiguous source request " + owner + "." + name);
        var actual = resolver.members.get(list.get(0).ref().key());
        if (actual == null && owner.equals("bmxs") && name.equals("o")) {
            var cancel = method("bmxs", "A").ref();
            var candidates = target.types.get(type("bmxs")).methods().stream()
                    .filter(m -> m.ref().type().equals("()V") && refs(m, 'M').contains(cancel)).toList();
            if (candidates.size() == 1) actual = candidates.get(0).ref();
        }
        if (actual == null) throw new IllegalStateException("Unresolved research method " + list.get(0).ref().key());
        var result = target.declaration(actual);
        if (result == null) throw new IllegalStateException("Missing target declaration");
        System.out.println("METHOD " + list.get(0).ref().key() + " => " + actual.key());
        return result;
    }
    private static boolean calls(DexGraph.Member method, String owner, String name) {
        var wanted = method(owner, name).ref();
        return refs(method, 'M').contains(wanted);
    }
    public static void main(String[] args) throws Exception {
        source = DexReader.read(List.of(new File(args[0])), null, ResourceNames.of(new File(args[0])));
        target = args[0].equals(args[1]) ? source : DexReader.read(List.of(new File(args[1])), null, ResourceNames.of(new File(args[1])));
        DexGraph template = new DexGraph();
        for (String name : List.of("red", "aibf", "arvf", "aibe", "bmxs", "bmxk", "bmxj", "bmxr", "bmxl", "bnad", "bncc", "bncb", "bnbc",
                "bnay", "bnau", "bmzn", "bnao", "bmig", "bmid", "bmir", "bmzz", "bkgv", "bkhk", "bjuv", "bjvk", "bkhy",
                "blhv", "blie", "blhk", "blhn", "blhy", "buia", "bjxm", "bjxi", "blmt", "bkjl", "adsq", "ahgp", "zqg", "olj", "olg", "asal", "aruh", "bzod", "ydr", "ahgl")) {
            var t = source.types.get("L" + name + ";");
            if (t == null) throw new IllegalStateException("Source role absent " + name);
            var methods = t.methods().stream().map(m -> new DexGraph.Member(m.ref(), m.flags(), m.hash(),
                    source.hashes.getOrDefault(m.hash(), List.of()).size() == 1 ? m.units() : -m.units(), m.refs())).toList();
            template.add(new DexGraph.Type(t.name(), t.parent(), t.interfaces(), t.flags(), t.fields(), methods));
        }
        resolver = new SymbolResolver(template, target); resolver.resolve();
        for (String name : template.types.keySet()) System.out.println("ROLE " + name + " => " + resolver.types.getOrDefault(name, "UNRESOLVED"));
        var dex = DexFileFactory.loadDexContainer(new File(args[1]), Opcodes.getDefault());
        for (String entry : dex.getDexEntryNames()) for (var cls : dex.getEntry(entry).getDexFile().getClasses())
            for (var m : cls.getMethods()) raw.put(m.getDefiningClass() + "->" + m.getName() + "(" + String.join("", m.getParameterTypes()) + ")" + m.getReturnType(), m);

        // Recover the speed setter from state writes and its scalar signature, despite R8 owner movement.
        String state = type("aibf");
        List<DexGraph.Member> speed = target.types.values().stream().flatMap(t -> t.methods().stream())
                .filter(m -> m.ref().type().equals("(F)V") && refs(m, 'F').stream().anyMatch(r -> r.owner().equals(state) && r.type().equals("F"))
                        && refs(m, 'F').stream().anyMatch(r -> r.owner().equals(state) && r.type().equals("I")))
                .filter(m -> refs(m, 'M').stream().anyMatch(r -> r.owner().equals(state) || r.type().equals("()Ljava/lang/Boolean;") || r.type().equals("()Z")))
                .toList();
        check(speed.size() == 1, "unique float speed update by state relations");
        System.out.println("SPEED " + speed.get(0).ref().key());
        var speedRaw = raw.get(speed.get(0).ref().key());
        Set<Long> constants = new HashSet<>();
        Set<String> writes = new HashSet<>();
        for (var instruction : speedRaw.getImplementation().getInstructions()) {
            if (instruction instanceof WideLiteralInstruction literal) constants.add(literal.getWideLiteral());
            if (instruction.getOpcode().name().startsWith("IPUT") && instruction instanceof ReferenceInstruction ref
                    && ref.getReference() instanceof FieldReference field) writes.add(field.getDefiningClass() + "|" + field.getType());
        }
        check(constants.contains((long)Float.floatToIntBits(3.6f)) && constants.contains((long)Float.floatToIntBits(2.2369363f)), "independent DEX contains m/s conversions to km/h and mph");
        check(writes.contains(state + "|F") && writes.contains(state + "|I"), "independent DEX writes raw float and display int speed");
        int resets = 0;
        for (var m : raw.values()) if (!m.getName().startsWith("<") && m.getImplementation() != null) {
            boolean negative = false, writesSpeed = false;
            for (var instruction : m.getImplementation().getInstructions()) {
                if (instruction instanceof WideLiteralInstruction literal && literal.getWideLiteral() == Float.floatToIntBits(-1f)) negative = true;
                if (instruction.getOpcode().name().startsWith("IPUT") && instruction instanceof ReferenceInstruction ref
                        && ref.getReference() instanceof FieldReference field && field.getDefiningClass().equals(state) && field.getType().equals("F")) writesSpeed = true;
            }
            if (negative && writesSpeed) { System.out.println("RESET " + m.getDefiningClass() + "->" + m.getName()); resets++; }
        }
        check(resets > 0, "native speed invalidation has negative sentinel writer");
        check(refs(method("bmxs", "<init>"), 'M').stream().anyMatch(r -> r.owner().equals(type("bzod"))), "voice service creates host SequentialExecutor");

        var idle = method("bmxs", "C");
        var queueFields = refs(idle, 'F');
        check(queueFields.size() == 2 && queueFields.stream().allMatch(r -> r.owner().equals(type("bmxs"))), "idle observes two distinct native jobs");
        var cancelQueued = method("bmxs", "A");
        var touched = refs(cancelQueued, 'F').stream().filter(queueFields::contains).toList();
        check(touched.size() == 1, "cancel-queued touches only one of current/next jobs");
        var current = queueFields.stream().filter(r -> !touched.contains(r)).findFirst().orElseThrow();
        var cancelNext = method("bmxs", "o");
        check(calls(cancelNext, "bmxs", "A"), "o delegates to queued cancellation A");
        check(!refs(cancelNext, 'F').contains(current) && !refs(cancelQueued, 'F').contains(current), "queued cancellation does not access current job");
        var submit = method("bmxk", "call");
        check(refs(submit, 'F').contains(current) && refs(submit, 'F').contains(touched.get(0)), "submit distinguishes current and pending jobs");
        check(calls(submit, "bmxs", "o") && calls(submit, "bmxs", "z"), "submit replaces pending or starts job");
        check(refs(submit, 'M').stream().noneMatch(r -> r.owner().equals(type("bnad"))), "submit does not directly stop or mutate current job");
        check(calls(method("bmxr", "b"), "bmxs", "z"), "completion callback advances queued job");
        var finished = method("bmzz", "a");
        check(refs(finished, 'M').stream().anyMatch(r -> r.owner().equals(type("bnay"))), "host completion callback exposed");

        var prepare = method("bmzn", "apply");
        check(refs(prepare, 'M').stream().anyMatch(r -> r.owner().equals("Landroid/net/Uri;") && r.name().equals("parse")), "URI path is media input");
        check(refs(prepare, 'M').stream().anyMatch(r -> r.owner().equals(type("bnao")) && r.type().contains(type("bncc"))), "non-URI preparation reaches host text synthesizer");
        var synth = method("bmid", "b");
        check(refs(synth, 'M').stream().anyMatch(r -> r.owner().equals("Landroid/speech/tts/TextToSpeech;") && r.name().equals("synthesizeToFile")), "host TTS synthesis terminal");

        var callback = method("bkgv", "p");
        check(refs(callback, 'M').stream().filter(r -> r.owner().equals(type("bjvk"))).count() == 2, "native object dispatches tap and long-press callbacks");
        check(target.types.get(type("bjuv")).methods().stream().flatMap(m -> refs(m, 'S').stream()).anyMatch(r -> r.name().equals("TAP")), "gesture enum explicitly contains TAP");
        check(calls(method("bkhk", "o"), "bkgv", "p"), "label object forwards native gestures");
        check(method("blhv", "j").ref().type().equals("()" + type("bkhy")), "labeler branch exposes native label object");
        var rendererLabel = method("blie", "j");
        var rendererRaw = raw.get(rendererLabel.ref().key());
        boolean zero = false, returnsObject = false;
        for (var instruction : rendererRaw.getImplementation().getInstructions()) {
            if (instruction instanceof WideLiteralInstruction literal && literal.getWideLiteral() == 0) zero = true;
            if (instruction.getOpcode().name().equals("RETURN_OBJECT")) returnsObject = true;
        }
        check(zero && returnsObject && refs(rendererLabel, 'M').isEmpty() && refs(rendererLabel, 'F').isEmpty(), "GeoXP renderer label accessor returns null");
        check(calls(method("buia", "g"), "blhk", "<init>"), "generic render builder factory");
        check(calls(method("blhk", "h"), "buia", "k"), "generic builder uses host renderer dispatch");
        var dispatch = method("buia", "k");
        check(refs(dispatch, 'M').stream().anyMatch(r -> r.owner().equals(type("blhv")))
                && refs(dispatch, 'M').stream().anyMatch(r -> r.owner().equals(type("blie"))), "both renderer branches retained");
        check(calls(method("ahgp", "g"), "bjxi", "e"), "host route helper fills native line builder");
        check(calls(method("adsq", "E"), "ydr", "a"), "host polyline style factory accepts color inputs");
        check(refs(method("zqg", "e"), 'M').stream().anyMatch(r -> r.owner().equals(type("aruh"))), "native dropped-pin path opens host place sheet");
        System.out.println("PASS " + checks + " research checks; static only, no runtime or feature acceptance.");
    }
}
