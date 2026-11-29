package tw.orstudio.clevermap;

import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Resolved semantic roles. APK identity invalidates a cache; it never grants or denies support. */
final class HostSymbols {
    private final Map<String,String> types=new HashMap<>();
    private final Map<String,DexGraph.Ref> methods=new HashMap<>(),fields=new HashMap<>();
    private final Map<String,String> logicalMethods=new HashMap<>();
    private final Map<String,Integer> presence=new HashMap<>();
    final boolean fromCache;
    private HostSymbols(boolean fromCache){this.fromCache=fromCache;}
    static HostSymbols discover(List<File> apks,File moduleApk,File cacheDirectory)throws IOException {
        return discover(apks,moduleApk,cacheDirectory,id->null);
    }
    static HostSymbols discover(List<File> apks,File moduleApk,File cacheDirectory,java.util.function.IntFunction<String> resources)throws IOException {
        return discover(apks,moduleApk,cacheDirectory,resources,true);
    }
    static HostSymbols discover(List<File> apks,File moduleApk,File cacheDirectory,java.util.function.IntFunction<String> resources,boolean useCache)throws IOException {
        return discover(apks,moduleApk,cacheDirectory,resources,useCache,stage->{});
    }
    static HostSymbols discover(List<File> apks,File moduleApk,File cacheDirectory,java.util.function.IntFunction<String> resources,boolean useCache,java.util.function.Consumer<String> progress)throws IOException {
        long start=System.nanoTime();
        byte[] evidence;
        try(ZipFile zip=new ZipFile(moduleApk);InputStream in=zip.getInputStream(zip.getEntry("assets/host-semantics.dat"))){evidence=DexGraph.bytes(in);}
        StringBuilder identity=new StringBuilder("CleverMap semantic cache 13\n");
        for(File apk:apks) {
            identity.append(apk.getAbsolutePath()).append(':').append(apk.length()).append(':').append(apk.lastModified()).append('\n');
            try(ZipFile zip=new ZipFile(apk)) {
                var entries=zip.entries();while(entries.hasMoreElements()){var entry=entries.nextElement();if(entry.getName().endsWith(".dex"))identity.append(entry.getName()).append(':').append(entry.getCrc()).append(':').append(entry.getSize()).append('\n');}
            }
        }
        CodeDigest key=new CodeDigest();key.token(identity.toString());key.token(Base64.getEncoder().encodeToString(evidence));String id=key.finish();
        File file=new File(cacheDirectory,"clevermap-symbols-v1.bin");
        if(useCache&&file.isFile())try(var in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            if(in.readInt()==0x434d4331&&in.readUTF().equals(id))return read(in);
        }catch(IOException|RuntimeException ignored){/* An invalid cache falls through to installed-code discovery. */}
        DexGraph template;try(var in=new GZIPInputStream(new ByteArrayInputStream(evidence))){template=DexGraph.read(in);}
        DexGraph target=DexReader.read(apks,template.hashes.keySet(),resources);
        progress.accept("Installed DEX indexed; elapsedMs="+(System.nanoTime()-start)/1000000);
        var resolver=new SymbolResolver(template,target);resolver.resolve();
        progress.accept("Semantic graph resolved; elapsedMs="+(System.nanoTime()-start)/1000000);
        HostSymbols symbols=from(template,target,resolver);
        try {
            if(cacheDirectory.isDirectory()||cacheDirectory.mkdirs()) {
                File temp=new File(cacheDirectory,"clevermap-symbols-v1.tmp");
                try(var out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){out.writeInt(0x434d4331);out.writeUTF(id);symbols.write(out);}
                try{java.nio.file.Files.move(temp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
                catch(java.nio.file.AtomicMoveNotSupportedException ignored){java.nio.file.Files.move(temp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
            }
        }catch(IOException ignored){/* Cache failure must not disable an otherwise valid contract. */}
        return symbols;
    }
    static HostSymbols from(DexGraph template,DexGraph target,SymbolResolver resolver) {
        HostSymbols symbols=new HostSymbols(false);symbols.types.putAll(resolver.types);
        var car=CarContract.find(target,resolver.types.get("Lbjwk;"));
        if(car!=null){symbols.methods.put("@carController",car.controller());symbols.methods.put("@carStart",car.start());
            symbols.methods.put("@carStop",car.stop());symbols.methods.put("@carDestroy",car.destroy());
            symbols.methods.put("@carContent",car.content());symbols.fields.put("@carRoot",car.root());}
        var carRoute=CarRouteContract.find(target,resolver.types.get("Lbmgp;"));
        if(carRoute!=null){symbols.fields.put("@carNavState",carRoute.state());for(int i=0;i<carRoute.updates().size();i++)symbols.methods.put("@carUpdate:"+i,carRoute.updates().get(i));}
        if(!resolver.members.containsKey("Lblrq;->b(Lbmgp;Lblux;Lbluw;Z)Z")) {
            DexGraph.Ref guided=GuidedContract.find(target,resolver.types.get("Lblrq;"),resolver.types.get("Lbmgp;"),
                    resolver.types.get("Lblux;"),resolver.types.get("Lbluw;"));
            if(guided!=null)symbols.methods.put("@guidedPublish",guided);
        }
        DexGraph.Ref speed=SpeedContract.find(target,resolver.types.get("Laibf;"));
        DexGraph.Ref speedOwner=SpeedContract.ownerField(target,speed,resolver.types.get("Laibf;"));
        if(speed!=null && speedOwner!=null) {symbols.methods.put("@nativeSpeed",speed);symbols.fields.put("@nativeSpeedOwner",speedOwner);}
        String networkType=resolver.types.get("Lbmim;");
        if(networkType==null&&resolver.types.get("Lbmiz;")!=null) {
            String interfaceType=resolver.types.get("Lbmiz;"),localType=resolver.types.get("Lbmig;");
            var candidates=target.types.values().stream().filter(t->t.interfaces().contains(interfaceType)&&!t.name().equals(localType))
                    .filter(t->VoiceContract.find(target,t.name())!=null).collect(java.util.stream.Collectors.toList());
            if(candidates.size()==1)networkType=candidates.get(0).name();
        }
        var voice=VoiceContract.find(target,networkType);
        if(voice!=null){symbols.fields.put("@nativeVoiceConfiguration",voice.field());symbols.methods.put("@nativeVoiceLocale",voice.locale());}
        for(var type:template.types.values()) {
            String owner=resolver.types.get(type.name());if(owner==null)continue;
            for(var member:type.methods()) {
                var mapped=resolver.members.get(member.ref().key());if(mapped==null)continue;
                String signature=resolver.translate(member.ref().type(),false);
                putUnique(symbols.methods,owner+"|"+member.ref().name()+signature,mapped);
                symbols.logicalMethods.put(type.name()+"|"+mapped.name()+mapped.type(),member.ref().name());
            }
            for(var member:type.fields()) {
                var mapped=resolver.members.get(member.ref().key());if(mapped==null)continue;
                putUnique(symbols.fields,owner+"|"+member.ref().name()+resolver.translate(member.ref().type(),false),mapped);
                var actual=target.declaration(mapped);
                if(actual!=null&&!actual.hash().isEmpty()&&actual.units()>=0&&actual.units()<32)
                    symbols.presence.put(type.name()+"|"+member.ref().name(),1<<actual.units());
            }
        }
        DexGraph.Ref play=resolver.members.get("Lbnau;->d(Lbnas;)V");
        if(play!=null) {
            var implementations=target.types.values().stream().filter(t->target.subtype(t.name(),play.owner()))
                    .flatMap(t->t.methods().stream()).filter(m->m.ref().name().equals(play.name()) && m.ref().type().equals(play.type())
                            && m.units()>0 && (m.flags()&(8|1024))==0).collect(java.util.stream.Collectors.toList());
            if(!implementations.isEmpty() && implementations.size()<=64)
                for(int i=0;i<implementations.size();i++)symbols.methods.put("@nativePlay:"+i,implementations.get(i).ref());
            var media=target.types.values().stream().filter(t->target.subtype(t.name(),play.owner()))
                    .flatMap(t->t.methods().stream()).filter(m->m.ref().type().equals("()Landroid/media/MediaPlayer;")
                            && m.units()>0 && (m.flags()&(8|1024))==0).collect(java.util.stream.Collectors.toList());
            if(!media.isEmpty() && media.size()<=8)
                for(int i=0;i<media.size();i++)symbols.methods.put("@nativeMediaPlayer:"+i,media.get(i).ref());
            var delegates=new ArrayList<>(SpeechPlayerContract.delegates(target,play,resolver.members.get("Lbnau;->j()J")));
            delegates.addAll(SpeechPlayerContract.players(target,play,resolver.members.get("Lbnau;->j()J")));
            delegates.addAll(SpeechPlayerContract.components(target,play,resolver.members.get("Lbnau;->j()J")));
            if(delegates.size()<=8)for(int i=0;i<delegates.size();i++)symbols.fields.put("@nativeSpeechDelegate:"+i,delegates.get(i));
        }
        return symbols;
    }
    private static void putUnique(Map<String,DexGraph.Ref> map,String key,DexGraph.Ref value) {
        var previous=map.putIfAbsent(key,value);if(previous!=null&&!previous.equals(value))map.put(key,new DexGraph.Ref('!',"","",""));
    }
    Field voiceConfiguration(ClassLoader loader)throws ReflectiveOperationException {
        DexGraph.Ref ref=fields.get("@nativeVoiceConfiguration");
        if(ref==null)throw new NoSuchFieldException("Native network voice configuration unresolved");
        Field field=Class.forName(binary(ref.owner()),false,loader).getDeclaredField(ref.name());
        if(Modifier.isStatic(field.getModifiers()))throw new NoSuchFieldException("Native network voice configuration must be an instance");
        field.setAccessible(true);return field;
    }
    Method voiceLocale(ClassLoader loader)throws ReflectiveOperationException {
        DexGraph.Ref ref=methods.get("@nativeVoiceLocale");
        if(ref==null)throw new NoSuchMethodException("Native network voice Locale unresolved");
        Method method=Class.forName(binary(ref.owner()),false,loader).getDeclaredMethod(ref.name());
        if(method.getReturnType()!=Locale.class || Modifier.isStatic(method.getModifiers()))throw new NoSuchMethodException("Native network voice Locale signature");
        method.setAccessible(true);return method;
    }
    Method speedUpdate(ClassLoader loader)throws ReflectiveOperationException {
        DexGraph.Ref ref=methods.get("@nativeSpeed");
        if(ref==null)throw new NoSuchMethodException("Native speed state update unresolved");
        Method method=Class.forName(binary(ref.owner()),false,loader).getDeclaredMethod(ref.name(),float.class);
        if(method.getReturnType()!=void.class || Modifier.isStatic(method.getModifiers()))throw new NoSuchMethodException("Native speed setter signature");
        method.setAccessible(true);return method;
    }
    Field speedOwner(ClassLoader loader)throws ReflectiveOperationException {
        DexGraph.Ref ref=fields.get("@nativeSpeedOwner");
        if(ref==null)throw new NoSuchFieldException("Native speed owner unresolved");
        Field field=Class.forName(binary(ref.owner()),false,loader).getDeclaredField(ref.name());
        if(Modifier.isStatic(field.getModifiers()))throw new NoSuchFieldException("Native speed owner must be an instance");
        field.setAccessible(true);return field;
    }
    List<Method> audioPlayMethods(ClassLoader loader,Class<?> callback)throws ReflectiveOperationException {
        List<Method> result=new ArrayList<>();
        for(var entry:methods.entrySet())if(entry.getKey().startsWith("@nativePlay:")) {
            DexGraph.Ref ref=entry.getValue();
            Method method=Class.forName(binary(ref.owner()),false,loader).getDeclaredMethod(ref.name(),callback);
            if(method.getReturnType()!=void.class || (method.getModifiers()&(Modifier.STATIC|Modifier.ABSTRACT))!=0)
                throw new NoSuchMethodException("Native audio play implementation changed");
            method.setAccessible(true);result.add(method);
        }
        if(result.isEmpty())throw new NoSuchMethodException("Native audio play implementations unresolved");
        return result;
    }
    List<Method> mediaPlayers(ClassLoader loader)throws ReflectiveOperationException {
        List<Method> result=new ArrayList<>();
        for(var entry:methods.entrySet())if(entry.getKey().startsWith("@nativeMediaPlayer:")) {
            DexGraph.Ref ref=entry.getValue();
            Method method=Class.forName(binary(ref.owner()),false,loader).getDeclaredMethod(ref.name());
            if(!method.getReturnType().getName().equals("android.media.MediaPlayer") || Modifier.isStatic(method.getModifiers()))
                throw new NoSuchMethodException("Native media accessor signature changed");
            method.setAccessible(true);result.add(method);
        }
        if(result.isEmpty())throw new NoSuchMethodException("Native media accessors unresolved");
        return result;
    }
    List<Field> speechDelegates(ClassLoader loader,Class<?> prepared)throws ReflectiveOperationException {
        List<Field> result=new ArrayList<>();
        for(var entry:fields.entrySet())if(entry.getKey().startsWith("@nativeSpeechDelegate:")) {
            var ref=entry.getValue();Field field=Class.forName(binary(ref.owner()),false,loader).getDeclaredField(ref.name());
            Class<?> value=field.getType();
            if(Modifier.isStatic(field.getModifiers()) || !(prepared.isAssignableFrom(value)||value.getName().equals("android.media.MediaPlayer")||value.isArray()&&prepared.isAssignableFrom(value.getComponentType())))throw new NoSuchFieldException("Native speech child signature changed");
            field.setAccessible(true);result.add(field);
        }
        return result;
    }
    Class<?> type(String logical,ClassLoader loader)throws ClassNotFoundException {
        String original="L"+logical.replace('.','/')+";",actual=types.get(original);
        if(actual==null)throw new ClassNotFoundException("Unresolved semantic type "+logical);
        return Class.forName(actual.substring(1,actual.length()-1).replace('/','.'),false,loader);
    }
    Method method(Class<?> owner,String name,Class<?> result,Class<?>... parameters)throws ReflectiveOperationException {
        String signature="("+String.join("",Arrays.stream(parameters).map(HostSymbols::descriptor).collect(java.util.stream.Collectors.toList()))+")"+descriptor(result);
        DexGraph.Ref ref=methods.get(descriptor(owner)+"|"+name+signature);
        if(ref==null||ref.kind()!='M')throw new NoSuchMethodException("Unresolved semantic method "+owner.getName()+"."+name+signature);
        Class<?> declaring=Class.forName(binary(ref.owner()),false,owner.getClassLoader());
        Method method=declaring.getDeclaredMethod(ref.name(),parameters);
        if(method.getReturnType()!=result||!Modifier.isStatic(method.getModifiers())&&!declaring.isAssignableFrom(owner))throw new NoSuchMethodException("Incompatible semantic method "+ref.key());
        method.setAccessible(true);return method;
    }
    Method guidedPublish(Class<?> owner,Class<?> route,Class<?> first,Class<?> second)throws ReflectiveOperationException {
        String semanticRole="b";
        try {return method(owner,semanticRole,boolean.class,route,first,second,boolean.class);}
        catch(NoSuchMethodException original) {
            DexGraph.Ref ref=methods.get("@guidedPublish");if(ref==null)throw original;
            String prefix="("+descriptor(route)+descriptor(first)+descriptor(second)+"Z";
            if(!ref.type().startsWith(prefix)||!ref.type().endsWith(")Z"))throw original;
            String extra=ref.type().substring(prefix.length(),ref.type().length()-2);
            if(!extra.matches("L[^;]+;"))throw original;
            ClassLoader loader=owner.getClassLoader();
            Class<?> declaring=Class.forName(binary(ref.owner()),false,loader);
            Class<?> context=Class.forName(binary(extra),false,loader);
            Method guided=declaring.getDeclaredMethod(ref.name(),route,first,second,boolean.class,context);
            if(guided.getReturnType()!=boolean.class||Modifier.isStatic(guided.getModifiers())||!declaring.isAssignableFrom(owner))throw original;
            guided.setAccessible(true);return guided;
        }
    }
    Field field(Class<?> owner,String name,Class<?> type)throws ReflectiveOperationException {
        DexGraph.Ref ref=fields.get(descriptor(owner)+"|"+name+descriptor(type));
        if(ref==null||ref.kind()!='F')throw new NoSuchFieldException("Unresolved semantic field "+owner.getName()+"."+name);
        Field field=Class.forName(binary(ref.owner()),false,owner.getClassLoader()).getDeclaredField(ref.name());
        if(field.getType()!=type||!Modifier.isStatic(field.getModifiers())&&!field.getDeclaringClass().isAssignableFrom(owner))throw new NoSuchFieldException("Incompatible semantic field "+ref.key());
        field.setAccessible(true);return field;
    }
    String logicalMethod(String logicalOwner,Method actual) {
        String signature="("+String.join("",Arrays.stream(actual.getParameterTypes()).map(HostSymbols::descriptor).collect(java.util.stream.Collectors.toList()))+")"+descriptor(actual.getReturnType());
        return logicalMethods.getOrDefault("L"+logicalOwner.replace('.','/')+";|"+actual.getName()+signature,"");
    }
    boolean hasLogicalMethod(String owner,String name){String prefix="L"+owner.replace('.','/')+";|";return logicalMethods.entrySet().stream().anyMatch(e->e.getKey().startsWith(prefix)&&e.getValue().equals(name));}
    int presence(String owner,String field)throws NoSuchFieldException {
        Integer bit=presence.get("L"+owner.replace('.','/')+";|"+field);if(bit==null)throw new NoSuchFieldException("Unresolved protobuf presence "+owner+"."+field);return bit;
    }
    private static String binary(String desc){return desc.substring(1,desc.length()-1).replace('/','.');}
    static String descriptor(Class<?> type) {
        if(type.isArray())return type.getName().replace('.','/');if(!type.isPrimitive())return "L"+type.getName().replace('.','/')+";";
        if(type==void.class)return "V";if(type==boolean.class)return "Z";if(type==int.class)return "I";if(type==double.class)return "D";
        if(type==float.class)return "F";if(type==long.class)return "J";if(type==byte.class)return "B";if(type==short.class)return "S";return "C";
    }
    Method carMethod(String role,ClassLoader loader,Class<?>... parameters)throws ReflectiveOperationException {
        var ref=methods.get("@car"+role);if(ref==null)throw new NoSuchMethodException("Car "+role+" unresolved");
        Method method=Class.forName(binary(ref.owner()),false,loader).getDeclaredMethod(ref.name(),parameters);
        String signature="("+String.join("",Arrays.stream(parameters).map(HostSymbols::descriptor).collect(java.util.stream.Collectors.toList()))+")"+descriptor(method.getReturnType());
        if(!signature.equals(ref.type())||Modifier.isStatic(method.getModifiers()))throw new NoSuchMethodException("Car signature changed");
        method.setAccessible(true);return method;
    }
    Field carRoot(ClassLoader loader)throws ReflectiveOperationException {
        return carField("Root",loader);
    }
    Field carField(String role,ClassLoader loader)throws ReflectiveOperationException {
        var ref=fields.get("@car"+role);if(ref==null)throw new NoSuchFieldException("Car "+role+" unresolved");
        Field field=Class.forName(binary(ref.owner()),false,loader).getDeclaredField(ref.name());
        if(!descriptor(field.getType()).equals(ref.type())||Modifier.isStatic(field.getModifiers()))throw new NoSuchFieldException("Car root changed");
        field.setAccessible(true);return field;
    }
    List<Method> carUpdates(ClassLoader loader,Class<?> wrapper)throws ReflectiveOperationException {
        List<Method> result=new ArrayList<>();
        for(int i=0;i<4;i++){if(!methods.containsKey("@carUpdate:"+i))break;result.add(carMethod("Update:"+i,loader,wrapper));}
        if(result.isEmpty())throw new NoSuchMethodException("Car guided updates unresolved");return result;
    }
    private void write(DataOutputStream out)throws IOException {
        out.writeInt(types.size());for(var e:types.entrySet()){out.writeUTF(e.getKey());out.writeUTF(e.getValue());}
        refs(out,methods);refs(out,fields);out.writeInt(logicalMethods.size());for(var e:logicalMethods.entrySet()){out.writeUTF(e.getKey());out.writeUTF(e.getValue());}
        out.writeInt(presence.size());for(var e:presence.entrySet()){out.writeUTF(e.getKey());out.writeInt(e.getValue());}
    }
    private static HostSymbols read(DataInputStream in)throws IOException {
        HostSymbols s=new HostSymbols(true);int n=count(in);for(int i=0;i<n;i++)s.types.put(in.readUTF(),in.readUTF());
        refs(in,s.methods);refs(in,s.fields);n=count(in);for(int i=0;i<n;i++)s.logicalMethods.put(in.readUTF(),in.readUTF());
        n=count(in);for(int i=0;i<n;i++)s.presence.put(in.readUTF(),in.readInt());return s;
    }
    private static int count(DataInputStream in)throws IOException{int n=in.readInt();if(n<0||n>100000)throw new IOException("Invalid cache count");return n;}
    private static void refs(DataOutputStream out,Map<String,DexGraph.Ref> refs)throws IOException {
        out.writeInt(refs.size());for(var e:refs.entrySet()){out.writeUTF(e.getKey());var r=e.getValue();out.writeChar(r.kind());out.writeUTF(r.owner());out.writeUTF(r.name());out.writeUTF(r.type());}
    }
    private static void refs(DataInputStream in,Map<String,DexGraph.Ref> refs)throws IOException {int n=count(in);for(int i=0;i<n;i++){String key=in.readUTF();refs.put(key,new DexGraph.Ref(in.readChar(),in.readUTF(),in.readUTF(),in.readUTF()));}}
}
