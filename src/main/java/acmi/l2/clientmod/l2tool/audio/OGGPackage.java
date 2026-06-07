package acmi.l2.clientmod.l2tool.audio;

import acmi.l2.clientmod.io.RandomAccess;
import acmi.l2.clientmod.io.RandomAccessFile;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class OGGPackage implements AutoCloseable {
    private static Charset defaultCharset = StandardCharsets.UTF_8;

    public RandomAccess file;

    public OGGPackage(File file, boolean readOnly) throws UncheckedIOException {
        this(new RandomAccessFile(file, readOnly, defaultCharset));
    }

    public OGGPackage(RandomAccessFile file) {
        this.file = Objects.requireNonNull(file);

        readHeader();
    }

    protected void readHeader() throws UncheckedIOException {
        file.setPosition(0);

        byte[] head = new byte[4];
        file.readFully(head, 0, 4);

        if (!Arrays.equals(head, new byte[]{'L', '2', 'S', 'D'}))
            throw new UncheckedIOException(new IOException("Not an L2 OGG file."));
    }

    public String toString() {
        return file.getName();
    }

    @Override
    public void close() throws UncheckedIOException {
        file.close();
    }
}
