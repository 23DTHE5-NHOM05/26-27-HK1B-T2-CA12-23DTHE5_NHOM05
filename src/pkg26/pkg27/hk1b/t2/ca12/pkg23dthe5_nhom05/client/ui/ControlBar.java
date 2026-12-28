package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

/**
 * Thanh luôn nổi trên cùng khi Client đang bị Server điều khiển (Issue #45).
 *
 * <p>Người dùng máy Client luôn thấy thông báo và nút
 * <strong>NGẮT KẾT NỐI NGAY</strong> để chủ động ngắt kết nối, kể cả khi chuột
 * và bàn phím đang bị Server điều khiển. Đóng thanh hoặc bấm Esc khi thanh
 * đang có focus cũng ngắt kết nối.</p>
 */
final class ControlBar extends JFrame {

    ControlBar(String serverAddress, Runnable onDisconnect) {
        super("Đang bị điều khiển từ xa");
        setAlwaysOnTop(true);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);

        Color background = new Color(153, 27, 27);
        JPanel content = new JPanel(new BorderLayout(14, 0));
        content.setBackground(background);
        content.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        JLabel title = new JLabel("ĐANG BỊ ĐIỀU KHIỂN TỪ XA");
        title.setForeground(Color.WHITE);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        JLabel detail = new JLabel("Máy " + serverAddress
                + " đang điều khiển máy này. Bấm nút để ngắt kết nối ngay.");
        detail.setForeground(new Color(254, 226, 226));
        detail.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        JPanel labels = new JPanel(new GridLayout(2, 1, 0, 3));
        labels.setOpaque(false);
        labels.add(title);
        labels.add(detail);

        JButton stopButton = new JButton("NGẮT KẾT NỐI NGAY");
        stopButton.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        stopButton.setBackground(Color.WHITE);
        stopButton.setForeground(new Color(185, 28, 28));
        stopButton.setOpaque(true);
        stopButton.setFocusPainted(true);
        stopButton.setToolTipText("Ngắt kết nối và dừng bị Server điều khiển");
        stopButton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(254, 202, 202)),
                BorderFactory.createEmptyBorder(10, 18, 10, 18)));
        stopButton.addActionListener(e -> onDisconnect.run());

        content.add(labels, BorderLayout.CENTER);
        content.add(stopButton, BorderLayout.EAST);
        setContentPane(content);

        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "disconnect");
        getRootPane().getActionMap().put("disconnect", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                onDisconnect.run();
            }
        });
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                onDisconnect.run();
            }
        });

        pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getMaximumWindowBounds();
        setLocation(screen.x + Math.max(0, (screen.width - getWidth()) / 2), screen.y + 16);
    }
}
