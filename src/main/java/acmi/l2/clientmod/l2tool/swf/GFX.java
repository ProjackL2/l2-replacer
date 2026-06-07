package acmi.l2.clientmod.l2tool.swf;

import static acmi.l2.clientmod.io.BufferUtil.getCompactInt;
import static acmi.l2.clientmod.io.ByteUtil.sizeOfCompactInt;

import acmi.l2.clientmod.l2tool.img.MipMapInfo;
import acmi.l2.clientmod.l2tool.img.Resource;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

public class GFX extends Resource {
    private GFX() {
    }

    public static acmi.l2.clientmod.l2tool.swf.GFX createFromData(byte[] data, MipMapInfo info) {
        acmi.l2.clientmod.l2tool.swf.GFX gfx = new acmi.l2.clientmod.l2tool.swf.GFX();
        gfx.setFormat(info.format);
        gfx.setName(info.name);

        ByteBuffer buffer = ByteBuffer.wrap(data);
        buffer.order(ByteOrder.LITTLE_ENDIAN);

        int nameTableIndex = getCompactInt(buffer);
        int version = getCompactInt(buffer);
        int serialSize = getCompactInt(buffer);

        int offset = 2 + sizeOfCompactInt(serialSize);
        byte[] gfxData = new byte[data.length - offset];
        buffer.get(gfxData, 0, data.length - offset);

        gfx.setData(new byte[][]{gfxData});
        return gfx;
    }

    public static acmi.l2.clientmod.l2tool.swf.GFX loadFromFile(File file) throws IOException {
        acmi.l2.clientmod.l2tool.swf.GFX gfx = new acmi.l2.clientmod.l2tool.swf.GFX();
        gfx.setFormat(Format.GFX);
        gfx.setName(file.getName().substring(0, file.getName().lastIndexOf('.')));
        byte[] gfxData = Files.readAllBytes(file.toPath());
        gfx.setData(new byte[][]{gfxData});
        return gfx;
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
