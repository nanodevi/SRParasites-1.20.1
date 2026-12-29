import java.nio.file.*;
import java.util.zip.*;
import org.objectweb.asm.*;

// Mirror Forge 47's access transformer for BlockEntitySupplier on javac's classpath.
// These compile-only signatures never enter either distributable.
class ForgeAccess {
    public static void main(String[] args)throws Exception{
        String base="net/minecraft/world/level/block/entity/BlockEntityType";
        String supplier=base+"$BlockEntitySupplier";
        try(var src=new ZipFile(args[0])){
            for(String type:new String[]{base,supplier}){
                var in=new ClassReader(src.getInputStream(src.getEntry(type+".class")));
                var out=new ClassWriter(0);
                in.accept(new ClassVisitor(Opcodes.ASM9,out){
                    public void visitInnerClass(String name,String owner,String inner,int flags){
                        if(name.equals(supplier))flags=(flags&~(Opcodes.ACC_PRIVATE|Opcodes.ACC_PROTECTED))|Opcodes.ACC_PUBLIC;
                        super.visitInnerClass(name,owner,inner,flags);
                    }
                },0);
                var file=Path.of(args[1],type+".class");
                Files.createDirectories(file.getParent());
                Files.write(file,out.toByteArray());
            }
        }
    }
}
