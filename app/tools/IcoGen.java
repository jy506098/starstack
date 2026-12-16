import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;

/**
 * icon.png（其实是 JPEG）→ icon.ico（经典 BMP 帧）。
 *
 * <p>csc 的 /win32icon 只认 BMP 帧的 ico，PNG 帧会报「数据无效」；
 * jpackage 生成的 StarStack.ico 可以拿来做参照。
 *
 * 用法: java -cp <dir> IcoGen <icon.png> <icon.ico>
 */
public class IcoGen {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        System.out.println("source: " + src.getWidth() + "x" + src.getHeight());
        int[] sizes = {16, 24, 32, 48, 64};
        byte[][] blobs = new byte[sizes.length][];
        for (int i = 0; i < sizes.length; i++) {
            int s = sizes[i];
            BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
            var g = img.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, s, s, null);
            g.dispose();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            DataOutputStream d = new DataOutputStream(bo);
            d.writeInt(40);                 // biSize
            d.writeInt(s);                  // biWidth
            d.writeInt(s * 2);              // biHeight（XOR + AND）
            d.writeShort(1);                // biPlanes
            d.writeShort(32);               // biBitCount
            d.writeInt(0);                  // biCompression = BI_RGB
            d.writeInt(s * s * 4);          // biSizeImage
            d.writeInt(0); d.writeInt(0);    // ppm
            d.writeInt(0); d.writeInt(0);    // clrUsed / clrImportant
            for (int y = s - 1; y >= 0; y--) {          // 自底向上
                for (int x = 0; x < s; x++) {
                    int p = img.getRGB(x, y);
                    d.writeByte(p & 0xFF);
                    d.writeByte((p >> 8) & 0xFF);
                    d.writeByte((p >> 16) & 0xFF);
                    d.writeByte((p >>> 24) & 0xFF);
                }
            }
            int rowBytes = ((s + 31) / 32) * 4;         // AND 掩码，每行 4 字节对齐
            for (int y = 0; y < s; y++) d.write(new byte[rowBytes]);
            d.flush();
            blobs[i] = bo.toByteArray();
        }
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(a[1]))) {
            out.writeShort(0); out.writeShort(1); out.writeShort(sizes.length);
            int offset = 6 + 16 * sizes.length;
            for (int i = 0; i < sizes.length; i++) {
                out.writeByte(sizes[i]); out.writeByte(sizes[i]);
                out.writeByte(0); out.writeByte(0);
                out.writeShort(1); out.writeShort(32);
                out.writeInt(blobs[i].length); out.writeInt(offset);
                offset += blobs[i].length;
            }
            for (int i = 0; i < sizes.length; i++) out.write(blobs[i]);
        }
        System.out.println("wrote " + a[1] + " (" + new File(a[1]).length() + " bytes)");
    }
}
