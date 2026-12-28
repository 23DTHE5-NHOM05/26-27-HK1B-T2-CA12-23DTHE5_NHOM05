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
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.capture.ScreenCapture;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.network.FrameSender;

/**
 * Một Client đã xác thực đang kết nối với Server (Issue #45).
 *
 * <p>Chế độ bình thường: Server gửi màn hình của mình ({@link FrameSender}) và
 * nhận sự kiện chuột/bàn phím, clipboard từ Client.</p>
 *
 * <p>Chế độ Server điều khiển Client: Server gửi {@link PacketType#CONTROL_START},
 * tạm dừng gửi màn hình của mình, nhận {@code SCREEN_INFO}/{@code FRAME}/
 * {@code FRAME_DELTA} của Client để hiển thị và gửi sự kiện chuột/bàn phím tới
 * Client. Gói {@link PacketType#CONTROL_STOP} kết thúc chế độ này.</p>
 */
public final class ClientSession {

    /** Nhận sự kiện của một phiên Client. Có thể được gọi từ luồng nền. */
    public interface Listener {

        void onLog(String message);

        void onControlChanged(ClientSession session, boolean active);

        void onScreenInfo(ClientSession session, int width, int height);

        void onFrame(ClientSession session, BufferedImage image);

        void onClosed(ClientSession session, String reason);
    }

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final InputController.Session input;
    private final Listener listener;
    private final FrameSender screenSender;
    private final EventSender eventSender;
    private final FrameDecoder frameDecoder = new FrameDecoder();
    private final String peer;
    private volatile boolean controlActive;
    private volatile boolean running = true;

    ClientSession(Socket socket, DataInputStream in, DataOutputStream out,
            ScreenCapture capture, InputController.Session input, Listener listener) {
        this.socket = socket;
        this.in = in;
        this.out = out;
        this.input = input;
        this.listener = listener;
        this.peer = String.valueOf(socket.getRemoteSocketAddress());
        this.screenSender = new FrameSender(socket, capture, out);
        this.eventSender = new EventSender(out, error ->
                listener.onLog("Lỗi gửi sự kiện tới Client " + peer + ": " + error.getMessage()));
    }

    public String getPeer() {
        return peer;
    }

    public boolean isControlActive() {
        return controlActive;
    }

    /**
     * Chạy vòng lặp đọc gói từ Client cho tới khi mất kết nối. Phương thức
     * này chặn luồng gọi; luồng gửi màn hình của Server được khởi động bên trong.
     */
    public void receive() {
        screenSender.start();
        String reason = "Đã ngắt kết nối";
        try {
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
            controlActive = false;
            try {
                input.close();
            } catch (RuntimeException ignored) {
                // Không cần xử lý khi dọn phiên.
            }
            screenSender.shutdown();
            screenSender.interrupt();
            closeSocket();
            frameDecoder.reset();
            listener.onClosed(this, reason);
        }
    }

    /**
     * Bắt đầu điều khiển màn hình Client: tạm dừng gửi màn hình Server và gửi
     * {@link PacketType#CONTROL_START}.
     */
    public void startControl() throws IOException {
        if (!running) {
            throw new IOException("Client đã ngắt kết nối");
        }
        if (controlActive) {
            return;
        }
        screenSender.pause();
        controlActive = true;
        frameDecoder.reset();
        try {
            writeControl(PacketType.CONTROL_START);
        } catch (IOException e) {
            controlActive = false;
            screenSender.resumeSending();
            throw e;
        }
        listener.onControlChanged(this, true);
    }

    /**
     * Dừng điều khiển Client: gửi {@link PacketType#CONTROL_STOP} và cho Server
     * gửi màn hình của mình trở lại.
     */
    public void stopControl() throws IOException {
        if (!controlActive) {
            return;
        }
        controlActive = false;
        frameDecoder.reset();
        try {
            writeControl(PacketType.CONTROL_STOP);
        } catch (IOException e) {
            closeSocket();
            throw e;
        } finally {
            screenSender.resumeSending();
        }
        listener.onControlChanged(this, false);
    }

    /** Gửi di chuyển chuột tới Client khi Server đang điều khiển Client. */
    public void moveMouse(int x, int y) {
        if (controlActive) {
            eventSender.sendMouseMove(x, y);
        }
    }

    /** Gửi thao tác nhấn chuột tới Client. */
    public void pressMouse(int x, int y, int awtButton) {
        if (controlActive) {
            eventSender.sendMousePress(x, y, awtButton);
        }
    }

