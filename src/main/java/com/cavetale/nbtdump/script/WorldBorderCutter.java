package com.cavetale.nbtdump.script;

import com.cavetale.nbtdump.region.RandomAccessRegionFile;
import com.cavetale.nbtdump.region.RegionFileName;
import com.cavetale.nbtdump.region.WorldFolder;
import com.github.steveice10.opennbt.NBTIO;
import com.github.steveice10.opennbt.conversion.ConverterRegistry;
import java.io.File;
import java.io.IOException;
import java.util.Map;

public final class WorldBorderCutter {
    public static void run(final File worldFolder, final int padding, final boolean simulate) throws Exception {
        final File regionFolder = WorldFolder.findRegionFolder(worldFolder);
        if (regionFolder == null) {
            System.err.println("Region folder not found: " + worldFolder);
            return;
        }
        final WorldBorder worldBorder = readWorldBorder(worldFolder, regionFolder);
        if (worldBorder == null) return;
        final double centerX = worldBorder.centerX();
        final double centerZ = worldBorder.centerZ();
        final double size = worldBorder.size();
        System.out.println("Center " + centerX + " " + centerZ);
        System.out.println("Size " + size);
        System.out.println("Simulate " + simulate);
        if (size >= 5.9E7) {
            System.err.println("World Border too large or not set");
            return;
        }
        final double sizeh = size * 0.5;
        final int west = (int) Math.floor(centerX - sizeh);
        final int east = (int) Math.ceil(centerX + sizeh);
        final int north = (int) Math.floor(centerZ - sizeh);
        final int south = (int) Math.ceil(centerZ + sizeh);
        final int westChunk = (west >> 4) - padding;
        final int eastChunk = (east >> 4) + padding;
        final int northChunk = (north >> 4) - padding;
        final int southChunk = (south >> 4) + padding;
        final int westRegion = westChunk >> 5;
        final int eastRegion = eastChunk >> 5;
        final int northRegion = northChunk >> 5;
        final int southRegion = southChunk >> 5;
        System.out.println("Using region folder: " + regionFolder);
        int deletedRegionFiles = 0;
        int erasedChunks = 0;
        for (File regionFile : WorldFolder.listRegionFiles(regionFolder)) {
            final RegionFileName name = RegionFileName.parse(regionFile.getName());
            final int regionX = name.regionX();
            final int regionZ = name.regionZ();
            if (regionX > westRegion && regionX < eastRegion && regionZ > northRegion && regionZ < southRegion) {
                continue;
            }
            if (regionX < westRegion || regionX > eastRegion || regionZ < northRegion || regionZ > southRegion) {
                System.out.println(regionFile.getName() + ": Deleting Region");
                if (!simulate) {
                    regionFile.delete();
                }
                deletedRegionFiles += 1;
                continue;
            }
            try (RandomAccessRegionFile region = new RandomAccessRegionFile(regionFile, "rw")) {
                if (region.isEmpty()) {
                    System.err.println(regionFile + ": File is empty");
                    continue;
                }
                for (int z = 0; z < 32; z += 1) {
                    for (int x = 0; x < 32; x += 1) {
                        final int chunkX = (regionX << 5) + x;
                        final int chunkZ = (regionZ << 5) + z;
                        if (chunkX >= westChunk && chunkX <= eastChunk && chunkZ >= northChunk && chunkZ <= southChunk) {
                            continue;
                        }
                        if (!region.hasChunk(x, z)) continue;
                        System.out.println(regionFile.getName() + ": Erasing Chunk " + chunkX + " " + chunkZ);
                        if (!simulate) {
                            region.eraseChunk(x, z);
                        }
                        erasedChunks += 1;
                    }
                }
            }
        }
        System.out.println("Done. Deleted " + deletedRegionFiles + " region files and erased " + erasedChunks + " chunks");
    }

    /**
     * Read the world border.  Recent versions store it in the data
     * folder next to the region folder, in 26.x in its minecraft
     * subfolder, older ones in level.dat.
     * @return the world border, or null if it was not found
     */
    @SuppressWarnings("unchecked")
    private static WorldBorder readWorldBorder(final File worldFolder, final File regionFolder) throws IOException {
        File borderFile = new File(regionFolder.getParentFile(), "data/minecraft/world_border.dat");
        if (!borderFile.exists()) {
            borderFile = new File(regionFolder.getParentFile(), "data/world_border.dat");
        }
        if (borderFile.exists()) {
            final Map<String, Object> root = (Map<String, Object>) ConverterRegistry.convertToValue(NBTIO.readFile(borderFile, true, false));
            final Map<String, Object> data = (Map<String, Object>) root.get("data");
            return new WorldBorder(((Number) data.get("center_x")).doubleValue(),
                                   ((Number) data.get("center_z")).doubleValue(),
                                   ((Number) data.get("size")).doubleValue());
        }
        final File levelDatFile = new File(worldFolder, "level.dat");
        if (!levelDatFile.exists()) {
            System.err.println("World border not found: " + borderFile + ", " + levelDatFile);
            return null;
        }
        final Map<String, Object> level = (Map<String, Object>) ConverterRegistry.convertToValue(NBTIO.readFile(levelDatFile, true, false));
        final Map<String, Object> levelData = (Map<String, Object>) level.get("Data");
        if (!(levelData.get("BorderSize") instanceof Number size)) {
            System.err.println("World border not found: " + borderFile + ", " + levelDatFile);
            return null;
        }
        return new WorldBorder(((Number) levelData.get("BorderCenterX")).doubleValue(),
                               ((Number) levelData.get("BorderCenterZ")).doubleValue(),
                               size.doubleValue());
    }

    private record WorldBorder(double centerX, double centerZ, double size) { }

    private WorldBorderCutter() { }
}
