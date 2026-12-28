package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Enumeration;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.ui.RemoteScreenPanel;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.ClipboardCodec;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.ClipboardWatcher;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.ClientSession;
import pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.ServerEngine;

/**
 * Giao diện riêng của Server (Issue #45), lấy ý tưởng từ UltraViewer:
 * khu vực "Cho phép điều khiển" của máy này gồm địa chỉ IP (LAN hoặc
 * Tailscale), PIN/mật khẩu và nút bật Server.
 *
 * <p>Bật/tắt cổng TLS, xem danh sách Client đang kết nối, nhật ký hoạt động và
 * điều khiển màn hình Client (chuột/bàn phím) trên cùng kết nối.</p>
 */
public class RemoteServerFrame extends JFrame {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int MAX_LOG_CHARS = 120_000;
    private static final Color APP_BACKGROUND = new Color(242, 245, 249);
    private static final Color CARD_BACKGROUND = Color.WHITE;
    private static final Color TEXT_PRIMARY = new Color(27, 43, 65);
    private static final Color TEXT_SECONDARY = new Color(94, 110, 130);
    private static final Color ACCENT = new Color(37, 99, 235);
    private static final Color SUCCESS = new Color(20, 125, 78);
    private static final Color ERROR = new Color(185, 55, 55);
    private static final Color WARNING = new Color(180, 95, 10);
    private static final int DEFAULT_PORT = 12345;

    private final JTabbedPane connectionModeTabs = new JTabbedPane();
    private final JLabel hostLabel = new JLabel("Địa chỉ IP LAN");
    private final JTextField hostField = new JTextField("", 16);
    private final JTextField portField = new JTextField(String.valueOf(DEFAULT_PORT), 5);
    private final JPasswordField pinField = new JPasswordField(12);
    private final JPasswordField storePasswordField = new JPasswordField(14);
    private final JButton startButton = new JButton("Bật Server");
    private final JButton stopButton = new JButton("Tắt Server");
    private final JLabel serverStatusLabel = new JLabel("Chưa bật Server");

    private final DefaultListModel<ClientSession> clientListModel = new DefaultListModel<>();
    private final JList<ClientSession> clientList = new JList<>(clientListModel);

    private final RemoteScreenPanel viewPanel = new RemoteScreenPanel();
    private final CardLayout viewCards = new CardLayout();
    private final JPanel viewCardsPanel = new JPanel(viewCards);
    private final JLabel placeholderLabel = new JLabel(
            "Chờ Client kết nối... Màn hình Client sẽ tự hiện ở đây", SwingConstants.CENTER);
    private final JTextArea logArea = new JTextArea(7, 80);

    private ServerEngine engine;
    /** Client đang được chọn để điều khiển; đọc từ cả EDT và luồng watcher clipboard. */
    private volatile ClientSession controlledSession;
    private ClipboardWatcher clipboardWatcher;
    private String listeningHost = "";
    private int listeningPort = DEFAULT_PORT;

    private final ServerEngine.Listener engineListener = new ServerEngine.Listener() {
        @Override
        public void onLog(String message) {
            SwingUtilities.invokeLater(() -> appendLog(message));
        }

        @Override
        public void onStarted(int port) {
            SwingUtilities.invokeLater(() -> handleStarted(port));
        }

        @Override
        public void onStopped() {
            SwingUtilities.invokeLater(RemoteServerFrame.this::handleStopped);
        }

        @Override
        public void onClientConnected(ClientSession session) {
            SwingUtilities.invokeLater(() -> handleClientConnected(session));
        }

        @Override
        public void onClientDisconnected(ClientSession session, String reason) {
            SwingUtilities.invokeLater(() -> handleClientDisconnected(session, reason));
        }

        @Override
        public void onScreenInfo(ClientSession session, int width, int height) {
            SwingUtilities.invokeLater(() -> {
                if (controlledSession == session) {
                    viewPanel.setScreenInfo(width, height);
                }
            });
        }

        @Override
        public void onFrame(ClientSession session, BufferedImage image) {
            SwingUtilities.invokeLater(() -> {
                if (controlledSession == session) {
                    viewPanel.setFrameImage(image);
                }
            });
        }

        @Override
        public void onClipboardFromClient(ClientSession session, String text) {
            SwingUtilities.invokeLater(() -> handleClipboardFromClient(session, text));
        }
    };

