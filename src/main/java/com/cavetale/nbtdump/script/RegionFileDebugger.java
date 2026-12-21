package com.cavetale.nbtdump.script;

import com.cavetale.nbtdump.region.RandomAccessRegionFile;
import com.cavetale.nbtdump.region.RegionFileHeader;
import java.io.File;

/**
 * Print the chunk and sector layout of a region file.
 */
public final class RegionFileDebugger {
    public static void run(final File file) throws Exception {
        try (RandomAccessRegionFile region = new RandomAccessRegionFile(file, "r")) {
            System.out.println("Region " + region.getRegionX() + " " + region.getRegionZ());
            final long length = region.length();
            System.out.println("Length " + length);
            final int sectorCount = (int) (length / RegionFileHeader.KIB);
            final int modulo = (int) (length % RegionFileHeader.KIB);
            System.out.println("Sectors " + sectorCount + " Mod " + modulo);
            final StringBuilder sectors = new StringBuilder(sectorCount);
            final char gap = '_';
            for (int i = 0; i < sectorCount; i += 1) {
                sectors.append(gap);
            }
            sectors.setCharAt(0, 'i');
            sectors.setCharAt(1, 'i');
            for (int z = 0; z < 32; z += 1) {
                final StringBuilder sb = new StringBuilder();
                for (int x = 0; x < 32; x += 1) {
                    final int location = region.getChunkLocation(x, z);
                    sb.append(location != 0 ? "XX" : "__");
                    if (location == 0) continue;
                    final int chunkOffset = RegionFileHeader.locationToOffset(location);
                    final int chunkLength = RegionFileHeader.locationToSectorCount(location);
                    for (int i = 0; i < chunkLength; i += 1) {
                        sectors.setCharAt(chunkOffset + i, 'O');
                    }
                }
                System.out.println(sb.toString());
            }
            int gaps = 0;
            for (int i = 0; i < sectorCount; i += 1) {
                if (sectors.charAt(i) == gap) gaps += 1;
            }
            System.out.println("Gaps " + gaps);
            final int lineLength = 64;
            for (int i = 0; i < sectorCount; i += lineLength) {
                System.out.println(sectors.substring(i, Math.min(sectorCount, i + lineLength)));
            }
        }
    }

    private RegionFileDebugger() { }
}
