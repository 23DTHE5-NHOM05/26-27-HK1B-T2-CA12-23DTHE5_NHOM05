package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.network;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.Arrays;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketIO;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.PacketType;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.capture.ScreenCapture;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.media.ImageEncoder;

/**
 * Luồng gửi khung hình màn hình của Server tới một Client qua TCP.
 *
 * <p>Ngay khi bắt đầu, luồng gửi gói {@link PacketType#SCREEN_INFO}. Sau đó
 * luồng lặp lại: chụp màn hình, nén JPEG và gửi gói {@link PacketType#FRAME}
 * theo tốc độ khung hình đã cấu hình.</p>
 *
 * <p>Khi bật tùy chọn bỏ qua khung hình trùng lặp, khung nào có điểm ảnh
 * giống hệt khung đã gửi trước đó sẽ không được nén và không được gửi.</p>
 *
 * <p>Khi bật gửi phần thay đổi (mặc định bật, Issue #36), nếu chỉ một phần
 * khung hình đổi thì Server tính hình chữ nhật bao vùng đổi, nén JPEG vùng đó
 * và gửi gói {@link PacketType#FRAME_DELTA} thay cho cả khung. Vùng đổi lớn
 * hơn nửa khung, đổi kích thước, hoặc đã lâu chưa gửi cả khung thì Server gửi
 * lại cả khung bằng gói {@link PacketType#FRAME}.</p>
 *
 * <p>Chất lượng JPEG và FPS được tự điều chỉnh theo tốc độ mạng, và ảnh được
 * thu nhỏ theo kích thước tối đa đã cấu hình.</p>
 */
public class FrameSender extends Thread {

    /** Số khung hình mỗi giây mặc định. */
    public static final int DEFAULT_FPS = 20;

    /** Chất lượng JPEG mặc định. */
    public static final float DEFAULT_JPEG_QUALITY = 0.7f;

    /** Chất lượng JPEG thấp nhất khi tự điều chỉnh theo tốc độ mạng. */
    public static final float MIN_ADAPTIVE_QUALITY = 0.5f;

    /** Chất lượng JPEG cao nhất khi tự điều chỉnh theo tốc độ mạng. */
    public static final float MAX_ADAPTIVE_QUALITY = 0.8f;

    /** Số khung hình mỗi giây thấp nhất khi tự điều chỉnh theo tốc độ mạng. */
    public static final int MIN_ADAPTIVE_FPS = 5;

    /** Chiều rộng khung hình tối đa mặc định (giúp giảm dữ liệu truyền). */
    public static final int DEFAULT_MAX_WIDTH = 1280;
    private static final int MIN_FPS = 1;
    private static final int MAX_FPS = 60;
    private static final int FPS_STEP = 1;
    private static final float STEP_DOWN = 0.05f;
    private static final float STEP_UP = 0.02f;
    /** Tỷ lệ diện tích đổi tối đa để gửi vùng thay đổi thay vì cả khung. */
    private static final float MAX_DELTA_RATIO = 0.5f;
    /** Sau khoảng thời gian này Server gửi lại cả khung để Client đồng bộ lại. */
    private static final long FULL_FRAME_INTERVAL_NS = 5_000_000_000L;

    /** Kết nối sở hữu luồng gửi; null khi gửi qua luồng dùng chung (Issue #45). */
    private final Socket socket;
    private final ScreenCapture capture;
    private final DataOutputStream sharedOut;
    private final Object pauseMonitor = new Object();
    private volatile boolean paused;
    private volatile int targetFps = DEFAULT_FPS;
    private volatile int activeFps = DEFAULT_FPS;
    private volatile float jpegQuality = DEFAULT_JPEG_QUALITY;
    private volatile float activeJpegQuality = DEFAULT_JPEG_QUALITY;
    private volatile int maxWidth = DEFAULT_MAX_WIDTH;
    private volatile int maxHeight;
    private volatile boolean skipUnchangedFrames = true;
    private volatile boolean deltaFrames = true;
    private volatile boolean running = true;
    private volatile int[] lastSentPixels;
    private int lastSentMaxWidth;
    private int lastSentMaxHeight;
    private int[] lastSentScaledPixels;
    private int lastSentWidth;
    private int lastSentHeight;
    private long lastFullFrameNanos;

    /**
     * @param socket kết nối TCP tới Client
     * @param capture bộ chụp màn hình của Server
     */
    public FrameSender(Socket socket, ScreenCapture capture) {
        this(socket, capture, null);
    }

