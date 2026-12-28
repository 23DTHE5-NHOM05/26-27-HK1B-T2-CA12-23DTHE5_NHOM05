package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server;

import java.awt.AWTException;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.TlsConfig;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.capture.ScreenCapture;

/**
 * Phần lõi của Server dùng cho giao diện Server (Issue #45).
 *
 * <p>Quản lý vòng đời cổng lắng nghe TLS, xác thực PIN, danh sách
 * {@link ClientSession} đang kết nối và chuyển sự kiện cho
 * {@link Listener}. Các hàm của {@link Listener} có thể được gọi từ luồng nền,
 * vì vậy giao diện cần chuyển chúng sang luồng Swing.</p>
 */
public final class ServerEngine {

    /** Nhận sự kiện từ Server. Có thể được gọi từ luồng nền. */
    public interface Listener {

        void onLog(String message);

        void onStarted(int port);

        void onStopped();

        void onClientConnected(ClientSession session);

        void onClientDisconnected(ClientSession session, String reason);

        void onControlChanged(ClientSession session, boolean active);

        void onScreenInfo(ClientSession session, int width, int height);

        void onFrame(ClientSession session, BufferedImage image);
    }

    private static final int PIN_MIN_BYTES = 6;
    private static final int PIN_MAX_BYTES = 256;

    private final Listener listener;
    private final List<ClientSession> sessions = new CopyOnWriteArrayList<>();
    /** Các kết nối đã nhận nhưng còn đang bắt tay/xác thực; bị đóng khi tắt Server. */
    private final Set<Socket> pendingClients = ConcurrentHashMap.newKeySet();
    private final ClientSession.Listener sessionListener = new ClientSession.Listener() {
        @Override
        public void onLog(String message) {
            listener.onLog(message);
        }

        @Override
        public void onControlChanged(ClientSession session, boolean active) {
            listener.onControlChanged(session, active);
        }

        @Override
        public void onScreenInfo(ClientSession session, int width, int height) {
            listener.onScreenInfo(session, width, height);
        }

        @Override
        public void onFrame(ClientSession session, BufferedImage image) {
            listener.onFrame(session, image);
        }

        @Override
        public void onClosed(ClientSession session, String reason) {
            listener.onClientDisconnected(session, reason);
        }
    };

    private volatile boolean running;
    private SSLServerSocket listenerSocket;
    private ScreenCapture capture;
    private InputController input;
    private byte[] secret;

