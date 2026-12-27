import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.swing.SwingUtilities;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.EventSender;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.FrameReceiver;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.RemoteClient;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.ui.RemoteScreenPanel;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.Packet;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.TlsConfig;

/**
 * Kiểm thử end-to-end phía Client cho Issue #16 (chạy trên 1 máy, loopback).
 *
 * <p>Server giả lập ở đây dùng TLS và xác thực PIN như Server thật: trả lời
 * AUTH_RESULT, gửi SCREEN_INFO + FRAME và đọc các gói sự kiện của Client.
 * Cần cấu hình TLS của dự án (~/.nhom05/server.p12, server.cer) và biến môi
 * trường REMOTE_STORE_PASSWORD. Bài thử chạy các kịch bản T1–T6, T8, T9 ở
 * phía Client và in kết quả từng kịch bản.</p>
 */
public class Issue16Test {

    private static final int SCREEN_W = 1920;
    private static final int SCREEN_H = 1080;
    private static final int IMAGE_W = 1280;
    private static final int IMAGE_H = 720;
    private static final String PIN = "issue16-pin";
    private static final String WRONG_PIN = "issue16-sai";

    private static boolean ok = true;

    private static void result(String code, boolean pass, String detail) {
        System.out.println(code + ": " + detail + " -> " + (pass ? "OK" : "FAIL"));
        ok &= pass;
    }

    /** Server giả: gửi SCREEN_INFO + FRAME theo tốc độ cố định, đọc gói từ Client. */
    static class MockServer {

        final SSLServerSocket server;
        final int frameIntervalMs;
        final int maxFramesPerConnection;
        final byte[] screenInfoPacket;
        final byte[] framePacket;
        final LinkedBlockingQueue<Packet> events = new LinkedBlockingQueue<>();
        final AtomicInteger connections = new AtomicInteger();
        final List<Socket> clients = new ArrayList<>();
        volatile boolean running = true;

        MockServer(int frameIntervalMs, int maxFramesPerConnection) throws IOException {
            this.frameIntervalMs = frameIntervalMs;
            this.maxFramesPerConnection = maxFramesPerConnection;
            this.server = TlsConfig.listen(0);
            this.screenInfoPacket = packetBytes(PacketType.SCREEN_INFO,
                    PacketIO.toBytes(SCREEN_W, SCREEN_H));
            this.framePacket = packetBytes(PacketType.FRAME, jpegFrame());
            Thread accept = new Thread(() -> {
                while (running) {
                    try {
                        Socket s = server.accept();
                        connections.incrementAndGet();
                        synchronized (clients) {
                            clients.add(s);
                        }
                        handle(s);
                    } catch (IOException e) {
                        break;
                    }
                }
            }, "MockServer-accept");
            accept.setDaemon(true);
            accept.start();
        }

        int port() {
            return server.getLocalPort();
        }

        private static byte[] packetBytes(byte type, byte[] data) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PacketIO.writePacket(new DataOutputStream(bytes), type, data);
            return bytes.toByteArray();
        }

