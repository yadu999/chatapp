import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Properties;
import java.util.HashMap;
import java.util.Map;

public class ChatGUI extends JFrame {
    private DefaultListModel<String> onlineUsersModel = new DefaultListModel<>();
    private JList<String> usersListView = new JList<>(onlineUsersModel);
    private JPanel chatPanel = new JPanel();
    private JScrollPane chatScrollPane;
    private JTextField messageField = new JTextField("Type a message...");
    private PrintWriter serverOut;
    private BufferedReader serverIn;
    private Socket socket;
    private String currentChatUser = null;
    private String username;
    private JPanel lastSentMessage = null;
    private JLabel chatHeaderLabel;
    private DiscussionRoomGUI discussionRoomGUI;

    // Connection host/port (change host if needed)
    private String serverHost = "localhost"; // <-- default to localhost
    private int serverPort = 9806;

    // Colors
    private static final Color DARK_BG = new Color(32, 34, 37);
    private static final Color USER_BUBBLE = new Color(0, 122, 255);
    private static final Color FRIEND_BUBBLE = new Color(88, 101, 242);
    private static final Color TEXT_COLOR = Color.WHITE;
    private static final Color ACCENT_COLOR = new Color(0, 163, 255);
    private static final Color PANEL_BG = new Color(47, 49, 54);
    private static final Color SIDEBAR_BG = new Color(40, 42, 46);

    public ChatGUI(String username) {
        this.username = username;
        setupUI();                // create UI first (so user sees window immediately)
        connectToServerAsync();   // connect in background and start listener only when ready
    }

    private void connectToServerAsync() {
        // Use a background thread so we don't block the EDT
        new Thread(() -> {
            try {
                // Attempt connection
                System.out.println("Attempting to connect to " + serverHost + ":" + serverPort);
                socket = new Socket(serverHost, serverPort);
                serverIn = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                serverOut = new PrintWriter(socket.getOutputStream(), true);

                // Send username
                serverOut.println(username);
                System.out.println("Sent username: " + username);

                // Start listening (on its own thread)
                startServerListener();

                // Request current rooms list once connected
                serverOut.println("GET_ROOMS");

            } catch (IOException e) {
                // Show error on EDT
                SwingUtilities.invokeLater(() -> {
                    showError("Connection Error", "Could not connect to server (" + serverHost + ":" + serverPort + "): " + e.getMessage());
                });
                e.printStackTrace();
            }
        }).start();
    }

    private void setupUI() {
        setTitle("HnS Chat - " + username);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 700);
        setLocationRelativeTo(null);
        getContentPane().setBackground(DARK_BG);

        // Create main layout with sidebar and chat area
        JSplitPane mainSplitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        mainSplitPane.setDividerLocation(250);
        mainSplitPane.setDividerSize(3);
        mainSplitPane.setBackground(DARK_BG);

        // Left sidebar
        JPanel sidebarPanel = createSidebarPanel();
        mainSplitPane.setLeftComponent(sidebarPanel);

        // Right chat area
        JPanel chatAreaPanel = createChatAreaPanel();
        mainSplitPane.setRightComponent(chatAreaPanel);

        getContentPane().add(mainSplitPane, BorderLayout.CENTER);

