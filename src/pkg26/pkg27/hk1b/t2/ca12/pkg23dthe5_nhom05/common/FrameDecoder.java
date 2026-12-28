package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import javax.imageio.ImageIO;

/**
 * Giải nén khung hình JPEG và ghép vùng thay đổi của gói
 * {@link PacketType#FRAME_DELTA} lên khung gần nhất.
 *
 * <p>Dùng chung cho Client (nhận màn hình Server) và Server (nhận màn hình
 * Client khi Server điều khiển Client, Issue #45).</p>
 */
public final class FrameDecoder {

    private static final int DELTA_HEADER_BYTES = 4 * Integer.BYTES;

    /** Khung ảnh đầy đủ gần nhất, dùng để ghép các gói FRAME_DELTA. */
    private BufferedImage lastImage;

    /**
     * Xoá khung gần nhất (dùng khi đổi chiều điều khiển hoặc kết nối lại).
     */
    public void reset() {
        lastImage = null;
    }

    /**
     * Giải nén một gói {@link PacketType#FRAME} đầy đủ.
     *
     * @return ảnh đã giải nén, hoặc null nếu dữ liệu không phải ảnh hợp lệ
     */
    public BufferedImage decodeFull(byte[] data) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
        if (image != null) {
            lastImage = image;
        }
        return image;
    }

    /**
     * Ghép vùng thay đổi trong gói FRAME_DELTA lên khung gần nhất.
     *
     * @param data dữ liệu gói FRAME_DELTA: [x, y, rộng, cao] + JPEG vùng đổi
     * @return khung ảnh mới sau khi ghép, hoặc null nếu gói không hợp lệ
     */
    public BufferedImage mergeDelta(byte[] data) {
        BufferedImage previous = lastImage;
        if (previous == null || data == null || data.length <= DELTA_HEADER_BYTES) {
            return null;
        }
        try {
            int[] header = PacketIO.toInts(Arrays.copyOfRange(data, 0, DELTA_HEADER_BYTES));
            int x = header[0];
            int y = header[1];
            int width = header[2];
            int height = header[3];
            if (width <= 0 || height <= 0 || x < 0 || y < 0
                    || x + width > previous.getWidth()
                    || y + height > previous.getHeight()) {
                return null;
            }
            BufferedImage region = ImageIO.read(new ByteArrayInputStream(
                    data, DELTA_HEADER_BYTES, data.length - DELTA_HEADER_BYTES));
            if (region == null || region.getWidth() != width || region.getHeight() != height) {
                return null;
            }
            BufferedImage merged = new BufferedImage(previous.getWidth(),
                    previous.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = merged.createGraphics();
            g.drawImage(previous, 0, 0, null);
            g.drawImage(region, x, y, null);
            g.dispose();
            lastImage = merged;
            return merged;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
