package tw.orstudio.clevermap;

import java.nio.charset.StandardCharsets;
import java.security.*;

final class CodeDigest {
    private static final byte[][] OPCODES=new byte[0x301][];
    static {for(int i=0;i<OPCODES.length;i++)OPCODES[i]=(Integer.toString(i)+'\0').getBytes(StandardCharsets.UTF_8);}
    private final MessageDigest hash;
    // Android's digest provider crosses into native code on update. Batch instruction
    // tokens instead of crossing that boundary for every DEX opcode.
    private final byte[] buffer=new byte[4096];
    private int used;
    private final java.util.function.IntFunction<String> resources;
    CodeDigest(){this(id->null);}
    CodeDigest(java.util.function.IntFunction<String> resources) {this.resources=resources;try{hash=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}}
    void token(String value) {token(value.getBytes(StandardCharsets.UTF_8));}
    void token(byte[] value) {
        append(value);
        if(used==buffer.length)flush();
        buffer[used++]=0;
    }
    private void append(byte[] value) {
        if(value.length>buffer.length){flush();hash.update(value);return;}
        if(used+value.length>buffer.length)flush();
        System.arraycopy(value,0,buffer,used,value.length);used+=value.length;
    }
    private void flush(){if(used>0){hash.update(buffer,0,used);used=0;}}
    void opcode(int value){append(OPCODES[value]);}
    void literal(long value) {
        if((value&0xff000000L)==0x7f000000L){String name=resources.apply((int)value);token(name==null?"resource":"resource:"+name);}
        else token(Long.toString(value));
    }
    void string(String value,String owner) {token(value.equals(owner.substring(1,owner.length()-1))?"$self":value);}
    String finish() {flush();char[] hex="0123456789abcdef".toCharArray();StringBuilder b=new StringBuilder();for(byte v:hash.digest()){b.append(hex[(v&255)>>>4]);b.append(hex[v&15]);}return b.toString();}
}
