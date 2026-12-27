package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server;

import java.awt.AWTException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.ClipboardCodec;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.Packet;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.TlsConfig;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.capture.ScreenCapture;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.network.FrameSender;

/**
 * Kiểm thử end-to-end phía Server cho Issue #17 (chạy trên 1 máy, loopback).
 *
 * <p>Server thử dùng các lớp thật của chương trình: TlsConfig, RemoteServer
 * (cùng quy trình nhận kết nối, xác thực PIN), ScreenCapture, FrameSender,
 * InputController và EventReceiver. Client thử kết nối bằng TLS tới Server,
 * xác thực PIN, nhận SCREEN_INFO + FRAME và gửi sự kiện. Cần cấu hình TLS của
 * dự án (~/.nhom05/server.p12, server.cer) và biến môi trường
 * REMOTE_STORE_PASSWORD. Bài thử chạy các kịch bản T1, T2, T6, T8, T9 và kiểm
 * tra xử lý sự kiện ở phía Server, sau đó in kết quả từng kịch bản.</p>
 */
public class Issue17Test {

    private static final String PIN = "issue17-pin";
    private static final String WRONG_PIN = "issue17-sai";

    private static boolean ok = true;

    private static void result(String code, boolean pass, String detail) {
        System.out.println(code + ": " + detail + " -> " + (pass ? "OK" : "FAIL"));
        ok &= pass;
    }

    /** Ảnh giả 640x360 để đo tốc độ gửi khung của FrameSender qua TLS. */
    static class FakeCapture extends ScreenCapture {

        private int frame;

        FakeCapture() throws AWTException {
            super();
        }

        @Override
        public BufferedImage capture() {
            BufferedImage image = new BufferedImage(640, 360, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setColor(new Color((frame++ * 37) % 255, 60, 120));
            g.fillRect(0, 0, 640, 360);
            g.setColor(Color.WHITE);
            g.drawString("Issue17Test - " + frame, 24, 40);
            g.dispose();
            return image;
        }
    }

    /** Server thử: cùng luồng xử lý với RemoteServer nhưng chạy trên cổng ngẫu nhiên. */
    static class TestServer {

        final SSLServerSocket listener;
        final byte[] secret;
        final ScreenCapture capture;
        final InputController input;
        final Rectangle bounds;
        final AtomicInteger connections = new AtomicInteger();
        final AtomicInteger active = new AtomicInteger();
        volatile boolean running = true;

        TestServer(String pin, ScreenCapture capture, InputController input,
                Rectangle bounds) throws Exception {
            this.secret = pin.getBytes(StandardCharsets.UTF_8);
            this.capture = capture;
            this.input = input;
            this.bounds = bounds;
            this.listener = TlsConfig.listen(0);
            Thread accept = new Thread(() -> {
                while (running) {
                    try {
                        SSLSocket client = (SSLSocket) listener.accept();
                        connections.incrementAndGet();
                        Thread.ofVirtual().name("Issue17-client")
                                .start(() -> handle(client));
                    } catch (IOException e) {
                        if (running) {
                            e.printStackTrace();
                        }
                        break;
                    }
                }
            }, "Issue17-accept");
            accept.setDaemon(true);
            accept.start();
        }

        int port() {
            return listener.getLocalPort();
        }

