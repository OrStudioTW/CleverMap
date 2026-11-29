package tw.orstudio.clevermap;

import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.*;
import java.io.*;
import java.util.*;

/** Independent desktop DEX reader, for generating semantic evidence and checking runtime parser parity. */
final class DexlibGraph {
    static DexGraph read(File apk)throws IOException {
        DexGraph graph=new DexGraph();var resources=ResourceNames.of(apk);Opcodes opcodes=Opcodes.getDefault();var container=DexFileFactory.loadDexContainer(apk,opcodes);
        for(String entry:container.getDexEntryNames())for(var cls:container.getEntry(entry).getDexFile().getClasses()) {
            List<DexGraph.Member> fields=new ArrayList<>(),methods=new ArrayList<>();
            for(var f:cls.getFields())fields.add(new DexGraph.Member(new DexGraph.Ref('F',f.getDefiningClass(),f.getName(),f.getType()),f.getAccessFlags(),"",0,List.of()));
            for(var m:cls.getMethods()) {
                String type="("+String.join("",m.getParameterTypes())+")"+m.getReturnType();
                CodeDigest digest=new CodeDigest(resources);List<DexGraph.Ref> refs=new ArrayList<>();int units=0;boolean supported=true;
                if(m.getImplementation()!=null)for(var instruction:m.getImplementation().getInstructions()) {
                    units+=instruction.getCodeUnits();digest.opcode(opcodes.getOpcodeValue(instruction.getOpcode())&0xffff);
                    if((opcodes.getOpcodeValue(instruction.getOpcode())&0xffff)>=0xfa&&(opcodes.getOpcodeValue(instruction.getOpcode())&0xffff)<0x100)supported=false;
                    if(instruction instanceof ReferenceInstruction r) {
                        var value=r.getReference();DexGraph.Ref ref=null;
                        if(value instanceof MethodReference v)ref=new DexGraph.Ref('M',v.getDefiningClass(),v.getName(),"("+String.join("",v.getParameterTypes())+")"+v.getReturnType());
                        else if(value instanceof FieldReference v)ref=new DexGraph.Ref('F',v.getDefiningClass(),v.getName(),v.getType());
                        else if(value instanceof TypeReference v)ref=new DexGraph.Ref('T',v.getType(),"","");
                        else if(value instanceof StringReference v){digest.string(v.getString(),cls.getType());refs.add(new DexGraph.Ref('S',"",v.getString(),""));}
                        if(ref!=null){refs.add(ref);digest.token(DexGraph.normalized(ref));}
                    }
                    if(instruction instanceof WideLiteralInstruction v)digest.literal(v.getWideLiteral());
                }
                methods.add(new DexGraph.Member(new DexGraph.Ref('M',m.getDefiningClass(),m.getName(),type),m.getAccessFlags(),units==0||!supported?"":digest.finish(),units,refs));
            }
            graph.add(new DexGraph.Type(cls.getType(),cls.getSuperclass(),cls.getInterfaces(),cls.getAccessFlags(),fields,methods));
        }
        return graph;
    }
}
