package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Kiểm thử ClipboardWatcher và ClipboardCodec cho Issue #49 bằng clipboard
 * giả lập (không đọc/ghi clipboard thật của máy).
 *
 * <p>Chạy:
 * {@code java -cp "build/classes;build/demo-classes" pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.Issue49ClipboardTest}
 * </p>
 */
public class Issue49ClipboardTest {

    private static boolean ok = true;

    private static void check(String code, String detail, boolean pass) {
        System.out.println(code + ": " + detail + " -> " + (pass ? "OK" : "FAIL"));
        ok &= pass;
    }

    private static boolean waitFor(java.util.function.BooleanSupplier cond, long timeoutMs)
            throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            if (cond.getAsBoolean()) {
                return true;
            }
            Thread.sleep(25);
        }
        return cond.getAsBoolean();
    }

    public static void main(String[] args) throws Exception {
        testFirstReadNull();
        testWatchAndSync();
        testCodecLimits();
        if (!ok) {
            System.out.println("ISSUE49_FAIL");
            System.exit(1);
        }
        System.out.println("ISSUE49_OK");
        System.exit(0);
    }

    /**
     * Trường hợp lần đọc đầu tiên trả null vì clipboard bận: không được gửi
     * văn bản có sẵn; lần đọc thành công đầu tiên chỉ đặt mốc, sau đó văn bản
     * mới mới được gửi đúng một lần.
     */
    private static void testFirstReadNull() throws Exception {
        AtomicReference<String> clipboard = new AtomicReference<>("văn bản cũ có sẵn");
        AtomicBoolean busy = new AtomicBoolean(true);
        List<String> sent = new CopyOnWriteArrayList<>();
        ClipboardWatcher watcher = new ClipboardWatcher(
                text -> sent.add(text),
                () -> busy.get() ? null : clipboard.get(),
                text -> {
                    if (busy.get()) {
                        return false;
                    }
                    clipboard.set(text);
                    return true;
                });
        watcher.start();
        Thread.sleep(600);
        check("R1", "start() khi lần đọc đầu trả null: không gửi gì", sent.isEmpty());

        busy.set(false);
        Thread.sleep(900);
        check("R2", "Đọc thành công văn bản cũ có sẵn: chỉ đặt mốc, không gửi", sent.isEmpty());

        clipboard.set("văn bản mới");
        boolean got = waitFor(() -> sent.size() == 1 && "văn bản mới".equals(sent.get(0)), 2000);
        Thread.sleep(600);
        check("R3", "Sau đó copy văn bản mới: gửi đúng một lần", got && sent.size() == 1);
        watcher.close();
    }

    private static void testWatchAndSync() throws Exception {
        AtomicReference<String> clipboard = new AtomicReference<>("ban đầu");
        AtomicBoolean busy = new AtomicBoolean(false);
        List<String> sent = new CopyOnWriteArrayList<>();
        ClipboardWatcher watcher = new ClipboardWatcher(
                text -> sent.add(text),
                () -> busy.get() ? null : clipboard.get(),
                text -> {
                    if (busy.get()) {
                        return false;
                    }
                    clipboard.set(text);
                    return true;
                });
        watcher.start();
        Thread.sleep(550);
        check("W1", "Không gửi văn bản có sẵn ngay khi bắt đầu: " + sent, sent.isEmpty());

        clipboard.set("local 1");
        boolean got1 = waitFor(() -> sent.contains("local 1"), 2000);
        check("W2", "Copy trên máy này (local 1) được báo để gửi: " + sent, got1);
        Thread.sleep(550);
        check("W3", "Không gửi lặp lại local 1: " + sent, sent.size() == 1);

        watcher.applyRemoteText("remote 1");
        boolean applied1 = waitFor(() -> "remote 1".equals(clipboard.get()), 1500);
        Thread.sleep(550);
        check("W4", "Văn bản từ máy kia được ghi vào clipboard máy này", applied1);
        check("W5", "Không gửi ngược văn bản remote 1 (chống lặp): " + sent, sent.size() == 1);

        busy.set(true);
        watcher.applyRemoteText("remote 2");
        Thread.sleep(550);
        boolean notYet = !"remote 2".equals(clipboard.get());
        busy.set(false);
        boolean retried = waitFor(() -> "remote 2".equals(clipboard.get()), 2000);
        Thread.sleep(500);
        check("W6", "Clipboard bận thì thử lại lần sau và ghi remote 2", notYet && retried);
        check("W7", "Không gửi ngược remote 2 sau khi thử lại: " + sent, sent.size() == 1);

        clipboard.set("");
        Thread.sleep(550);
        check("W8", "Bỏ qua clipboard rỗng, không gửi: " + sent, sent.size() == 1);

        clipboard.set("local 2");
        boolean again = waitFor(() -> sent.size() == 2 && "local 2".equals(sent.get(1)), 2000);
        check("W9", "Copy văn bản mới sau khi clipboard rỗng vẫn được gửi: " + sent, again);

        watcher.close();
        clipboard.set("sau khi đóng");
        Thread.sleep(550);
        check("W10", "Sau close() watcher dừng hẳn, không gửi thêm: " + sent,
                sent.size() == 2 && !watcher.isRunning());

        check("W11", "ClipboardText.writeText(null) trả về false", !ClipboardText.writeText(null));
        ClipboardText.readText(); // Chỉ đọc thử, không thay đổi clipboard hệ thống.
        check("W12", "ClipboardText.readText() không ném lỗi khi đọc clipboard hệ thống", true);
    }

    private static void testCodecLimits() {
        try {
            ClipboardCodec.decode(new byte[]{(byte) 0xFF, (byte) 0xFE});
            check("D1", "ClipboardCodec.decode từ chối UTF-8 sai", false);
        } catch (IOException e) {
            check("D1", "ClipboardCodec.decode từ chối UTF-8 sai", true);
        }
        try {
            ClipboardCodec.encode("c".repeat(ClipboardCodec.MAX_CLIPBOARD_BYTES + 1));
            check("D2", "ClipboardCodec.encode từ chối quá 64 KB", false);
        } catch (IOException e) {
            check("D2", "ClipboardCodec.encode từ chối quá 64 KB", true);
        }
    }
}