        setVisible(true);
    }

    private JPanel createSidebarPanel() {
        JPanel sidebarPanel = new JPanel(new BorderLayout());
        sidebarPanel.setBackground(SIDEBAR_BG);
        sidebarPanel.setPreferredSize(new Dimension(250, 700));
        sidebarPanel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Welcome label
        JLabel welcomeLabel = new JLabel("Welcome, " + username + "!");
        welcomeLabel.setForeground(TEXT_COLOR);
        welcomeLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        welcomeLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));

        // Discussion Room Button with icon
        JButton discussionRoomBtn = createIconButton("💬 Discussion Rooms", new Color(87, 242, 135));
        discussionRoomBtn.addActionListener(e -> openDiscussionRooms());

        // Online Users label
        JLabel usersLabel = new JLabel("Online Users:");
        usersLabel.setForeground(TEXT_COLOR);
        usersLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        usersLabel.setBorder(BorderFactory.createEmptyBorder(20, 0, 10, 0));

        // Users list
        usersListView.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        usersListView.setBackground(PANEL_BG);
        usersListView.setForeground(TEXT_COLOR);
        usersListView.setFont(new Font("SansSerif", Font.PLAIN, 14));
        usersListView.setSelectionBackground(ACCENT_COLOR);
        usersListView.setSelectionForeground(Color.WHITE);
        usersListView.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        usersListView.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && usersListView.getSelectedValue() != null) {
                currentChatUser = usersListView.getSelectedValue();
                openChatWithUser(currentChatUser);
            }
        });

        JScrollPane usersScrollPane = new JScrollPane(usersListView);
        usersScrollPane.setBorder(BorderFactory.createLineBorder(PANEL_BG, 1));
        usersScrollPane.setPreferredSize(new Dimension(200, 400));

        // Add components to sidebar
        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.setBackground(SIDEBAR_BG);
        topPanel.add(welcomeLabel, BorderLayout.NORTH);
        topPanel.add(discussionRoomBtn, BorderLayout.CENTER);

        sidebarPanel.add(topPanel, BorderLayout.NORTH);
        sidebarPanel.add(usersLabel, BorderLayout.CENTER);
        sidebarPanel.add(usersScrollPane, BorderLayout.SOUTH);

        return sidebarPanel;
    }

    private JButton createIconButton(String text, Color bgColor) {
        JButton button = new JButton(text);
        button.setBackground(bgColor);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setFont(new Font("SansSerif", Font.BOLD, 14));
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(12, 15, 12, 15));
        button.setBorderPainted(false);
        button.setPreferredSize(new Dimension(200, 50));

        // Add hover effect
        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                button.setBackground(bgColor.brighter());
            }
            public void mouseExited(MouseEvent e) {
                button.setBackground(bgColor);
            }
        });

        return button;
    }

    private JPanel createChatAreaPanel() {
        JPanel chatAreaPanel = new JPanel(new BorderLayout());
        chatAreaPanel.setBackground(DARK_BG);
        chatAreaPanel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Chat header
        chatHeaderLabel = new JLabel("Select a user to start chatting");
        chatHeaderLabel.setForeground(TEXT_COLOR);
        chatHeaderLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        chatHeaderLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));

        // Chat messages area
        chatPanel.setLayout(new BoxLayout(chatPanel, BoxLayout.Y_AXIS));
        chatPanel.setBackground(DARK_BG);

        chatScrollPane = new JScrollPane(chatPanel);
        chatScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        chatScrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        chatScrollPane.getViewport().setBackground(DARK_BG);
        chatScrollPane.setBorder(BorderFactory.createLineBorder(PANEL_BG, 1));

        // Input area
        JPanel inputPanel = createInputPanel();

        chatAreaPanel.add(chatHeaderLabel, BorderLayout.NORTH);
        chatAreaPanel.add(chatScrollPane, BorderLayout.CENTER);
        chatAreaPanel.add(inputPanel, BorderLayout.SOUTH);

        return chatAreaPanel;
    }

    private JPanel createInputPanel() {
        JPanel inputPanel = new JPanel(new BorderLayout(10, 10));
        inputPanel.setBackground(DARK_BG);
        inputPanel.setBorder(BorderFactory.createEmptyBorder(15, 0, 0, 0));

        messageField.setFont(new Font("SansSerif", Font.PLAIN, 14));
        messageField.setForeground(Color.GRAY);
        messageField.setBackground(PANEL_BG);
        messageField.setCaretColor(ACCENT_COLOR);
        messageField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PANEL_BG, 2),
                BorderFactory.createEmptyBorder(12, 15, 12, 15)
        ));

        messageField.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) {
                if (messageField.getText().equals("Type a message...")) {
                    messageField.setText("");
                    messageField.setForeground(TEXT_COLOR);
                }
            }
            public void focusLost(FocusEvent e) {
                if (messageField.getText().isEmpty()) {
                    messageField.setForeground(Color.GRAY);
                    messageField.setText("Type a message...");
                }
            }
        });
        messageField.addActionListener(e -> sendMessage());

        JButton sendButton = new JButton("Send");
        sendButton.setBackground(ACCENT_COLOR);
        sendButton.setForeground(Color.WHITE);
        sendButton.setFont(new Font("SansSerif", Font.BOLD, 14));
        sendButton.setFocusPainted(false);
        sendButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        sendButton.setPreferredSize(new Dimension(100, 50));
        sendButton.addActionListener(e -> sendMessage());

        inputPanel.add(messageField, BorderLayout.CENTER);
        inputPanel.add(sendButton, BorderLayout.EAST);

        return inputPanel;
    }

    private void openDiscussionRooms() {
        if (discussionRoomGUI == null) {
            discussionRoomGUI = new DiscussionRoomGUI(username, serverOut);
        } else {
            // If serverOut has been updated after connect, make sure it's set
            discussionRoomGUI.setServerOut(serverOut);
        }
        discussionRoomGUI.setVisible(true);
        discussionRoomGUI.toFront();
    }

    private void startServerListener() {
        Thread listenerThread = new Thread(() -> {
            try {
                String message;
                while (serverIn != null && (message = serverIn.readLine()) != null) {
                    final String msg = message;
                    System.out.println("RECV: " + msg);
                    SwingUtilities.invokeLater(() -> handleIncomingMessage(msg));
                }
            } catch (IOException e) {
                e.printStackTrace();
                SwingUtilities.invokeLater(() ->
                        showError("Connection Error", "Lost connection to server: " + e.getMessage()));
            }
        });
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    private void handleIncomingMessage(String message) {
        if (message == null) return;

        if (message.startsWith("USERS:")) {
            String usersList = message.substring(6);
            onlineUsersModel.clear();
            if (!usersList.trim().isEmpty()) {
                String[] users = usersList.split(",");
                for (String user : users) {
                    if (user == null) continue;
                    user = user.trim();
                    if (user.isEmpty()) continue;
                    if (!user.equals(username)) {
                        onlineUsersModel.addElement(user);
                    }
                }
            }
        } else if (message.startsWith("ROOMS:")) {
            // Forward room list to discussion room GUI
            if (discussionRoomGUI != null) {
                discussionRoomGUI.updateRoomList(message.substring(6));
            }
        } else if (message.startsWith("ROOM_MSG:")) {
            // Forward room message to discussion room GUI
            if (discussionRoomGUI != null && discussionRoomGUI.isVisible()) {
                String roomMessage = message.substring(9);
                // Expect format roomName:sender:msg
                String[] parts = roomMessage.split(":", 3);
                if (parts.length == 3) {
                    String roomName = parts[0];
                    String sender = parts[1];
                    String msgContent = parts[2];
                    discussionRoomGUI.addRoomMessage(msgContent, sender, sender.equals(username));
                }
            }
        } else {
            // Direct messages are sent as "sender: message"
            if (message.contains(": ")) {
                String sender = message.substring(0, message.indexOf(": "));
                String actualMessage = message.substring(message.indexOf(": ") + 2);

                if (currentChatUser == null || sender.equals(currentChatUser)) {
                    addMessageBubble(actualMessage, sender.equals(username));
                    if (lastSentMessage != null && !sender.equals(username)) {
                        JLabel seenLabel = new JLabel("Seen");
                        seenLabel.setFont(new Font("SansSerif", Font.ITALIC, 10));
                        seenLabel.setForeground(new Color(180, 180, 220));
                        lastSentMessage.add(seenLabel, BorderLayout.SOUTH);
                        lastSentMessage.revalidate();
                    }
                } else {
                    // Optionally notify user that a message came from another user
                    // (not implemented: system tray or badge)
                }
            } else {
                // Unexpected format - print to console for debugging
                System.out.println("Unhandled message format: " + message);
            }
        }
    }

    private void openChatWithUser(String user) {
        chatPanel.removeAll();
        chatHeaderLabel.setText("Chat with " + user);
        chatPanel.revalidate();
        chatPanel.repaint();
        messageField.requestFocus();
    }

    private void sendMessage() {
        String message = messageField.getText().trim();
        if (!message.isEmpty() && !message.equals("Type a message...") && currentChatUser != null && serverOut != null) {
            serverOut.println("@" + currentChatUser + " " + message);
            lastSentMessage = addMessageBubble(message, true);
            messageField.setText("");
        } else {
            if (currentChatUser == null) {
                JOptionPane.showMessageDialog(this, "Please select a user to chat with.");
            } else if (serverOut == null) {
                JOptionPane.showMessageDialog(this, "Not connected to server.");
            }
        }
    }

    private JPanel addMessageBubble(String text, boolean fromUser) {
        JPanel messagePanel = new JPanel(new BorderLayout());
        messagePanel.setOpaque(false);
        messagePanel.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));

        RoundedPanel bubblePanel = new RoundedPanel(fromUser ? USER_BUBBLE : FRIEND_BUBBLE);
        bubblePanel.setLayout(new BorderLayout());
        bubblePanel.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        bubblePanel.setMaximumSize(new Dimension(320, Integer.MAX_VALUE));

        // Message text with compact styling
        JLabel messageLabel = new JLabel("<html><div style='width: 250px; padding: 2px; font-size: 13px;'>" + escapeHtml(text) + "</div></html>");
        messageLabel.setForeground(TEXT_COLOR);
        messageLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));

        // Time label
        String time = new SimpleDateFormat("HH:mm").format(new Date());
        JLabel timeLabel = new JLabel(time);
        timeLabel.setForeground(new Color(200, 200, 220));
        timeLabel.setFont(new Font("SansSerif", Font.PLAIN, 9));
        timeLabel.setHorizontalAlignment(SwingConstants.RIGHT);

        JPanel contentPanel = new JPanel(new BorderLayout(0, 2));
        contentPanel.setOpaque(false);
        contentPanel.add(messageLabel, BorderLayout.CENTER);
        contentPanel.add(timeLabel, BorderLayout.SOUTH);

        bubblePanel.add(contentPanel, BorderLayout.CENTER);

        // Alignment wrapper
        JPanel alignWrapper = new JPanel(new FlowLayout(fromUser ? FlowLayout.RIGHT : FlowLayout.LEFT, 0, 0));
        alignWrapper.setOpaque(false);
        alignWrapper.add(bubblePanel);

        messagePanel.add(alignWrapper, fromUser ? BorderLayout.EAST : BorderLayout.WEST);
        chatPanel.add(messagePanel);

        // Refresh and scroll to bottom
        chatPanel.revalidate();
        chatPanel.repaint();

        SwingUtilities.invokeLater(() -> {
            JScrollBar vertical = chatScrollPane.getVerticalScrollBar();
            vertical.setValue(vertical.getMaximum());
        });

        return bubblePanel;
    }

    // simple escape for HTML in labels
    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void showError(String title, String content) {
        JOptionPane.showMessageDialog(this, content, title, JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            String username = LoginSystem.showLoginDialog();
            if (username != null) {
                new ChatGUI(username);
            } else {
                System.exit(0);
            }
        });
    }
}

