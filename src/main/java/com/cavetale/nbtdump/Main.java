package com.cavetale.nbtdump;

import com.cavetale.nbtdump.script.RegionFileDebugger;
import com.cavetale.nbtdump.script.StructureFinder;
import com.cavetale.nbtdump.script.WorldBorderCutter;
import com.cavetale.nbtdump.script.WorldBorderGuesser;
import java.io.File;
import java.io.PrintStream;
import java.util.Arrays;

public final class Main {
    private Main() { }

    public static void main(String[] args) throws Exception {
        final Flags flags;
        try {
            flags = Flags.parse(Arrays.asList(args).iterator());
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            printHelp(System.err);
            System.exit(1);
            return;
        }
        if (flags.help) {
            printHelp(System.out);
            System.exit(0);
            return;
        }
        if (flags.structures != null) {
            StructureFinder.run(new File(flags.structures));
        } else if (flags.guessWorldBorder != null) {
            WorldBorderGuesser.run(new File(flags.guessWorldBorder));
        } else if (flags.cutWorldBorder != null) {
            WorldBorderCutter.run(new File(flags.cutWorldBorder), flags.cutWorldBorderPadding, flags.simulate);
        } else if (flags.debugRegionFile != null) {
            RegionFileDebugger.run(new File(flags.debugRegionFile));
        } else {
            new TagPrinter(flags).run();
        }
        System.exit(0);
    }

    static void printHelp(PrintStream out) {
        out.println("Usage: java -jar NBTDump [OPTION] [FILE]");
        out.println("File Formats");
        out.println("  *.dat\t\tAssume gzip compressed NBT file");
        out.println("  *.mca\t\tAssume anvil file format");
        out.println("Options");
        out.println("  -h, --help\t\t\tPrint help and exit");
        out.println("  -c, --chunk <X> <Z>\t\tSpecify chunk index for anvil files");
        out.println("  -b, --beauty\t\t\tEnable pretty printing");
        out.println("  -z, --gzip\t\t\tEnable gzip decompression");
        out.println("  -Z, --nogzip\t\t\tDisable gzip decompression");
        out.println("  -l, --lendian\t\t\tUse little endian");
        out.println("  -g, --get\t\t\tGet a value (repeatable)");
        out.println("  -e, --eq <PATH> <VALUE>\tOnly print if value at PATH equals VALUE");
        out.println("  -n, --neq <PATH> <VALUE>\tOnly print if value at PATH differs from VALUE");
        out.println("  -s, --skipempty\t\tSkip empty or null tags");
        out.println("  -p, --printchunkcoords\tPrint chunk coordinates");
        out.println("  -o, --output\t\t\tPrint each file to an output folder");
        out.println("  --simulate\t\t\tSimulate only mode for invasive scripts");
        out.println("  --structures FOLDER\t\t(Script) Store world structures in SQLite");
        out.println("  --guessworldborder FOLDER\t(Script) Find non-empty chunks and suggest a world border");
        out.println("  --cutworldborder FOLDER PADDING\t(Script) Delete region files, delete chunks outside the world border");
        out.println("  --debugregionfile FILE\t(Script) Debug region file");
    }
}