        private static byte[] jpegFrame() throws IOException {
            BufferedImage image = new BufferedImage(IMAGE_W, IMAGE_H, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setColor(new Color(24, 52, 96));
            g.fillRect(0, 0, IMAGE_W, IMAGE_H);
            g.setColor(Color.WHITE);
            g.drawString("Mock Server - Issue #16", 60, 80);
            g.dispose();
            ByteArrayOutputStream jpg = new ByteArrayOutputStream();
            ImageIO.write(image, "jpg", jpg);
            return jpg.toByteArray();
        }

        private boolean authenticate(SSLSocket s) throws IOException {
            s.setSoTimeout(10000);
            s.startHandshake();
            DataInputStream in = new DataInputStream(s.getInputStream());
            byte type = in.readByte();
            int length = in.readInt();
            if (length < 0 || length > 256) {
                throw new IOException("Độ dài PIN không hợp lệ: " + length);
            }
            String supplied = "";
            byte[] pin = new byte[length];
            try {
                in.readFully(pin);
                if (type == PacketType.AUTH && length > 0) {
                    supplied = new String(pin, StandardCharsets.UTF_8);
                }
            } finally {
                java.util.Arrays.fill(pin, (byte) 0);
            }
            boolean valid = PIN.equals(supplied);
            PacketIO.writePacket(new DataOutputStream(s.getOutputStream()),
                    PacketType.AUTH_RESULT, new byte[]{(byte) (valid ? 1 : 0)});
            s.setSoTimeout(0);
            return valid;
        }

        private void handle(Socket socket) {
            SSLSocket s = (SSLSocket) socket;
            try {
                if (!authenticate(s)) {
                    s.close();
                    return;
                }
            } catch (IOException e) {
                try {
                    s.close();
                } catch (IOException ignored) {
                }
                return;
            }
            Thread writer = new Thread(() -> {
                try {
                    DataOutputStream out = new DataOutputStream(
                            new BufferedOutputStream(s.getOutputStream()));
                    out.write(screenInfoPacket);
                    out.flush();
                    int sent = 0;
                    while (running && !s.isClosed()
                            && (maxFramesPerConnection == 0 || sent < maxFramesPerConnection)) {
                        out.write(framePacket);
                        out.flush();
                        sent++;
                        if (frameIntervalMs > 0) {
                            Thread.sleep(frameIntervalMs);
                        }
                    }
                } catch (Exception e) {
                    // Kết nối đóng khi kết thúc bài thử.
                }
            }, "MockServer-writer");
            writer.setDaemon(true);
            writer.start();
            Thread reader = new Thread(() -> {
                try {
                    DataInputStream in = new DataInputStream(
                            new BufferedInputStream(s.getInputStream()));
                    while (true) {
                        events.add(PacketIO.readPacket(in));
                    }
                } catch (IOException e) {
                    // Client đóng kết nối.
                }
            }, "MockServer-reader");
            reader.setDaemon(true);
            reader.start();
        }

        void closeCurrentClients() {
            synchronized (clients) {
                for (Socket s : clients) {
                    try {
                        s.close();
                    } catch (IOException ignored) {
                    }
                }
                clients.clear();
            }
        }

        void close() {
            running = false;
            closeCurrentClients();
            try {
                server.close();
            } catch (IOException ignored) {
            }
        }
    }

    static class ClientSession {
        final RemoteClient client = new RemoteClient();
        final LinkedBlockingQueue<String> disconnects = new LinkedBlockingQueue<>();
        final CountDownLatch screenInfo = new CountDownLatch(1);
        final CountDownLatch firstFrame = new CountDownLatch(1);
        final AtomicInteger frames = new AtomicInteger();
        final int[] screenSize = new int[2];
        volatile long screenInfoAtNanos;
        volatile long firstFrameAtNanos;
        volatile BufferedImage lastImage;
        FrameReceiver receiver;

        void start(String host, int port, String pin) throws IOException {
            client.connect(host, port, pin);
            receiver = new FrameReceiver(client.getInputStream(), new FrameReceiver.Listener() {
                @Override
                public void onScreenInfo(int width, int height) {
                    screenSize[0] = width;
                    screenSize[1] = height;
                    screenInfoAtNanos = System.nanoTime();
                    screenInfo.countDown();
                }

                @Override
                public void onFrame(BufferedImage image, int compressedBytes, long latencyNanos) {
                    frames.incrementAndGet();
                    if (firstFrameAtNanos == 0) {
                        lastImage = image;
                        firstFrameAtNanos = System.nanoTime();
                        firstFrame.countDown();
                    }
                }

                @Override
                public void onClipboardData(byte[] data) {
                    // Issue16Test không kiểm tra clipboard
                }

                @Override
                public void onDisconnected(String reason) {
                    disconnects.add(reason);
                }
            });
            receiver.start();
        }
    }

