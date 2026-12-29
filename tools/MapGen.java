import net.minecraftforge.srgutils.IMappingFile;
import java.io.File;
import java.nio.file.Paths;

// named(mojmap) -> obf (proguard) chained with obf -> srg (tsrg2 merged) gives named -> srg.
public class MapGen {
    public static void main(String[] a) throws Exception {
        IMappingFile moj = IMappingFile.load(new File(a[0]));   // proguard: named -> obf
        IMappingFile srg = IMappingFile.load(new File(a[1]));   // tsrg2: obf -> srg
        IMappingFile named2srg = moj.chain(srg);
        named2srg.write(Paths.get(a[2]), IMappingFile.Format.TSRG2, false);
        named2srg.reverse().write(Paths.get(a[3]), IMappingFile.Format.TSRG2, false);
        System.out.println("classes: " + named2srg.getClasses().size());
    }
}
