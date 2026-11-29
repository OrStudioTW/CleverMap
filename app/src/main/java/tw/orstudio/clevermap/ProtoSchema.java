package tw.orstudio.clevermap;

import java.util.*;

/** Lite RawMessageInfo field numbers/presence, not obfuscated Java field order. */
final class ProtoSchema {
    record Field(String identity,int presence) {}
    static Map<String,Field> decode(String info,Object[] objects) {
        Numbers n=new Numbers(info);int flags=n.next(),count=n.next();Map<String,Field> result=new HashMap<>();
        if(count==0)return result;
        int oneofs=n.next(),hasbits=n.next();for(int i=0;i<6;i++)n.next();
        for(int i=0;i<oneofs;i++) {
            result.put(name(objects[2*i]),new Field("oneof-value:"+i,-1));
            result.put(name(objects[2*i+1]),new Field("oneof-case:"+i,-1));
        }
        for(int i=0;i<hasbits;i++)result.put(name(objects[2*oneofs+i]),new Field("hasbits:"+i,-1));
        int position=2*oneofs+hasbits;
        for(int i=0;i<count;i++) {
            int number=n.next(),bits=n.next(),type=bits&255,presence=-1;
            boolean closed=(bits&0x800)!=0;
            if(type>=51) {n.next();int valueType=type-51;if(valueType==9||valueType==17||valueType==12&&closed)position++;}
            else {
                String field=name(objects[position++]);
                if(type==27||type==49||((type==12||type==30||type==44)&&closed))position++;
                else if(type==50){position++;if(closed)position++;}
                if((bits&0x1000)!=0)presence=n.next();
                if(result.put(field,new Field("wire:"+number+":"+type,presence))!=null)throw new IllegalArgumentException("Duplicate protobuf field");
            }
        }
        if(n.position!=info.length()||position!=objects.length)throw new IllegalArgumentException("Unsupported protobuf schema");
        return result;
    }
    private static String name(Object o){if(!(o instanceof String s))throw new IllegalArgumentException("Invalid protobuf field reference");return s;}
    private static final class Numbers {
        final String value;int position;Numbers(String value){this.value=value;}
        int next(){int next=value.charAt(position++),result=0,shift=0;while(next>=0xd800){result|=(next&8191)<<shift;shift+=13;if(shift>26)throw new IllegalArgumentException("Invalid protobuf integer");next=value.charAt(position++);}return result|(next<<shift);}
    }
}
