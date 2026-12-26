package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.net.ssl.SSLSocket;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.TlsConfig;

/**
 * Kết nối TCP của Client tới Server.
 *
 * <p>Một đối tượng giữ một {@link Socket} dùng chung cho luồng nhận khung
 * hình và luồng gửi sự kiện.</p>
 */
public class RemoteClient {

    /** Cổng mặc định của Server. */
    public static final int DEFAULT_PORT = 12345;

    /** Thời gian chờ tối đa khi kết nối (mili giây). */
    public static final int CONNECT_TIMEOUT_MS = 5000;

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;

    /**
     * Mở kết nối TCP tới Server.
     *
     * @param host địa chỉ IP hoặc tên máy Server
     * @param port cổng của Server
     * @throws IOException nếu không kết nối được
     */
    public void connect(String host, int port) throws IOException {
        connect(host, port, System.getenv("REMOTE_PIN"));
    }

    public void connect(String host, int port, String pin) throws IOException {
        if (pin == null || pin.isBlank() || pin.getBytes(StandardCharsets.UTF_8).length > 256) {
            throw new java.net.ProtocolException("Cần nhập mật khẩu/PIN hợp lệ");
        }
        if (host == null || host.isBlank()) {
            throw new IOException("Địa chỉ IP không được để trống");
        }
        if (port < 1 || port > 65535) {
            throw new IOException("Cổng phải trong khoảng 1 đến 65535");
        }
        disconnect();
        SSLSocket s = TlsConfig.clientSocket();
        try {
            s.connect(new InetSocketAddress(host.trim(), port), CONNECT_TIMEOUT_MS);
            s.setTcpNoDelay(true);
            s.setSoTimeout(10000);
            s.startHandshake();
            DataInputStream input = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            DataOutputStream output = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            byte[] password = pin.getBytes(StandardCharsets.UTF_8);
            try {
                PacketIO.writePacket(output, PacketType.AUTH, password);
            } finally {
                Arrays.fill(password, (byte) 0);
            }
            if (input.readByte() != PacketType.AUTH_RESULT || input.readInt() != 1) {
                throw new java.net.ProtocolException("Phản hồi xác thực không hợp lệ");
            }
            if (input.readByte() != 1) {
                throw new java.net.ProtocolException("Mật khẩu/PIN không đúng");
            }
            s.setSoTimeout(0);
            this.socket = s;
            this.in = input;
            this.out = output;
        } catch (IOException e) {
            try {
                s.close();
            } catch (IOException ignored) {
                // Không cần xử lý khi đóng socket.
            }
            throw e;
        }
    }

    /**
     * Đóng kết nối nếu đang mở. Gọi nhiều lần vẫn an toàn.
     */
    public synchronized void disconnect() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Không cần xử lý khi đóng kết nối.
            }
        }
        socket = null;
        in = null;
        out = null;
    }

    /**
     * Kiểm tra kết nối còn mở hay không.
     */
    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    /**
     * Luồng nhận dữ liệu từ Server. Có thể null nếu chưa kết nối.
     */
    public DataInputStream getInputStream() {
        return in;
    }

    /**
     * Luồng gửi dữ liệu tới Server. Có thể null nếu chưa kết nối.
     */
    public DataOutputStream getOutputStream() {
        return out;
    }
}
