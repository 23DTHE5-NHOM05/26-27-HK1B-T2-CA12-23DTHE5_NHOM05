package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.ui;

import java.awt.AWTException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.KeyEvent;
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
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.ClipboardSync;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.ConnectionStats;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.EventSender;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.FrameReceiver;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.network.RemoteClient;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.ClipboardCodec;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.InputController;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.capture.ScreenCapture;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.network.FrameSender;

/**
 * Giao diện Client điều khiển màn hình từ xa.
 *
 * <p>Hỗ trợ hiển thị FPS/độ trễ/băng thông, bật/tắt toàn màn hình bằng F11 và
 * tự kết nối lại khi mất kết nối.</p>
 */
public class RemoteClientFrame extends JFrame {

    private static final int STATS_INTERVAL_MS = 1000;
    private static final int RECONNECT_MIN_DELAY_MS = 1000;
    private static final int RECONNECT_MAX_DELAY_MS = 5000;
    /** Thời gian giữ thông báo clipboard trên dòng trạng thái (giây). */
    private static final long NOTICE_DURATION_NANOS = 4_000_000_000L;
    private static final Color APP_BACKGROUND = new Color(242, 245, 249);
    private static final Color CARD_BACKGROUND = Color.WHITE;
    private static final Color TEXT_PRIMARY = new Color(27, 43, 65);
    private static final Color TEXT_SECONDARY = new Color(94, 110, 130);
    private static final Color ACCENT = new Color(37, 99, 235);

    private final RemoteScreenPanel screenPanel = new RemoteScreenPanel();
    private final JTextField hostField = new JTextField("127.0.0.1", 22);
    private final JTextField portField = new JTextField(String.valueOf(RemoteClient.DEFAULT_PORT), 6);
    private final JPasswordField pinField = new JPasswordField(14);
    private final JButton connectButton = new JButton("Kết nối LAN");
    private final JButton disconnectButton = new JButton("Ngắt kết nối");
    private final JButton sendClipboardButton = new JButton("Gửi clipboard");
    private final JButton fetchClipboardButton = new JButton("Lấy clipboard");
    private final JLabel statusLabel = new JLabel("Chưa kết nối");
    private final JLabel statsLabel = new JLabel("FPS: —    Độ trễ: —    Băng thông: —");
    private final JTabbedPane connectionModeTabs = new JTabbedPane();
    private final JLabel hostLabel = new JLabel("Địa chỉ máy chủ");
    private final ConnectionStats stats = new ConnectionStats();
    private final Timer statsTimer = new Timer(STATS_INTERVAL_MS, e -> updateStatsStatus());

    private RemoteClient client;
    private FrameReceiver frameReceiver;
    private EventSender eventSender;
    private ClipboardSync clipboardSync;
    private Timer reconnectTimer;

    /** Client đang bị Server điều khiển (Issue #45). */
    private boolean controlled;
    private ScreenCapture controlledCapture;
    private InputController controlledInputController;
    private volatile InputController.Session controlledInput;
    private FrameSender reverseSender;
    private ControlBar controlBar;

    /** Thông báo tạm thời (ví dụ kết quả clipboard) đang hiển thị trên dòng trạng thái. */
    private String noticeText;
    private long noticeUntilNanos;

    /** Người dùng chủ động ngắt -> không tự kết nối lại. */
    private boolean userDisconnected = true;

    /** Tăng mỗi lần kết nối/ngắt để bỏ qua callback cũ. */
    private long connectionId;
    private String lastHost = "";
    private int lastPort;
    private int reconnectAttempt;

    private boolean fullScreen;
    private Rectangle windowedBounds;
    private final KeyEventDispatcher fullScreenKeyDispatcher = this::handleGlobalKey;

    public RemoteClientFrame() {
        super("Remote Desktop | Client");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(0, 0));
        getContentPane().setBackground(APP_BACKGROUND);

        styleInput(hostField);
        styleInput(portField);
        styleInput(pinField);
        styleButton(connectButton, true);
        styleButton(disconnectButton, false);
        styleButton(sendClipboardButton, false);
        styleButton(fetchClipboardButton, false);