/* ---------------- DiscussionRoomGUI (unchanged logic, small setter added) ---------------- */
class DiscussionRoomGUI extends JFrame {
    private String username;
    private PrintWriter serverOut;
    private DefaultListModel<String> roomsModel = new DefaultListModel<>();
    private JList<String> roomsListView = new JList<>(roomsModel);
    private JPanel chatPanel = new JPanel();
    private JScrollPane chatScrollPane;
    private JTextField messageField = new JTextField("Type a room message...");
    private JTextField roomNameField = new JTextField();
    private String currentRoom = null;
    private Map<String, Boolean> roomOwnership = new HashMap<>();
    private JLabel chatHeaderLabel;

    // Colors
    private static final Color DARK_BG = new Color(32, 34, 37);
    private static final Color ROOM_BUBBLE = new Color(87, 242, 135);
    private static final Color OTHER_USER_BUBBLE = new Color(88, 101, 242);
    private static final Color TEXT_COLOR = Color.WHITE;
    private static final Color ACCENT_COLOR = new Color(0, 163, 255);
    private static final Color PANEL_BG = new Color(47, 49, 54);

    public DiscussionRoomGUI(String username, PrintWriter serverOut) {
        this.username = username;
        this.serverOut = serverOut;
        setupUI();
        setTitle("Discussion Rooms - " + username);
        setSize(800, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        // Request room list when opening (if serverOut available)
        if (this.serverOut != null) {
            this.serverOut.println("GET_ROOMS");
        }
    }

    public void setServerOut(PrintWriter out) {
        this.serverOut = out;
    }

    private void setupUI() {
        getContentPane().setLayout(new BorderLayout());
        getContentPane().setBackground(DARK_BG);

        // Top panel for room creation
        JPanel topPanel = new JPanel(new BorderLayout(10, 10));
        topPanel.setBackground(DARK_BG);
        topPanel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel titleLabel = new JLabel("💬 Discussion Rooms");
        titleLabel.setForeground(TEXT_COLOR);
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 20));

