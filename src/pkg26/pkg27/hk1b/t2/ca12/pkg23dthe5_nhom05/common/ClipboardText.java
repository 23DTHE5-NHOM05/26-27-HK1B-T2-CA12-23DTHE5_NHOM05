package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common;

import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;

/**
 * Đọc và ghi clipboard văn bản của máy (Issue #49).
 *
 * <p>Dùng ở cả Server và Client để đọc/ghi clipboard an toàn: không ném lỗi
 * khi clipboard đang bị ứng dụng khác chiếm hoặc máy chạy headless.</p>
 */
public final class ClipboardText {

    private ClipboardText() {
    }

    /**
     * Đọc nội dung văn bản hiện tại của clipboard hệ thống.
     *
     * @return văn bản hiện tại; chuỗi rỗng nếu clipboard trống hoặc không chứa
     * văn bản (ảnh, tệp, ...); {@code null} nếu clipboard đang bận hoặc không
     * đọc được
     */
    public static String readText() {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            if (!clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                return "";
            }
            Object data = clipboard.getData(DataFlavor.stringFlavor);
            return data == null ? "" : data.toString();
        } catch (UnsupportedFlavorException | IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Đặt nội dung văn bản vào clipboard hệ thống.
     *
     * @param text nội dung cần đặt (không được null)
     * @return {@code true} nếu ghi thành công; {@code false} nếu clipboard
     * đang bận hoặc không ghi được
     */
    public static boolean writeText(String text) {
        if (text == null) {
            return false;
        }
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            clipboard.setContents(new StringSelection(text), null);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
