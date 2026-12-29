import java.io.*;
import java.nio.file.*;
import net.minecraftforge.srgutils.IMappingFile;
class Names {
 public static void main(String[] args)throws Exception {
  var srg = IMappingFile.load(new File(args[0]));
  var named = IMappingFile.load(new File(args[1]));
  srg.reverse().chain(named.reverse()).write(Path.of(args[2]), IMappingFile.Format.TSRG2,false);
 }
}