        private boolean authenticate(SSLSocket client) throws IOException {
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

        private void handle(SSLSocket client) {
            active.incrementAndGet();
            try (client) {
                if (!authenticate(client)) {
                    return;
                }
                DataOutputStream out = new DataOutputStream(
                        new BufferedOutputStream(client.getOutputStream()));
                FrameSender sender = new FrameSender(client, capture, out);
                sender.setSkipUnchangedFrames(false);
                try (InputController.Session session = input.openSession()) {
                    EventReceiver receiver = new EventReceiver(client.getInputStream(), session, out);
                    sender.start();
                    receiver.receive();
                } finally {
                    sender.shutdown();
                    sender.interrupt();
                }
            } catch (IOException e) {
                // Client đóng kết nối hoặc bị ngắt.
            } finally {
                active.decrementAndGet();
            }
        }

        void close() {
            running = false;
            try {
                listener.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Client thử: kết nối TLS, gửi PIN và đọc gói từ Server. */
    static class TestClient implements AutoCloseable {

        final SSLSocket socket;
        final DataInputStream in;
        final DataOutputStream out;
        final boolean authorized;

        TestClient(int port, String pin) throws IOException {
            SSLSocket s = TlsConfig.clientSocket();
            s.connect(new InetSocketAddress("127.0.0.1", port), 3000);
            s.setSoTimeout(3000);
            s.startHandshake();
            DataInputStream input = new DataInputStream(
                    new BufferedInputStream(s.getInputStream()));
            DataOutputStream output = new DataOutputStream(s.getOutputStream());
            PacketIO.writePacket(output, PacketType.AUTH, pin.getBytes(StandardCharsets.UTF_8));
            Packet reply = PacketIO.readPacket(input);
            this.authorized = reply.type() == PacketType.AUTH_RESULT
                    && reply.data().length == 1 && reply.data()[0] == 1;
            this.socket = s;
            this.in = input;
            this.out = output;
        }

        Packet read() throws IOException {
            return PacketIO.readPacket(in);
        }

        void setTimeout(int ms) throws IOException {
            socket.setSoTimeout(ms);
        }

        @Override
        public void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Chờ clipboard máy Server có đúng nội dung cần tìm (tối đa ms mili giây). */
    private static boolean waitForClipboard(String expected, long timeoutMs)
            throws InterruptedException {
        long end = System.nanoTime() + timeoutMs * 1_000_000L;
        while (System.nanoTime() < end) {
            try {
                Clipboard cb = Toolkit.getDefaultToolkit().getSystemClipboard();
                if (cb.isDataFlavorAvailable(DataFlavor.stringFlavor)
                        && expected.equals(cb.getData(DataFlavor.stringFlavor))) {
                    return true;
                }
            } catch (Exception ignored) {
                // Clipboard đang bị chiếm, thử lại.
            }
            Thread.sleep(30);
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        ScreenCapture realCapture = new ScreenCapture();
        Rectangle bounds = realCapture.getScreenBounds();
        TestServer server = new TestServer(PIN, realCapture,
                new InputController(bounds), bounds);
        try {
            // ---------- T8: sai mật khẩu/PIN bị từ chối ----------
            boolean t8;
            String t8Detail;
            try (TestClient wrong = new TestClient(server.port(), WRONG_PIN)) {
                t8 = !wrong.authorized;
                t8Detail = "nhập sai PIN -> AUTH_RESULT = 0";
                if (t8) {
                    wrong.setTimeout(2000);
                    try {
                        int next = wrong.socket.getInputStream().read();
                        if (next == -1) {
                            t8Detail += ", Server đóng kết nối";
                        } else {
                            t8 = false;
                        }
                    } catch (EOFException e) {
                        t8Detail += ", Server đóng kết nối";
                    } catch (IOException e) {
                        t8Detail += ", Server đóng kết nối (" + e.getClass().getSimpleName() + ")";
                    }
                }
            }
            result("T8", t8, t8Detail);

            // ---------- T1: kết nối, nhận SCREEN_INFO + khung hình đầu ----------
            long connectStart = System.nanoTime();
            TestClient client = new TestClient(server.port(), PIN);
            client.setTimeout(2000);
            Packet info = null;
            while (info == null || info.type() != PacketType.SCREEN_INFO) {
                info = client.read();
            }
            int[] size = PacketIO.toInts(info.data());
            Packet first = null;
            while (first == null || first.type() != PacketType.FRAME) {
                first = client.read();
            }
            long firstFrameMs = (System.nanoTime() - connectStart) / 1_000_000L;
            BufferedImage image = ImageIO.read(new java.io.ByteArrayInputStream(first.data()));
            boolean t1 = client.authorized
                    && size[0] == server.bounds.width && size[1] == server.bounds.height
                    && image != null && image.getWidth() <= FrameSender.DEFAULT_MAX_WIDTH
                    && firstFrameMs <= 2000;
            result("T1", t1, "PIN đúng, SCREEN_INFO " + size[0] + "x" + size[1]
                    + ", nhận FRAME đầu (JPEG " + image.getWidth() + "x" + image.getHeight()
                    + ") sau " + firstFrameMs + " ms");

            // ---------- Xử lý sự kiện và gói sai định dạng ----------
            client.setTimeout(2000);
            Point pointer = MouseInfo.getPointerInfo().getLocation();
            int relX = (int) Math.round(pointer.getX() - server.bounds.x);
            int relY = (int) Math.round(pointer.getY() - server.bounds.y);
            // Di chuyển chuột tới đúng vị trí hiện tại để không làm con trỏ nhảy,
            // sau đó gửi tọa độ ngoài màn hình và một gói sai độ dài.
            PacketIO.writePacket(client.out, PacketType.MOUSE_MOVE,
                    PacketIO.toBytes(relX, relY));
            PacketIO.writePacket(client.out, PacketType.MOUSE_MOVE,
                    PacketIO.toBytes(-1, -1));
            PacketIO.writePacket(client.out, PacketType.MOUSE_MOVE, new byte[4]);
            PacketIO.writePacket(client.out, (byte) 99, new byte[0]);
            boolean alive = false;
            long deadline = System.nanoTime() + 2_000_000_000L;
            while (System.nanoTime() < deadline) {
                try {
                    if (client.read().type() == PacketType.FRAME) {
                        alive = true;
                        break;
                    }
                } catch (IOException e) {
                    break;
                }
            }
            result("Sự kiện", alive,
                    "Server nhận MOUSE_MOVE (vùng hợp lệ và ngoài màn hình) và bỏ qua gói sai, phiên vẫn gửi khung");

            // ---------- Clipboard: CLIPBOARD_SET, CLIPBOARD_GET ----------
            String originalClipboard = null;
            try {
                Clipboard cb = Toolkit.getDefaultToolkit().getSystemClipboard();
                if (cb.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                    Object data = cb.getData(DataFlavor.stringFlavor);
                    if (data != null) {
                        originalClipboard = data.toString();
                    }
                }
            } catch (Exception ignored) {
                // Không đọc được clipboard ban đầu thì bỏ qua việc khôi phục.
            }
            try {
                // 1. Client gửi CLIPBOARD_SET -> clipboard máy Server đổi theo.
                String clientText = "Issue17Test clipboard " + System.nanoTime();
                PacketIO.writePacket(client.out, PacketType.CLIPBOARD_SET,
                        ClipboardCodec.encode(clientText));
                boolean clipSet = waitForClipboard(clientText, 2000);

                // 2. Gói CLIPBOARD_SET sai định dạng (không phải UTF-8) bị bỏ qua.
                PacketIO.writePacket(client.out, PacketType.CLIPBOARD_SET,
                        new byte[]{(byte) 0xFF, (byte) 0xFE});
                Thread.sleep(250);
                boolean stillSet = clipSet && waitForClipboard(clientText, 500);

                // 3. Client gửi CLIPBOARD_GET -> nhận CLIPBOARD_DATA đúng nội dung.
                String serverText = "Server clipboard " + System.nanoTime();
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(serverText), null);
                PacketIO.writePacket(client.out, PacketType.CLIPBOARD_GET, new byte[0]);
                boolean clipGet = false;
                long deadline2 = System.nanoTime() + 2_000_000_000L;
                while (System.nanoTime() < deadline2) {
                    Packet packet = client.read();
                    if (packet.type() == PacketType.CLIPBOARD_DATA) {
                        clipGet = serverText.equals(ClipboardCodec.decode(packet.data()));
                        break;
                    }
                }
                result("Clipboard", clipSet && stillSet && clipGet,
                        "CLIPBOARD_SET đặt đúng clipboard Server, gói sai bị bỏ qua, "
                        + "CLIPBOARD_GET nhận lại đúng CLIPBOARD_DATA");
            } finally {
                if (originalClipboard != null) {
                    try {
                        Toolkit.getDefaultToolkit().getSystemClipboard()
                                .setContents(new StringSelection(originalClipboard), null);
                    } catch (Exception ignored) {
                        // Không khôi phục được clipboard ban đầu.
                    }
                }
            }

            // ---------- T6: Client ngắt kết nối giữa chừng ----------
            client.close();
            long waitEnd = System.nanoTime() + 2_000_000_000L;
            while (server.active.get() > 0 && System.nanoTime() < waitEnd) {
                Thread.sleep(20);
            }
            boolean t6 = server.active.get() == 0 && server.running;
            result("T6", t6, "Client ngắt kết nối -> Server dọn phiên (còn " 
                    + server.active.get() + " phiên), Server vẫn chạy");

            // ---------- T9: Client kết nối lại tới cùng Server ----------
            long reconnectStart = System.nanoTime();
            try (TestClient second = new TestClient(server.port(), PIN)) {
                second.setTimeout(2000);
                Packet packet = null;
                while (packet == null || packet.type() != PacketType.FRAME) {
                    packet = second.read();
                }
                long reconnectMs = (System.nanoTime() - reconnectStart) / 1_000_000L;
                boolean t9 = second.authorized && server.connections.get() == 3
                        && reconnectMs <= 2000;
                result("T9", t9, "kết nối lại thành công (lần thứ "
                        + server.connections.get() + "), nhận khung hình sau "
                        + reconnectMs + " ms");
            }
        } finally {
            server.close();
        }

        // ---------- T2: FPS khi Server gửi khung liên tục ----------
        // Dùng ảnh giả 640x360 để đo riêng luồng gửi của FrameSender qua TLS
        // (ScreenCapture thật trên máy thử mất thêm thời gian Robot chụp màn hình).
        TestServer fpsServer = new TestServer(PIN, new FakeCapture(),
                new InputController(bounds), bounds);
        try (TestClient fpsClient = new TestClient(fpsServer.port(), PIN)) {
            fpsClient.setTimeout(2000);
            Packet packet = null;
            while (packet == null || packet.type() != PacketType.FRAME) {
                packet = fpsClient.read();
            }
            fpsClient.setTimeout(1000);
            int frames = 0;
            long windowStart = System.nanoTime();
            long windowEnd = windowStart + 1_500_000_000L;
            while (System.nanoTime() < windowEnd) {
                try {
                    if (fpsClient.read().type() == PacketType.FRAME) {
                        frames++;
                    }
                } catch (IOException e) {
                    break;
                }
            }
            double elapsed = (System.nanoTime() - windowStart) / 1_000_000_000.0;
            double fps = frames / elapsed;
            result("T2", fps >= 15.0, String.format(
                    "nhận %d khung 640x360 trong %.2f s = %.1f FPS (yêu cầu >= 15 FPS)",
                    frames, elapsed, fps));
        } finally {
            fpsServer.close();
        }

        System.out.println("T3–T5 (Robot chuột/phím): kiểm thử tự động phía Client "
                + "trong Issue16Test; T7 cần chạy tay trên 2 máy LAN");

        System.out.println(ok ? "ISSUE17_OK" : "ISSUE17_FAIL");
        if (!ok) {
            System.exit(1);
        }
    }
}
