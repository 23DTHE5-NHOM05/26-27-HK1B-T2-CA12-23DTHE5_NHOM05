package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network;

import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import javax.swing.SwingUtilities;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.FrameDecoder;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.Packet;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;

/**
 * Luồng nhận dữ liệu từ Server.
 *
 * <p>Đọc lần lượt các gói {@link PacketType#SCREEN_INFO},
 * {@link PacketType#FRAME}, {@link PacketType#FRAME_DELTA}, giải nén JPEG và
 * báo cho {@link Listener} trên luồng giao diện Swing. Gói
 * {@link PacketType#FRAME_DELTA} chỉ chứa vùng thay đổi; luồng vẽ vùng đó đè
 * lên khung gần nhất rồi báo khung đã ghép (Issue #36).</p>
 *
 * <p>Khi Server điều khiển ngược Client (Issue #45), luồng này nhận
 * {@link PacketType#CONTROL_START}, {@link PacketType#CONTROL_STOP} và các
 * gói sự kiện chuột/bàn phím từ Server để Client thực hiện bằng {@code Robot}.</p>
 */
public class FrameReceiver extends Thread {

    /**
     * Nhận kết quả nhận khung hình. Các hàm được gọi trên luồng giao diện Swing,
     * trừ các hàm sự kiện điều khiển ngược (được gọi trên luồng nhận để giảm độ trễ).
     */
    public interface Listener {

        void onScreenInfo(int width, int height);

        /**
         * Một khung hình đã giải nén xong và sẵn sàng hiển thị.
         *
         * @param image ảnh JPEG đã giải nén
         * @param compressedBytes kích thước gói FRAME nhận được (byte)
         * @param latencyNanos thời gian từ lúc nhận gói đến khi gọi hàm này
         * (gồm giải nén JPEG và chờ luồng giao diện), tính bằng nano giây
         */
        void onFrame(BufferedImage image, int compressedBytes, long latencyNanos);

        /**
         * Nhận nội dung clipboard Server gửi về (gói {@link PacketType#CLIPBOARD_DATA}).
         *
         * @param data dữ liệu thô (UTF-8) của gói clipboard; dùng
         * {@code ClipboardCodec.decode(data)} để đổi thành chuỗi
         */
        void onClipboardData(byte[] data);

        void onDisconnected(String reason);

        /** Server bắt đầu điều khiển Client (Issue #45). Gọi trên luồng giao diện. */
        default void onControlStart() {
        }

        /** Server dừng điều khiển Client (Issue #45). Gọi trên luồng giao diện. */
        default void onControlStop() {
        }

        /** Chuột Server di chuyển tới tọa độ trên màn hình Client. Gọi trên luồng nhận. */
        default void onRemoteMouseMove(int x, int y) {
        }

        default void onRemoteMousePress(int button) {
        }

        default void onRemoteMouseRelease(int button) {
        }

        default void onRemoteMouseWheel(int steps) {
        }

        default void onRemoteKeyPress(int keyCode) {
        }

        default void onRemoteKeyRelease(int keyCode) {
        }
    }

    private final DataInputStream in;
    private final Listener listener;
    private volatile boolean running = true;
    /** Bộ giải nén và ghép gói FRAME_DELTA dùng chung với Server (Issue #45). */
    private final FrameDecoder decoder = new FrameDecoder();

    public FrameReceiver(DataInputStream in, Listener listener) {
        super("FrameReceiver");
        this.in = in;
        this.listener = listener;
        setDaemon(true);
    }

    /**
     * Yêu cầu luồng dừng. Luồng sẽ thoát khi gói hiện tại đọc xong
     * hoặc khi kết nối bị đóng.
     */
    public void shutdown() {
        running = false;
    }

