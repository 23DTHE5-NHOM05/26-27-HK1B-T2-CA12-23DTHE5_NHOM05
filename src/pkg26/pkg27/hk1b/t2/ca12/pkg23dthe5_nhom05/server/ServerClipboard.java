package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server;

import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;

/**
 * Đọc và ghi clipboard văn bản của máy Server (Issue #35).
 */
final class ServerClipboard {

    private ServerClipboard() {
    }

    /**
     * Đặt nội dung clipboard của máy Server.
     *
     * @param text nội dung cần đặt
     * @throws IllegalStateException nếu clipboard đang bị chiếm hoặc không dùng được
     */
    static void setText(String text) {
        Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
        clipboard.setContents(new StringSelection(text), null);
    }

    /**
     * Đọc nội dung văn bản của clipboard máy Server.
     *
     * @return nội dung văn bản; chuỗi rỗng nếu clipboard trống, bị chiếm hoặc
     * không chứa văn bản
     * @throws IOException nếu không đọc được clipboard
     */
    static String getText() throws IOException {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            if (!clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                return "";
            }
            Object data = clipboard.getData(DataFlavor.stringFlavor);
            return data == null ? "" : data.toString();
        } catch (UnsupportedFlavorException | IllegalStateException e) {
            throw new IOException("Không đọc được clipboard máy Server: " + e.getMessage(), e);
        }
    }
}
