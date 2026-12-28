package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05;

import javax.swing.SwingUtilities;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.ui.RemoteServerFrame;

/**
 * Điểm khởi động giao diện Server (máy điều khiển, Issue #45, #47).
 *
 * <p>Server tự động xem và điều khiển mọi Client kết nối thành công. Chạy
 * riêng với giao diện Client ({@link App}).</p>
 */
public class ServerApp {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new RemoteServerFrame().setVisible(true));
    }
}