    @Override
    public void run() {
        String reason = "Đã ngắt kết nối";
        try {
            while (running) {
                Packet packet = PacketIO.readPacket(in);
                byte type = packet.type();
                if (type == PacketType.SCREEN_INFO) {
                    int[] size = PacketIO.toInts(packet.data());
                    if (size.length >= 2) {
                        int width = size[0];
                        int height = size[1];
                        SwingUtilities.invokeLater(() -> listener.onScreenInfo(width, height));
                    }
                } else if (type == PacketType.FRAME) {
                    long receivedNanos = System.nanoTime();
                    int compressedBytes = packet.data().length;
                    BufferedImage image = decoder.decodeFull(packet.data());
                    if (image != null) {
                        SwingUtilities.invokeLater(() -> {
                            long latencyNanos = System.nanoTime() - receivedNanos;
                            listener.onFrame(image, compressedBytes, latencyNanos);
                        });
                    }
                } else if (type == PacketType.FRAME_DELTA) {
                    long receivedNanos = System.nanoTime();
                    int compressedBytes = packet.data().length;
                    BufferedImage merged = decoder.mergeDelta(packet.data());
                    if (merged != null) {
                        SwingUtilities.invokeLater(() -> {
                            long latencyNanos = System.nanoTime() - receivedNanos;
                            listener.onFrame(merged, compressedBytes, latencyNanos);
                        });
                    }
                } else if (type == PacketType.CLIPBOARD_DATA) {
                    byte[] data = packet.data();
                    SwingUtilities.invokeLater(() -> listener.onClipboardData(data));
                } else if (type == PacketType.CONTROL_START) {
                    decoder.reset();
                    SwingUtilities.invokeLater(listener::onControlStart);
                } else if (type == PacketType.CONTROL_STOP) {
                    decoder.reset();
                    SwingUtilities.invokeLater(listener::onControlStop);
                } else {
                    handleRemoteInput(type, packet.data());
                }
            }
        } catch (EOFException e) {
            reason = "Server đã đóng kết nối";
        } catch (IOException e) {
            if (running) {
                reason = "Mất kết nối: " + e.getMessage();
            }
        } finally {
            running = false;
            if (listener != null) {
                String finalReason = reason;
                SwingUtilities.invokeLater(() -> listener.onDisconnected(finalReason));
            }
        }
    }

    /**
     * Xử lý gói sự kiện chuột/bàn phím Server gửi khi Server đang điều khiển
     * Client (Issue #45). Gọi trực tiếp trên luồng nhận.
     */
    private void handleRemoteInput(byte type, byte[] data) {
        if (listener == null) {
            return;
        }
        try {
            switch (type) {
                case PacketType.MOUSE_MOVE -> {
                    int[] xy = PacketIO.toInts(data);
                    if (xy.length == 2) {
                        listener.onRemoteMouseMove(xy[0], xy[1]);
                    }
                }
                case PacketType.MOUSE_PRESS -> {
                    int button = protocolButton(data);
                    if (button > 0) {
                        listener.onRemoteMousePress(button);
                    }
                }
                case PacketType.MOUSE_RELEASE -> {
                    int button = protocolButton(data);
                    if (button > 0) {
                        listener.onRemoteMouseRelease(button);
                    }
                }
                case PacketType.MOUSE_WHEEL -> {
                    int[] steps = PacketIO.toInts(data);
                    if (steps.length == 1) {
                        listener.onRemoteMouseWheel(steps[0]);
                    }
                }
                case PacketType.KEY_PRESS -> {
                    int[] key = PacketIO.toInts(data);
                    if (key.length == 1) {
                        listener.onRemoteKeyPress(key[0]);
                    }
                }
                case PacketType.KEY_RELEASE -> {
                    int[] key = PacketIO.toInts(data);
                    if (key.length == 1) {
                        listener.onRemoteKeyRelease(key[0]);
                    }
                }
                default -> {
                    // Bỏ qua gói không xác định.
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Gói sai định dạng hoặc Robot từ chối mã phím: bỏ qua gói này.
        }
    }

    /**
     * Đọc mã nút chuột: 1 byte (phiên bản hiện tại) hoặc 4 byte (phiên bản cũ).
     */
    private static int protocolButton(byte[] data) throws IOException {
        if (data.length == Byte.BYTES) {
            return data[0] & 0xFF;
        }
        if (data.length == Integer.BYTES) {
            return PacketIO.toInts(data)[0];
        }
        return 0;
    }
}
