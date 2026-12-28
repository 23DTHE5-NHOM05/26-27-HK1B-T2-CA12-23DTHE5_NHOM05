package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.ui;

import java.awt.AWTException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.ClipboardSync;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.FrameReceiver;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.RemoteClient;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.ClipboardCodec;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.ClipboardWatcher;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.InputController;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.capture.ScreenCapture;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.network.FrameSender;

/**
 * Giao diện Client (máy được điều khiển, Issue #45, #47).
 *
 * <p>Client chỉ nhập địa chỉ IP, cổng, PIN để kết nối tới Server. Sau khi
 * Server xác thực và gửi {@code CONTROL_START}, Client chia sẻ màn hình của
 * mình cho Server, thực hiện sự kiện chuột/bàn phím Server gửi tới và hiện
 * thanh luôn nổi trên cùng có nút <strong>NGẮT KẾT NỐI NGAY</strong>. Client
 * không hiển thị và không điều khiển màn hình Server.</p>
 */
public class RemoteClientFrame extends JFrame {

    private static final int RECONNECT_MIN_DELAY_MS = 1000;
    private static final int RECONNECT_MAX_DELAY_MS = 5000;
    private static final Color APP_BACKGROUND = new Color(242, 245, 249);
    private static final Color CARD_BACKGROUND = Color.WHITE;
    private static final Color TEXT_PRIMARY = new Color(27, 43, 65);
    private static final Color TEXT_SECONDARY = new Color(94, 110, 130);
    private static final Color ACCENT = new Color(37, 99, 235);
    private static final Color SUCCESS = new Color(20, 125, 78);
    private static final Color DANGER = new Color(185, 55, 55);

    private final JTextField hostField = new JTextField("127.0.0.1", 22);
    private final JTextField portField = new JTextField(String.valueOf(RemoteClient.DEFAULT_PORT), 6);
    private final JPasswordField pinField = new JPasswordField(14);
    private final JButton connectButton = new JButton("Kết nối");
    private final JButton disconnectButton = new JButton("Ngắt kết nối");
    private final JLabel statusLabel = new JLabel("Chưa kết nối");
    private final JLabel infoTitleLabel = new JLabel("Chưa kết nối", SwingConstants.CENTER);
    private final JLabel infoDetailLabel = new JLabel(
            "Nhập địa chỉ IP máy Server, cổng và PIN rồi bấm Kết nối.", SwingConstants.CENTER);

    private RemoteClient client;
    private FrameReceiver frameReceiver;
    private Timer reconnectTimer;

    /** Người dùng chủ động ngắt -> không tự kết nối lại. */
    private boolean userDisconnected = true;

    /** Tăng mỗi lần kết nối/ngắt để bỏ qua callback cũ. */
    private long connectionId;
    private String lastHost = "";
    private int lastPort;
    private int reconnectAttempt;

    /** Client đang bị Server điều khiển. */
    private volatile boolean controlled;
    private ScreenCapture controlledCapture;
    private InputController controlledInputController;
    private volatile InputController.Session controlledInput;
    private FrameSender reverseSender;
    private ClipboardWatcher clipboardWatcher;
    private ClipboardSync clipboardSync;
    private ControlBar controlBar;

