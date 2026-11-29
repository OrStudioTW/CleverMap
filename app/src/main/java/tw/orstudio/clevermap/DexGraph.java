package tw.orstudio.clevermap;

import java.io.*;
import java.util.*;

/** Identifier-independent DEX evidence shared by runtime resolution and desktop verification. */
final class DexGraph {
    record Ref(char kind,String owner,String name,String type) {
        String key() { return owner+"->"+name+type; }
    }
    record Member(Ref ref,int flags,String hash,int units,List<Ref> refs) {}
    record Scalar(Set<Long> literals,Set<Ref> writes) {}
    // Installed-code facts only; semantic templates do not serialize or grant these facts.
    final Map<String,Scalar> scalars=new HashMap<>();
    record Type(String name,String parent,List<String> interfaces,int flags,List<Member> fields,List<Member> methods) {}
    final Map<String,Type> types=new LinkedHashMap<>();
    final Map<String,List<Member>> hashes=new HashMap<>();
    static byte[] bytes(InputStream in)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int size;
        while((size=in.read(buffer))!=-1){if(out.size()>256*1024*1024-size)throw new IOException("DEX evidence too large");out.write(buffer,0,size);}return out.toByteArray();
    }
    void add(Type type) {
        Type previous=types.put(type.name,type);
        if(previous!=null)for(Member m:previous.methods)if(!m.hash.isEmpty()) {var values=hashes.get(m.hash);if(values!=null){values.remove(m);if(values.isEmpty())hashes.remove(m.hash);}}
        for (Member m:type.methods) if (!m.hash.isEmpty()) hashes.computeIfAbsent(m.hash,k->new ArrayList<>()).add(m);
    }
    Member declaration(Ref ref) {return declaration(ref,new HashSet<>());}
    private Member declaration(Ref ref,Set<String> seen) {
        Type t=types.get(ref.owner);if(t==null||!seen.add(ref.owner))return null;
        for(Member m:ref.kind=='F'?t.fields:t.methods)if(m.ref.name.equals(ref.name)&&m.ref.type.equals(ref.type))return m;
        List<String> parents=new ArrayList<>(t.interfaces);if(t.parent!=null)parents.add(t.parent);
        for(String p:parents){Member m=declaration(new Ref(ref.kind,p,ref.name,ref.type),seen);if(m!=null)return m;}return null;
    }
    boolean subtype(String type,String parent) {return subtype(type,parent,new HashSet<>());}
    private boolean subtype(String type,String parent,Set<String> seen) {
        if(type.equals(parent))return true;Type t=types.get(type);if(t==null||!seen.add(type))return false;
        if(t.parent!=null&&subtype(t.parent,parent,seen))return true;for(String i:t.interfaces)if(subtype(i,parent,seen))return true;return false;
    }
    static boolean stable(String type) { return type.startsWith("L") && type.contains("/"); }
    static boolean platform(String type) {return type.startsWith("Ljava/")||type.startsWith("Ljavax/")||type.startsWith("Landroid/");}
    static String shape(String text) {
        return text.indexOf('L')<0?text:descriptorShape(text);
    }
    private static String descriptorShape(String text) {
        StringBuilder b=new StringBuilder();
        for (int i=0;i<text.length();) {
            if (text.charAt(i)=='L') { int end=text.indexOf(';',i)+1;String t=text.substring(i,end);b.append(stable(t)?t:"L?;");i=end; }
            else b.append(text.charAt(i++));
        }
        return b.toString();
    }
    static String normalized(Ref ref) {
        if(ref.kind=='S')return ref.name;
        return shape(ref.owner)+"->"+(platform(ref.owner)||ref.name.startsWith("<")?ref.name:"?")+shape(ref.type);
    }
    static void write(DexGraph graph,OutputStream stream) throws IOException {
        DataOutputStream out=new DataOutputStream(stream);out.writeInt(0x434d5331);out.writeInt(graph.types.size());
        for (Type t:graph.types.values()) {
            out.writeUTF(t.name);out.writeUTF(t.parent==null?"":t.parent);strings(out,t.interfaces);out.writeInt(t.flags);
            members(out,t.fields);members(out,t.methods);
        }
        out.flush();
    }
    static DexGraph read(InputStream stream) throws IOException {
        DataInputStream in=new DataInputStream(stream);if(in.readInt()!=0x434d5331)throw new IOException("Unsupported symbol evidence");
        DexGraph graph=new DexGraph();int size=count(in);
        for(int i=0;i<size;i++) {String n=in.readUTF(),p=in.readUTF();List<String> interfaces=strings(in);int flags=in.readInt();
            graph.add(new Type(n,p.isEmpty()?null:p,interfaces,flags,members(in),members(in)));}
        return graph;
    }
    private static int count(DataInputStream in)throws IOException {int n=in.readInt();if(n<0||n>1000000)throw new IOException("Invalid evidence length");return n;}
    private static void strings(DataOutputStream out,List<String> values)throws IOException {out.writeInt(values.size());for(String v:values)out.writeUTF(v);}
    private static List<String> strings(DataInputStream in)throws IOException {int n=count(in);List<String> v=new ArrayList<>();for(int i=0;i<n;i++)v.add(in.readUTF());return v;}
    private static void ref(DataOutputStream out,Ref r)throws IOException {out.writeChar(r.kind);out.writeUTF(r.owner);out.writeUTF(r.name);out.writeUTF(r.type);}
    private static Ref ref(DataInputStream in)throws IOException {return new Ref(in.readChar(),in.readUTF(),in.readUTF(),in.readUTF());}
    private static void members(DataOutputStream out,List<Member> members)throws IOException {
        out.writeInt(members.size());for(Member m:members){ref(out,m.ref);out.writeInt(m.flags);out.writeUTF(m.hash);out.writeInt(m.units);out.writeInt(m.refs.size());for(Ref r:m.refs)ref(out,r);}
    }
    private static List<Member> members(DataInputStream in)throws IOException {
        int n=count(in);List<Member> members=new ArrayList<>();for(int i=0;i<n;i++) {
            Ref r=ref(in);int flags=in.readInt();String hash=in.readUTF();int units=in.readInt(),size=count(in);List<Ref> refs=new ArrayList<>();
            for(int j=0;j<size;j++)refs.add(ref(in));members.add(new Member(r,flags,hash,units,refs));}
        return members;
    }
}
