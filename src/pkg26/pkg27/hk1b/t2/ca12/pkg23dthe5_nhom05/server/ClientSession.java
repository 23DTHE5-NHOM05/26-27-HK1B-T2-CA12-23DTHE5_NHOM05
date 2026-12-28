package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server;

import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.EventSender;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.ClipboardCodec;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.FrameDecoder;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.Packet;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;

/**
 * Một Client đã xác thực đang kết nối với Server (Issue #45, #47).
 *
 * <p>Server là bên điều khiển: ngay khi bắt đầu nhận phiên, Server gửi
 * {@link PacketType#CONTROL_START} để Client chia sẻ màn hình và nhận sự kiện
 * chuột/bàn phím từ Server. Server nhận {@code SCREEN_INFO}/{@code FRAME}/
 * {@code FRAME_DELTA} của Client để hiển thị. Client không điều khiển ngược
 * Server.</p>
 *
 * <p>Clipboard (Issue #49): Server gửi văn bản clipboard của mình bằng gói
 * {@link PacketType#CLIPBOARD_DATA}; nhận văn bản clipboard Client gửi lên
 * bằng gói {@link PacketType#CLIPBOARD_SET} và báo cho {@link Listener}.</p>
 */
public final class ClientSession {

    /** Nhận sự kiện của một phiên Client. Có thể được gọi từ luồng nền. */
    public interface Listener {

        void onLog(String message);

        void onScreenInfo(ClientSession session, int width, int height);

        void onFrame(ClientSession session, BufferedImage image);

        /** Nhận văn bản clipboard Client gửi lên (gói CLIPBOARD_SET, Issue #49). */
        void onClipboardFromClient(ClientSession session, String text);

        void onClosed(ClientSession session, String reason);
    }

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final Listener listener;
    private final EventSender eventSender;
    private final FrameDecoder frameDecoder = new FrameDecoder();
    private final String peer;
    private volatile boolean running = true;

    ClientSession(Socket socket, DataInputStream in, DataOutputStream out, Listener listener) {
        this.socket = socket;
        this.in = in;
        this.out = out;
        this.listener = listener;
        this.peer = String.valueOf(socket.getRemoteSocketAddress());
        this.eventSender = new EventSender(out, error ->
                listener.onLog("Lỗi gửi sự kiện tới Client " + peer + ": " + error.getMessage()));
    }

    public String getPeer() {
        return peer;
    }

    /**
     * Chạy vòng lặp điều khiển Client cho tới khi mất kết nối. Phương thức
     * này chặn luồng gọi: gửi {@link PacketType#CONTROL_START}, sau đó đọc
     * màn hình Client gửi lên và chuyển cho {@link Listener}.
     */
    public void receive() {
        String reason = "Đã ngắt kết nối";
        try {
            synchronized (out) {
                PacketIO.writePacket(out, PacketType.CONTROL_START, new byte[0]);
            }
            while (running) {
                Packet packet = PacketIO.readPacket(in);
                handlePacket(packet);
            }
        } catch (EOFException e) {
            reason = "Client đã đóng kết nối";
        } catch (IOException e) {
            if (running) {
                reason = "Mất kết nối: " + e.getMessage();
            }
        } finally {
            running = false;
            closeSocket();
            frameDecoder.reset();
            listener.onClosed(this, reason);
        }
    }

    /** Gửi di chuyển chuột tới Client. */
    public void moveMouse(int x, int y) {
        eventSender.sendMouseMove(x, y);
    }

    /** Gửi thao tác nhấn chuột tới Client. */
    public void pressMouse(int x, int y, int awtButton) {
        eventSender.sendMousePress(x, y, awtButton);
    }

    /** Gửi thao tác nhả chuột tới Client. */
    public void releaseMouse(int x, int y, int awtButton) {
        eventSender.sendMouseRelease(x, y, awtButton);
    }

    /** Gửi thao tác cuộn chuột tới Client. */
    public void wheel(int x, int y, int steps) {
        eventSender.sendMouseWheel(x, y, steps);
    }

    /** Gửi thao tác nhấn phím tới Client. */
    public void keyPress(int keyCode) {
        eventSender.sendKeyPress(keyCode);
    }

    /** Gửi thao tác nhả phím tới Client. */
    public void keyRelease(int keyCode) {
        eventSender.sendKeyRelease(keyCode);
    }

    /**
     * Gửi nội dung clipboard văn bản của Server tới Client (gói
     * {@link PacketType#CLIPBOARD_DATA}, Issue #49). Văn bản được mã hoá UTF-8
     * và giới hạn tối đa {@link ClipboardCodec#MAX_CLIPBOARD_BYTES} byte; văn
     * bản rỗng hoặc quá lớn bị bỏ qua, không ngắt kết nối.
     */
    public void sendClipboard(String text) {
        if (text == null || text.isEmpty() || !running) {
            return;
        }
        byte[] payload;
        try {
            payload = ClipboardCodec.encode(text);
        } catch (IOException e) {
            listener.onLog("Bỏ qua clipboard Server không hợp lệ: " + e.getMessage());
            return;
        }
        try {
            synchronized (out) {
                PacketIO.writePacket(out, PacketType.CLIPBOARD_DATA, payload);
            }
            listener.onLog("Đã gửi clipboard tới Client " + peer + " (" + payload.length + " byte)");
        } catch (IOException e) {
            if (running) {
                listener.onLog("Lỗi gửi clipboard tới Client " + peer + ": " + e.getMessage());
            }
        }
    }

    /** Đóng kết nối của Client này. */
    public void close() {
        running = false;
        closeSocket();
    }

    @Override
    public String toString() {
        return peer + "  —  Server đang điều khiển";
    }

    private void handlePacket(Packet packet) {
        byte type = packet.type();
        byte[] data = packet.data();
        if (type == PacketType.SCREEN_INFO) {
            try {
                int[] size = PacketIO.toInts(data);
                if (size.length >= 2 && size[0] > 0 && size[1] > 0) {
                    listener.onScreenInfo(this, size[0], size[1]);
                }
            } catch (IOException ignored) {
                // Bỏ qua gói sai định dạng.
            }
            return;
        }
        if (type == PacketType.FRAME) {
            try {
                BufferedImage image = frameDecoder.decodeFull(data);
                if (image != null) {
                    listener.onFrame(this, image);
                }
            } catch (IOException ignored) {
                // Bỏ qua ảnh hỏng.
            }
            return;
        }
        if (type == PacketType.FRAME_DELTA) {
            BufferedImage merged = frameDecoder.mergeDelta(data);
            if (merged != null) {
                listener.onFrame(this, merged);
            }
            return;
        }
        if (type == PacketType.CLIPBOARD_SET) {
            try {
                String text = ClipboardCodec.decode(data);
                if (!text.isEmpty()) {
                    listener.onClipboardFromClient(this, text);
                }
            } catch (IOException e) {
                listener.onLog("Bỏ qua clipboard Client không hợp lệ (" + peer + "): " + e.getMessage());
            }
            return;
        }
        // Client không điều khiển Server: bỏ qua mọi gói sự kiện chuột/phím Client gửi lên.
    }

    private void closeSocket() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Không cần xử lý khi đóng kết nối.
        }
    }
}