        connectionModeTabs.addTab("Mạng LAN", createModeInfoPanel(
                "Kết nối trong cùng mạng Wi-Fi hoặc mạng nội bộ.",
                "Nhập địa chỉ IP của máy chủ, ví dụ 192.168.1.10."));
        connectionModeTabs.addTab("Tailscale", createModeInfoPanel(
                "Kết nối riêng tư giữa hai máy ở các mạng khác nhau.",
                "Cài và đăng nhập Tailscale trên cả hai máy, rồi nhập IP 100.x hoặc tên máy chủ."));
        connectionModeTabs.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        connectionModeTabs.setBackground(CARD_BACKGROUND);
        hostField.setToolTipText("Nhập IP LAN, IP Tailscale (100.x) hoặc tên máy Tailscale");
        portField.setToolTipText("Cổng Server (mặc định 12345)");
        pinField.setToolTipText("PIN đã cấu hình trên máy Server");
        connectionModeTabs.addChangeListener(e -> updateConnectionMode());

        JPanel connectionCard = buildConnectionCard();
        JPanel topArea = new JPanel(new BorderLayout(0, 14));
        topArea.setBackground(APP_BACKGROUND);
        topArea.setBorder(BorderFactory.createEmptyBorder(18, 20, 14, 20));
        topArea.add(buildHeader(), BorderLayout.NORTH);
        topArea.add(connectionCard, BorderLayout.CENTER);