    /**
     * @param socket kết nối TCP tới Client
     * @param capture bộ chụp màn hình của Server
     * @param out luồng gửi dùng chung với {@code EventReceiver} (ví dụ để trả
     * lời gói clipboard), hoặc {@code null} để tự tạo luồng gửi mới
     */
    public FrameSender(Socket socket, ScreenCapture capture, DataOutputStream out) {
        super("FrameSender-" + socket.getRemoteSocketAddress());
        this.socket = socket;
        this.capture = capture;
        this.sharedOut = out;
        setDaemon(true);
    }

    /**
     * Tạo luồng gửi khung hình qua luồng ghi dùng chung, không sở hữu kết nối
     * (dùng khi Client gửi màn hình cho Server lúc bị điều khiển, Issue #45).
     *
     * @param out luồng ghi của kết nối đang mở
     * @param capture bộ chụp màn hình của máy đang gửi
     * @param name tên luồng
     */
    public FrameSender(DataOutputStream out, ScreenCapture capture, String name) {
        super(name);
        this.socket = null;
        this.capture = capture;
        this.sharedOut = out;
        setDaemon(true);
    }

    public int getTargetFps() {
        return targetFps;
    }

    /**
     * Số khung hình mỗi giây đang thực sự dùng, tự giảm khi mạng chậm và
     * tăng lại khi mạng tốt.
     */
    public int getActiveFps() {
        return activeFps;
    }

    public void setTargetFps(int fps) {
        if (fps < MIN_FPS || fps > MAX_FPS) {
            throw new IllegalArgumentException("FPS phải trong khoảng " + MIN_FPS + " đến " + MAX_FPS);
        }
        this.targetFps = fps;
        this.activeFps = fps;
    }

    public float getJpegQuality() {
        return jpegQuality;
    }

    public void setJpegQuality(float quality) {
        float safeQuality = Math.max(MIN_ADAPTIVE_QUALITY,
                Math.min(MAX_ADAPTIVE_QUALITY, quality));
        this.jpegQuality = safeQuality;
        this.activeJpegQuality = safeQuality;
    }

    /**
     * Chất lượng JPEG đang được dùng cho khung hình gần nhất.
     */
    public float getActiveJpegQuality() {
        return activeJpegQuality;
    }

    /**
     * Chiều rộng khung hình tối đa. Dùng 0 để giữ nguyên kích thước màn hình.
     */
    public int getMaxWidth() {
        return maxWidth;
    }

    public void setMaxWidth(int maxWidth) {
        if (maxWidth < 0) {
            throw new IllegalArgumentException("Chiều rộng tối đa không được âm");
        }
        this.maxWidth = maxWidth;
    }

    /**
     * Chiều cao khung hình tối đa. Dùng 0 để giữ nguyên chiều cao màn hình.
     */
    public int getMaxHeight() {
        return maxHeight;
    }

    public void setMaxHeight(int maxHeight) {
        if (maxHeight < 0) {
            throw new IllegalArgumentException("Chiều cao tối đa không được âm");
        }
        this.maxHeight = maxHeight;
    }

    /**
     * Đặt kích thước tối đa của khung hình gửi cho Client (ví dụ theo kích
     * thước vùng hiển thị của Client). Dùng 0 để không giới hạn chiều đó.
     */
    public void setTargetSize(int width, int height) {
        setMaxWidth(width);
        setMaxHeight(height);
    }

    /**
     * Có đang bỏ qua khung hình trùng lặp hay không (mặc định bật).
     */
    public boolean isSkipUnchangedFrames() {
        return skipUnchangedFrames;
    }

    /**
     * Bật hoặc tắt việc bỏ qua khung hình trùng lặp.
     *
     * <p>Khi bật, khung hình có điểm ảnh giống hệt khung đã gửi gần nhất sẽ
     * không được nén và không được gửi, giúp giảm băng thông và CPU. Tắt tùy
     * chọn này để luôn gửi mọi khung hình.</p>
     */
    public void setSkipUnchangedFrames(boolean skipUnchangedFrames) {
        this.skipUnchangedFrames = skipUnchangedFrames;
        if (!skipUnchangedFrames) {
            lastSentPixels = null;
            lastSentScaledPixels = null;
        }
    }

    /**
     * Có đang gửi phần thay đổi của khung hình hay không (mặc định bật).
     */
    public boolean isDeltaFrames() {
        return deltaFrames;
    }

    /**
     * Bật hoặc tắt việc gửi phần thay đổi (Issue #36).
     *
     * <p>Khi bật, khung hình chỉ đổi một phần sẽ được gửi bằng gói
     * {@link PacketType#FRAME_DELTA}. Khi tắt, mọi khung hình thay đổi đều gửi
     * cả khung bằng gói {@link PacketType#FRAME}.</p>
     */
    public void setDeltaFrames(boolean deltaFrames) {
        this.deltaFrames = deltaFrames;
        lastSentScaledPixels = null;
    }

