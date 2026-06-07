package acmi.l2.clientmod.l2tool.audio;

import acmi.l2.clientmod.l2tool.img.Resource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public class OGG extends Resource {
    private OGG() {
    }

    public static acmi.l2.clientmod.l2tool.audio.OGG loadFromFile(File file) throws IOException {
        acmi.l2.clientmod.l2tool.audio.OGG ogg = new acmi.l2.clientmod.l2tool.audio.OGG();
        ogg.setFormat(Format.OGG);
        ogg.setName(file.getName().substring(0, file.getName().lastIndexOf('.')));
        byte[] gfxData = Files.readAllBytes(file.toPath());
        ogg.setData(new byte[][]{gfxData});
        return ogg;
    }

    @Override
    public boolean isImage() {
        return false;
    }

    @Override
    public void write(File file) throws IOException {
        try (acmi.l2.clientmod.io.RandomAccessFile out = new acmi.l2.clientmod.io.RandomAccessFile(file, false, null)) {
            out.writeBytes(getData()[0]);
            out.trimToPosition();
        }
    }
}
