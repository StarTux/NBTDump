package com.cavetale.nbtdump.region;

import com.github.steveice10.opennbt.NBTIO;
import com.github.steveice10.opennbt.tag.builtin.Tag;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * A region file with an underlying random access file.
 */
public final class RandomAccessRegionFile implements RegionFileHeader, AutoCloseable {
    private final File file;
    private final int regionX;
    private final int regionZ;
    private final RandomAccessFile raf;

    public RandomAccessRegionFile(final File file, final String mode) throws FileNotFoundException {
        final String filename = file.getName();
        final String[] tokens = filename.split("\\.", 4);
        if (tokens.length != 4) {
            throw new IllegalArgumentException("filename=" + filename);
        }
        if (!"r".equals(tokens[0]) || !"mca".equals(tokens[3])) {
            throw new IllegalArgumentException("filename=" + filename);
        }
        try {
            this.regionX = Integer.parseInt(tokens[1]);
            this.regionZ = Integer.parseInt(tokens[2]);
        } catch (NumberFormatException nfe) {
            throw new IllegalArgumentException("filename=" + filename, nfe);
        }
        this.file = file;
        this.raf = new RandomAccessFile(file, mode);
    }

    public File getFile() {
        return file;
    }

    public int getRegionX() {
        return regionX;
    }

    public int getRegionZ() {
        return regionZ;
    }

    public long length() {
        try {
            return raf.length();
        } catch (IOException ioe) {
            throw new UncheckedIOException(ioe);
        }
    }

    public boolean isEmpty() {
        return length() == 0L;
    }

    public int getChunkLocation(final int x, final int z) {
        try {
            return readChunkLocation(x, z);
        } catch (IOException ioe) {
            throw new UncheckedIOException(ioe);
        }
    }

    private int readChunkLocation(final int x, final int z) throws IOException {
        raf.seek(RegionFileHeader.getChunkLocationOffset(x, z));
        return raf.readInt();
    }

    @Override
    public boolean hasChunk(final int x, final int z) {
        return getChunkLocation(x, z) != 0;
    }

    @Override
    public int getChunkOffset(final int x, final int z) {
        return RegionFileHeader.locationToOffset(getChunkLocation(x, z));
    }

    @Override
    public int getChunkSectorCount(final int x, final int z) {
        return RegionFileHeader.locationToSectorCount(getChunkLocation(x, z));
    }

    @Override
    public int getChunkTimestamp(final int x, final int z) {
        final long offset = RegionFileHeader.getChunkTimestampOffset(x, z);
        try {
            raf.seek(offset);
            return raf.readInt();
        } catch (IOException ioe) {
            throw new UncheckedIOException(ioe);
        }
    }

    /**
     * Read and decompress the tag of a chunk.
     * @return the tag, or null if the chunk does not exist or its
     *   data are cut short
     */
    public Tag readChunkTag(final int x, final int z) throws IOException {
        final int location = readChunkLocation(x, z);
        if (location == 0) return null;
        raf.seek(RegionFileHeader.locationToOffset(location) * KIB);
        final int length = raf.readInt();
        final int compressionType = (int) raf.readByte();
        final byte[] compressed = new byte[length];
        int read = 0;
        while (read < length) {
            try {
                final int res = raf.read(compressed, read, length - read);
                if (res < 0) return null;
                read += res;
            } catch (Exception e) {
                System.err.println("read=" + read + " length=" + length);
                e.printStackTrace();
                return null;
            }
        }
        InputStream inp = new ByteArrayInputStream(compressed);
        if (compressionType == 1) {
            inp = new GZIPInputStream(inp);
        } else if (compressionType == 2) {
            inp = new InflaterInputStream(inp);
        }
        return NBTIO.readTag(inp);
    }

    /**
     * Remove a chunk from the header.  Its sectors stay in the file
     * until the server rewrites it.
     */
    public void eraseChunk(final int x, final int z) {
        try {
            raf.seek(RegionFileHeader.getChunkLocationOffset(x, z));
            raf.writeInt(0);
        } catch (IOException ioe) {
            throw new UncheckedIOException(ioe);
        }
    }

    @Override
    public void close() throws IOException {
        raf.close();
    }

    public void debug() throws IOException {
        System.out.println("Region " + regionX + " " + regionZ);
        final long length = raf.length();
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
                final int location = getChunkLocation(x, z);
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