    public static void main(String[] args) throws Exception {
        MockServer server = new MockServer(50, 0);
        try {
            // ---------- T1: kết nối và hiện màn hình trong 2 giây ----------
            ClientSession session = new ClientSession();
            long t0 = System.nanoTime();
            session.start("127.0.0.1", server.port(), PIN);
            boolean gotScreen = session.screenInfo.await(2, TimeUnit.SECONDS);
            boolean gotFrame = session.firstFrame.await(2, TimeUnit.SECONDS);
            long firstFrameMs = (session.firstFrameAtNanos - t0) / 1_000_000L;
            RemoteScreenPanel panel = new RemoteScreenPanel();
            panel.setSize(800, 600);
            panel.setScreenInfo(session.screenSize[0], session.screenSize[1]);
            panel.setFrameImage(session.lastImage);
            java.awt.Rectangle bounds = panel.getImageBounds();
            boolean t1 = gotScreen && gotFrame && firstFrameMs <= 2000
                    && session.screenSize[0] == SCREEN_W && session.screenSize[1] == SCREEN_H
                    && session.lastImage != null
                    && session.lastImage.getWidth() == IMAGE_W
                    && session.lastImage.getHeight() == IMAGE_H
                    && bounds != null && bounds.width == 800 && bounds.height == 450;
            result("T1", t1, "nhận SCREEN_INFO + khung hình đầu sau " + firstFrameMs
                    + " ms (yêu cầu <= 2000 ms), ảnh " + IMAGE_W + "x" + IMAGE_H
                    + " vẽ trong khung 800x600 thành " + (bounds == null ? "null"
                            : bounds.width + "x" + bounds.height) + " giữ tỷ lệ");

            // ---------- T2: khung hình cập nhật >= 15 FPS ----------
            session.frames.set(0);
            long t2Start = System.nanoTime();
            Thread.sleep(1500);
            int received = session.frames.get();
            double fps = received / ((System.nanoTime() - t2Start) / 1_000_000_000.0);
            result("T2", fps >= 15.0, String.format(java.util.Locale.ROOT,
                    "nhận %d khung trong 1.5 s = %.1f FPS (yêu cầu >= 15 FPS)", received, fps));

            // ---------- T3, T4, T5: gửi sự kiện chuột/bàn phím ----------
            EventSender events = new EventSender(session.client.getOutputStream(), err -> {
            });
            panel.setEventListener(new RemoteScreenPanel.EventListener() {
                @Override
                public void onMouseMove(int x, int y) {
                    events.sendMouseMove(x, y);
                }

                @Override
                public void onMousePress(int x, int y, int awtButton) {
                    events.sendMousePress(x, y, awtButton);
                }

                @Override
                public void onMouseRelease(int x, int y, int awtButton) {
                    events.sendMouseRelease(x, y, awtButton);
                }

                @Override
                public void onMouseWheel(int x, int y, int steps) {
                    events.sendMouseWheel(x, y, steps);
                }

                @Override
                public void onKeyPress(int keyCode) {
                    events.sendKeyPress(keyCode);
                }

                @Override
                public void onKeyRelease(int keyCode) {
                    events.sendKeyRelease(keyCode);
                }
            });
            panel.setScreenInfo(SCREEN_W, SCREEN_H);
            panel.setFrameImage(session.lastImage);
            panel.setSize(800, 600);
            server.events.clear();

            // T3: di chuyển chuột vào giữa ảnh (panel 800x600, ảnh vẽ 800x450 tại y=75).
            panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_MOVED,
                    System.currentTimeMillis(), 0, 400, 300, 0, false, MouseEvent.NOBUTTON));
            Packet move = server.events.poll(2, TimeUnit.SECONDS);
            int[] xy = move != null && move.type() == PacketType.MOUSE_MOVE
                    ? PacketIO.toInts(move.data()) : new int[]{-1, -1};
            boolean t3 = xy.length == 2 && xy[0] == 960 && xy[1] == 540;
            result("T3", t3, "chuột panel (400,300) -> Server (" + xy[0] + "," + xy[1]
                    + "), đúng tâm màn hình " + SCREEN_W + "x" + SCREEN_H);

