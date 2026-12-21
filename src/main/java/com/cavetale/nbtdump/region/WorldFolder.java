package com.cavetale.nbtdump.region;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Find the region files of a world folder.
 */
public final class WorldFolder {
    /**
     * Region folders of the overworld, the end, and the nether.  A
     * Bukkit world folder contains only one of them.
     */
    private static final List<String> REGION_FOLDER_PATHS = List.of("region", "DIM1/region", "DIM-1/region");

    /**
     * Find the region folder of a world.
     * @return the first region folder which exists, or null
     */
    public static File findRegionFolder(final File worldFolder) {
        for (String path : REGION_FOLDER_PATHS) {
            final File folder = new File(worldFolder, path);
            if (folder.exists()) return folder;
        }
        return null;
    }

    /**
     * List the files in a folder which are named like region files.
     */
    public static List<File> listRegionFiles(final File regionFolder) {
        final File[] files = regionFolder.listFiles();
        final List<File> result = new ArrayList<>();
        if (files == null) return result;
        for (File file : files) {
            if (RegionFileName.parse(file.getName()) != null) {
                result.add(file);
            }
        }
        return result;
    }

    private WorldFolder() { }
}
