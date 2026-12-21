package com.cavetale.nbtdump;

import com.cavetale.nbtdump.region.RandomAccessRegionFile;
import com.github.steveice10.opennbt.NBTIO;
import com.github.steveice10.opennbt.conversion.ConverterRegistry;
import com.github.steveice10.opennbt.tag.builtin.Tag;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.File;
import java.io.InputStream;
import java.io.PrintStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPInputStream;

/**
 * Print tags from files or standard input as JSON, as the flags
 * say.
 */
final class TagPrinter {
    private final Flags flags;
    private final Gson gson;

    TagPrinter(final Flags flags) {
        this.flags = flags;
        final GsonBuilder builder = new GsonBuilder().disableHtmlEscaping();
        if (flags.pretty) builder.setPrettyPrinting();
        this.gson = builder.create();
    }

    void run() throws Exception {
        if (flags.paths != null) {
            for (String path : flags.paths) {
                File file = new File(path);
                if (!file.exists()) {
                    System.err.println("File not found: " + file);
                    continue;
                }
                PrintStream out = flags.outputPath != null
                    ? new PrintStream(new File(flags.outputPath + "/" + file.getName()))
                    : System.out;
                if (path.endsWith(".dat")) {
                    boolean gzip = flags.gzipSpecified ? flags.gzip : true;
                    boolean littleEndian = flags.endianSpecified ? flags.littleEndian : false;
                    Tag tag = NBTIO.readFile(file, gzip, littleEndian);
                    print(out, tag);
                } else if (path.endsWith(".mca")) {
                    try (RandomAccessRegionFile region = new RandomAccessRegionFile(file, "r")) {
                        if (region.isEmpty()) {
                            System.err.println(path + ": File is empty");
                            continue;
                        }
                        if (flags.chunkSpecified) {
                            final Tag tag = region.readChunkTag(flags.chunkX, flags.chunkZ);
                            print(out, tag);
                        } else {
                            for (int z = 0; z < 32; z += 1) {
                                for (int x = 0; x < 32; x += 1) {
                                    final Tag tag = region.readChunkTag(x, z);
                                    print(out, tag, (flags.printChunkCoords ? x + "," + z + "," : ""));
                                }
                            }
                        }
                    }
                } else {
                    Tag tag = NBTIO.readFile(file, flags.gzip, flags.littleEndian);
                    print(out, tag);
                }
                if (out != System.out) {
                    out.close();
                }
            }
        } else {
            InputStream inp = System.in;
            if (flags.gzip) inp = new GZIPInputStream(inp);
            boolean littleEndian = flags.endianSpecified ? flags.littleEndian : false;
            Tag tag = NBTIO.readTag(inp, littleEndian);
            print(System.out, tag);
        }
    }

    private void print(PrintStream out, Tag tag) {
        print(out, tag, "");
    }

    private void print(PrintStream out, Tag tag, String prefix) {
        if (tag == null) return;
        Object o = ConverterRegistry.convertToValue(tag);
        if (flags.conditions != null) {
            for (Condition condition : flags.conditions) {
                Object value = path(o, condition.path());
                switch (condition.comparison()) {
                case EQUAL:
                    if (!Objects.equals(condition.value(), value)) return;
                    break;
                case NOT_EQUAL:
                    if (Objects.equals(condition.value(), value)) return;
                    break;
                default: throw new IllegalStateException("comparison=" + condition.comparison());
                }
            }
        }
        if (flags.gets != null) {
            if (flags.gets.size() > 1) {
                Map<String, Object> omap = new HashMap<>();
                for (String pat : flags.gets) {
                    Object p = path(o, pat);
                    if (flags.skipEmpty) {
                        if (p == null) continue;
                        if (p instanceof Map map && map.isEmpty()) continue;
                        if (p instanceof List list && list.isEmpty()) continue;
                    }
                    omap.put(pat, p);
                }
                o = omap;
            } else {
                o = path(o, flags.gets.get(0));
            }
        }
        if (flags.skipEmpty) {
            if (o == null) return;
            if (o instanceof Map map && map.isEmpty()) return;
            if (o instanceof List list && list.isEmpty()) return;
        }
        out.println(prefix + gson.toJson(o));
    }

    private static Object path(Object current, String path) {
        Iterator<String> iter = Arrays.asList(path.split("\\.")).iterator();
        return path(current, iter);
    }

    private static Object path(Object current, Iterator<String> components) {
        if (!components.hasNext()) return current;
        if (current instanceof Map) {
            Map map = (Map) current;
            String it = components.next();
            return path(map.get(it), components);
        } else if (current instanceof List) {
            List list = (List) current;
            String it = components.next();
            int index = Integer.parseInt(it);
            return path(list.get(index), components);
        } else {
            return null;
        }
    }
}
