package com.cavetale.nbtdump.script;

import com.cavetale.nbtdump.region.RandomAccessRegionFile;
import com.cavetale.nbtdump.region.WorldFolder;
import com.github.steveice10.opennbt.conversion.ConverterRegistry;
import com.github.steveice10.opennbt.tag.builtin.Tag;
import java.io.File;
import java.util.List;
import java.util.Map;

public final class WorldBorderGuesser {
    @SuppressWarnings("unchecked")
    public static void run(final File worldFolder) throws Exception {
        final File regionFolder = WorldFolder.findRegionFolder(worldFolder);
        if (regionFolder == null) {
            System.err.println("Region folder not found: " + worldFolder);
            return;
        }
        System.err.println("Using region folder: " + regionFolder);
        int west = Integer.MAX_VALUE;
        int east = Integer.MIN_VALUE;
        int north = Integer.MAX_VALUE;
        int south = Integer.MIN_VALUE;
        Vec2i westmost = new Vec2i(west, 0);
        Vec2i eastmost = new Vec2i(east, 0);
        Vec2i northmost = new Vec2i(0, north);
        Vec2i southmost = new Vec2i(0, south);
        for (File regionFile : WorldFolder.listRegionFiles(regionFolder)) {
            try (RandomAccessRegionFile region = new RandomAccessRegionFile(regionFile, "r")) {
                final int regionX = region.getRegionX();
                final int regionZ = region.getRegionZ();
                if (region.isEmpty()) {
                    System.err.println(regionFile + ": File is empty");
                    continue;
                }
                for (int z = 0; z < 32; z += 1) {
                    for (int x = 0; x < 32; x += 1) {
                        final Tag chunkTag = region.readChunkTag(x, z);
                        if (chunkTag == null) continue;
                        boolean chunkIsEmpty = true;
                        final Map<String, Object> tag = (Map<String, Object>) ConverterRegistry.convertToValue(chunkTag);
                        final List<Object> sections = (List<Object>) tag.get("sections");
                        for (int i = 0; i < sections.size(); i += 1) {
                            final Map<String, Object> section = (Map<String, Object>) sections.get(i);
                            final Map<String, Object> blockStates = (Map<String, Object>) section.get("block_states");
                            // Sections below and above the world only store light
                            if (blockStates == null) continue;
                            final List<Object> palette = (List<Object>) blockStates.get("palette");
                            if (palette.size() > 1) {
                                chunkIsEmpty = false;
                                break;
                            }
                            if (!"minecraft:air".equals(getBlockName(palette.get(0)))) {
                                chunkIsEmpty = false;
                                break;
                            }
                        }
                        if (chunkIsEmpty) {
                            continue;
                        }
                        final int chunkX = (regionX << 5) + x;
                        final int chunkZ = (regionZ << 5) + z;
                        if (chunkX < west) {
                            west = chunkX;
                            westmost = new Vec2i(chunkX, chunkZ);
                        }
                        if (chunkX > east) {
                            east = chunkX;
                            eastmost = new Vec2i(chunkX, chunkZ);
                        }
                        if (chunkZ < north) {
                            north = chunkZ;
                            northmost = new Vec2i(chunkX, chunkZ);
                        }
                        if (chunkZ > south) {
                            south = chunkZ;
                            southmost = new Vec2i(chunkX, chunkZ);
                        }
                    }
                }
            }
        }
        west = west << 4;
        east = (east << 4) + 15;
        north = north << 4;
        south = (south << 4) + 15;
        int centerX = (west + east) / 2;
        int centerZ = (north + south) / 2;
        int sizeX = east - west + 1;
        int sizeZ = south - north + 1;
        System.out.println("Guessing World Border");
        System.out.println(" x: " + west + " " + east);
        System.out.println(" z: " + north + " " + south);
        System.out.println(" center: " + centerX + " " + centerZ);
        System.out.println(" size: " + sizeX + " " + sizeZ);
        System.out.println("Extremes");
        System.out.println(" west: " + westmost + " " + westmost.toBlock());
        System.out.println(" east: " + eastmost + " " + eastmost.toBlock());
        System.out.println(" north: " + northmost + " " + northmost.toBlock());
        System.out.println(" south: " + southmost + " " + southmost.toBlock());
    }

    /**
     * Get the block name of a palette entry.  Older versions store a
     * compound with Name and Properties.  In 26.x, blocks without
     * properties are a plain string, others a compound with id and
     * properties.  Strings in a list which also contains compounds
     * are wrapped in a compound with an empty key.
     */
    @SuppressWarnings("unchecked")
    private static Object getBlockName(final Object paletteEntry) {
        if (!(paletteEntry instanceof Map)) return paletteEntry;
        final Map<String, Object> map = (Map<String, Object>) paletteEntry;
        for (String key : List.of("Name", "id", "")) {
            if (map.containsKey(key)) return map.get(key);
        }
        return null;
    }

    private record Vec2i(int x, int z) {
        @Override public String toString() {
            return "(" + x + "," + z + ")";
        }

        public Vec2i toBlock() {
            return new Vec2i(x() << 4, z() << 4);
        }
    }

    private WorldBorderGuesser() { }
}
