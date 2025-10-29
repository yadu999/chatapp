import java.io.*;
import java.net.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Server {
    private static final String DB_URL = "jdbc:mysql://localhost:3306/chat_app"; // updated
    private static final String DB_USER = "root"; // keep as your MySQL user
    private static final String DB_PASS = ""; // empty if no password

    private static Set<String> onlineUsers = new HashSet<>();
    private static Map<String, PrintWriter> clientWriters = new ConcurrentHashMap<>();
    private static Map<String, Set<String>> rooms = new HashMap<>();

    public static void main(String[] args) {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");

            ServerSocket ss = new ServerSocket(9806);
            System.out.println("Server started on port 9806...");

            while (true) {
                Socket client = ss.accept();
                System.out.println("Client connected: " + client.getInetAddress());
                new ClientHandler(client).start();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static class ClientHandler extends Thread {
        private Socket client;
        private String username;
        private BufferedReader in;
        private PrintWriter out;

        public ClientHandler(Socket socket) {
            this.client = socket;
        }

        public void run() {
            try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS)) {
                in = new BufferedReader(new InputStreamReader(client.getInputStream()));
                out = new PrintWriter(client.getOutputStream(), true);

                // Expect username and password from client
                out.println("Enter username:");
                username = in.readLine();

                out.println("Enter password:");
                String password = in.readLine();

                if (username == null || password == null || username.isEmpty() || password.isEmpty()) {
                    out.println("Invalid credentials. Disconnecting...");
                    client.close();
                    return;
                }

                // Register or verify user
                if (registerOrVerifyUser(conn, username, password)) {
                    onlineUsers.add(username);
                    clientWriters.put(username, out);
                    broadcastUserList();
                    out.println("ROOMS:" + String.join(",", rooms.keySet()));
                } else {
                    out.println("Username or password incorrect.");
                    client.close();
                    return;
                }

                String message;
                while ((message = in.readLine()) != null) {
                    System.out.println("Received from " + username + ": " + message);

                    if (message.startsWith("CREATE_ROOM:")) {
                        String roomName = message.substring(12);
                        rooms.putIfAbsent(roomName, new HashSet<>());
                        rooms.get(roomName).add(username);
                        broadcastRoomList();
                    } else if (message.startsWith("JOIN_ROOM:")) {
                        String roomName = message.substring(10);
                        if (rooms.containsKey(roomName)) {
                            rooms.get(roomName).add(username);
                        }
                    } else if (message.startsWith("DELETE_ROOM:")) {
                        String roomName = message.substring(12);
                        rooms.remove(roomName);
                        broadcastRoomList();
                    } else if (message.trim().equals("GET_ROOMS")) {
                        out.println("ROOMS:" + String.join(",", rooms.keySet()));
                    } else if (message.startsWith("ROOM_MSG:")) {
                        String[] parts = message.split(":", 4);
                        if (parts.length == 4) {
                            String roomName = parts[1];
                            String msgText = parts[3];
                            broadcastToRoom(roomName, "ROOM_MSG:" + roomName + ":" + username + ":" + msgText);
                        }
                    } else if (message.startsWith("@")) {
                        int spaceIndex = message.indexOf(" ");
                        if (spaceIndex > 1) {
                            String targetUser = message.substring(1, spaceIndex);
                            String actualMessage = message.substring(spaceIndex + 1);
                            PrintWriter targetOut = clientWriters.get(targetUser);
                            if (targetOut != null) targetOut.println(username + ": " + actualMessage);
                            out.println(username + ": " + actualMessage);
                        }
                    }
                }

            } catch (Exception e) {
                System.out.println("Client " + username + " disconnected or error: " + e.getMessage());
            } finally {
                if (username != null) {
                    onlineUsers.remove(username);
                    clientWriters.remove(username);
                    removeUserFromRooms(username);
                    broadcastUserList();
                }
                try {
                    client.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }

        private boolean registerOrVerifyUser(Connection conn, String user, String pass) {
            try {
                String checkQuery = "SELECT password FROM users WHERE username = ?";
                PreparedStatement psCheck = conn.prepareStatement(checkQuery);
                psCheck.setString(1, user);
                ResultSet rs = psCheck.executeQuery();

                if (rs.next()) {
                    String existingPass = rs.getString("password");
                    return existingPass.equals(pass);
                } else {
                    String insertQuery = "INSERT INTO users (username, password) VALUES (?, ?)";
                    PreparedStatement psInsert = conn.prepareStatement(insertQuery);
                    psInsert.setString(1, user);
                    psInsert.setString(2, pass);
                    psInsert.executeUpdate();
                    return true;
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
                return false;
            }
        }

        private void removeUserFromRooms(String user) {
            for (Set<String> members : rooms.values()) {
                members.remove(user);
            }
        }

        private void broadcastUserList() {
            String userList = "USERS:" + String.join(",", onlineUsers);
            broadcastToAll(userList);
        }

        private void broadcastRoomList() {
            String roomList = "ROOMS:" + String.join(",", rooms.keySet());
            broadcastToAll(roomList);
        }

        private void broadcastToAll(String msg) {
            for (PrintWriter writer : clientWriters.values()) {
                writer.println(msg);
            }
        }

        private void broadcastToRoom(String roomName, String msg) {
            Set<String> members = rooms.get(roomName);
            if (members != null) {
                for (String member : members) {
                    PrintWriter writer = clientWriters.get(member);
                    if (writer != null) {
                        writer.println(msg);
                    }
                }
            }
        }
    }
}
