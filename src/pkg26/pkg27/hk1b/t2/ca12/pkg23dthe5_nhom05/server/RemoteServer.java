package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server;

import java.awt.AWTException;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.logging.Logger;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.TlsConfig;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.capture.ScreenCapture;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.network.FrameSender;

/** Điểm khởi chạy Server và quản lý vòng đời từng kết nối. */
public final class RemoteServer {

    public static final int DEFAULT_PORT = 12345;

    private static final Logger LOG = Logger.getLogger(RemoteServer.class.getName());

    private RemoteServer() {
    }

    public static void main(String[] args) throws IOException, AWTException {
        int port = args.length == 0 ? DEFAULT_PORT : Integer.parseInt(args[0]);
        String password = System.getenv("REMOTE_PIN");
        if (password == null || password.isBlank()) {
            throw new IOException("Cần đặt REMOTE_PIN trước khi chạy Server");
        }
        byte[] secret = password.getBytes(StandardCharsets.UTF_8);
        if (secret.length < 6 || secret.length > 256) {
            throw new IOException("Mật khẩu/PIN phải dài từ 6 đến 256 byte UTF-8");
        }
        ScreenCapture capture = new ScreenCapture();
        InputController input = new InputController(capture.getScreenBounds());

        try (SSLServerSocket listener = TlsConfig.listen(port)) {
            LOG.info("Server TLS đang lắng nghe cổng " + listener.getLocalPort());
            while (true) {
                SSLSocket client = (SSLSocket) listener.accept();
                Thread.ofVirtual().name("Client-" + client.getRemoteSocketAddress())
                        .start(() -> handleClient(client, capture, input, secret));
            }
        }
    }

    private static boolean authenticate(SSLSocket client, byte[] secret) throws IOException {
        client.setSoTimeout(10000);
        client.startHandshake();
        DataInputStream in = new DataInputStream(client.getInputStream());
        byte type = in.readByte();
        int length = in.readInt();
        boolean valid = false;
        if (type == PacketType.AUTH && length > 0 && length <= 256) {
            byte[] supplied = new byte[length];
            try {
                in.readFully(supplied);
                valid = MessageDigest.isEqual(secret, supplied);
            } finally {
                Arrays.fill(supplied, (byte) 0);
            }
        }
        PacketIO.writePacket(new DataOutputStream(client.getOutputStream()),
                PacketType.AUTH_RESULT, new byte[]{(byte) (valid ? 1 : 0)});
        client.setSoTimeout(0);
        return valid;
    }

    private static void handleClient(SSLSocket client, ScreenCapture capture,
            InputController input, byte[] secret) {
        String peer = client.getRemoteSocketAddress().toString();
        LOG.info("Kết nối mới từ " + peer);
        try (client) {
            if (!authenticate(client, secret)) {
                LOG.warning("Từ chối xác thực " + peer);
                return;
            }
            LOG.info("Xác thực thành công " + peer + " " + client.getSession().getProtocol());
            // Dùng chung một luồng gửi có bộ đệm cho cả FrameSender và
            // EventReceiver (trả lời gói CLIPBOARD_GET).
            DataOutputStream out = new DataOutputStream(
                    new BufferedOutputStream(client.getOutputStream()));
            FrameSender sender = new FrameSender(client, capture, out);
            try (InputController.Session session = input.openSession()) {
                EventReceiver receiver = new EventReceiver(client.getInputStream(), session, out);
                sender.start();
                receiver.receive();
            } finally {
                sender.shutdown();
                sender.interrupt();
            }
        } catch (IOException e) {
            LOG.warning("Lỗi kết nối " + peer + " (" + e.getClass().getSimpleName() + ")");
        } finally {
            LOG.info("Đã đóng kết nối " + peer);
        }
    }
}