    public RemoteClientFrame() {
        super("Remote Desktop | Client");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(APP_BACKGROUND);

        styleInput(hostField);
        styleInput(portField);
        styleInput(pinField);
        styleButton(connectButton, true);
        styleButton(disconnectButton, false);

        hostField.setToolTipText("Nhập địa chỉ IP LAN hoặc Tailscale của máy Server");
        portField.setToolTipText("Cổng Server (mặc định 12345)");
        pinField.setToolTipText("PIN / mật khẩu đã cấu hình trên máy Server");

        JPanel topArea = new JPanel(new BorderLayout(0, 14));
        topArea.setBackground(APP_BACKGROUND);
        topArea.setBorder(BorderFactory.createEmptyBorder(18, 20, 14, 20));
        topArea.add(buildHeader(), BorderLayout.NORTH);
        topArea.add(buildConnectionCard(), BorderLayout.CENTER);

        JPanel centerArea = new JPanel(new BorderLayout());
        centerArea.setBackground(APP_BACKGROUND);
        centerArea.setBorder(BorderFactory.createEmptyBorder(0, 20, 12, 20));
        centerArea.add(buildStatusCard(), BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setBackground(CARD_BACKGROUND);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(222, 228, 236)),
                BorderFactory.createEmptyBorder(10, 20, 10, 20)));
        statusLabel.setForeground(TEXT_PRIMARY);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        statusLabel.setText("Chưa kết nối");
        JLabel roleLabel = new JLabel("Máy này chỉ chia sẻ màn hình cho Server");
        roleLabel.setForeground(TEXT_SECONDARY);
        roleLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        footer.add(statusLabel, BorderLayout.WEST);
        footer.add(roleLabel, BorderLayout.EAST);

        JPanel bottomArea = new JPanel(new BorderLayout());
        bottomArea.setBackground(APP_BACKGROUND);
        bottomArea.setBorder(BorderFactory.createEmptyBorder(0, 20, 16, 20));
        bottomArea.add(footer, BorderLayout.CENTER);

        disconnectButton.setEnabled(false);

        add(topArea, BorderLayout.NORTH);
        add(centerArea, BorderLayout.CENTER);
        add(bottomArea, BorderLayout.SOUTH);

        connectButton.addActionListener(e -> connect());
        disconnectButton.addActionListener(e -> disconnect());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                if (!isDisplayable()) {
                    shutdown();
                }
            }
        });

        pack();
        setMinimumSize(new Dimension(820, 560));
        setSize(Math.max(getWidth(), 1000), Math.max(getHeight(), 640));
        setLocationRelativeTo(null);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = new JLabel("Remote Desktop — Client");
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
        title.setForeground(TEXT_PRIMARY);
        JLabel subtitle = new JLabel("Máy được điều khiển • nhập IP và PIN của Server để kết nối");
        subtitle.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        subtitle.setForeground(TEXT_SECONDARY);
        JPanel titles = new JPanel(new BorderLayout(0, 3));
        titles.setOpaque(false);
        titles.add(title, BorderLayout.NORTH);
        titles.add(subtitle, BorderLayout.SOUTH);
        header.add(titles, BorderLayout.WEST);
        return header;
    }

    private JPanel buildConnectionCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(CARD_BACKGROUND);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(222, 228, 236)),
                BorderFactory.createEmptyBorder(8, 12, 12, 12)));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(CARD_BACKGROUND);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 5, 4, 8);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridy = 0;
        c.gridx = 0;
        JLabel hostLabel = new JLabel("Địa chỉ IP máy chủ");
        hostLabel.setForeground(TEXT_PRIMARY);
        hostLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        hostLabel.setLabelFor(hostField);
        form.add(hostLabel, c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(hostField, c);
        c.gridx = 2;
        c.weightx = 0;
        form.add(fieldLabel("Cổng", portField), c);
        c.gridx = 3;
        form.add(portField, c);
        c.gridx = 4;
        form.add(fieldLabel("PIN", pinField), c);
        c.gridx = 5;
        c.weightx = 0.35;
        form.add(pinField, c);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        actions.setBackground(CARD_BACKGROUND);
        actions.add(connectButton);
        actions.add(disconnectButton);
        JPanel fieldsAndActions = new JPanel(new BorderLayout(0, 5));
        fieldsAndActions.setBackground(CARD_BACKGROUND);
        fieldsAndActions.add(form, BorderLayout.CENTER);
        fieldsAndActions.add(actions, BorderLayout.SOUTH);
        card.add(fieldsAndActions, BorderLayout.CENTER);
        return card;
    }

    private JLabel fieldLabel(String text, JTextField field) {
        JLabel label = new JLabel(text);
        label.setForeground(TEXT_SECONDARY);
        label.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        label.setLabelFor(field);
        return label;
    }

    private JPanel buildStatusCard() {
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(CARD_BACKGROUND);
        card.setBorder(BorderFactory.createLineBorder(new Color(222, 228, 236)));
        JPanel texts = new JPanel(new GridLayout(2, 1, 0, 8));
        texts.setOpaque(false);
        infoTitleLabel.setForeground(TEXT_PRIMARY);
        infoTitleLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        infoDetailLabel.setForeground(TEXT_SECONDARY);
        infoDetailLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        texts.add(infoTitleLabel);
        texts.add(infoDetailLabel);
        card.add(texts);
        return card;
    }

    private void styleInput(JTextField field) {
        field.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        field.setForeground(TEXT_PRIMARY);
        field.setBackground(Color.WHITE);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(205, 214, 225)),
                BorderFactory.createEmptyBorder(7, 9, 7, 9)));
    }

    private void styleButton(JButton button, boolean primary) {
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        button.setFocusPainted(true);
        button.setOpaque(true);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(primary ? ACCENT : new Color(205, 214, 225)),
                BorderFactory.createEmptyBorder(7, 12, 7, 12)));
        button.setBackground(primary ? ACCENT : Color.WHITE);
        button.setForeground(primary ? Color.WHITE : TEXT_PRIMARY);
    }

    private void connect() {
        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            setStatus("Cổng không hợp lệ");
            return;
        }
        if (host.isEmpty()) {
            setStatus("Địa chỉ máy chủ không được để trống");
            return;
        }
        lastHost = host;
        lastPort = port;
        userDisconnected = false;
        reconnectAttempt = 0;
        cancelReconnect();
        startConnect(false);
    }

    /**
     * Mở kết nối tới {@code lastHost:lastPort}. Nếu thất bại và không phải
     * người dùng chủ động ngắt thì hẹn tự kết nối lại.
     */
    private void startConnect(boolean isReconnect) {
        final long id = ++connectionId;
        final RemoteClient attemptClient = new RemoteClient();
        final String host = lastHost;
        final int port = lastPort;
        final String pin = new String(pinField.getPassword());

        setControlsEnabled(false);
        connectButton.setEnabled(false);
        disconnectButton.setEnabled(true);
        if (isReconnect) {
            setStatus("Đang thử kết nối lại (lần " + reconnectAttempt + ") tới "
                    + host + ":" + port + "...");
        } else {
            setStatus("Đang kết nối tới " + host + ":" + port + "...");
        }
        setInfo("Đang kết nối...", "Tới " + host + ":" + port);

        SwingWorker<Void, Void> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() throws Exception {
                attemptClient.connect(host, port, pin);
                return null;
            }

            @Override
            protected void done() {
                if (id != connectionId || userDisconnected) {
                    attemptClient.disconnect();
                    return;
                }
                try {
                    get();
                    client = attemptClient;
                    onConnected();
                } catch (Exception e) {
                    attemptClient.disconnect();
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    String message = cause instanceof IOException && cause.getMessage() != null
                            ? cause.getMessage() : "Không kết nối được";
                    if (isReconnect && !(cause instanceof java.net.ProtocolException)
                            && !(cause instanceof javax.net.ssl.SSLHandshakeException)) {
                        scheduleReconnect("Kết nối lại thất bại: " + message);
                    } else {
                        setStatus("Kết nối thất bại: " + message);
                        setInfo("Kết nối thất bại", message);
                        setControlsEnabled(true);
                        connectButton.setEnabled(true);
                        disconnectButton.setEnabled(false);
                    }
                }
            }
        };
        worker.execute();
    }

    private void onConnected() {
        reconnectAttempt = 0;
        setStatus("Đã kết nối tới " + lastHost + ":" + lastPort);
        setInfo("Đã kết nối", "Đang chờ Server bắt đầu điều khiển...");
        connectButton.setEnabled(false);
        disconnectButton.setEnabled(true);
        hostField.setEnabled(false);
        portField.setEnabled(false);
        pinField.setEnabled(false);
        startReceiver();
    }

    /**
     * Xử lý khi mất kết nối ngoài ý muốn: dọn kết nối cũ và hẹn thử lại.
     */
    private void handleConnectionLost(String reason) {
        connectionId++;
        cleanupConnection();
        if (userDisconnected) {
            return;
        }
        scheduleReconnect(reason);
    }

    private void scheduleReconnect(String reason) {
        if (userDisconnected) {
            return;
        }
        cancelReconnect();
        int delay = Math.min(RECONNECT_MAX_DELAY_MS,
                RECONNECT_MIN_DELAY_MS * Math.max(1, reconnectAttempt));
        setStatus(reason + " - tự kết nối lại sau " + (delay / 1000)
                + " giây (lần " + (reconnectAttempt + 1) + ")");
        setInfo("Mất kết nối", reason + " - đang thử kết nối lại...");
        connectButton.setEnabled(false);
        disconnectButton.setEnabled(true);
        hostField.setEnabled(false);
        portField.setEnabled(false);
        pinField.setEnabled(false);
        reconnectTimer = new Timer(delay, e -> {
            cancelReconnect();
            if (!userDisconnected) {
                reconnectAttempt++;
                startConnect(true);
            }
        });
        reconnectTimer.setRepeats(false);
        reconnectTimer.start();
    }

    private void cancelReconnect() {
        if (reconnectTimer != null) {
            reconnectTimer.stop();
            reconnectTimer = null;
        }
    }

    private void startReceiver() {
        final long id = connectionId;
        FrameReceiver.Listener listener = new FrameReceiver.Listener() {
            @Override
            public void onScreenInfo(int width, int height) {
                // Client không hiển thị màn hình Server.
            }

            @Override
            public void onFrame(BufferedImage image, int compressedBytes, long latencyNanos) {
                // Client không hiển thị màn hình Server.
            }

            @Override
            public void onClipboardData(byte[] data) {
                // Server gửi clipboard của mình xuống (gói CLIPBOARD_DATA, Issue #49).
                if (id != connectionId || !controlled || data == null || data.length == 0) {
                    return;
                }
                try {
                    String text = ClipboardCodec.decode(data);
                    if (text.isEmpty()) {
                        return;
                    }
                    ClipboardWatcher watcher = clipboardWatcher;
                    if (watcher != null) {
                        watcher.applyRemoteText(text);
                    }
                } catch (IOException e) {
                    // Dữ liệu sai UTF-8 hoặc quá 64 KB: bỏ qua.
                }
            }

            @Override
            public void onControlStart() {
                if (id == connectionId) {
                    enterControlledMode();
                }
            }

            @Override
            public void onControlStop() {
                if (id == connectionId) {
                    exitControlledMode();
                }
            }

            @Override
            public void onRemoteMouseMove(int x, int y) {
                InputController.Session input = controlledInput;
                if (input != null) {
                    input.moveMouse(x, y);
                }
            }

            @Override
            public void onRemoteMousePress(int button) {
                InputController.Session input = controlledInput;
                if (input != null) {
                    input.pressMouse(button);
                }
            }

            @Override
            public void onRemoteMouseRelease(int button) {
                InputController.Session input = controlledInput;
                if (input != null) {
                    input.releaseMouse(button);
                }
            }

            @Override
            public void onRemoteMouseWheel(int steps) {
                InputController.Session input = controlledInput;
                if (input != null) {
                    input.scroll(steps);
                }
            }

            @Override
            public void onRemoteKeyPress(int keyCode) {
                InputController.Session input = controlledInput;
                if (input != null) {
                    input.pressKey(keyCode);
                }
            }

            @Override
            public void onRemoteKeyRelease(int keyCode) {
                InputController.Session input = controlledInput;
                if (input != null) {
                    input.releaseKey(keyCode);
                }
            }

            @Override
            public void onDisconnected(String reason) {
                if (id == connectionId) {
                    handleConnectionLost(reason);
                }
            }
        };
        frameReceiver = new FrameReceiver(client.getInputStream(), listener);
        frameReceiver.start();
    }

    /**
     * Server bắt đầu điều khiển máy này (nhận gói CONTROL_START, Issue #45/#47):
     * bật thanh cảnh báo luôn nổi trên cùng, chia sẻ màn hình Client cho Server
     * và thực hiện sự kiện chuột/bàn phím Server gửi tới.
     */
    private void enterControlledMode() {
        if (controlled || client == null) {
            return;
        }
        try {
            if (controlledCapture == null) {
                controlledCapture = new ScreenCapture();
                controlledInputController = new InputController(controlledCapture.getScreenBounds());
            }
            controlledInput = controlledInputController.openSession();
        } catch (AWTException e) {
            setStatus("Không thể bắt đầu bị điều khiển: " + e.getMessage());
            setInfo("Không thể chia sẻ màn hình", e.getMessage() == null ? "" : e.getMessage());
            return;
        }
        controlled = true;
        DataOutputStream out = client.getOutputStream();
        if (out != null) {
            FrameSender sender = new FrameSender(out, controlledCapture, "ClientScreenSender");
            reverseSender = sender;
            sender.start();
            clipboardSync = new ClipboardSync(out, null);
        }
        startClipboardWatcher();
        showControlBar();
        setInfo("Server đang điều khiển máy này",
                "Màn hình của bạn đang được chia sẻ. Bấm NGẮT KẾT NỐI NGAY trên thanh đỏ để dừng.");
        setStatus("Server đang điều khiển máy này");
    }

    /**
     * Server dừng điều khiển (gói CONTROL_STOP): tắt thanh cảnh báo, dừng gửi
     * màn hình Client.
     */
    private void exitControlledMode() {
        if (!controlled) {
            return;
        }
        stopControlledMode();
        setInfo("Đã kết nối", "Server đã dừng điều khiển. Đang chờ...");
        setStatus("Server đã dừng điều khiển");
    }

    /**
     * Dọn trạng thái bị điều khiển: nhả phím/nút đang giữ, dừng luồng gửi màn
     * hình Client và đóng thanh ngắt kết nối.
     */
    private void stopControlledMode() {
        controlled = false;
        stopClipboardWatcher();
        clipboardSync = null;
        InputController.Session input = controlledInput;
        controlledInput = null;
        if (input != null) {
            try {
                input.close();
            } catch (RuntimeException ignored) {
                // Không cần xử lý khi dọn phiên điều khiển.
            }
        }
        FrameSender sender = reverseSender;
        reverseSender = null;
        if (sender != null) {
            sender.shutdown();
            sender.interrupt();
        }
        hideControlBar();
    }

    /**
     * Bắt đầu theo dõi clipboard Client khi đang bị điều khiển (Issue #49).
     * Lấy clipboard hiện tại làm mốc, không tự gửi ngay khi vừa kết nối.
     */
    private void startClipboardWatcher() {
        stopClipboardWatcher();
        ClipboardWatcher watcher = new ClipboardWatcher(text -> {
            if (!controlled) {
                return;
            }
            ClipboardSync sync = clipboardSync;
            if (sync == null) {
                return;
            }
            try {
                sync.sendText(text);
            } catch (IOException e) {
                // Văn bản quá 64 KB hoặc không encode được: bỏ qua.
            }
        });
        clipboardWatcher = watcher;
        watcher.start();
    }

    private void stopClipboardWatcher() {
        ClipboardWatcher watcher = clipboardWatcher;
        clipboardWatcher = null;
        if (watcher != null) {
            watcher.close();
        }
    }

    private void showControlBar() {
        if (controlBar != null) {
            controlBar.setVisible(true);
            controlBar.toFront();
            return;
        }
        controlBar = new ControlBar(lastHost.isEmpty() ? "Server" : lastHost, this::disconnect);
        controlBar.setVisible(true);
        controlBar.toFront();
    }

    private void hideControlBar() {
        if (controlBar != null) {
            controlBar.dispose();
            controlBar = null;
        }
    }

    /**
     * Dọn tài nguyên của kết nối hiện tại (không đổi trạng thái người dùng).
     */
    private void cleanupConnection() {
        cancelReconnect();
        stopControlledMode();
        if (frameReceiver != null) {
            frameReceiver.shutdown();
            frameReceiver = null;
        }
        if (client != null) {
            client.disconnect();
            client = null;
        }
    }

    private void disconnect() {
        userDisconnected = true;
        connectionId++;
        reconnectAttempt = 0;
        cleanupConnection();
        setStatus("Đã ngắt kết nối");
        setInfo("Chưa kết nối", "Nhập địa chỉ IP máy Server, cổng và PIN rồi bấm Kết nối.");
        setControlsEnabled(true);
        connectButton.setEnabled(true);
        disconnectButton.setEnabled(false);
    }

    private void shutdown() {
        userDisconnected = true;
        connectionId++;
        cancelReconnect();
        cleanupConnection();
    }

    private void setStatus(String text) {
        statusLabel.setText(text);
        String lower = text.toLowerCase(Locale.ROOT);
        if (text.startsWith("Đã kết nối")) {
            statusLabel.setForeground(SUCCESS);
        } else if (text.startsWith("Server đang điều khiển")) {
            statusLabel.setForeground(DANGER);
        } else if (lower.contains("thất bại") || lower.contains("không hợp lệ")
                || lower.contains("không được để trống") || lower.contains("mất kết nối")) {
            statusLabel.setForeground(DANGER);
        } else if (text.startsWith("Đang")) {
            statusLabel.setForeground(ACCENT);
        } else {
            statusLabel.setForeground(TEXT_PRIMARY);
        }
    }

    private void setInfo(String title, String detail) {
        infoTitleLabel.setText(title);
        infoDetailLabel.setText(detail);
    }

    private void setControlsEnabled(boolean enabled) {
        hostField.setEnabled(enabled);
        portField.setEnabled(enabled);
        pinField.setEnabled(enabled);
        connectButton.setEnabled(enabled);
    }

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("Không chạy giao diện trong môi trường headless");
            return;
        }
        SwingUtilities.invokeLater(() -> new RemoteClientFrame().setVisible(true));
    }
}