    public ServerEngine(Listener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("Listener không được null");
        }
        this.listener = listener;
    }

    /**
     * Bật Server: mở cổng TLS, chuẩn bị chụp màn hình và bắt đầu nhận Client.
     *
     * @param port cổng TCP (1..65535)
     * @param pin PIN điều khiển (6..256 byte UTF-8)
     * @param storePassword mật khẩu mở tệp {@code server.p12}
     */
    public synchronized void start(int port, String pin, String storePassword)
            throws IOException, AWTException {
        start(null, port, pin, storePassword);
    }

    /**
     * Bật Server trên một địa chỉ cụ thể (IP LAN hoặc IP Tailscale của máy
     * Server, Issue #45). {@code host} rỗng hoặc null nghĩa là mọi địa chỉ.
     */
    public synchronized void start(String host, int port, String pin, String storePassword)
            throws IOException, AWTException {
        if (running) {
            throw new IOException("Server đang chạy");
        }
        if (port < 1 || port > 65535) {
            throw new IOException("Cổng phải trong khoảng 1 đến 65535");
        }
        if (pin == null || pin.isBlank()) {
            throw new IOException("Cần nhập PIN điều khiển");
        }
        byte[] pinBytes = pin.getBytes(StandardCharsets.UTF_8);
        if (pinBytes.length < PIN_MIN_BYTES || pinBytes.length > PIN_MAX_BYTES) {
            throw new IOException("PIN phải dài từ 6 đến 256 byte UTF-8");
        }
        ScreenCapture newCapture = new ScreenCapture();
        InputController newInput = new InputController(newCapture.getScreenBounds());
        SSLServerSocket socket = TlsConfig.listen(host, port, storePassword);
        this.secret = pinBytes;
        this.capture = newCapture;
        this.input = newInput;
        this.listenerSocket = socket;
        this.running = true;
        int actualPort = socket.getLocalPort();
        listener.onStarted(actualPort);
        Thread.ofVirtual().name("ServerAccept-" + actualPort).start(this::acceptLoop);
    }

    /**
     * Tắt Server: đóng cổng lắng nghe, huỷ các kết nối đang bắt tay/xác thực và
     * ngắt tất cả Client đang kết nối. Sau khi tắt, không kết nối nào còn đang
     * xác thực được chấp nhận nữa.
     */
    public void stop() {
        boolean wasRunning;
        SSLServerSocket socket;
        synchronized (this) {
            wasRunning = running;
            running = false;
            socket = listenerSocket;
            listenerSocket = null;
        }
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Không cần xử lý khi đóng cổng.
            }
        }
        for (Socket pending : List.copyOf(pendingClients)) {
            closeQuietly(pending);
        }
        pendingClients.clear();
        for (ClientSession session : List.copyOf(sessions)) {
            session.close();
        }
        if (wasRunning) {
            listener.onStopped();
        }
    }

    public boolean isRunning() {
        return running;
    }

    private void acceptLoop() {
        while (running) {
            try {
                SSLSocket client = (SSLSocket) listenerSocket.accept();
                Thread.ofVirtual().name("Client-" + client.getRemoteSocketAddress())
                        .start(() -> handleClient(client));
            } catch (IOException e) {
                if (running) {
                    listener.onLog("Lỗi lắng nghe: " + e.getMessage());
                    stop();
                }
            }
        }
    }

    private void handleClient(SSLSocket client) {
        String peer = String.valueOf(client.getRemoteSocketAddress());
        synchronized (this) {
            if (!running) {
                closeQuietly(client);
                return;
            }
            pendingClients.add(client);
        }
        listener.onLog("Kết nối mới từ " + peer);
        try (client) {
            boolean authenticated = authenticate(client);
            if (!running) {
                // Server đã tắt trong lúc xác thực: không chấp nhận kết nối này.
                return;
            }
            if (!authenticated) {
                listener.onLog("Từ chối xác thực " + peer);
                return;
            }
            String protocol = client.getSession() == null ? "TLS" : client.getSession().getProtocol();
            listener.onLog("Xác thực thành công " + peer + " " + protocol);
            DataInputStream in = new DataInputStream(new BufferedInputStream(client.getInputStream()));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(client.getOutputStream()));
            InputController.Session inputSession = input.openSession();
            ClientSession session = new ClientSession(client, in, out, capture, inputSession,
                    sessionListener);
            synchronized (this) {
                if (!running) {
                    try {
                        inputSession.close();
                    } catch (RuntimeException ignored) {
                        // Không cần xử lý khi Server đã tắt.
                    }
                    return;
                }
                sessions.add(session);
            }
            listener.onClientConnected(session);
            try {
                session.receive();
            } finally {
                sessions.remove(session);
            }
        } catch (IOException e) {
            if (running) {
                listener.onLog("Lỗi kết nối " + peer + " (" + e.getClass().getSimpleName() + ")");
            }
        } finally {
            pendingClients.remove(client);
            listener.onLog("Đã đóng kết nối " + peer);
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Không cần xử lý khi đóng kết nối.
        }
    }

    private boolean authenticate(SSLSocket client) throws IOException {
        client.setSoTimeout(10000);
        client.startHandshake();
        DataInputStream in = new DataInputStream(client.getInputStream());
        DataOutputStream out = new DataOutputStream(client.getOutputStream());
        byte type = in.readByte();
        int length = in.readInt();
        boolean valid = false;
        if (type == PacketType.AUTH && length > 0 && length <= PIN_MAX_BYTES) {
            byte[] supplied = new byte[length];
            try {
                in.readFully(supplied);
                valid = MessageDigest.isEqual(secret, supplied);
            } finally {
                Arrays.fill(supplied, (byte) 0);
            }
        }
        PacketIO.writePacket(out, PacketType.AUTH_RESULT, new byte[]{(byte) (valid ? 1 : 0)});
        client.setSoTimeout(0);
        return valid;
    }
}
