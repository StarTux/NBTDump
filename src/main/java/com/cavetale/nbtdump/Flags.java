package com.cavetale.nbtdump;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The parsed command line.
 */
final class Flags {
    boolean help;
    boolean chunkSpecified;
    int chunkX;
    int chunkZ;
    boolean pretty;
    List<String> paths;
    boolean gzipSpecified;
    boolean gzip;
    boolean endianSpecified;
    boolean littleEndian;
    List<String> gets;
    List<Condition> conditions;
    boolean skipEmpty;
    boolean printChunkCoords;
    String outputPath;
    String structures;
    String guessWorldBorder;
    String cutWorldBorder;
    int cutWorldBorderPadding;
    boolean simulate;
    boolean scriptDefined;
    String debugRegionFile;

    private void ensureSingleScript() {
        if (scriptDefined) {
            throw new IllegalArgumentException("Multiple scripts selected");
        }
        scriptDefined = true;
    }

    static Flags parse(Iterator<String> iter) {
        final Flags flags = new Flags();
        while (iter.hasNext()) {
            String it = iter.next();
            if (it.startsWith("--")) {
                if (it.length() < 4) {
                    throw new IllegalArgumentException("Invalid flag: " + it);
                }
                parseFlag(flags, iter, it.substring(2));
            } else if (it.startsWith("-")) {
                int max = it.length() - 1;
                for (int i = 1; i <= max; i += 1) {
                    parseFlag(flags, i == max ? iter : null, "" + it.charAt(i));
                }
            } else {
                if (flags.paths == null) flags.paths = new ArrayList<>();
                flags.paths.add(it);
                continue;
            }
        }
        return flags;
    }

    private static void parseFlag(Flags flags, Iterator<String> iter, String it) {
        switch (it) {
        case "h": case "help":
            flags.help = true;
            break;
        case "c": case "chunk":
            if (flags.chunkSpecified) {
                throw new IllegalArgumentException("Chunk selected more than once");
            }
            flags.chunkSpecified = true;
            flags.chunkX = Integer.parseInt(iter.next());
            flags.chunkZ = Integer.parseInt(iter.next());
            break;
        case "b": case "beauty":
            if (flags.pretty) {
                throw new IllegalArgumentException("Pretty printing set more than once");
            }
            flags.pretty = true;
            break;
        case "z": case "gzip":
            if (flags.gzipSpecified) {
                throw new IllegalArgumentException("Gzip set more than once");
            }
            flags.gzipSpecified = true;
            flags.gzip = true;
            break;
        case "Z": case "nogzip":
            if (flags.gzipSpecified) {
                throw new IllegalArgumentException("Gzip set more than once");
            }
            flags.gzipSpecified = true;
            flags.gzip = false;
            break;
        case "l": case "lendian":
            if (flags.endianSpecified) {
                throw new IllegalArgumentException("Endianness set more than once");
            }
            flags.endianSpecified = true;
            flags.littleEndian = true;
            break;
        case "g": case "get":
            if (flags.gets == null) flags.gets = new ArrayList<>();
            flags.gets.add(iter.next());
            break;
        case "e": case "eq": {
            if (flags.conditions == null) flags.conditions = new ArrayList<>();
            String path = iter.next();
            Gson gson = new Gson();
            Object value = gson.fromJson(iter.next(), Object.class);
            flags.conditions.add(new Condition(Condition.Comparison.EQUAL, path, value));
            break;
        }
        case "n": case "neq": {
            if (flags.conditions == null) flags.conditions = new ArrayList<>();
            String path = iter.next();
            Gson gson = new Gson();
            Object value = gson.fromJson(iter.next(), Object.class);
            flags.conditions.add(new Condition(Condition.Comparison.NOT_EQUAL, path, value));
            break;
        }
        case "s": case "skipempty":
            flags.skipEmpty = true;
            break;
        case "p": case "printchunkcoords":
            flags.printChunkCoords = true;
            break;
        case "o": case "output":
            if (flags.outputPath != null) {
                throw new IllegalArgumentException("Output path specified more than once");
            }
            flags.outputPath = iter.next();
            break;
        case "structures":
            flags.ensureSingleScript();
            flags.structures = iter.next();
            break;
        case "guessworldborder":
            flags.ensureSingleScript();
            flags.guessWorldBorder = iter.next();
            break;
        case "cutworldborder":
            flags.ensureSingleScript();
            flags.cutWorldBorder = iter.next();
            flags.cutWorldBorderPadding = Integer.parseInt(iter.next());
            break;
        case "simulate":
            flags.simulate = true;
            break;
        case "debugregionfile":
            flags.ensureSingleScript();
            flags.debugRegionFile = iter.next();
            break;
        default:
            throw new IllegalArgumentException("Invalid flag: " + it);
        }
    }
}