            // T4: click trái, click phải.
            server.events.clear();
            panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED,
                    System.currentTimeMillis(), 0, 200, 187, 1, false, MouseEvent.BUTTON1));
            panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED,
                    System.currentTimeMillis(), 0, 200, 187, 1, false, MouseEvent.BUTTON1));
            panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED,
                    System.currentTimeMillis(), 0, 600, 412, 1, false, MouseEvent.BUTTON3));
            panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED,
                    System.currentTimeMillis(), 0, 600, 412, 1, false, MouseEvent.BUTTON3));
            List<Integer> presses = new ArrayList<>();
            List<Integer> releases = new ArrayList<>();
            List<int[]> pressPoints = new ArrayList<>();
            long deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline
                    && (presses.size() < 2 || releases.size() < 2)) {
                Packet p = server.events.poll(200, TimeUnit.MILLISECONDS);
                if (p == null) {
                    continue;
                }
                if (p.type() == PacketType.MOUSE_PRESS) {
                    presses.add((int) p.data()[0]);
                } else if (p.type() == PacketType.MOUSE_RELEASE) {
                    releases.add((int) p.data()[0]);
                } else if (p.type() == PacketType.MOUSE_MOVE) {
                    pressPoints.add(PacketIO.toInts(p.data()));
                }
            }
            boolean t4 = presses.equals(List.of(1, 3)) && releases.equals(List.of(1, 3))
                    && pressPoints.size() == 4
                    && pressPoints.get(0)[0] == 480 && pressPoints.get(0)[1] == 268
                    && pressPoints.get(1)[0] == 480 && pressPoints.get(1)[1] == 268
                    && pressPoints.get(2)[0] == 1440 && pressPoints.get(2)[1] == 808
                    && pressPoints.get(3)[0] == 1440 && pressPoints.get(3)[1] == 808;
            result("T4", t4, "click trái: nút " + presses + " / nhả " + releases
                    + ", tọa độ Server " + pressPoints.get(0)[0] + "," + pressPoints.get(0)[1]
                    + " (trái) và " + pressPoints.get(2)[0] + "," + pressPoints.get(2)[1]
                    + " (phải)");

            // T5: gõ phím.
            server.events.clear();
            for (java.awt.event.KeyListener kl : panel.getKeyListeners()) {
                kl.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED,
                        System.currentTimeMillis(), 0, KeyEvent.VK_H, 'h'));
                kl.keyReleased(new KeyEvent(panel, KeyEvent.KEY_RELEASED,
                        System.currentTimeMillis(), 0, KeyEvent.VK_H, 'h'));
            }
            Packet keyPress = server.events.poll(2, TimeUnit.SECONDS);
            Packet keyRelease = server.events.poll(2, TimeUnit.SECONDS);
            boolean t5 = keyPress != null && keyRelease != null
                    && keyPress.type() == PacketType.KEY_PRESS
                    && keyRelease.type() == PacketType.KEY_RELEASE
                    && PacketIO.toInts(keyPress.data())[0] == KeyEvent.VK_H
                    && PacketIO.toInts(keyRelease.data())[0] == KeyEvent.VK_H;
            result("T5", t5, "gửi KEY_PRESS/KEY_RELEASE mã " + KeyEvent.VK_H + " (phím H)");

            // ---------- T6: ngắt kết nối giữa chừng ----------
            server.closeCurrentClients();
            String reason = session.disconnects.poll(2, TimeUnit.SECONDS);
            session.receiver.shutdown();
            session.client.disconnect();
            boolean t6 = reason != null && reason.contains("Server đã đóng kết nối");
            result("T6", t6, "Server đóng kết nối -> Client báo \"" + reason + "\"");

            // ---------- T9: tự kết nối lại khi có mạng trở lại ----------
            // Client (RemoteClientFrame) tạo RemoteClient mới và thử lại sau 1..5 giây.
            // Ở đây kiểm tra phần Client: kết nối mới tới cùng Server nhận được khung hình tiếp.
            ClientSession second = new ClientSession();
            long reconnectStart = System.nanoTime();
            second.start("127.0.0.1", server.port(), PIN);
            boolean reconnected = second.firstFrame.await(2, TimeUnit.SECONDS);
            long reconnectMs = (second.firstFrameAtNanos - reconnectStart) / 1_000_000L;
            boolean t9 = reconnected && server.connections.get() == 2 && reconnectMs <= 2000;
            result("T9", t9, "kết nối lại thành công (" + server.connections.get()
                    + " lần kết nối), nhận khung hình sau " + reconnectMs + " ms");
            second.receiver.shutdown();
            second.client.disconnect();

            // ---------- T8: sai mật khẩu/PIN bị từ chối ----------
            ClientSession wrong = new ClientSession();
            String rejectMessage = null;
            try {
                wrong.start("127.0.0.1", server.port(), WRONG_PIN);
            } catch (IOException e) {
                rejectMessage = e.getMessage();
            }
            boolean t8 = rejectMessage != null
                    && rejectMessage.contains("Mật khẩu/PIN không đúng");
            result("T8", t8, "nhập sai PIN -> Server từ chối, Client báo \""
                    + rejectMessage + "\"");

            // ---------- T7: cần chạy tay trên 2 máy LAN ----------
            System.out.println("T7: cần chạy tay trên 2 máy trong cùng mạng LAN (RemoteServer đã có trên main)");
        } finally {
            server.close();
        }

        System.out.println(ok ? "ISSUE16_OK" : "ISSUE16_FAIL");
        if (!ok) {
            System.exit(1);
        }
    }
}
