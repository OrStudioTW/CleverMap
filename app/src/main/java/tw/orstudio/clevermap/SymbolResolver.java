package tw.orstudio.clevermap;

import java.util.*;

/** Matches semantics and connected type signatures, never an APK version or obfuscation-name list. */
final class SymbolResolver {
    final Map<String,String> types=new LinkedHashMap<>();
    final Map<String,DexGraph.Ref> members=new LinkedHashMap<>();
    private final Set<String> conflicts=new HashSet<>();
    private final Map<String,Integer> typeEvidence=new HashMap<>(),memberEvidence=new HashMap<>();
    private final DexGraph template,target;
    private final Map<String,List<DexGraph.Type>> ancestors=new HashMap<>();
    SymbolResolver(DexGraph template,DexGraph target) {
        this.template=template;this.target=target;
        for(var type:template.types.values())ancestors.put(type.name(),template.types.values().stream().filter(a->!a.name().equals(type.name())&&template.subtype(type.name(),a.name())).collect(java.util.stream.Collectors.toList()));
    }
    void resolve() {
        for(String name:template.types.keySet())if(DexGraph.stable(name)&&target.types.containsKey(name))bindType(name,name,10);
        // Enum value names are retained semantics. Require an exact, unique set in both graphs.
        for(var original:template.types.values())if((original.flags()&0x4000)!=0) {
            Set<String> values=enumNames(original);if(values.size()<2)continue;
            if(template.types.values().stream().filter(t->(t.flags()&0x4000)!=0&&enumNames(t).equals(values)).count()!=1)continue;
            var candidates=target.types.values().stream().filter(t->(t.flags()&0x4000)!=0&&enumNames(t).equals(values)).collect(java.util.stream.Collectors.toList());
            if(candidates.size()==1)bindType(original.name(),candidates.get(0).name(),6);
        }
        // A body anchor must be informative and unique in the original and installed APKs.
        for(var entry:template.hashes.entrySet()) {
            var matches=target.hashes.getOrDefault(entry.getKey(),List.of());
            if(entry.getValue().size()==1&&matches.size()==1) {
                var anchor=entry.getValue().get(0);
                if(anchor.units()>0&&(anchor.units()>=12||anchor.refs().stream().anyMatch(r->r.kind()=='S'&&r.name().length()>=20)))pair(anchor,matches.get(0));
            }
        }
        for(int pass=0;pass<32;pass++) {
            int before=types.size()+members.size();
            for(var original:template.types.values()) {
                var actual=target.types.get(types.get(original.name()));if(actual==null)continue;
                if(original.parent()!=null&&actual.parent()!=null)bindType(original.parent(),actual.parent(),1);
                var oldInterfaces=original.interfaces().stream().filter(n->!types.containsKey(n)).collect(java.util.stream.Collectors.toList());
                var newInterfaces=actual.interfaces().stream().filter(n->!types.containsValue(n)).collect(java.util.stream.Collectors.toList());
                if(oldInterfaces.size()==1&&newInterfaces.size()==1)bindType(oldInterfaces.get(0),newInterfaces.get(0),1);
                for(var method:original.methods()) {
                    if(!method.hash().isEmpty()) {
                        var candidates=actual.methods().stream().filter(m->m.hash().equals(method.hash())&&signatureCompatible(method,m)&&referencesCompatible(method,m)).collect(java.util.stream.Collectors.toList());
                        if(candidates.size()==1)pair(method,candidates.get(0));
                    }
                    if(!members.containsKey(method.ref().key())) {
                        var anchors=method.refs().stream().filter(r->r.kind()=='S'&&r.name().length()>=20).map(DexGraph.Ref::name).collect(java.util.stream.Collectors.toList());
                        if(!anchors.isEmpty()) {
                            var candidates=actual.methods().stream().filter(m->signatureCompatible(method,m)&&anchors.stream().allMatch(s->m.refs().contains(new DexGraph.Ref('S',"",s,"")))).collect(java.util.stream.Collectors.toList());
                            // Trace anchors must also identify one source method in the original type.
                            long originals=original.methods().stream().filter(m->anchors.stream().allMatch(s->m.refs().contains(new DexGraph.Ref('S',"",s,"")))).count();
                            if(originals==1&&candidates.size()==1)bindMember(method.ref(),candidates.get(0).ref(),4);
                        }
                    }
                    if(!members.containsKey(method.ref().key())) {
                        var candidates=actual.methods().stream().filter(m->signatureExact(method,m)).collect(java.util.stream.Collectors.toList());
                        if(candidates.size()==1)bindMember(method.ref(),candidates.get(0).ref(),1);
                    }
                }
                for(var field:original.fields())if(!members.containsKey(field.ref().key())) {
                    if(!field.hash().isEmpty()) {
                        var schema=actual.fields().stream().filter(m->m.hash().equals(field.hash())&&signatureCompatible(field,m)).collect(java.util.stream.Collectors.toList());
                        if(schema.size()==1){bindMember(field.ref(),schema.get(0).ref(),5);continue;}
                    }
                    var candidates=actual.fields().stream().filter(m->signatureExact(field,m)).collect(java.util.stream.Collectors.toList());
                    if(candidates.size()==1)bindMember(field.ref(),candidates.get(0).ref(),1);
                }
                // R8 may rename abstract declarations. Confirm overrides through both actual type graphs.
                for(var m:original.methods()) {
                    var mapped=members.get(m.ref().key());if(mapped==null||m.ref().name().startsWith("<"))continue;
                    for(var ancestor:ancestors.get(original.name())) {
                        var actualAncestor=target.types.get(types.get(ancestor.name()));if(actualAncestor==null||!target.subtype(actual.name(),actualAncestor.name()))continue;
                        for(var declaration:ancestor.methods())if(declaration.ref().name().equals(m.ref().name())&&declaration.ref().type().equals(m.ref().type())) {
                            var candidates=actualAncestor.methods().stream().filter(v->v.ref().name().equals(mapped.name())&&v.ref().type().equals(mapped.type())).collect(java.util.stream.Collectors.toList());
                            if(candidates.size()==1)bindMember(declaration.ref(),candidates.get(0).ref(),3);
                        }
                    }
                }
            }
            if(types.size()+members.size()==before)break;
        }
        resolvePointBitmapPart();
        resolveRoadPathFactory();
    }
    private void resolveRoadPathFactory() {
        var source=template.declaration(new DexGraph.Ref('M',"Ladsq;","u","(Lbjpp;I)Lbjxk;"));
        var renderer=members.get("Lbjwk;->ag()Lbuia;");
        var builder=members.get("Lbuia;->g(Lbjxm;)Lblhk;");
        var option=members.get("Lbjxl;->c(Z)V");
        String flags=types.get("Lbknc;"),layer=types.get("Lbjwa;"),style=types.get("Lchxf;"),styleInterface=types.get("Lblgl;");
        if(source==null||renderer==null||builder==null||option==null||flags==null||layer==null||style==null||styleInterface==null)return;
        String signature=translate(source.ref().type(),false);
        var candidates=target.types.values().stream().flatMap(t->t.methods().stream())
                .filter(m->m.ref().type().equals(signature)&&m.refs().contains(renderer)&&m.refs().contains(builder)&&m.refs().contains(option))
                .filter(m->m.refs().stream().anyMatch(r->r.kind()=='M'&&r.name().equals("<init>")&&r.type().equals("("+style+")V")
                        &&target.types.containsKey(r.owner())&&target.types.get(r.owner()).interfaces().contains(styleInterface)))
                .collect(java.util.stream.Collectors.toList());
        if(candidates.size()!=1)return;
        var actual=candidates.get(0);
        DexGraph.Ref sourceFlag=lastFlagBefore(source.refs(),"Lbknc;",new DexGraph.Ref('M',"Lbjxl;","c","(Z)V"));
        DexGraph.Ref targetFlag=lastFlagBefore(actual.refs(),flags,option);
        if(sourceFlag!=null&&sourceFlag.key().equals("Lbknc;->C()Z")&&targetFlag!=null&&target.declaration(targetFlag)!=null)
            bindMember(sourceFlag,targetFlag,5);
        DexGraph.Ref sourceVariant=firstFlagAfter(source.refs(),"Lbknc;",new DexGraph.Ref('M',"Lbjxl;","c","(Z)V"));
        DexGraph.Ref targetVariant=firstFlagAfter(actual.refs(),flags,option);
        if(sourceVariant!=null&&sourceVariant.key().equals("Lbknc;->I()Z")&&targetVariant!=null&&target.declaration(targetVariant)!=null)
            bindMember(sourceVariant,targetVariant,5);
        var oldLayer=new DexGraph.Ref('F',"Lbjwa;","a","Lbjwa;");
        var sourceLayers=source.refs().stream().filter(r->r.equals(oldLayer)).distinct().collect(java.util.stream.Collectors.toList());
        var targetLayers=actual.refs().stream().filter(r->r.kind()=='F'&&r.owner().equals(layer)&&r.type().equals(layer)).distinct().collect(java.util.stream.Collectors.toList());
        if(sourceLayers.size()==1&&targetLayers.size()==1&&target.declaration(targetLayers.get(0))!=null)
            bindMember(oldLayer,targetLayers.get(0),5);
        var oldStyle=new DexGraph.Ref('M',"Lblgj;","<init>","(Lchxf;)V");
        var sourceStyle=source.refs().stream().filter(r->r.equals(oldStyle)).distinct().collect(java.util.stream.Collectors.toList());
        var targetStyles=actual.refs().stream().filter(r->r.kind()=='M'&&r.name().equals("<init>")&&r.type().equals("("+style+")V"))
                .filter(r->{var owner=target.types.get(r.owner());return owner!=null&&owner.interfaces().contains(styleInterface)&&target.declaration(r)!=null;})
                .distinct().collect(java.util.stream.Collectors.toList());
        if(sourceStyle.size()==1&&targetStyles.size()==1)bindMember(oldStyle,targetStyles.get(0),5);
        var oldLine=new DexGraph.Ref('M',"Lblhk;","e","(Lbjwn;)Lcnbo;");
        String lineOwner=types.get("Lblhk;");
        if(lineOwner!=null&&source.refs().stream().filter(r->r.equals(oldLine)).count()==1) {
            var targetLines=actual.refs().stream().filter(r->r.kind()=='M'&&r.owner().equals(lineOwner)
                    &&r.type().equals(translate(oldLine.type(),false))).distinct().collect(java.util.stream.Collectors.toList());
            if(targetLines.size()==1&&target.declaration(targetLines.get(0))!=null)bindMember(oldLine,targetLines.get(0),5);
        }
    }
    private static DexGraph.Ref lastFlagBefore(List<DexGraph.Ref> refs,String owner,DexGraph.Ref boundary) {
        int end=refs.indexOf(boundary);if(end<0)return null;
        for(int i=end-1;i>=0;i--) {
            var ref=refs.get(i);if(ref.kind()=='M'&&ref.owner().equals(owner)&&ref.type().equals("()Z"))return ref;
        }
        return null;
    }
    private static DexGraph.Ref firstFlagAfter(List<DexGraph.Ref> refs,String owner,DexGraph.Ref boundary) {
        int start=refs.indexOf(boundary);if(start<0)return null;
        for(int i=start+1;i<refs.size();i++) {
            var ref=refs.get(i);if(ref.kind()=='M'&&ref.owner().equals(owner)&&ref.type().equals("()Z"))return ref;
        }
        return null;
    }
    private void resolvePointBitmapPart() {
        String caller="Lbliz;->e(Ljava/util/List;Lbjwn;)Lcnbo;";
        String part="Lbliz;->b(Lbjwn;)Lcnbo;";
        var mappedCaller=members.get(caller);
        var sourceCaller=template.declaration(new DexGraph.Ref('M',"Lbliz;","e","(Ljava/util/List;Lbjwn;)Lcnbo;"));
        var targetCaller=mappedCaller==null?null:target.declaration(mappedCaller);
        if(sourceCaller==null||targetCaller==null||
                sourceCaller.refs().stream().filter(r->r.kind()=='M'&&r.key().equals(part)).count()!=1)return;
        String owner=types.get("Lbliz;"),signature=translate("(Lbjwn;)Lcnbo;",false);
        if(owner==null||types.get("Lbjwn;")==null||types.get("Lcnbo;")==null)return;
        var matches=targetCaller.refs().stream().filter(r->r.kind()=='M'&&r.owner().equals(owner)&&r.type().equals(signature)).distinct().collect(java.util.stream.Collectors.toList());
        if(matches.size()!=1)return;
        var actual=target.declaration(matches.get(0));
        if(actual!=null&&(actual.flags()&8)==0)bindMember(new DexGraph.Ref('M',"Lbliz;","b","(Lbjwn;)Lcnbo;"),matches.get(0),5);
    }
    private boolean signatureCompatible(DexGraph.Member a,DexGraph.Member b) {
        return ((a.flags()^b.flags())&8)==0 && DexGraph.shape(a.ref().type()).equals(DexGraph.shape(b.ref().type()));
    }
    private static Set<String> enumNames(DexGraph.Type type) {
        return type.methods().stream().filter(m->m.ref().name().equals("<clinit>"))
                .flatMap(m->m.refs().stream()).filter(r->r.kind()=='S').map(DexGraph.Ref::name).collect(java.util.stream.Collectors.toSet());
    }
    private boolean referencesCompatible(DexGraph.Member a,DexGraph.Member b) {
        if(a.refs().size()!=b.refs().size())return false;
        for(int i=0;i<a.refs().size();i++) {
            var x=a.refs().get(i);var y=b.refs().get(i);var known=known(x);
            if(x.kind()=='S')continue;
            if(known!=null&&(!known.name().equals(y.name())||!known.type().equals(y.type())))return false;
            String type=types.get(x.owner());if(type!=null&&!type.equals(y.owner()))return false;
            if(x.kind()=='M') {
                var left=method(template,x);var right=method(target,y);
                if(left!=null&&right!=null&&!left.hash().isEmpty()&&!right.hash().isEmpty()&&!left.hash().equals(right.hash()))return false;
            }
        }
        return true;
    }
    private DexGraph.Ref known(DexGraph.Ref ref) {var direct=members.get(ref.key());if(direct!=null)return direct;var declaration=template.declaration(ref);return declaration==null?null:members.get(declaration.ref().key());}
    private static DexGraph.Member method(DexGraph graph,DexGraph.Ref ref) {
        var owner=graph.types.get(ref.owner());if(owner==null)return null;return owner.methods().stream().filter(m->m.ref().equals(ref)).findFirst().orElse(null);
    }
    private boolean signatureExact(DexGraph.Member a,DexGraph.Member b) {
        if(!signatureCompatible(a,b))return false;
        // Constructors and stable library methods retain semantic names. Other names carry no evidence.
        if((a.ref().name().startsWith("<")||DexGraph.platform(a.ref().owner()))&&!a.ref().name().equals(b.ref().name()))return false;
        return translate(a.ref().type(),false).equals(b.ref().type());
    }
    private void pair(DexGraph.Member a,DexGraph.Member b) {
        if(!signatureCompatible(a,b)||a.refs().size()!=b.refs().size())return;
        bindMember(a.ref(),b.ref(),(a.flags()&0x10000000)!=0?4:3);
        for(int i=0;i<a.refs().size();i++) {
            var x=a.refs().get(i);var y=b.refs().get(i);
            if(x.kind()=='S')continue;
            if(x.kind()!=y.kind()||!DexGraph.normalized(x).equals(DexGraph.normalized(y)))continue;
            if(x.kind()=='T')bindType(x.owner(),y.owner(),2);else bindMember(x,y,2);
        }
    }
    private void bindMember(DexGraph.Ref a,DexGraph.Ref b,int evidence) {
        bindType(a.owner(),b.owner(),evidence);
        List<String> left=descriptors(a.type()),right=descriptors(b.type());
        if(left.size()!=right.size())return;
        for(int i=0;i<left.size();i++)bindType(left.get(i),right.get(i),evidence==4?3:evidence);
        String key=a.key();var previous=members.get(key);
        int prior=memberEvidence.getOrDefault(key,0);if(evidence<prior)return;
        if(evidence>prior){conflicts.remove(key);memberEvidence.put(key,evidence);members.put(key,b);}
        else if(previous!=null&&!previous.equals(b)){members.remove(key);conflicts.add(key);}
        else if(!conflicts.contains(key))members.put(key,b);
    }
    private void bindType(String a,String b,int evidence) {
        if(a==null||!a.startsWith("L")||a.equals("Ljava/lang/Object;"))return;
        if(DexGraph.stable(a)&&!a.equals(b))return;
        String previous=types.get(a);
        int prior=typeEvidence.getOrDefault(a,0);if(evidence<prior)return;
        if(evidence>prior){conflicts.remove(a);typeEvidence.put(a,evidence);types.put(a,b);}
        else if(previous!=null&&!previous.equals(b)){types.remove(a);conflicts.add(a);}
        else if(!conflicts.contains(a))types.put(a,b);
    }
    String translate(String descriptor,boolean required) {
        StringBuilder b=new StringBuilder();
        for(int i=0;i<descriptor.length();) {
            if(descriptor.charAt(i)=='L') {
                int end=descriptor.indexOf(';',i)+1;String type=descriptor.substring(i,end),mapped=types.get(type);
                if(mapped==null){if(required&&!DexGraph.stable(type))throw new IllegalStateException("Unresolved type "+type);mapped=type;}
                b.append(mapped);i=end;
            } else b.append(descriptor.charAt(i++));
        }
        return b.toString();
    }
    static List<String> descriptors(String text) {
        List<String> types=new ArrayList<>();for(int i=0;i<text.length();i++)if(text.charAt(i)=='L'){int end=text.indexOf(';',i)+1;types.add(text.substring(i,end));i=end-1;}return types;
    }
    DexGraph.Ref member(String owner,String name,String type) {return members.get(owner+"->"+name+type);}
    Set<String> conflicts() {return Set.copyOf(conflicts);}
}
