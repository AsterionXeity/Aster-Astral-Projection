import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import net.fabricmc.accesswidener.*;
import net.fabricmc.mappingio.MappingReader;
import net.fabricmc.mappingio.tree.*;
import net.fabricmc.tinyremapper.*;
import net.fabricmc.tinyremapper.extension.mixin.MixinExtension;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.Remapper;

/** widen in.jar out.jar file.accesswidener | remap in.jar out.jar mappings.tiny file-in-jar.accesswidener classpath... */
public final class Remap {
    public static void main(String[] a) throws Exception {
        if (a[0].equals("widen")) widen(a[1], a[2], a[3]);
        else remap(a);
    }

    static void widen(String in, String out, String file) throws Exception {
        AccessWidener aw = new AccessWidener();
        try (BufferedReader r = Files.newBufferedReader(Path.of(file))) {
            new AccessWidenerReader(aw).read(r, "named");
        }
        Set<String> targets = aw.getTargets();
        try (ZipFile z = new ZipFile(in); ZipOutputStream o = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
            o.setLevel(1);
            for (ZipEntry e : Collections.list(z.entries())) {
                byte[] b = z.getInputStream(e).readAllBytes();
                String n = e.getName();
                if (n.endsWith(".class") && targets.contains(n.substring(0, n.length() - 6).replace('/', '.'))) {
                    ClassWriter w = new ClassWriter(0);
                    new ClassReader(b).accept(AccessWidenerClassVisitor.createClassVisitor(Opcodes.ASM9, w, aw), 0);
                    b = w.toByteArray();
                    System.out.println("widened " + n);
                }
                o.putNextEntry(new ZipEntry(n));
                o.write(b);
                o.closeEntry();
            }
        }
    }

    static void remap(String[] a) throws Exception {
        Path in = Path.of(a[1]), out = Path.of(a[2]), tiny = Path.of(a[3]);
        Files.deleteIfExists(out);
        TinyRemapper r = TinyRemapper.newRemapper().withMappings(TinyUtils.createTinyMappingProvider(tiny, "named", "intermediary"))
                .extension(new MixinExtension()).ignoreConflicts(true).build();
        try (OutputConsumerPath to = new OutputConsumerPath.Builder(out).build()) {
            to.addNonClassFiles(in, NonClassCopyMode.FIX_META_INF, r);
            for (int i = 5; i < a.length; i++) r.readClassPath(Path.of(a[i]));
            r.readInputs(in);
            r.apply(to);
        } finally {
            r.finish();
        }
        MemoryMappingTree tree = new MemoryMappingTree();
        MappingReader.read(tiny, tree);
        int from = tree.getNamespaceId("named"), dest = tree.getNamespaceId("intermediary");
        try (FileSystem fs = FileSystems.newFileSystem(out)) {
            Path p = fs.getPath(a[4]);
            AccessWidenerWriter w = new AccessWidenerWriter();
            try (BufferedReader br = Files.newBufferedReader(p)) {
                new AccessWidenerReader(new AccessWidenerRemapper(w, new Remapper() {
                    @Override public String map(String n) { return tree.mapClassName(n, from, dest); }
                    @Override public String mapMethodName(String o, String n, String d) {
                        MappingTree.MethodMapping m = tree.getMethod(o, n, d, from);
                        return m == null || m.getDstName(dest) == null ? n : m.getDstName(dest);
                    }
                    @Override public String mapFieldName(String o, String n, String d) {
                        MappingTree.FieldMapping m = tree.getField(o, n, d, from);
                        return m == null || m.getDstName(dest) == null ? n : m.getDstName(dest);
                    }
                }, "named", "intermediary")).read(br, "named");
            }
            Files.writeString(p, w.writeString());
        }
    }
}
