package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common;

import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Theo dõi clipboard văn bản của máy để đồng bộ với máy kia (Issue #49).
 *
 * <p>Watcher chạy trên luồng nền, đọc clipboard định kỳ mỗi
 * {@link #POLL_INTERVAL_MS} mili giây. Khi văn bản trên máy thay đổi so với
 * mốc {@code baseline}, watcher gọi {@link Listener#onLocalClipboardChanged}
 * để bên nhận gửi sang máy kia. Khi nhận văn bản từ máy kia, gọi
 * {@link #applyRemoteText(String)}: watcher ghi vào clipboard máy và cập nhật
 * {@code baseline} để không gửi ngược lại (chống vòng lặp). Nếu clipboard đang
 * bận, watcher thử lại ở lần sau.</p>
 */
public final class ClipboardWatcher implements AutoCloseable {

    /** Nhận văn bản mới khi người dùng copy trên máy này. Gọi trên luồng nền. */
    public interface Listener {

        /**
         * @param text văn bản không rỗng, đã khác lần trước
         */
        void onLocalClipboardChanged(String text);
    }

    /** Khoảng thời gian giữa hai lần đọc clipboard (mili giây). */
    public static final long POLL_INTERVAL_MS = 400L;

    private final Listener listener;
    private final Supplier<String> reader;
    private final Predicate<String> writer;
    private final Object lock = new Object();

    private boolean running;
    private Thread thread;
    /** Đã có mốc clipboard chưa; false khi lần đọc đầu tiên thất bại (null). */
    private boolean hasBaseline;
    private String baseline = "";
    private String pendingRemote;

    public ClipboardWatcher(Listener listener) {
        this(listener, ClipboardText::readText, ClipboardText::writeText);
    }

    /**
     * Dùng cho kiểm thử: thay clipboard hệ thống bằng hàm đọc/ghi giả.
     */
    ClipboardWatcher(Listener listener, Supplier<String> reader, Predicate<String> writer) {
        if (listener == null) {
            throw new IllegalArgumentException("Listener không được null");
        }
        if (reader == null || writer == null) {
            throw new IllegalArgumentException("Hàm đọc/ghi clipboard không được null");
        }
        this.listener = listener;
        this.reader = reader;
        this.writer = writer;
    }

    /**
     * Bắt đầu theo dõi. Lấy văn bản clipboard hiện tại làm mốc nên không gửi
     * văn bản có sẵn ngay khi vừa bắt đầu. Gọi lại khi đang chạy thì bỏ qua.
     */
    public void start() {
        synchronized (lock) {
            if (running) {
                return;
            }
            String initial = reader.get();
            if (initial != null) {
                baseline = initial;
                hasBaseline = true;
            } else {
                // Clipboard đang bận: chưa có mốc; lần đọc thành công đầu tiên
                // chỉ dùng để đặt mốc, không gửi văn bản có sẵn từ trước.
                baseline = "";
                hasBaseline = false;
            }
            pendingRemote = null;
            running = true;
            thread = new Thread(this::loop, "ClipboardWatcher");
            thread.setDaemon(true);
            thread.start();
        }
    }

    /** Dừng theo dõi và bỏ văn bản đang chờ ghi. Gọi nhiều lần vẫn an toàn. */
    @Override
    public void close() {
        Thread worker;
        synchronized (lock) {
            if (!running && thread == null) {
                return;
            }
            running = false;
            pendingRemote = null;
            worker = thread;
            thread = null;
            lock.notifyAll();
        }
        if (worker != null) {
            worker.interrupt();
        }
    }

    public boolean isRunning() {
        synchronized (lock) {
            return running;
        }
    }

    /**
     * Áp dụng văn bản nhận từ máy kia vào clipboard máy này. Watcher sẽ ghi
     * ngay (hoặc thử lại nếu clipboard bận) và không gửi ngược văn bản đó.
     * Nếu watcher chưa/không chạy thì bỏ qua.
     */
    public void applyRemoteText(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        synchronized (lock) {
            if (!running) {
                return;
            }
            pendingRemote = text;
            lock.notifyAll();
        }
    }

    private void loop() {
        while (true) {
            String textToSend = null;
            synchronized (lock) {
                if (!running) {
                    return;
                }
                if (pendingRemote != null) {
                    // Đang có văn bản từ máy kia: ưu tiên ghi, bận thì thử lại lần sau.
                    if (writer.test(pendingRemote)) {
                        baseline = pendingRemote;
                        hasBaseline = true;
                        pendingRemote = null;
                    }
                } else {
                    String current = reader.get();
                    if (current != null) {
                        if (!hasBaseline) {
                            // Lần đọc thành công đầu tiên chỉ đặt mốc, không gửi.
                            baseline = current;
                            hasBaseline = true;
                        } else if (!current.equals(baseline)) {
                            baseline = current;
                            if (!current.isEmpty()) {
                                textToSend = current;
                            }
                        }
                    }
                }
            }
            if (textToSend != null) {
                listener.onLocalClipboardChanged(textToSend);
            }
            synchronized (lock) {
                if (!running) {
                    return;
                }
                try {
                    lock.wait(POLL_INTERVAL_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }
}