    /** Gửi thao tác nhả chuột tới Client. */
    public void releaseMouse(int x, int y, int awtButton) {
        if (controlActive) {
            eventSender.sendMouseRelease(x, y, awtButton);
        }
    }

    /** Gửi thao tác cuộn chuột tới Client. */
    public void wheel(int x, int y, int steps) {
        if (controlActive) {
            eventSender.sendMouseWheel(x, y, steps);
        }
    }

    /** Gửi thao tác nhấn phím tới Client. */
    public void keyPress(int keyCode) {
        if (controlActive) {
            eventSender.sendKeyPress(keyCode);
        }
    }

    /** Gửi thao tác nhả phím tới Client. */
    public void keyRelease(int keyCode) {
        if (controlActive) {
            eventSender.sendKeyRelease(keyCode);
        }
    }

    /** Đóng kết nối của Client này. */
    public void close() {
        running = false;
        closeSocket();
    }

    @Override
    public String toString() {
        return peer + (controlActive ? "  —  Server đang điều khiển" : "  —  Đang kết nối");
    }

    private void writeControl(byte type) throws IOException {
        synchronized (out) {
            PacketIO.writePacket(out, type, new byte[0]);
        }
    }

    private void handlePacket(Packet packet) {
        byte type = packet.type();
        byte[] data = packet.data();

        if (type == PacketType.CLIPBOARD_SET) {
            if (controlActive) {
                return;
            }
            try {
                ServerClipboard.setText(ClipboardCodec.decode(data));
                listener.onLog("Đã đặt clipboard máy Server từ Client (" + data.length + " byte)");
            } catch (IOException | RuntimeException e) {
                listener.onLog("Bỏ qua gói CLIPBOARD_SET không hợp lệ: " + e.getMessage());
            }
            return;
        }
        if (type == PacketType.CLIPBOARD_GET) {
            if (!controlActive) {
                sendClipboard();
            }
            return;
        }
        if (type == PacketType.SCREEN_INFO) {
            if (!controlActive) {
                return;
            }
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
            if (!controlActive) {
                return;
            }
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
            if (!controlActive) {
                return;
            }
            BufferedImage merged = frameDecoder.mergeDelta(data);
            if (merged != null) {
                listener.onFrame(this, merged);
            }
            return;
        }

        // Sự kiện chuột/bàn phím của Client chỉ áp dụng khi Server đang chia sẻ màn hình.
        if (controlActive) {
            return;
        }
        try {
            switch (type) {
                case PacketType.MOUSE_MOVE -> {
                    int[] xy = PacketIO.toInts(data);
                    if (xy.length == 2) {
                        input.moveMouse(xy[0], xy[1]);
                    }
                }
                case PacketType.MOUSE_PRESS -> {
                    int button = protocolButton(data);
                    if (button > 0) {
                        input.pressMouse(button);
                    }
                }
                case PacketType.MOUSE_RELEASE -> {
                    int button = protocolButton(data);
                    if (button > 0) {
                        input.releaseMouse(button);
                    }
                }
                case PacketType.MOUSE_WHEEL -> {
                    int[] steps = PacketIO.toInts(data);
                    if (steps.length == 1) {
                        input.scroll(steps[0]);
                    }
                }
                case PacketType.KEY_PRESS -> {
                    int[] key = PacketIO.toInts(data);
                    if (key.length == 1) {
                        input.pressKey(key[0]);
                    }
                }
                case PacketType.KEY_RELEASE -> {
                    int[] key = PacketIO.toInts(data);
                    if (key.length == 1) {
                        input.releaseKey(key[0]);
                    }
                }
                default -> {
                    // Bỏ qua loại gói không hỗ trợ.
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

    private void sendClipboard() {
        byte[] payload;
        try {
            payload = ClipboardCodec.encode(ServerClipboard.getText());
        } catch (IOException | RuntimeException e) {
            listener.onLog("Không đọc được clipboard máy Server: " + e.getMessage());
            payload = new byte[0];
        }
        try {
            synchronized (out) {
                PacketIO.writePacket(out, PacketType.CLIPBOARD_DATA, payload);
            }
            listener.onLog("Đã gửi clipboard máy Server cho Client (" + payload.length + " byte)");
        } catch (IOException e) {
            listener.onLog("Không gửi được clipboard: " + e.getMessage());
        }
    }

    private void closeSocket() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Không cần xử lý khi đóng kết nối.
        }
    }
}
