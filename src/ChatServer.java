import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ChatServer {
    private static final int PORT = 12345;
    private static final Set<ClientHandler> clients = Collections.synchronizedSet(new HashSet<>());
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static void main(String[] args) {
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println(formatSystemMessage("Chat server started on port " + PORT + "."));
            System.out.println(formatSystemMessage("Waiting for clients..."));

            while (true) {
                Socket socket = serverSocket.accept();
                System.out.println(formatSystemMessage(
                        "Connection received from " + socket.getRemoteSocketAddress() + "."
                ));
                new ClientHandler(socket).start();
            }
        } catch (IOException e) {
            System.out.println(formatSystemMessage("Server stopped: " + e.getMessage()));
        }
    }

    static void addClient(ClientHandler client) {
        clients.add(client);
    }

    static void removeClient(ClientHandler client) {
        clients.remove(client);
    }

    static void broadcastChatMessage(String message, ClientHandler sender) {
        // synchronizedSet protects single operations; iteration still needs explicit locking.
        synchronized (clients) {
            for (ClientHandler client : clients) {
                if (client != sender) {
                    client.sendMessage(message);
                }
            }
        }
    }

    static void broadcastSystemMessage(String message, ClientHandler excludedClient) {
        String formattedMessage = formatSystemMessage(message);

        synchronized (clients) {
            for (ClientHandler client : clients) {
                if (client != excludedClient) {
                    client.sendMessage(formattedMessage);
                }
            }
        }
    }

    static List<String> getOnlineUsernames() {
        List<String> usernames = new ArrayList<>();

        synchronized (clients) {
            for (ClientHandler client : clients) {
                usernames.add(client.getUsername());
            }
        }

        usernames.sort(String.CASE_INSENSITIVE_ORDER);
        return usernames;
    }

    static String formatChatMessage(String username, String message) {
        return "[" + currentTime() + "] " + username + ": " + message;
    }

    static String formatSystemMessage(String message) {
        return "[" + currentTime() + "] [Server] " + message;
    }

    private static String currentTime() {
        return LocalTime.now().format(TIME_FORMAT);
    }
}

class ClientHandler extends Thread {
    private final Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private String username = "Guest";
    private boolean joinedChat;

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try {
            initializeStreams();
            username = readUsername();

            ChatServer.addClient(this);
            joinedChat = true;

            sendSystemMessage("Welcome, " + username + ". Type /help to view commands.");
            ChatServer.broadcastSystemMessage(username + " joined the chat.", this);
            System.out.println(ChatServer.formatSystemMessage(
                    username + " joined from " + socket.getRemoteSocketAddress() + "."
            ));

            String input;
            while ((input = in.readLine()) != null) {
                if (handleCommand(input)) {
                    if (isExitCommand(input)) {
                        break;
                    }
                    continue;
                }

                String trimmedMessage = input.trim();
                if (trimmedMessage.isEmpty()) {
                    continue;
                }

                String formattedMessage = ChatServer.formatChatMessage(username, trimmedMessage);
                System.out.println(formattedMessage);
                ChatServer.broadcastChatMessage(formattedMessage, this);
            }
        } catch (IOException e) {
            System.out.println(ChatServer.formatSystemMessage(
                    "Connection issue with " + username + ": " + e.getMessage()
            ));
        } finally {
            closeConnection();
        }
    }

    private void initializeStreams() throws IOException {
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out = new PrintWriter(socket.getOutputStream(), true);
    }

    private String readUsername() throws IOException {
        String providedUsername = in.readLine();
        if (providedUsername == null) {
            throw new IOException("Client disconnected before sending a username.");
        }

        String trimmedUsername = providedUsername.trim();
        if (trimmedUsername.isEmpty()) {
            return "Guest-" + socket.getPort();
        }

        return trimmedUsername;
    }

    private boolean handleCommand(String input) {
        String trimmedInput = input.trim();
        String normalizedInput = trimmedInput.toLowerCase();

        switch (normalizedInput) {
            case "/help":
                sendSystemMessage("Commands: /help, /online, /exit");
                return true;
            case "/online":
                sendOnlineUsers();
                return true;
            case "/exit":
            case "exit":
                sendSystemMessage("Disconnecting from chat...");
                return true;
            default:
                if (trimmedInput.startsWith("/")) {
                    sendSystemMessage("Unknown command. Type /help to view available commands.");
                    return true;
                }
                return false;
        }
    }

    private boolean isExitCommand(String input) {
        String trimmedInput = input.trim();
        return "/exit".equalsIgnoreCase(trimmedInput) || "exit".equalsIgnoreCase(trimmedInput);
    }

    private void sendOnlineUsers() {
        List<String> onlineUsers = ChatServer.getOnlineUsernames();
        sendSystemMessage("Online users (" + onlineUsers.size() + "): " + String.join(", ", onlineUsers));
    }

    private void sendSystemMessage(String message) {
        sendMessage(ChatServer.formatSystemMessage(message));
    }

    private void closeConnection() {
        if (joinedChat) {
            ChatServer.removeClient(this);
            ChatServer.broadcastSystemMessage(username + " left the chat.", this);
            System.out.println(ChatServer.formatSystemMessage(username + " left the chat."));
        }

        try {
            socket.close();
        } catch (IOException e) {
            System.out.println(ChatServer.formatSystemMessage(
                    "Failed to close connection for " + username + ": " + e.getMessage()
            ));
        }
    }

    public synchronized void sendMessage(String message) {
        if (out != null) {
            out.println(message);
        }
    }

    public String getUsername() {
        return username;
    }
}
