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
import java.nio.file.Files;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * A region file with an underlying random access file.
 */
public final class RandomAccessRegionFile implements RegionFileHeader, AutoCloseable {
    /** Compression type flag for chunks stored in an external .mcc file. */
    private static final int EXTERNAL_FLAG = 0x80;
    private final File file;
    private final int regionX;
    private final int regionZ;
    private final RandomAccessFile raf;

    public RandomAccessRegionFile(final File file, final String mode) throws FileNotFoundException {
        final RegionFileName name = RegionFileName.parse(file.getName());
        if (name == null) {
            throw new IllegalArgumentException("filename=" + file.getName());
        }
        this.regionX = name.regionX();
        this.regionZ = name.regionZ();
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
     * Read and decompress the tag of a chunk.  Oversized chunks are
     * read from their external .mcc file.
     * @return the tag, or null if the chunk does not exist or its
     *   data are cut short
     */
    public Tag readChunkTag(final int x, final int z) throws IOException {
        final int location = readChunkLocation(x, z);
        if (location == 0) return null;
        raf.seek(RegionFileHeader.locationToOffset(location) * KIB);
        // The length includes the compression type byte
        final int length = raf.readInt() - 1;
        final int compressionType = raf.readUnsignedByte();
        final byte[] compressed;
        if ((compressionType & EXTERNAL_FLAG) != 0) {
            final File externalFile = new File(file.getParentFile(),
                                               "c." + (regionX * 32 + x) + "." + (regionZ * 32 + z) + ".mcc");
            compressed = Files.readAllBytes(externalFile.toPath());
        } else {
            compressed = new byte[length];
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
        }
        final InputStream inp = new ByteArrayInputStream(compressed);
        return switch (compressionType & ~EXTERNAL_FLAG) {
        case 1 -> NBTIO.readTag(new GZIPInputStream(inp));
        case 2 -> NBTIO.readTag(new InflaterInputStream(inp));
        case 3 -> NBTIO.readTag(inp);
        default -> throw new IOException("Unsupported compression type " + compressionType
                                         + " in chunk " + x + " " + z + " of " + file);
        };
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
}