    /**
     * Tạm dừng gửi khung hình nhưng không đóng kết nối (Issue #45).
     */
    public void pause() {
        paused = true;
    }

    /**
     * Gửi tiếp khung hình sau khi tạm dừng. Lần gửi kế tiếp là cả khung để
     * bên nhận đồng bộ lại.
     */
    public void resumeSending() {
        synchronized (pauseMonitor) {
            lastSentPixels = null;
            lastSentScaledPixels = null;
            lastSentWidth = 0;
            lastSentHeight = 0;
            lastFullFrameNanos = 0;
            paused = false;
            pauseMonitor.notifyAll();
        }
    }

    /**
     * Dừng luồng gửi và đóng kết nối của Client (nếu luồng sở hữu kết nối).
     */
    public void shutdown() {
        running = false;
        closeQuietly();
    }

    @Override
    public void run() {
        try {
            DataOutputStream out = sharedOut;
            if (out == null) {
                out = new DataOutputStream(
                        new BufferedOutputStream(socket.getOutputStream()));
            }
            if (socket != null) {
                socket.setTcpNoDelay(true);
            }
            sendScreenInfo(out);

            while (running && (socket == null || !socket.isClosed())) {
                synchronized (pauseMonitor) {
                    while (running && paused) {
                        pauseMonitor.wait();
                    }
                }
                if (!running) {
                    break;
                }
                long frameStart = System.nanoTime();
                long frameInterval = 1_000_000_000L / Math.max(MIN_FPS, activeFps);

                BufferedImage image = capture.capture();
                int limitWidth = maxWidth;
                int limitHeight = maxHeight;
                int[] pixels = skipUnchangedFrames ? copyPixels(image) : null;
                if (pixels != null && isSameAsLastSent(pixels, limitWidth, limitHeight)) {
                    sleepRemaining(frameStart, frameInterval);
                    continue;
                }

                image = scaleIfNeeded(image);
                byte[] payload;
                byte type;
                int[] scaledPixels = null;
                Rectangle changed = null;
                if (pixels != null && deltaFrames && canSendDelta(image)) {
                    scaledPixels = copyPixels(image);
                    changed = diffBounds(lastSentScaledPixels, scaledPixels,
                            image.getWidth(), image.getHeight());
                    if (changed == null) {
                        // Điểm ảnh đổi nhưng sau khi thu nhỏ thì ảnh không đổi.
                        lastSentMaxWidth = limitWidth;
                        lastSentMaxHeight = limitHeight;
                        lastSentPixels = pixels;
                        sleepRemaining(frameStart, frameInterval);
                        continue;
                    }
                }
                boolean sendDelta = changed != null
                        && (long) changed.width * changed.height
                        <= (long) (MAX_DELTA_RATIO * image.getWidth() * image.getHeight())
                        && System.nanoTime() - lastFullFrameNanos < FULL_FRAME_INTERVAL_NS;
                if (sendDelta) {
                    BufferedImage region = image.getSubimage(changed.x, changed.y,
                            changed.width, changed.height);
                    byte[] jpeg = ImageEncoder.encodeJpeg(region, activeJpegQuality);
                    payload = deltaPayload(changed, jpeg);
                    type = PacketType.FRAME_DELTA;
                } else {
                    payload = ImageEncoder.encodeJpeg(image, activeJpegQuality);
                    type = PacketType.FRAME;
                    lastFullFrameNanos = System.nanoTime();
                }
                synchronized (out) {
                    PacketIO.writePacket(out, type, payload);
                }
                if (pixels != null) {
                    lastSentMaxWidth = limitWidth;
                    lastSentMaxHeight = limitHeight;
                    lastSentPixels = pixels;
                    lastSentScaledPixels = !deltaFrames ? null
                            : (scaledPixels != null ? scaledPixels : copyPixels(image));
                    lastSentWidth = image.getWidth();
                    lastSentHeight = image.getHeight();
                }

                long elapsed = System.nanoTime() - frameStart;
                adjustAdaptive(elapsed, frameInterval);
                long nextInterval = 1_000_000_000L / Math.max(MIN_FPS, activeFps);
                sleepRemaining(frameStart, nextInterval);
            }
        } catch (IOException e) {
            if (running) {
                String target = socket == null ? "Client"
                        : String.valueOf(socket.getRemoteSocketAddress());
                System.out.println("[FrameSender] Mất kết nối với "
                        + target + ": " + e.getMessage());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            running = false;
            closeQuietly();
        }
    }

    /**
     * Thu nhỏ ảnh theo kích thước tối đa (chiều rộng, chiều cao) đã cấu
     * hình, giữ đúng tỷ lệ và không phóng to.
     */
    private BufferedImage scaleIfNeeded(BufferedImage image) {
        int limitWidth = maxWidth;
        int limitHeight = maxHeight;
        if ((limitWidth <= 0 || image.getWidth() <= limitWidth)
                && (limitHeight <= 0 || image.getHeight() <= limitHeight)) {
            return image;
        }
        return ImageEncoder.scaleToFit(image, limitWidth, limitHeight);
    }

    /**
     * Chép điểm ảnh ra mảng int để so sánh với khung đã gửi trước đó.
     */
    private static int[] copyPixels(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (image.getType() == BufferedImage.TYPE_INT_RGB) {
            int[] data = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            return Arrays.copyOf(data, width * height);
        }
        return image.getRGB(0, 0, width, height, null, 0, width);
    }

    /**
     * Có thể gửi phần thay đổi không: cần đã gửi cả khung trước đó với cùng
     * kích thước ảnh đã thu nhỏ.
     */
    private boolean canSendDelta(BufferedImage image) {
        return lastSentScaledPixels != null
                && lastSentWidth == image.getWidth()
                && lastSentHeight == image.getHeight();
    }

    /**
     * Tìm hình chữ nhật nhỏ nhất bao hết các điểm ảnh khác nhau giữa hai khung.
     *
     * @return hình chữ nhật vùng đổi, hoặc {@code null} nếu hai khung giống hệt
     */
    private static Rectangle diffBounds(int[] previous, int[] current, int width, int height) {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = -1;
        int maxY = -1;
        int idx = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++, idx++) {
                if (previous[idx] != current[idx]) {
                    if (x < minX) {
                        minX = x;
                    }
                    if (x > maxX) {
                        maxX = x;
                    }
                    if (y < minY) {
                        minY = y;
                    }
                    if (y > maxY) {
                        maxY = y;
                    }
                }
            }
        }
        return maxX < 0 ? null : new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }

    /**
     * Tạo dữ liệu gói FRAME_DELTA: 4 số nguyên [x, y, rộng, cao] + ảnh JPEG.
     */
    private static byte[] deltaPayload(Rectangle region, byte[] jpeg) {
        byte[] payload = new byte[4 * Integer.BYTES + jpeg.length];
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        buffer.putInt(region.x);
        buffer.putInt(region.y);
        buffer.putInt(region.width);
        buffer.putInt(region.height);
        buffer.put(jpeg);
        return payload;
    }

    /**
     * Kiểm tra khung mới có trùng khớp hoàn toàn với khung đã gửi gần nhất
     * không. Nếu kích thước tối đa thay đổi thì coi như khác để gửi lại.
     */
    private boolean isSameAsLastSent(int[] pixels, int limitWidth, int limitHeight) {
        int[] lastPixels = lastSentPixels;
        return lastPixels != null
                && limitWidth == lastSentMaxWidth
                && limitHeight == lastSentMaxHeight
                && Arrays.equals(pixels, lastPixels);
    }

    /**
     * Giảm chất lượng JPEG và FPS khi một khung gửi quá lâu (mạng chậm),
     * tăng lại khi đường truyền còn nhanh để giữ độ trễ thấp.
     */
    private void adjustAdaptive(long elapsedNs, long frameIntervalNs) {
        if (elapsedNs > frameIntervalNs) {
            activeJpegQuality = Math.max(MIN_ADAPTIVE_QUALITY, activeJpegQuality - STEP_DOWN);
            activeFps = Math.max(MIN_ADAPTIVE_FPS, activeFps - FPS_STEP);
        } else {
            activeJpegQuality = Math.min(MAX_ADAPTIVE_QUALITY, activeJpegQuality + STEP_UP);
            if (elapsedNs < (long) (frameIntervalNs * 0.7)) {
                activeFps = Math.min(targetFps, activeFps + FPS_STEP);
            }
        }
    }

    /**
     * Gửi kích thước màn hình gốc để Client biết cách quy đổi tọa độ chuột.
     */
    private void sendScreenInfo(DataOutputStream out) throws IOException {
        synchronized (out) {
            PacketIO.writePacket(out, PacketType.SCREEN_INFO,
                    PacketIO.toBytes(capture.getScreenWidth(), capture.getScreenHeight()));
        }
    }

    /**
     * Nghỉ cho đủ thời gian của một khung để giữ đúng tốc độ FPS.
     */
    private void sleepRemaining(long frameStartNs, long frameIntervalNs) throws InterruptedException {
        long remainingNs = frameIntervalNs - (System.nanoTime() - frameStartNs);
        if (remainingNs > 0) {
            Thread.sleep(remainingNs / 1_000_000L, (int) (remainingNs % 1_000_000L));
        }
    }

    private void closeQuietly() {
        if (socket != null && !socket.isClosed()) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Không cần xử lý khi đóng kết nối.
            }
        }
    }
}
