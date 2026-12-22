package com.cavetale.nbtdump.script;

import com.cavetale.nbtdump.region.RandomAccessRegionFile;
import com.cavetale.nbtdump.region.WorldFolder;
import com.github.steveice10.opennbt.conversion.ConverterRegistry;
import com.github.steveice10.opennbt.tag.builtin.Tag;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Store the structures and chunk biomes of a world in its
 * structures.db file.
 */
public final class StructureFinder {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String SQL_INSERT_STRUCTURE = "INSERT INTO `structures`"
        + " (`type`, `chunk_x`, `chunk_z`, `ax`, `ay`, `az`, `bx`, `by`, `bz`, `json`, `discovered`)"
        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)";
    private static final String SQL_INSERT_REFERENCES = "INSERT INTO `struct_refs`"
        + " (`structure_id`, `region_x`, `region_z`)"
        + " VALUES ";
    private static final String SQL_INSERT_BIOMES = "INSERT INTO `biomes` (`chunk_x`, `chunk_z`, `biome`) VALUES ";
    private final PreparedStatement stmtStructure;
    private final Statement statement;
    private int regionFileCount;
    private int structureCount;

    private StructureFinder(final PreparedStatement stmtStructure, final Statement statement) {
        this.stmtStructure = stmtStructure;
        this.statement = statement;
    }

    public static void run(final File worldFolder) throws Exception {
        final File databaseFile = new File(worldFolder, "structures.db");
        Class.forName("org.sqlite.JDBC");
        final StructureFinder finder;
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile)) {
            createTables(connection);
            try (PreparedStatement stmtStructure = connection.prepareStatement(SQL_INSERT_STRUCTURE, Statement.RETURN_GENERATED_KEYS);
                 Statement statement = connection.createStatement()) {
                finder = new StructureFinder(stmtStructure, statement);
                finder.findInWorld(worldFolder);
            }
        }
        if (finder.regionFileCount == 0) {
            System.err.println("No region files found!");
            System.exit(1);
        }
        if (finder.structureCount == 0) {
            System.err.println("No structures found!");
            System.exit(1);
        }
    }

    private static void createTables(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS `structures` ("
                              + " `id` INTEGER PRIMARY KEY,"
                              + " `type` VARCHAR(255) NOT NULL,"
                              + " `chunk_x` INTEGER NOT NULL,"
                              + " `chunk_z` INTEGER NOT NULL,"
                              + " `ax` INTEGER NOT NULL,"
                              + " `ay` INTEGER NOT NULL,"
                              + " `az` INTEGER NOT NULL,"
                              + " `bx` INTEGER NOT NULL,"
                              + " `by` INTEGER NOT NULL,"
                              + " `bz` INTEGER NOT NULL,"
                              + " `json` TEXT NOT NULL,"
                              + " `discovered` INTEGER NOT NULL"
                              + ")");
            statement.execute("CREATE TABLE IF NOT EXISTS `struct_refs` ("
                              + " `id` INTEGER PRIMARY KEY,"
                              + " `structure_id` INTEGER NOT NULL,"
                              + " `region_x` INTEGER NOT NULL,"
                              + " `region_z` INTEGER NOT NULL,"
                              + " UNIQUE(`region_x`, `region_z`, `structure_id`)"
                              + ")");
            statement.execute("CREATE TABLE IF NOT EXISTS `biomes` ("
                              + " `id` INTEGER PRIMARY KEY,"
                              + " `chunk_x` INTEGER NOT NULL,"
                              + " `chunk_z` INTEGER NOT NULL,"
                              + " `biome` TEXT NOT NULL,"
                              + " UNIQUE(`chunk_x`, `chunk_z`) ON CONFLICT REPLACE"
                              + ")");
        }
    }

    private void findInWorld(final File worldFolder) throws IOException, SQLException {
        final File regionFolder = WorldFolder.findRegionFolder(worldFolder);
        if (regionFolder == null) return;
        final List<File> regionFiles = WorldFolder.listRegionFiles(regionFolder);
        for (File file : regionFiles) {
            try (RandomAccessRegionFile region = new RandomAccessRegionFile(file, "r")) {
                if (region.isEmpty()) {
                    System.err.println(file + ": File is empty");
                    continue;
                }
                regionFileCount += 1;
                findInRegion(region, regionFiles.size());
            }
        }
    }

    private void findInRegion(final RandomAccessRegionFile region, final int regionFileTotal) throws SQLException {
        final File file = region.getFile();
        int chunksPerRegion = 0;
        int structuresPerRegion = 0;
        int biomesPerRegion = 0;
        for (int z = 0; z < 32; z += 1) {
            final List<String> biomeValues = new ArrayList<>();
            for (int x = 0; x < 32; x += 1) {
                final Map<String, Object> chunkTag = readChunk(region, x, z);
                if (chunkTag == null) continue;
                chunksPerRegion += 1;
                if (!(chunkTag.get("xPos") instanceof Number xPosNumber)
                    || !(chunkTag.get("zPos") instanceof Number zPosNumber)) {
                    System.err.println(file + ": Chunk " + x + " " + z + ": Missing xPos or zPos,"
                                       + " DataVersion=" + chunkTag.get("DataVersion"));
                    continue;
                }
                final List<StructureStart> starts;
                final String biome;
                try {
                    starts = readStructureStarts(chunkTag);
                    biome = findTopBiome(chunkTag);
                } catch (RuntimeException re) {
                    System.err.println(file + ": Chunk " + x + " " + z + ": " + re
                                       + ", DataVersion=" + chunkTag.get("DataVersion"));
                    continue;
                }
                for (StructureStart start : starts) {
                    insertStructure(start);
                    structuresPerRegion += 1;
                    structureCount += 1;
                }
                if (biome != null) {
                    biomeValues.add("(" + xPosNumber.intValue() + ", " + zPosNumber.intValue() + ", '" + biome + "')");
                    biomesPerRegion += 1;
                }
            }
            if (!biomeValues.isEmpty()) {
                statement.execute(SQL_INSERT_BIOMES + String.join(", ", biomeValues));
            }
        }
        System.err.println("Region File " + file.getName()
                           + " " + regionFileCount + "/" + regionFileTotal
                           + " chunks:" + chunksPerRegion
                           + " structures:" + structuresPerRegion
                           + " biomes:" + biomesPerRegion);
    }

    /**
     * Read a chunk.
     * @return the chunk tag, or null if it is missing or unreadable
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> readChunk(final RandomAccessRegionFile region, final int x, final int z) {
        final Tag tag;
        try {
            tag = region.readChunkTag(x, z);
        } catch (IOException ioe) {
            System.err.println(region.getFile() + ": Chunk " + x + " " + z + ": " + ioe);
            return null;
        }
        if (tag == null) return null;
        return (Map<String, Object>) ConverterRegistry.convertToValue(tag);
    }

    /**
     * Read the structures which start in a chunk.  Their JSON keeps
     * only the id, bounding box, and children of every piece.
     * @throws IllegalStateException if the chunk is in an outdated
     *   format, or a structure has no pieces
     */
    @SuppressWarnings("unchecked")
    private static List<StructureStart> readStructureStarts(final Map<String, Object> chunkTag) {
        final Map<String, Object> structuresMap = (Map<String, Object>) chunkTag.get("structures");
        if (structuresMap == null) return List.of();
        final Map<String, Object> starts = (Map<String, Object>) structuresMap.get("starts");
        if (starts == null) return List.of();
        final List<StructureStart> result = new ArrayList<>();
        for (Map.Entry<String, Object> entry : starts.entrySet()) {
            final Map<String, Object> structureMap = (Map<String, Object>) entry.getValue();
            final String key = (String) structureMap.get("id");
            if (key == null || key.equals("INVALID")) continue;
            if (!key.equals(entry.getKey())) {
                throw new IllegalStateException("Structure key " + entry.getKey() + " != " + key);
            }
            BoundingBox boundingBox = BoundingBox.EMPTY;
            for (Map<String, Object> childMap : (List<Map<String, Object>>) structureMap.get("Children")) {
                childMap.keySet().removeIf(k -> !k.equals("id") && !k.equals("Children") && !k.equals("BB"));
                final int[] childBoundingBox = (int[]) childMap.get("BB");
                if (childBoundingBox == null) continue;
                boundingBox = boundingBox.union(BoundingBox.of(childBoundingBox));
            }
            if (boundingBox.equals(BoundingBox.EMPTY)) {
                throw new IllegalStateException("Structure without pieces: " + key);
            }
            final int chunkX = ((Number) structureMap.get("ChunkX")).intValue();
            final int chunkZ = ((Number) structureMap.get("ChunkZ")).intValue();
            structureMap.keySet().removeIf(k -> !k.equals("id") && !k.equals("Children"));
            result.add(new StructureStart(key, chunkX, chunkZ, boundingBox, GSON.toJson(structureMap)));
        }
        return result;
    }

    /**
     * Insert a structure, and a reference in every region file which
     * its bounding box touches.
     */
    private void insertStructure(final StructureStart start) throws SQLException {
        final BoundingBox boundingBox = start.boundingBox();
        stmtStructure.setString(1, start.type());
        stmtStructure.setInt(2, start.chunkX());
        stmtStructure.setInt(3, start.chunkZ());
        stmtStructure.setInt(4, boundingBox.ax());
        stmtStructure.setInt(5, boundingBox.ay());
        stmtStructure.setInt(6, boundingBox.az());
        stmtStructure.setInt(7, boundingBox.bx());
        stmtStructure.setInt(8, boundingBox.by());
        stmtStructure.setInt(9, boundingBox.bz());
        stmtStructure.setString(10, start.json());
        stmtStructure.executeUpdate();
        final int structureId;
        try (ResultSet generatedKeys = stmtStructure.getGeneratedKeys()) {
            if (!generatedKeys.next()) throw new IllegalStateException("No id: " + start.json());
            structureId = generatedKeys.getInt(1);
        }
        final List<String> values = new ArrayList<>();
        for (int regionZ = boundingBox.az() >> 9; regionZ <= boundingBox.bz() >> 9; regionZ += 1) {
            for (int regionX = boundingBox.ax() >> 9; regionX <= boundingBox.bx() >> 9; regionX += 1) {
                values.add("(" + structureId + "," + regionX + "," + regionZ + ")");
            }
        }
        statement.execute(SQL_INSERT_REFERENCES + String.join(", ", values));
    }

    /**
     * Pick the biome which appears in the most section palettes of a
     * chunk.
     * @return the biome without the minecraft namespace, or null if
     *   the chunk has no biomes
     */
    @SuppressWarnings("unchecked")
    private static String findTopBiome(final Map<String, Object> chunkTag) {
        final List<Map<String, Object>> sectionList = (List<Map<String, Object>>) chunkTag.get("sections");
        if (sectionList == null) return null;
        final Map<String, Integer> biomeCount = new HashMap<>();
        for (Map<String, Object> sectionMap : sectionList) {
            final Map<String, Object> biomesMap = (Map<String, Object>) sectionMap.get("biomes");
            if (biomesMap == null) continue;
            final List<String> palette = (List<String>) biomesMap.get("palette");
            if (palette == null) continue;
            for (String p : palette) {
                biomeCount.put(p, biomeCount.getOrDefault(p, 0) + 1);
            }
        }
        String topBiome = null;
        int topCount = 0;
        for (Map.Entry<String, Integer> entry : biomeCount.entrySet()) {
            final int count = entry.getValue();
            if (count > topCount) {
                topBiome = entry.getKey();
                topCount = count;
            }
        }
        if (topBiome != null && topBiome.startsWith("minecraft:")) {
            topBiome = topBiome.substring(10);
        }
        return topBiome;
    }

    private record StructureStart(String type, int chunkX, int chunkZ, BoundingBox boundingBox, String json) { }

    private record BoundingBox(int ax, int ay, int az, int bx, int by, int bz) {
        /**
         * Contains nothing, and leaves any box unchanged in a union.
         */
        static final BoundingBox EMPTY = new BoundingBox(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE,
                                                         Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);

        static BoundingBox of(final int[] array) {
            return new BoundingBox(array[0], array[1], array[2], array[3], array[4], array[5]);
        }

        BoundingBox union(final BoundingBox other) {
            return new BoundingBox(Math.min(ax, other.ax), Math.min(ay, other.ay), Math.min(az, other.az),
                                   Math.max(bx, other.bx), Math.max(by, other.by), Math.max(bz, other.bz));
        }
    }
}
