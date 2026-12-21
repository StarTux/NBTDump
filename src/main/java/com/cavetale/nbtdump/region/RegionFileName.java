package com.cavetale.nbtdump.region;

/**
 * The region coordinates in a region file name: r.X.Z.mca.
 */
public record RegionFileName(int regionX, int regionZ) {
    /**
     * Parse a region file name.
     * @return the region file name, or null if the name is not one
     */
    public static RegionFileName parse(final String filename) {
        final String[] tokens = filename.split("\\.", 4);
        if (tokens.length != 4) return null;
        if (!"r".equals(tokens[0]) || !"mca".equals(tokens[3])) return null;
        try {
            return new RegionFileName(Integer.parseInt(tokens[1]), Integer.parseInt(tokens[2]));
        } catch (NumberFormatException nfe) {
            return null;
        }
    }

    @Override
    public String toString() {
        return "r." + regionX + "." + regionZ + ".mca";
    }
}