        JPanel roomCreationPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        roomCreationPanel.setBackground(DARK_BG);

        roomNameField.setPreferredSize(new Dimension(200, 35));
        roomNameField.setFont(new Font("SansSerif", Font.PLAIN, 14));
        roomNameField.setBackground(PANEL_BG);
        roomNameField.setForeground(TEXT_COLOR);
        roomNameField.setCaretColor(ACCENT_COLOR);
        roomNameField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PANEL_BG, 2),
                BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));

        JButton createRoomBtn = createStyledButton("Create Room", new Color(87, 242, 135));
        createRoomBtn.addActionListener(e -> createRoom());

        JButton joinRoomBtn = createStyledButton("Join Room", ACCENT_COLOR);
        joinRoomBtn.addActionListener(e -> joinRoom());

        JButton deleteRoomBtn = createStyledButton("Delete Room", new Color(255, 87, 87));
        deleteRoomBtn.addActionListener(e -> deleteRoom());

        JButton refreshBtn = createStyledButton("Refresh", new Color(180, 180, 220));
        refreshBtn.addActionListener(e -> refreshRooms());

        roomCreationPanel.add(new JLabel("Room Name:"));
        roomCreationPanel.add(roomNameField);
        roomCreationPanel.add(createRoomBtn);
        roomCreationPanel.add(joinRoomBtn);
        roomCreationPanel.add(deleteRoomBtn);
        roomCreationPanel.add(refreshBtn);

        topPanel.add(titleLabel, BorderLayout.NORTH);
        topPanel.add(roomCreationPanel, BorderLayout.CENTER);

        // Rooms list
        JPanel roomsPanel = new JPanel(new BorderLayout());
        roomsPanel.setBackground(DARK_BG);
        roomsPanel.setBorder(BorderFactory.createEmptyBorder(0, 15, 15, 15));

        JLabel roomsLabel = new JLabel("Available Rooms:");
        roomsLabel.setForeground(TEXT_COLOR);
        roomsLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        roomsLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));

        roomsListView.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        roomsListView.setBackground(PANEL_BG);
        roomsListView.setForeground(TEXT_COLOR);
        roomsListView.setFont(new Font("SansSerif", Font.PLAIN, 14));
        roomsListView.setSelectionBackground(ACCENT_COLOR);
        roomsListView.setSelectionForeground(Color.WHITE);
        roomsListView.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && roomsListView.getSelectedValue() != null) {
                currentRoom = roomsListView.getSelectedValue();
                openRoomChat(currentRoom);
            }
        });

        JScrollPane roomsScrollPane = new JScrollPane(roomsListView);
        roomsScrollPane.setPreferredSize(new Dimension(200, 150));
        roomsScrollPane.setBorder(BorderFactory.createLineBorder(PANEL_BG, 1));

        roomsPanel.add(roomsLabel, BorderLayout.NORTH);
        roomsPanel.add(roomsScrollPane, BorderLayout.CENTER);

        // Chat area
        JPanel chatAreaPanel = new JPanel(new BorderLayout());
        chatAreaPanel.setBackground(DARK_BG);
        chatAreaPanel.setBorder(BorderFactory.createEmptyBorder(0, 15, 15, 15));

        // Chat header
        chatHeaderLabel = new JLabel("Select a room to start chatting");
        chatHeaderLabel.setForeground(TEXT_COLOR);
        chatHeaderLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        chatHeaderLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));

        chatPanel.setLayout(new BoxLayout(chatPanel, BoxLayout.Y_AXIS));
        chatPanel.setBackground(DARK_BG);

        chatScrollPane = new JScrollPane(chatPanel);
        chatScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        chatScrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        chatScrollPane.getViewport().setBackground(DARK_BG);
        chatScrollPane.setBorder(BorderFactory.createLineBorder(PANEL_BG, 1));

        // Message input
        JPanel inputPanel = new JPanel(new BorderLayout(10, 10));
        inputPanel.setBackground(DARK_BG);
        inputPanel.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));

        messageField.setFont(new Font("SansSerif", Font.PLAIN, 14));
        messageField.setForeground(Color.GRAY);
        messageField.setBackground(PANEL_BG);
        messageField.setCaretColor(ACCENT_COLOR);
        messageField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PANEL_BG, 2),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)
        ));
        messageField.addActionListener(e -> sendRoomMessage());

        // Focus listener for placeholder text
        messageField.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) {
                if (messageField.getText().equals("Type a room message...")) {
                    messageField.setText("");
                    messageField.setForeground(TEXT_COLOR);
                }
            }
            public void focusLost(FocusEvent e) {
                if (messageField.getText().isEmpty()) {
                    messageField.setForeground(Color.GRAY);
                    messageField.setText("Type a room message...");
                }
            }
        });

        JButton sendButton = createStyledButton("Send", ACCENT_COLOR);
        sendButton.addActionListener(e -> sendRoomMessage());
        sendButton.setPreferredSize(new Dimension(80, 40));

        inputPanel.add(messageField, BorderLayout.CENTER);
        inputPanel.add(sendButton, BorderLayout.EAST);

        chatAreaPanel.add(chatHeaderLabel, BorderLayout.NORTH);
        chatAreaPanel.add(chatScrollPane, BorderLayout.CENTER);
        chatAreaPanel.add(inputPanel, BorderLayout.SOUTH);

        // Main split pane
        JSplitPane mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, roomsPanel, chatAreaPanel);
        mainSplit.setDividerLocation(200);
        mainSplit.setDividerSize(3);

        getContentPane().add(topPanel, BorderLayout.NORTH);
        getContentPane().add(mainSplit, BorderLayout.CENTER);
    }

    private JButton createStyledButton(String text, Color bgColor) {
        JButton button = new JButton(text);
        button.setBackground(bgColor);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setFont(new Font("SansSerif", Font.BOLD, 12));
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(8, 15, 8, 15));

        // Add hover effect
        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                button.setBackground(bgColor.brighter());
            }
            public void mouseExited(MouseEvent e) {
                button.setBackground(bgColor);
            }
        });

        return button;
    }

    public void updateRoomList(String roomsList) {
        roomsModel.clear();
        if (roomsList != null && !roomsList.trim().isEmpty()) {
            String[] rooms = roomsList.split(",");
            for (String room : rooms) {
                if (!room.trim().isEmpty()) {
                    roomsModel.addElement(room.trim());
                }
            }
        }
    }

    private void createRoom() {
        String roomName = roomNameField.getText().trim();
        if (!roomName.isEmpty()) {
            if (!roomsModel.contains(roomName)) {
                if (serverOut != null) serverOut.println("CREATE_ROOM:" + roomName);
                roomOwnership.put(roomName, true);
                roomsModel.addElement(roomName);
                roomNameField.setText("");
                JOptionPane.showMessageDialog(this, "Room created: " + roomName);
            } else {
                JOptionPane.showMessageDialog(this, "A room with this name already exists.");
            }
        } else {
            JOptionPane.showMessageDialog(this, "Please enter a room name");
        }
    }

    private void joinRoom() {
        String roomName = roomNameField.getText().trim();
        if (!roomName.isEmpty()) {
            if (serverOut != null) serverOut.println("JOIN_ROOM:" + roomName);
            roomNameField.setText("");
            JOptionPane.showMessageDialog(this, "Joined room: " + roomName);
            if (serverOut != null) serverOut.println("GET_ROOMS");
        } else {
            JOptionPane.showMessageDialog(this, "Please enter a room name");
        }
    }

    private void deleteRoom() {
        if (currentRoom != null) {
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Delete room '" + currentRoom + "'?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                if (serverOut != null) serverOut.println("DELETE_ROOM:" + currentRoom);
                roomOwnership.remove(currentRoom);
                currentRoom = null;
                chatPanel.removeAll();
                chatPanel.revalidate();
                chatPanel.repaint();
                if (serverOut != null) serverOut.println("GET_ROOMS");
            }
        } else {
            JOptionPane.showMessageDialog(this, "Please select a room to delete");
        }
    }

    private void refreshRooms() {
        if (serverOut != null) serverOut.println("GET_ROOMS");
        JOptionPane.showMessageDialog(this, "Room list refreshed");
    }

    private void openRoomChat(String roomName) {
        chatPanel.removeAll();
        chatHeaderLabel.setText("Chat in room: " + roomName);
        addRoomMessage("Joined room: " + roomName, "System", false);
        chatPanel.revalidate();
        chatPanel.repaint();
        messageField.requestFocus();

        if (serverOut != null) serverOut.println("JOIN_ROOM:" + roomName);
    }

    private void sendRoomMessage() {
        String message = messageField.getText().trim();
        if (!message.isEmpty() && !message.equals("Type a room message...") && currentRoom != null) {
            if (serverOut != null) serverOut.println("ROOM_MSG:" + currentRoom + ":" + username + ":" + message);
            addRoomMessage(message, username, true);
            messageField.setText("");
        } else if (currentRoom == null) {
            JOptionPane.showMessageDialog(this, "Please select a room first");
        }
    }

    public void addRoomMessage(String text, String sender, boolean fromUser) {
        JPanel messagePanel = new JPanel(new BorderLayout());
        messagePanel.setOpaque(false);
        messagePanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));

        Color bubbleColor = fromUser ? ROOM_BUBBLE : OTHER_USER_BUBBLE;
        if (sender.equals("System")) {
            bubbleColor = new Color(180, 180, 220); // System messages get a different color
        }

        RoundedPanel bubblePanel = new RoundedPanel(bubbleColor);
        bubblePanel.setLayout(new BorderLayout());
        bubblePanel.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));
        bubblePanel.setMaximumSize(new Dimension(350, Integer.MAX_VALUE));

        // Sender label (only show for others' messages and system messages)
        if (!fromUser || sender.equals("System")) {
            JLabel senderLabel = new JLabel(sender + (sender.equals("System") ? "" : ":"));
            senderLabel.setFont(new Font("SansSerif", Font.BOLD, 11));
            senderLabel.setForeground(new Color(40, 40, 40));
            bubblePanel.add(senderLabel, BorderLayout.NORTH);
        }

        // Message text
        JLabel messageLabel = new JLabel("<html><div style='width: 280px; padding: 2px; font-size: 13px;'>" + text + "</div></html>");
        messageLabel.setForeground(new Color(30, 30, 30));
        messageLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));

        // Time label
        String time = new SimpleDateFormat("HH:mm").format(new Date());
        JLabel timeLabel = new JLabel(time);
        timeLabel.setForeground(new Color(80, 80, 80));
        timeLabel.setFont(new Font("SansSerif", Font.PLAIN, 9));
        timeLabel.setHorizontalAlignment(SwingConstants.RIGHT);

        JPanel contentPanel = new JPanel(new BorderLayout(2, 2));
        contentPanel.setOpaque(false);
        contentPanel.add(messageLabel, BorderLayout.CENTER);
        contentPanel.add(timeLabel, BorderLayout.SOUTH);

        bubblePanel.add(contentPanel, BorderLayout.CENTER);

        // Alignment wrapper
        JPanel alignWrapper = new JPanel(new FlowLayout(fromUser ? FlowLayout.RIGHT : FlowLayout.LEFT, 0, 0));
        alignWrapper.setOpaque(false);
        alignWrapper.add(bubblePanel);

        messagePanel.add(alignWrapper, fromUser ? BorderLayout.EAST : BorderLayout.WEST);
        chatPanel.add(messagePanel);

        // Refresh and scroll to bottom
        chatPanel.revalidate();
        chatPanel.repaint();

        SwingUtilities.invokeLater(() -> {
            JScrollBar vertical = chatScrollPane.getVerticalScrollBar();
            vertical.setValue(vertical.getMaximum());
        });
    }
}

