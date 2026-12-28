package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05;

import javax.swing.SwingUtilities;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.ui.RemoteClientFrame;

/**
 * Điểm khởi động giao diện Client (máy được điều khiển, Issue #47).
 *
 * <p>Client nhập IP + PIN của Server để kết nối; Server tự động điều khiển
 * Client. Giao diện Server chạy riêng bằng {@link ServerApp} (Issue #45).</p>
 */
public class App {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new RemoteClientFrame().setVisible(true));
    }
}
