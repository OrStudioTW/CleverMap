package tw.orstudio.clevermap;

import java.util.*;

/** Restricted data-flow reader for generated BUILD_MESSAGE_INFO constants; never executes host code. */
final class ProtoRegisters {
    final Object[] registers;
    Object result;
    Map<String,ProtoSchema.Field> schema=Map.of();
    ProtoRegisters(int count){registers=new Object[count];}
    void instruction(int op,int word,int second,int third,DexGraph.Ref ref,String string,Long literal) {
        int a=word>>>8;
        if(literal!=null&&op>=0x12&&op<=0x15)registers[op==0x12?a&15:a]=literal.intValue();
        if(op==0x1a||op==0x1b)registers[a]=string;
        else if(op==0x1c)registers[a]=Boolean.TRUE;
        else if(op==0x07)registers[a&15]=registers[word>>>12];
        else if(op==0x08)registers[a]=registers[second];
        else if(op==0x09)registers[second]=registers[third];
        else if(op==0x0c)registers[a]=result;
        else if(op==0x23) {
            Object size=registers[word>>>12];int n=size instanceof Integer?(Integer)size:-1;
            registers[a&15]=n>=0&&n<4096?new Object[n]:null;
        } else if(op==0x24||op==0x25) {
            int[] args=arguments(op,word,third);Object[] array=new Object[args.length];for(int i=0;i<args.length;i++)array[i]=registers[args[i]];result=array;
        } else if(op==0x4d) {
            Object array=registers[second&255],index=registers[second>>>8];
            if(array instanceof Object[] values&&index instanceof Integer i&&i>=0&&i<values.length)values[i]=registers[a];
        } else if(op>=0x60&&op<=0x66)registers[a]=Boolean.TRUE;
        else if((op>=0x6e&&op<=0x72)||(op>=0x74&&op<=0x78)) {
            int[] args=arguments(op,word,third);
            if(ref!=null&&ref.type().contains("Ljava/lang/String;[Ljava/lang/Object;)")&&args.length==3
                    &&registers[args[1]] instanceof String info&&registers[args[2]] instanceof Object[] objects) {
                try{schema=ProtoSchema.decode(info,objects);}catch(IllegalArgumentException|IndexOutOfBoundsException ignored){schema=Map.of();}
            }
            result=Boolean.TRUE;
        }
    }
    private static int[] arguments(int op,int word,int third) {
        boolean range=op==0x25||op>=0x74;int count=range?word>>>8:word>>>12;int[] args=new int[count];
        for(int i=0;i<count;i++)args[i]=range?third+i:i<4?(third>>>(4*i))&15:(word>>>8)&15;return args;
    }
}