    public RemoteServerFrame() {
        super("Remote Desktop | Server");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(APP_BACKGROUND);

        styleInput(hostField);
        styleInput(portField);
        styleInput(pinField);
        styleInput(storePasswordField);
        styleButton(startButton, true);
        styleButton(stopButton, false);

        String defaultPin = System.getenv("REMOTE_PIN");
        if (defaultPin != null && !defaultPin.isBlank()) {
            pinField.setText(defaultPin);
        }
        String defaultStore = System.getenv("REMOTE_STORE_PASSWORD");
        if (defaultStore != null && !defaultStore.isBlank()) {
            storePasswordField.setText(defaultStore);
        }

        hostField.setToolTipText("Địa chỉ IP LAN hoặc Tailscale của máy này; Client sẽ nhập địa chỉ này để kết nối");
        portField.setToolTipText("Cổng TCP Server lắng nghe (mặc định 12345)");
        pinField.setToolTipText("PIN / mật khẩu Client nhập để kết nối, từ 6 đến 256 ký tự");
        storePasswordField.setToolTipText("Mật khẩu mở tệp ~/.nhom05/server.p12");

        JPanel topArea = new JPanel(new BorderLayout(0, 14));
        topArea.setBackground(APP_BACKGROUND);
        topArea.setBorder(BorderFactory.createEmptyBorder(18, 20, 14, 20));
        topArea.add(buildHeader(), BorderLayout.NORTH);
        topArea.add(buildConfigCard(), BorderLayout.CENTER);

        JPanel centerArea = new JPanel(new BorderLayout(14, 0));
        centerArea.setBackground(APP_BACKGROUND);
        centerArea.setBorder(BorderFactory.createEmptyBorder(0, 20, 14, 20));
        centerArea.add(buildClientListCard(), BorderLayout.WEST);
        centerArea.add(buildViewCard(), BorderLayout.CENTER);

        JPanel logCard = new JPanel(new BorderLayout(0, 6));
        logCard.setBackground(CARD_BACKGROUND);
        logCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(222, 228, 236)),
                BorderFactory.createEmptyBorder(8, 12, 10, 12)));
        JLabel logTitle = new JLabel("Nhật ký Server");
        logTitle.setForeground(TEXT_PRIMARY);
        logTitle.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setForeground(TEXT_PRIMARY);
        logArea.setBackground(new Color(247, 249, 252));
        logCard.add(logTitle, BorderLayout.NORTH);
        logCard.add(new JScrollPane(logArea), BorderLayout.CENTER);

        JPanel bottomArea = new JPanel(new BorderLayout());
        bottomArea.setBackground(APP_BACKGROUND);
        bottomArea.setBorder(BorderFactory.createEmptyBorder(0, 20, 16, 20));
        bottomArea.add(logCard, BorderLayout.CENTER);

        add(topArea, BorderLayout.NORTH);
        add(centerArea, BorderLayout.CENTER);
        add(bottomArea, BorderLayout.SOUTH);

        startButton.addActionListener(e -> startServer());
        stopButton.addActionListener(e -> stopServer());
        clientList.addListSelectionListener(e -> handleClientSelection());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown();
            }
        });

        stopButton.setEnabled(false);
        updateListenAddress();

        pack();
        setMinimumSize(new Dimension(1000, 720));
        setSize(Math.max(getWidth(), 1180), Math.max(getHeight(), 820));
        setLocationRelativeTo(null);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = new JLabel("Remote Desktop — Server");
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
        title.setForeground(TEXT_PRIMARY);
        JLabel subtitle = new JLabel("Điều khiển Client từ xa • chọn IP LAN/Tailscale, nhập PIN rồi bật Server");
        subtitle.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        subtitle.setForeground(TEXT_SECONDARY);
        JPanel titles = new JPanel(new BorderLayout(0, 3));
        titles.setOpaque(false);
        titles.add(title, BorderLayout.NORTH);
        titles.add(subtitle, BorderLayout.SOUTH);
        header.add(titles, BorderLayout.WEST);
        return header;
    }

    private JPanel buildConfigCard() {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBackground(CARD_BACKGROUND);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(222, 228, 236)),
                BorderFactory.createEmptyBorder(8, 14, 10, 14)));

        connectionModeTabs.addTab("Mạng LAN", createModeInfoPanel(
                "Kết nối trong cùng mạng Wi-Fi hoặc mạng nội bộ.",
                "Chọn địa chỉ IPv4 của máy này trong mạng LAN; Client nhập địa chỉ này để kết nối."));
        connectionModeTabs.addTab("Tailscale", createModeInfoPanel(
                "Kết nối riêng tư qua Tailscale giữa các mạng khác nhau.",
                "Chọn địa chỉ IP Tailscale (100.x) hoặc nhập tên máy Tailscale; Client nhập địa chỉ này."));
        connectionModeTabs.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        connectionModeTabs.setBackground(CARD_BACKGROUND);
        connectionModeTabs.addChangeListener(e -> updateListenAddress());

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(CARD_BACKGROUND);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 5, 4, 8);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridy = 0;

        hostLabel.setForeground(TEXT_SECONDARY);
        hostLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        hostLabel.setLabelFor(hostField);
        c.gridx = 0;
        c.weightx = 0;
        form.add(hostLabel, c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(hostField, c);
        c.gridx = 2;
        c.weightx = 0;
        form.add(fieldLabel("Cổng", portField), c);
        c.gridx = 3;
        form.add(portField, c);

        c.gridy = 1;
        c.gridx = 0;
        form.add(fieldLabel("PIN / Mật khẩu", pinField), c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(pinField, c);
        c.gridx = 2;
        c.weightx = 0;
        form.add(fieldLabel("Mật khẩu server.p12", storePasswordField), c);
        c.gridx = 3;
        form.add(storePasswordField, c);

        JPanel statusRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 3));
        statusRow.setBackground(CARD_BACKGROUND);
        statusRow.add(startButton);
        statusRow.add(stopButton);
        serverStatusLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        serverStatusLabel.setForeground(TEXT_PRIMARY);
        statusRow.add(serverStatusLabel);

        card.add(connectionModeTabs, BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        card.add(statusRow, BorderLayout.SOUTH);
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

    private JLabel fieldLabel(String text, JTextField field) {
        JLabel label = new JLabel(text);
        label.setForeground(TEXT_SECONDARY);
        label.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        label.setLabelFor(field);
        return label;
    }

    private JPanel buildClientListCard() {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBackground(CARD_BACKGROUND);
        card.setPreferredSize(new Dimension(300, 0));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(222, 228, 236)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));

        JLabel title = new JLabel("Client đã kết nối");
        title.setForeground(TEXT_PRIMARY);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        clientList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        clientList.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        clientList.setVisibleRowCount(14);
        clientList.setFixedCellHeight(30);

        card.add(title, BorderLayout.NORTH);
        card.add(new JScrollPane(clientList), BorderLayout.CENTER);
        return card;
    }

    private JPanel buildViewCard() {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBackground(CARD_BACKGROUND);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(222, 228, 236)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));

        JLabel title = new JLabel("Màn hình Client đang điều khiển");
        title.setForeground(TEXT_PRIMARY);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));

        placeholderLabel.setOpaque(true);
        placeholderLabel.setBackground(CARD_BACKGROUND);
        placeholderLabel.setForeground(TEXT_SECONDARY);
        placeholderLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        viewPanel.setBorder(BorderFactory.createLineBorder(new Color(210, 218, 229)));

        viewCardsPanel.add(placeholderLabel, "placeholder");
        viewCardsPanel.add(viewPanel, "screen");
        viewCards.show(viewCardsPanel, "placeholder");

        card.add(title, BorderLayout.NORTH);
        card.add(viewCardsPanel, BorderLayout.CENTER);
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

    private boolean isTailscaleMode() {
        return connectionModeTabs.getSelectedIndex() == 1;
    }

    /**
     * Cập nhật ô địa chỉ theo tab đang chọn: điền sẵn IP LAN hoặc IP Tailscale
     * phát hiện được trên máy này (người dùng vẫn sửa được).
     */
    private void updateListenAddress() {
        boolean tailscale = isTailscaleMode();
        hostLabel.setText(tailscale ? "Địa chỉ Tailscale" : "Địa chỉ IP LAN");
        if (connectionModeTabs.getSelectedIndex() < 0) {
            return;
        }
        hostField.setText(tailscale ? detectTailscaleIp() : detectLanIp());
    }

    private void startServer() {
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            setServerStatus("Cổng không hợp lệ", ERROR);
            return;
        }
        String host = hostField.getText().trim();
        if (host.isEmpty()) {
            setServerStatus(isTailscaleMode()
                    ? "Nhập địa chỉ Tailscale của máy này"
                    : "Nhập địa chỉ IP LAN của máy này", ERROR);
            return;
        }
        String pin = new String(pinField.getPassword());
        String storePassword = new String(storePasswordField.getPassword());
        if (pin.isBlank()) {
            setServerStatus("Nhập PIN / mật khẩu điều khiển", ERROR);
            return;
        }
        if (storePassword.isBlank()) {
            setServerStatus("Nhập mật khẩu tệp server.p12", ERROR);
            return;
        }
        ServerEngine newEngine = new ServerEngine(engineListener);
        try {
            newEngine.start(host, port, pin, storePassword);
            engine = newEngine;
            listeningHost = host;
        } catch (IOException e) {
            String message = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            setServerStatus("Không bật được Server: " + message, ERROR);
            appendLog("Không bật được Server: " + message);
        } catch (RuntimeException e) {
            String message = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            setServerStatus("Không bật được Server: " + message, ERROR);
            appendLog("Không bật được Server: " + message);
        }
    }

    private void stopServer() {
        ServerEngine current = engine;
        if (current != null) {
            current.stop();
        }
    }

    private void handleStarted(int port) {
        listeningPort = port;
        String address = listeningHost + ":" + port;
        setServerStatus(listeningStatusText(address), SUCCESS);
        appendLog("Server TLS đang lắng nghe tại " + address);
        clientListModel.clear();
        controlledSession = null;
        stopClipboardWatcher();
        viewPanel.setEventListener(null);
        viewPanel.clearFrame();
        showPlaceholder();
        updateButtons();
    }

    private String listeningStatusText(String address) {
        return "Server TLS đang lắng nghe tại " + address + " — chờ Client kết nối";
    }

    private String listeningStatusText() {
        return listeningStatusText(listeningHost + ":" + listeningPort);
    }

    private void handleStopped() {
        engine = null;
        setServerStatus("Đã tắt Server", TEXT_PRIMARY);
        appendLog("Đã tắt Server");
        controlledSession = null;
        stopClipboardWatcher();
        viewPanel.setEventListener(null);
        viewPanel.clearFrame();
        showPlaceholder();
        clientListModel.clear();
        updateButtons();
    }

    private void handleClientConnected(ClientSession session) {
        clientListModel.addElement(session);
        appendLog("Client sẵn sàng: " + session.getPeer());
        if (clientList.getSelectedValue() == null && !clientListModel.isEmpty()) {
            clientList.setSelectedIndex(0);
        }
        updateButtons();
    }

    private void handleClientSelection() {
        ClientSession selected = clientList.getSelectedValue();
        if (selected != null && selected == controlledSession) {
            return;
        }
        controlledSession = selected;
        if (selected == null) {
            stopClipboardWatcher();
        } else {
            startClipboardWatcher();
        }
        viewPanel.setEventListener(null);
        viewPanel.clearFrame();
        if (selected == null) {
            showPlaceholder();
            if (engine != null && engine.isRunning()) {
                setServerStatus(listeningStatusText(), SUCCESS);
            }
        } else {
            attachViewEvents(selected);
            showScreen();
            viewPanel.requestFocusInWindow();
            appendLog("Đang điều khiển Client " + selected.getPeer());
            setServerStatus("Đang điều khiển Client " + selected.getPeer(), WARNING);
        }
        updateButtons();
    }

    private void handleClientDisconnected(ClientSession session, String reason) {
        boolean wasViewed = controlledSession == session;
        if (wasViewed) {
            controlledSession = null;
            viewPanel.setEventListener(null);
            viewPanel.clearFrame();
        }
        clientListModel.removeElement(session);
        appendLog("Ngắt Client " + session.getPeer() + ": " + reason);
        if (wasViewed) {
            appendLog("Đã dừng điều khiển vì Client ngắt kết nối");
            if (!clientListModel.isEmpty()) {
                clientList.setSelectedIndex(0);
            }
            handleClientSelection();
        }
        updateButtons();
    }

    /**
     * Bắt đầu theo dõi clipboard Server để gửi sang Client đang được điều
     * khiển (Issue #49). Lấy clipboard hiện tại làm mốc, không tự gửi ngay.
     */
    private void startClipboardWatcher() {
        stopClipboardWatcher();
        ClipboardWatcher watcher = new ClipboardWatcher(text -> {
            ClientSession session = controlledSession;
            if (session != null) {
                session.sendClipboard(text);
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

    /**
     * Nhận văn bản clipboard Client gửi lên: chỉ áp dụng cho đúng Client đang
     * được chọn điều khiển và khi watcher đang chạy; ghi vào clipboard Server
     * thông qua watcher để không gửi ngược lại.
     */
    private void handleClipboardFromClient(ClientSession session, String text) {
        if (session == null || session != controlledSession) {
            return;
        }
        if (text == null || text.isEmpty()) {
            return;
        }
        ClipboardWatcher watcher = clipboardWatcher;
        if (watcher == null || !watcher.isRunning()) {
            return;
        }
        int bytes;
        try {
            bytes = ClipboardCodec.encode(text).length;
        } catch (IOException e) {
            return;
        }
        watcher.applyRemoteText(text);
        appendLog("Đã đồng bộ clipboard từ Client (" + bytes + " byte)");
    }

    private void attachViewEvents(ClientSession session) {
        viewPanel.setEventListener(new RemoteScreenPanel.EventListener() {
            @Override
            public void onMouseMove(int x, int y) {
                session.moveMouse(x, y);
            }

            @Override
            public void onMousePress(int x, int y, int awtButton) {
                session.pressMouse(x, y, awtButton);
            }

            @Override
            public void onMouseRelease(int x, int y, int awtButton) {
                session.releaseMouse(x, y, awtButton);
            }

            @Override
            public void onMouseWheel(int x, int y, int steps) {
                session.wheel(x, y, steps);
            }

            @Override
            public void onKeyPress(int keyCode) {
                session.keyPress(keyCode);
            }

            @Override
            public void onKeyRelease(int keyCode) {
                session.keyRelease(keyCode);
            }
        });
    }

    private void showPlaceholder() {
        viewCards.show(viewCardsPanel, "placeholder");
    }

    private void showScreen() {
        viewCards.show(viewCardsPanel, "screen");
    }

    private void updateButtons() {
        boolean running = engine != null && engine.isRunning();
        startButton.setEnabled(!running);
        stopButton.setEnabled(running);
        connectionModeTabs.setEnabled(!running);
        hostField.setEnabled(!running);
        portField.setEnabled(!running);
        pinField.setEnabled(!running);
        storePasswordField.setEnabled(!running);
    }

    private void setServerStatus(String text, Color color) {
        serverStatusLabel.setText(text);
        serverStatusLabel.setForeground(color);
    }

    private void appendLog(String message) {
        String line = LocalTime.now().format(TIME_FORMAT) + "  " + message;
        logArea.append(line + System.lineSeparator());
        if (logArea.getDocument().getLength() > MAX_LOG_CHARS) {
            try {
                logArea.getDocument().remove(0,
                        logArea.getDocument().getLength() - MAX_LOG_CHARS / 2);
            } catch (javax.swing.text.BadLocationException ignored) {
                // Không cần xử lý khi cắt bớt nhật ký.
            }
        }
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private void shutdown() {
        stopClipboardWatcher();
        if (engine != null) {
            engine.stop();
            engine = null;
        }
        dispose();
    }

    /** Tìm địa chỉ IPv4 LAN của máy (bỏ qua Tailscale, loopback và card ảo). */
    private static String detectLanIp() {
        String fallback = "";
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                String name = ((ni.getName() == null ? "" : ni.getName()) + " "
                        + (ni.getDisplayName() == null ? "" : ni.getDisplayName()))
                        .toLowerCase(Locale.ROOT);
                if (name.contains("tailscale") || name.contains("virtualbox")
                        || name.contains("vmware") || name.contains("vethernet")
                        || name.contains("wsl") || name.contains("docker")
                        || name.contains("hyper-v") || name.contains("loopback")) {
                    continue;
                }
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress address = ia.getAddress();
                    if (address instanceof Inet4Address && address.isSiteLocalAddress()) {
                        String ip = address.getHostAddress();
                        if (name.contains("wi-fi") || name.contains("wifi")
                                || name.contains("wlan") || name.contains("wireless")
                                || name.contains("ethernet") || name.contains("eth")) {
                            return ip;
                        }
                        if (fallback.isEmpty()) {
                            fallback = ip;
                        }
                    }
                }
            }
        } catch (SocketException ignored) {
            // Không đọc được danh sách giao diện mạng.
        }
        return fallback;
    }

    /** Tìm địa chỉ IPv4 Tailscale (dải 100.64.0.0/10) của máy. */
    private static String detectTailscaleIp() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress address = ia.getAddress();
                    if (address instanceof Inet4Address) {
                        byte[] bytes = address.getAddress();
                        int first = bytes[0] & 0xFF;
                        int second = bytes[1] & 0xFF;
                        if (first == 100 && second >= 64 && second <= 127) {
                            return address.getHostAddress();
                        }
                    }
                }
            }
        } catch (SocketException ignored) {
            // Không đọc được danh sách giao diện mạng.
        }
        return "";
    }

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("Không chạy giao diện trong môi trường headless");
            return;
        }
        SwingUtilities.invokeLater(() -> new RemoteServerFrame().setVisible(true));
    }
}