        JPanel screenArea = new JPanel(new BorderLayout());
        screenArea.setBackground(APP_BACKGROUND);
        screenArea.setBorder(BorderFactory.createEmptyBorder(0, 20, 12, 20));
        screenPanel.setBorder(BorderFactory.createLineBorder(new Color(210, 218, 229)));
        screenArea.add(screenPanel, BorderLayout.CENTER);

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actionBar.setBackground(CARD_BACKGROUND);
        actionBar.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        actionBar.add(sendClipboardButton);
        actionBar.add(fetchClipboardButton);
        JLabel shortcutLabel = new JLabel("F11  Toàn màn hình");
        shortcutLabel.setForeground(TEXT_SECONDARY);
        shortcutLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        actionBar.add(shortcutLabel);

        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setBackground(CARD_BACKGROUND);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(222, 228, 236)),
                BorderFactory.createEmptyBorder(10, 20, 10, 20)));
        statusLabel.setForeground(TEXT_PRIMARY);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        statusLabel.setText("Chưa kết nối");
        statsLabel.setForeground(TEXT_SECONDARY);
        statsLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        footer.add(statusLabel, BorderLayout.WEST);
        footer.add(statsLabel, BorderLayout.EAST);

        JPanel bottomArea = new JPanel(new BorderLayout());
        bottomArea.setBackground(APP_BACKGROUND);
        bottomArea.setBorder(BorderFactory.createEmptyBorder(0, 20, 16, 20));
        bottomArea.add(actionBar, BorderLayout.NORTH);
        bottomArea.add(footer, BorderLayout.SOUTH);

        disconnectButton.setEnabled(false);
        sendClipboardButton.setEnabled(false);
        fetchClipboardButton.setEnabled(false);

        add(topArea, BorderLayout.NORTH);
        add(screenArea, BorderLayout.CENTER);
        add(bottomArea, BorderLayout.SOUTH);

        connectButton.addActionListener(e -> connect());
        disconnectButton.addActionListener(e -> disconnect());
        sendClipboardButton.addActionListener(e -> sendClipboardToServer());
        fetchClipboardButton.addActionListener(e -> requestClipboardFromServer());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                // dispose() cũng được gọi khi bật/tắt toàn màn hình (sau đó
                // cửa sổ được hiện lại). Chỉ dọn khi cửa sổ thật sự đóng.
                if (!isDisplayable()) {
                    shutdown();
                }
            }
        });
        KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .addKeyEventDispatcher(fullScreenKeyDispatcher);

        pack();
        setMinimumSize(new java.awt.Dimension(860, 620));
        setSize(Math.max(getWidth(), 1120), Math.max(getHeight(), 760));
        setLocationRelativeTo(null);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = new JLabel("Remote Desktop");
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
        title.setForeground(TEXT_PRIMARY);
        JLabel subtitle = new JLabel("Kết nối và điều khiển máy tính từ xa");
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
        card.add(connectionModeTabs, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(CARD_BACKGROUND);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 5, 4, 8);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridy = 0;
        c.gridx = 0;
        hostLabel.setLabelFor(hostField);
        form.add(hostLabel, c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(hostField, c);
        c.gridx = 2;
        c.weightx = 0;
        JLabel portLabel = new JLabel("Cổng");
        portLabel.setForeground(TEXT_SECONDARY);
        portLabel.setLabelFor(portField);
        form.add(portLabel, c);
        c.gridx = 3;
        form.add(portField, c);
        c.gridx = 4;
        JLabel pinLabel = new JLabel("PIN");
        pinLabel.setForeground(TEXT_SECONDARY);
        pinLabel.setLabelFor(pinField);
        form.add(pinLabel, c);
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

    private JPanel createModeInfoPanel(String title, String detail) {
        JPanel panel = new JPanel(new BorderLayout(8, 2));
        panel.setBackground(CARD_BACKGROUND);
        panel.setBorder(BorderFactory.createEmptyBorder(6, 4, 3, 4));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setForeground(TEXT_PRIMARY);
        titleLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        JLabel detailLabel = new JLabel(detail);
        detailLabel.setForeground(TEXT_SECONDARY);
        detailLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        panel.add(titleLabel, BorderLayout.NORTH);
        panel.add(detailLabel, BorderLayout.CENTER);
        return panel;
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

    private boolean isTailscaleMode() {
        return connectionModeTabs.getSelectedIndex() == 1;
    }

    private void updateConnectionMode() {
        boolean tailscale = isTailscaleMode();
        hostLabel.setText(tailscale ? "Địa chỉ Tailscale" : "Địa chỉ máy chủ");
        connectButton.setText(tailscale ? "Kết nối Tailscale" : "Kết nối LAN");
        if (tailscale && ("127.0.0.1".equals(hostField.getText().trim())
                || "localhost".equalsIgnoreCase(hostField.getText().trim()))) {
            hostField.setText("");
        } else if (!tailscale && hostField.getText().trim().isEmpty()) {
            hostField.setText("127.0.0.1");
        }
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
            setStatus(isTailscaleMode()
                    ? "Nhập IP Tailscale hoặc tên máy chủ"
                    : "Địa chỉ máy chủ không được để trống");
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
                        setControlsEnabled(true);
                        connectButton.setEnabled(true);
                        disconnectButton.setEnabled(false);
                        statsLabel.setText("FPS: —    Độ trễ: —    Băng thông: —");
                    }
                }
            }
        };
        worker.execute();
    }

    private void onConnected() {
        reconnectAttempt = 0;
        stats.reset();
        screenPanel.clearFrame();
        setStatus("Đã kết nối tới " + lastHost + ":" + lastPort);
        connectButton.setEnabled(false);
        disconnectButton.setEnabled(true);
        hostField.setEnabled(false);
        portField.setEnabled(false);
        pinField.setEnabled(false);
        connectionModeTabs.setEnabled(false);
        startEventSender();
        startReceiver();
        statsTimer.start();
        screenPanel.requestFocusInWindow();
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
        connectButton.setEnabled(false);
        disconnectButton.setEnabled(true);
        hostField.setEnabled(false);
        portField.setEnabled(false);
        pinField.setEnabled(false);
        connectionModeTabs.setEnabled(false);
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
                if (id != connectionId) {
                    return;
                }
                screenPanel.setScreenInfo(width, height);
            }

            @Override
            public void onFrame(BufferedImage image, int compressedBytes, long latencyNanos) {
                if (id != connectionId) {
                    return;
                }
                stats.recordFrame(compressedBytes, latencyNanos);
                screenPanel.setFrameImage(image);
            }

            @Override
            public void onClipboardData(byte[] data) {
                if (id != connectionId) {
                    return;
                }
                handleClipboardData(data);
            }

            @Override
            public void onControlStart() {
                if (id != connectionId) {
                    return;
                }
                enterControlledMode();
            }

            @Override
            public void onControlStop() {
                if (id != connectionId) {
                    return;
                }
                exitControlledMode();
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
                if (id != connectionId) {
                    return;
                }
                handleConnectionLost(reason);
            }
        };
        frameReceiver = new FrameReceiver(client.getInputStream(), listener);
        frameReceiver.start();
    }

    private void startEventSender() {
        final long id = connectionId;
        EventSender.ErrorListener errorListener = error -> SwingUtilities.invokeLater(() -> {
            if (id != connectionId) {
                return;
            }
            handleConnectionLost("Mất kết nối: " + error.getMessage());
        });
        eventSender = new EventSender(client.getOutputStream(), errorListener);
        clipboardSync = new ClipboardSync(client.getOutputStream(), errorListener);
        sendClipboardButton.setEnabled(true);
        fetchClipboardButton.setEnabled(true);
        attachScreenEvents();
    }

    /**
     * Gắn sự kiện chuột/bàn phím trên khung xem màn hình để gửi tới Server
     * (chế độ Client điều khiển Server).
     */
    private void attachScreenEvents() {
        screenPanel.setEventListener(new RemoteScreenPanel.EventListener() {
            @Override
            public void onMouseMove(int x, int y) {
                EventSender sender = eventSender;
                if (sender != null) {
                    sender.sendMouseMove(x, y);
                }
            }

            @Override
            public void onMousePress(int x, int y, int awtButton) {
                EventSender sender = eventSender;
                if (sender != null) {
                    sender.sendMousePress(x, y, awtButton);
                }
            }

            @Override
            public void onMouseRelease(int x, int y, int awtButton) {
                EventSender sender = eventSender;
                if (sender != null) {
                    sender.sendMouseRelease(x, y, awtButton);
                }
            }

            @Override
            public void onMouseWheel(int x, int y, int steps) {
                EventSender sender = eventSender;
                if (sender != null) {
                    sender.sendMouseWheel(x, y, steps);
                }
            }

            @Override
            public void onKeyPress(int keyCode) {
                EventSender sender = eventSender;
                if (sender != null) {
                    sender.sendKeyPress(keyCode);
                }
            }

            @Override
            public void onKeyRelease(int keyCode) {
                EventSender sender = eventSender;
                if (sender != null) {
                    sender.sendKeyRelease(keyCode);
                }
            }
        });
    }

    private void stopEventSender() {
        eventSender = null;
        clipboardSync = null;
        sendClipboardButton.setEnabled(false);
        fetchClipboardButton.setEnabled(false);
        screenPanel.setEventListener(null);
    }

    /**
     * Gửi clipboard văn bản của máy Client lên Server. Chuỗi quá lớn bị từ
     * chối và báo trên dòng trạng thái, không gửi gì qua mạng.
     */
    private void sendClipboardToServer() {
        ClipboardSync sync = clipboardSync;
        if (sync == null) {
            setNotice("Chưa kết nối tới Server");
            return;
        }
        String text;
        try {
            text = readLocalClipboard();
        } catch (IOException | UnsupportedFlavorException | IllegalStateException e) {
            setNotice("Không đọc được clipboard máy Client: " + e.getMessage());
            return;
        }
        if (text == null || text.isEmpty()) {
            setNotice("Clipboard máy Client đang trống - không có gì để gửi");
            return;
        }
        try {
            sync.sendText(text);
            setNotice("Đã gửi clipboard tới Server (" + text.length() + " ký tự)");
        } catch (IOException e) {
            setNotice("Không gửi được clipboard: " + e.getMessage());
        }
    }

    /**
     * Yêu cầu Server gửi clipboard của máy Server về Client.
     */
    private void requestClipboardFromServer() {
        ClipboardSync sync = clipboardSync;
        if (sync == null) {
            setNotice("Chưa kết nối tới Server");
            return;
        }
        sync.requestFromServer();
        setNotice("Đang lấy clipboard từ Server...");
    }

    /**
     * Xử lý gói CLIPBOARD_DATA nhận từ Server: giải mã và đặt vào clipboard
     * của máy Client. Gói quá lớn hoặc sai UTF-8 bị bỏ qua và báo lỗi.
     */
    private void handleClipboardData(byte[] data) {
        String text;
        try {
            text = ClipboardCodec.decode(data);
        } catch (IOException e) {
            setNotice("Clipboard từ Server không hợp lệ: " + e.getMessage());
            return;
        }
        if (text.isEmpty()) {
            setNotice("Clipboard trên Server đang trống");
            return;
        }
        try {
            writeLocalClipboard(text);
            setNotice("Đã nhận clipboard từ Server (" + text.length() + " ký tự)");
        } catch (IllegalStateException e) {
            setNotice("Không ghi được clipboard máy Client: " + e.getMessage());
        }
    }

    private static String readLocalClipboard()
            throws IOException, UnsupportedFlavorException {
        Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
        if (!clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
            return null;
        }
        Object data = clipboard.getData(DataFlavor.stringFlavor);
        return data instanceof String ? (String) data : null;
    }

    private static void writeLocalClipboard(String text) {
        Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
        clipboard.setContents(new StringSelection(text), null);
    }

    private void stopReceiver() {
        if (frameReceiver != null) {
            frameReceiver.shutdown();
            frameReceiver = null;
        }
    }

    /**
     * Server bắt đầu điều khiển máy này (nhận gói CONTROL_START, Issue #45):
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
            setNotice("Không thể bắt đầu bị điều khiển: " + e.getMessage());
            return;
        }
        controlled = true;
        screenPanel.clearFrame();
        screenPanel.setEventListener(null);
        sendClipboardButton.setEnabled(false);
        fetchClipboardButton.setEnabled(false);
        DataOutputStream out = client.getOutputStream();
        if (out != null) {
            FrameSender sender = new FrameSender(out, controlledCapture, "ClientScreenSender");
            reverseSender = sender;
            sender.start();
        }
        showControlBar();
        setStatus("Server đang điều khiển máy này");
    }

    /**
     * Server dừng điều khiển (gói CONTROL_STOP): tắt thanh cảnh báo, dừng gửi
     * màn hình Client và trở lại chế độ bình thường.
     */
    private void exitControlledMode() {
        if (!controlled) {
            return;
        }
        stopControlledMode();
        screenPanel.clearFrame();
        if (client != null && client.isConnected() && eventSender != null) {
            attachScreenEvents();
            sendClipboardButton.setEnabled(true);
            fetchClipboardButton.setEnabled(true);
        }
        setStatus("Đã dừng bị điều khiển");
    }

    /**
     * Dọn trạng thái bị điều khiển: nhả phím/nút đang giữ, dừng luồng gửi màn
     * hình Client và đóng thanh ngắt kết nối.
     */
    private void stopControlledMode() {
        controlled = false;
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
        statsTimer.stop();
        cancelReconnect();
        stopControlledMode();
        stopReceiver();
        stopEventSender();
        if (client != null) {
            client.disconnect();
            client = null;
        }
        screenPanel.clearFrame();
    }

    private void disconnect() {
        userDisconnected = true;
        connectionId++;
        reconnectAttempt = 0;
        noticeText = null;
        cleanupConnection();
        setStatus("Đã ngắt kết nối");
        statsLabel.setText("FPS: —    Độ trễ: —    Băng thông: —");
        setControlsEnabled(true);
        connectButton.setEnabled(true);
        disconnectButton.setEnabled(false);
    }

    private void shutdown() {
        userDisconnected = true;
        connectionId++;
        statsTimer.stop();
        cleanupConnection();
        KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .removeKeyEventDispatcher(fullScreenKeyDispatcher);
    }

    private void updateStatsStatus() {
        if (userDisconnected) {
            return;
        }
        if (controlled) {
            statusLabel.setText("Server đang điều khiển máy này - bấm nút đỏ để ngắt kết nối");
            statusLabel.setForeground(new Color(185, 55, 55));
            statsLabel.setText("Đang chia sẻ màn hình cho Server");
            return;
        }
        // Giữ thông báo clipboard trên dòng trạng thái một lúc trước khi trả lại số liệu.
        if (noticeText != null && System.nanoTime() < noticeUntilNanos) {
            return;
        }
        noticeText = null;
        ConnectionStats.Snapshot s = stats.takeSnapshot();
        statusLabel.setText("Đã kết nối tới " + lastHost + ":" + lastPort);
        statsLabel.setText(String.format(Locale.ROOT,
                "FPS: %.1f    Độ trễ: %.0f ms    Băng thông: %.0f KB/s",
                s.fps(), s.latencyMs(), s.bandwidthKBps()));
    }

    private void setStatus(String text) {
        statusLabel.setText(text);
        if (text.startsWith("Đã kết nối")) {
            statusLabel.setForeground(new Color(20, 125, 78));
        } else if (text.startsWith("Server đang điều khiển")) {
            statusLabel.setForeground(new Color(185, 55, 55));
        } else if (text.toLowerCase(Locale.ROOT).contains("thất bại")
                || text.toLowerCase(Locale.ROOT).contains("không hợp lệ")
                || text.toLowerCase(Locale.ROOT).contains("không được để trống")
                || text.toLowerCase(Locale.ROOT).startsWith("nhập ip")) {
            statusLabel.setForeground(new Color(185, 55, 55));
        } else if (text.startsWith("Đang")) {
            statusLabel.setForeground(ACCENT);
        } else {
            statusLabel.setForeground(TEXT_PRIMARY);
        }
    }

    /**
     * Hiện thông báo tạm thời trên dòng trạng thái. Số liệu FPS/độ trễ/băng
     * thông quay lại sau {@link #NOTICE_DURATION_NANOS} nano giây.
     */
    private void setNotice(String text) {
        noticeText = text;
        noticeUntilNanos = System.nanoTime() + NOTICE_DURATION_NANOS;
        setStatus(text);
    }

    private void setControlsEnabled(boolean enabled) {
        hostField.setEnabled(enabled);
        portField.setEnabled(enabled);
        pinField.setEnabled(enabled);
        connectButton.setEnabled(enabled);
        connectionModeTabs.setEnabled(enabled);
    }

    /**
     * Bắt phím F11 ở mọi nơi trong ứng dụng để bật/tắt toàn màn hình.
     */
    private boolean handleGlobalKey(KeyEvent e) {
        if (e.getID() == KeyEvent.KEY_PRESSED && e.getKeyCode() == KeyEvent.VK_F11) {
            toggleFullScreen();
            return true;
        }
        return false;
    }

    private void toggleFullScreen() {
        GraphicsDevice device = getGraphicsConfiguration() == null
                ? null : getGraphicsConfiguration().getDevice();
        if (device == null) {
            return;
        }
        if (!fullScreen) {
            windowedBounds = getBounds();
            try {
                dispose();
                setUndecorated(true);
                setVisible(true);
                device.setFullScreenWindow(this);
                fullScreen = true;
            } catch (RuntimeException ex) {
                // Nếu không vào được toàn màn hình thì trở lại cửa sổ bình thường.
                device.setFullScreenWindow(null);
                setUndecorated(false);
                setBounds(windowedBounds);
                setVisible(true);
                fullScreen = false;
            }
        } else {
            device.setFullScreenWindow(null);
            dispose();
            setUndecorated(false);
            setVisible(true);
            if (windowedBounds != null) {
                setBounds(windowedBounds);
                validate();
            }
            fullScreen = false;
        }
        SwingUtilities.invokeLater(screenPanel::requestFocusInWindow);
    }

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("Không chạy giao diện trong môi trường headless");
            return;
        }
        SwingUtilities.invokeLater(() -> new RemoteClientFrame().setVisible(true));
    }
}
