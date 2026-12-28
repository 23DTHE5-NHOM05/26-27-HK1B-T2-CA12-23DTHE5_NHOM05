package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Logger;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.ClipboardCodec;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;

/**
 * Đọc và kiểm tra các gói sự kiện của một Client.
 *
 * <p>Cũng xử lý gói clipboard: {@link PacketType#CLIPBOARD_SET} đặt nội dung
 * clipboard của máy Server, {@link PacketType#CLIPBOARD_GET} được trả lời bằng
 * gói {@link PacketType#CLIPBOARD_DATA}. Gói trả lời được ghi qua cùng luồng
 * gửi với {@code FrameSender}; mọi lệnh ghi đều khoá trên đối tượng
 * {@code out} để gói clipboard và gói FRAME không xen nhau.</p>
 */
final class EventReceiver {

    private static final Logger LOG = Logger.getLogger(EventReceiver.class.getName());

    private final DataInputStream in;
    private final InputController.Session input;
    private final DataOutputStream out;

    EventReceiver(InputStream in, InputController.Session input) {
        this(in, input, null);
    }

    EventReceiver(InputStream in, InputController.Session input, DataOutputStream out) {
        this.in = new DataInputStream(new BufferedInputStream(in));
        this.input = input;
        this.out = out;
    }

    void receive() throws IOException {
        int type;
        while ((type = in.read()) != -1) {
            int length = in.readInt();
            if (length < 0 || length > PacketIO.MAX_PAYLOAD_SIZE) {
                throw new IOException("Độ dài gói không hợp lệ: " + length);
            }

            if (type == PacketType.CLIPBOARD_SET) {
                byte[] data = in.readNBytes(length);
                try {
                    ServerClipboard.setText(ClipboardCodec.decode(data));
                    LOG.info("Đã đặt clipboard máy Server từ Client (" + data.length + " byte)");
                } catch (IOException | RuntimeException e) {
                    LOG.warning("Bỏ qua gói CLIPBOARD_SET không hợp lệ: " + e.getMessage());
                }
                continue;
            }
            if (type == PacketType.CLIPBOARD_GET) {
                in.skipNBytes(length);
                sendClipboard();
                continue;
            }

            int expectedLength = switch (type) {
                case PacketType.MOUSE_MOVE -> 2 * Integer.BYTES;
                // Client gửi mã nút 1 byte. Vẫn nhận mã int của phiên bản cũ.
                case PacketType.MOUSE_PRESS, PacketType.MOUSE_RELEASE ->
                        length == Byte.BYTES ? Byte.BYTES : Integer.BYTES;
                case PacketType.MOUSE_WHEEL,
                        PacketType.KEY_PRESS, PacketType.KEY_RELEASE -> Integer.BYTES;
                default -> -1;
            };
            if (length != expectedLength) {
                in.skipNBytes(length);
                continue;
            }

            int value = length == Byte.BYTES ? in.readUnsignedByte() : in.readInt();
            try {
                switch (type) {
                    case PacketType.MOUSE_MOVE -> input.moveMouse(value, in.readInt());
                    case PacketType.MOUSE_PRESS -> input.pressMouse(value);
                    case PacketType.MOUSE_RELEASE -> input.releaseMouse(value);
                    case PacketType.MOUSE_WHEEL -> input.scroll(value);
                    case PacketType.KEY_PRESS -> input.pressKey(value);
                    case PacketType.KEY_RELEASE -> input.releaseKey(value);
                    default -> throw new IllegalStateException("Loại sự kiện chưa được xử lý");
                }
            } catch (IllegalArgumentException ignored) {
                // Robot từ chối mã phím không hợp lệ. Tiếp tục đọc gói tiếp theo.
            }
        }
    }

    /**
     * Gửi clipboard hiện tại của máy Server cho Client. Nếu clipboard trống
     * hoặc không đọc được thì gửi gói rỗng để Client báo "đang trống".
     */
    private void sendClipboard() throws IOException {
        if (out == null) {
            return;
        }
        byte[] payload;
        try {
            payload = ClipboardCodec.encode(ServerClipboard.getText());
        } catch (IOException | RuntimeException e) {
            LOG.warning("Không đọc được clipboard máy Server: " + e.getMessage());
            payload = new byte[0];
        }
        synchronized (out) {
            PacketIO.writePacket(out, PacketType.CLIPBOARD_DATA, payload);
        }
        LOG.info("Đã gửi clipboard máy Server cho Client (" + payload.length + " byte)");
    }
}
