package tw.orstudio.clevermap;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Reads installed code only. No class initialization, user-data reads, native scanner, or executable downloads. */
final class DexReader {
    private static final int[] WIDTHS=widths();
    private final byte[] data;
    private final String[] strings,types,protos;
    private final DexGraph.Ref[] fields,methods;
    private Map<String,ProtoSchema.Field> schema=Map.of();
    private final java.util.function.IntFunction<String> resources;
    private final CodeDigest digest;
    private final Map<DexGraph.Ref,byte[]> tokens=new HashMap<>();
    private final Map<String,DexGraph.Scalar> scalars=new HashMap<>();
    private DexReader(byte[] bytes,java.util.function.IntFunction<String> resources)throws IOException {
        data=bytes;this.resources=resources;digest=new CodeDigest(resources);
        if(data.length<112||data[0]!='d'||data[1]!='e'||data[2]!='x'||data[3]!='\n'||i32(32)!=data.length)throw new IOException("Unsupported DEX header");
        strings=new String[length(56)];int off=i32(60);
        for(int i=0;i<strings.length;i++)strings[i]=string(i32(off+4*i));
        types=new String[length(64)];off=i32(68);for(int i=0;i<types.length;i++)types[i]=strings[i32(off+4*i)];
        protos=new String[length(72)];off=i32(76);
        for(int i=0;i<protos.length;i++){int p=off+12*i;StringBuilder b=new StringBuilder("(");for(String t:typeList(i32(p+8)))b.append(t);protos[i]=b.append(')').append(types[i32(p+4)]).toString();}
        fields=new DexGraph.Ref[length(80)];off=i32(84);
        for(int i=0;i<fields.length;i++){int p=off+8*i;fields[i]=new DexGraph.Ref('F',types[u16(p)],strings[i32(p+4)],types[u16(p+2)]);}
        methods=new DexGraph.Ref[length(88)];off=i32(92);
        for(int i=0;i<methods.length;i++){int p=off+8*i;methods[i]=new DexGraph.Ref('M',types[u16(p)],strings[i32(p+4)],protos[u16(p+2)]);}
    }
    static DexGraph read(List<File> apks,Set<String> wantedHashes)throws IOException {
        return read(apks,wantedHashes,id->null);
    }
    static DexGraph read(List<File> apks,Set<String> wantedHashes,java.util.function.IntFunction<String> resources)throws IOException {
        DexGraph graph=new DexGraph();
        Map<Integer,String> names=new HashMap<>();java.util.function.IntFunction<String> cached=id->{if(!names.containsKey(id))names.put(id,resources.apply(id));return names.get(id);};
        try {
            for(File apk:apks)try(ZipFile zip=new ZipFile(apk)) {
                var entries=zip.entries();while(entries.hasMoreElements()) {
                    var entry=entries.nextElement();if(!entry.getName().matches("classes(?:[2-9][0-9]*|1[0-9]+)?\\.dex"))continue;
                    if(entry.getSize()<112||entry.getSize()>256*1024*1024)throw new IOException("Invalid DEX size");
                    byte[] bytes;try(InputStream in=zip.getInputStream(entry)){bytes=DexGraph.bytes(in);}
                    new DexReader(bytes,cached).add(graph,wantedHashes);
                }
            }
        }catch(IndexOutOfBoundsException|NegativeArraySizeException e){throw new IOException("Invalid DEX bounds",e);}
        return graph;
    }
    private void add(DexGraph graph,Set<String> wanted)throws IOException {
        int count=length(96),off=i32(100);
        for(int c=0;c<count;c++) {
            if(Thread.currentThread().isInterrupted())throw new IOException("DEX scan cancelled");
            int p=off+32*c;String name=types[i32(p)];int flags=i32(p+4),parent=i32(p+8),encoded=i32(p+24);
            List<DexGraph.Member> fs=new ArrayList<>(),ms=new ArrayList<>();
            schema=Map.of();
            if(encoded!=0) {
                Cursor cursor=new Cursor(encoded);int sf=cursor.uleb(),inf=cursor.uleb(),dm=cursor.uleb(),vm=cursor.uleb();
                for(int size:new int[]{sf,inf}) {int index=0;for(int i=0;i<size;i++){index+=cursor.uleb();int access=cursor.uleb();fs.add(new DexGraph.Member(fields[index],access,"",0,List.of()));}}
                for(int size:new int[]{dm,vm}) {int index=0;for(int i=0;i<size;i++) {index+=cursor.uleb();int access=cursor.uleb(),code=cursor.uleb();ms.add(body(methods[index],access,code,wanted));}}
            }
            var fieldSchema=schema;
            fs=fs.stream().map(f->{var info=fieldSchema.get(f.ref().name());return info==null?f:new DexGraph.Member(f.ref(),f.flags(),info.identity(),info.presence(),f.refs());}).collect(java.util.stream.Collectors.toList());
            if(graph.types.containsKey(name))throw new IOException("Duplicate installed DEX type");
            graph.add(new DexGraph.Type(name,parent==-1?null:types[parent],typeList(i32(p+12)),flags,fs,ms));
        }
        graph.scalars.putAll(scalars);
    }
    private DexGraph.Member body(DexGraph.Ref method,int flags,int code,Set<String> wanted)throws IOException {
        if(code==0)return new DexGraph.Member(method,flags,"",0,List.of());
        int size=i32(code+12),start=code+16;List<DexGraph.Ref> refs=new ArrayList<>();boolean supported=true;
        boolean scalar=method.type().equals("(F)V");
        Set<Long> literals=scalar?new HashSet<>():null;Set<DexGraph.Ref> writes=scalar?new HashSet<>():null;
        ProtoRegisters registers=method.name().equals("dynamicMethod")?new ProtoRegisters(u16(code)):null;
        for(int i=0;i<size;) {
            int word=u16(start+2*i),op=word&255,width=WIDTHS[op];int second=i+1<size?u16(start+2*i+2):0;
            if(op==0&&word!=0) {
                if(word==0x100)width=4+second*2;
                else if(word==0x200)width=2+second*4;
                else if(word==0x300)width=4+(int)(((long)second*Integer.toUnsignedLong(i32(start+2*i+4))+1)/2);
                else throw new IOException("Invalid DEX payload");
            }
            if(width<=0||width>size-i)throw new IOException("Unsupported DEX instruction");
            digest.opcode(op==0?word:op);DexGraph.Ref ref=null;
            String string=null;
            if(op==0x1a||op==0x1b){string=strings[op==0x1a?second:i32(start+2*i+2)];digest.string(string,method.owner());refs.add(new DexGraph.Ref('S',"",string,""));}
            else if(op==0x1c||op==0x1f||op==0x20||op==0x22||op==0x23||op==0x24||op==0x25)ref=new DexGraph.Ref('T',types[second],"","");
            else if(op>=0x52&&op<=0x6d)ref=fields[second];
            else if((op>=0x6e&&op<=0x72)||(op>=0x74&&op<=0x78))ref=methods[second];
            if(ref!=null){refs.add(ref);digest.token(tokens.computeIfAbsent(ref,r->DexGraph.normalized(r).getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
            if(scalar && op>=0x59 && op<=0x5f)writes.add(ref);
            Long literal=null;
            if(op==0x12)literal=(long)((word>>12)>=8?(word>>12)-16:word>>12);
            else if(op==0x13||op==0x16||op>=0xd0&&op<=0xd7)literal=(long)(short)second;
            else if(op==0x14||op==0x17)literal=(long)i32(start+2*i+2);
            else if(op==0x15)literal=(long)(second<<16);
            else if(op==0x18)literal=Integer.toUnsignedLong(i32(start+2*i+2))|((long)i32(start+2*i+6)<<32);
            else if(op==0x19)literal=(long)second<<48;
            else if(op>=0xd8&&op<=0xe2)literal=(long)(byte)(second>>8);
            if(literal!=null)digest.literal(literal);
            if(scalar && literal!=null)literals.add(literal);
            if(registers!=null)registers.instruction(op,word,second,width>=3?u16(start+2*i+4):0,ref,string,literal);
            if(op>=0xfa)supported=false; // Call-site/polymorphic operands need their own semantic model.
            i+=width;
        }
        String completed=digest.finish(),hash=supported?completed:"";
        if(registers!=null&&!registers.schema.isEmpty())schema=registers.schema;
        if(scalar)scalars.put(method.key(),new DexGraph.Scalar(literals,writes));
        boolean voiceLocale=refs.stream().anyMatch(r->r.kind()=='M'&&r.type().equals("()Ljava/util/Locale;"));
        boolean pointPartCaller=method.type().matches("\\(Ljava/util/List;L[^;]+;\\)L[^;]+;");
        boolean roadFactory=size>=200&&method.type().matches("\\(L[^;]+;I\\)L[^;]+;")
                &&refs.stream().anyMatch(r->r.kind()=='M'&&r.owner().equals("Landroid/util/SparseArray;")&&r.name().equals("get"))
                &&refs.stream().anyMatch(r->r.kind()=='M'&&r.name().equals("copyOnWrite"));
        return new DexGraph.Member(method,flags,hash,size,wanted==null||wanted.contains(hash)||scalar||method.name().equals("dynamicMethod")||voiceLocale||pointPartCaller||roadFactory||SpeechPlayerContract.retain(method,size,refs)||CarContract.retain(method,refs)?refs:refs.stream().filter(r->r.kind()=='S').collect(java.util.stream.Collectors.toList()));
    }
    private int length(int p)throws IOException {int n=i32(p);if(n<0||n>data.length/4)throw new IOException("Invalid DEX table length");return n;}
    private int u16(int p){return(data[p]&255)|((data[p+1]&255)<<8);}
    private int i32(int p){return u16(p)|(u16(p+2)<<16);}
    private List<String> typeList(int p)throws IOException {
        if(p==0)return List.of();int n=length(p);List<String> result=new ArrayList<>();for(int i=0;i<n;i++)result.add(types[u16(p+4+2*i)]);return result;
    }
    private String string(int p)throws IOException {
        Cursor cursor=new Cursor(p);int length=cursor.uleb();if(length<0||length>data.length)throw new IOException("Invalid DEX string");
        char[] chars=new char[length];int i=0;
        while(i<length) {
            int a=data[cursor.p++]&255;
            if(a==0)throw new IOException("Truncated DEX string");
            if(a<128)chars[i++]=(char)a;
            else if((a&0xe0)==0xc0)chars[i++]=(char)(((a&31)<<6)|(data[cursor.p++]&63));
            else if((a&0xf0)==0xe0){int b=data[cursor.p++]&63;chars[i++]=(char)(((a&15)<<12)|(b<<6)|(data[cursor.p++]&63));}
            else throw new IOException("Invalid modified UTF8");
        }
        if(data[cursor.p]!=0)throw new IOException("Unterminated DEX string");return new String(chars);
    }
    private final class Cursor {
        int p;Cursor(int p){this.p=p;}
        int uleb()throws IOException {int value=0;for(int shift=0;shift<35;shift+=7){int b=data[p++]&255;value|=(b&127)<<shift;if(b<128)return value;}throw new IOException("Invalid DEX uleb128");}
    }
    private static int[] widths() {
        int[] w=new int[256];Arrays.fill(w,1);
        for(int i:new int[]{2,5,8,0x13,0x15,0x16,0x19,0x1a,0x1c,0x1f,0x20,0x22,0x23,0x29,0xfe,0xff})w[i]=2;
        for(int i:new int[]{3,6,9,0x14,0x17,0x1b,0x24,0x25,0x26,0x2a,0x2b,0x2c,0xfc,0xfd})w[i]=3;
        w[0x18]=5;w[0xfa]=4;w[0xfb]=4;
        Arrays.fill(w,0x2d,0x3e,2);Arrays.fill(w,0x44,0x6e,2);Arrays.fill(w,0x6e,0x73,3);Arrays.fill(w,0x74,0x79,3);
        Arrays.fill(w,0x90,0xb0,2);Arrays.fill(w,0xd0,0xe3,2);Arrays.fill(w,0xe3,0xfa,0);return w;
    }
}