/* ---------------- LoginSystem and RoundedPanel classes (unchanged) ---------------- */

class LoginSystem {
    private static final File USERS_FILE = new File("users.properties");

    public static String showLoginDialog() {
        Properties users = loadUsers();
        while (true) {
            String[] options = {"New User", "Existing User", "Exit"};
            int choice = JOptionPane.showOptionDialog(null, "Choose an option:", "Login System",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);

            if (choice == 0) {
                while (true) {
                    JTextField userField = new JTextField();
                    JPasswordField passField = new JPasswordField();
                    Object[] message = {
                            "Enter Username:", userField,
                            "Enter Password:", passField
                    };
                    int option = JOptionPane.showConfirmDialog(null, message, "New User", JOptionPane.OK_CANCEL_OPTION);
                    if (option == JOptionPane.OK_OPTION) {
                        String user = userField.getText().trim();
                        String pass = new String(passField.getPassword());
                        if (users.containsKey(user)) {
                            JOptionPane.showMessageDialog(null, "This username already exists.", "Error", JOptionPane.ERROR_MESSAGE);
                        } else if (user.isEmpty() || pass.isEmpty()) {
                            JOptionPane.showMessageDialog(null, "Username and Password cannot be empty.", "Error", JOptionPane.ERROR_MESSAGE);
                        } else {
                            users.setProperty(user, pass);
                            saveUsers(users);
                            JOptionPane.showMessageDialog(null, "Account created successfully! Please login as existing user.");
                            break;
                        }
                    } else break;
                }
            } else if (choice == 1) {
                JTextField userField = new JTextField();
                JPasswordField passField = new JPasswordField();
                Object[] message = {
                        "Enter Username:", userField,
                        "Enter Password:", passField
                };
                int option = JOptionPane.showConfirmDialog(null, message, "Login", JOptionPane.OK_CANCEL_OPTION);
                if (option == JOptionPane.OK_OPTION) {
                    String user = userField.getText().trim();
                    String pass = new String(passField.getPassword());
                    if (users.containsKey(user) && users.getProperty(user).equals(pass)) {
                        return user;
                    } else {
                        JOptionPane.showMessageDialog(null, "Invalid username or password.", "Error", JOptionPane.ERROR_MESSAGE);
                    }
                }
            } else {
                return null;
            }
        }
    }

    private static Properties loadUsers() {
        Properties props = new Properties();
        if (USERS_FILE.exists()) {
            try (FileInputStream fis = new FileInputStream(USERS_FILE)) {
                props.load(fis);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return props;
    }

    private static void saveUsers(Properties props) {
        try (FileOutputStream fos = new FileOutputStream(USERS_FILE)) {
            props.store(fos, "User credentials");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}

class RoundedPanel extends JPanel {
    private Color backgroundColor;
    private int cornerRadius = 15;

    public RoundedPanel(Color bgColor) {
        super();
        this.backgroundColor = bgColor;
        setOpaque(false);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(backgroundColor);
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), cornerRadius, cornerRadius);
    }
}
