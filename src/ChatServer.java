import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * High-performance, concurrent multi-client Chat Server.
 * Features:
 *  - Fixed Thread Pool (ExecutorService) for thread scalability
 *  - ConcurrentHashMap for thread-safe lock-free client tracking and atomic registration/renaming
 *  - Structured logging for operational visibility
 *  - OOP Message protocol for clean domain modeling
 *  - Persistent storage (SQLite/JDBC) for chat history replay and user presence tracking
 */
public class ChatServer {

    private static final int PORT = 12345;
    private static final int THREAD_POOL_SIZE = 50;

    // Concurrent map storing active connected users (username -> ClientHandler)
    private static final ConcurrentHashMap<String, ClientHandler> clients = new ConcurrentHashMap<>();

    // Managed thread pool to handle client socket connections
    private static final ExecutorService clientPool = Executors.newFixedThreadPool(THREAD_POOL_SIZE);

    private static volatile boolean running = true;
    private static ServerSocket serverSocket;

    public static void main(String[] args) {
        // Initialize database persistence
        DatabaseManager.initialize();

        // Register JVM shutdown hook for graceful cleanup
        Runtime.getRuntime().addShutdownHook(new Thread(ChatServer::shutdown, "server-shutdown-hook"));

        try {
            serverSocket = new ServerSocket(PORT);
            ServerLogger.logSystem("Chat server started on port " + PORT + " with thread pool size " + THREAD_POOL_SIZE + ".");
            ServerLogger.logSystem("Waiting for incoming client connections...");

            while (running && !serverSocket.isClosed()) {
                try {
                    Socket socket = serverSocket.accept();
                    ServerLogger.logConnect("Pending Handshake", socket.getRemoteSocketAddress());

                    // Hand off client connection to the thread pool
                    clientPool.execute(new ClientHandler(socket));
                } catch (IOException e) {
                    if (running) {
                        ServerLogger.logError("ACCEPT_LOOP", "Socket accept error: " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            ServerLogger.logError("SERVER_START", "Failed to start server on port " + PORT + ": " + e.getMessage());
        } finally {
            shutdown();
        }
    }

    /**
     * Atomically registers a client with a unique username in the ConcurrentHashMap.
     */
    public static String registerClient(String requestedUsername, ClientHandler handler) {
        String baseName = (requestedUsername == null || requestedUsername.trim().isEmpty()) ? "Guest" : requestedUsername.trim();
        String uniqueUsername = baseName;
        int suffix = 1;

        while (clients.putIfAbsent(uniqueUsername, handler) != null) {
            uniqueUsername = baseName + "_" + suffix++;
        }

        return uniqueUsername;
    }

    /**
     * Atomically renames a client in the ConcurrentHashMap.
     */
    public static boolean renameClient(String oldUsername, String newUsername, ClientHandler handler) {
        if (newUsername == null || newUsername.trim().isEmpty() || newUsername.equalsIgnoreCase(oldUsername)) {
            return false;
        }

        String sanitizedNewName = newUsername.trim();
        // Atomic check-and-put for new username
        if (clients.putIfAbsent(sanitizedNewName, handler) == null) {
            clients.remove(oldUsername, handler);
            return true;
        }
        return false;
    }

    /**
     * Removes client from the active map.
     */
    public static void removeClient(String username, ClientHandler handler) {
        if (username != null) {
            clients.remove(username, handler);
        }
    }

    /**
     * Finds a client handler by username in O(1) time.
     */
    public static ClientHandler findClient(String username) {
        if (username == null) return null;
        return clients.get(username);
    }

    /**
     * Broadcasts a message object to all connected clients and persists it.
     */
    public static void broadcastMessage(Message message) {
        if (message == null) return;

        // Persist public messages to DB
        DatabaseManager.saveMessageAsync(message);

        // Weakly consistent, non-blocking iteration over concurrent collection
        for (ClientHandler client : clients.values()) {
            client.sendMessage(message);
        }
    }

    /**
     * Broadcasts a message to all clients except the sender.
     */
    public static void broadcastMessageExcept(Message message, ClientHandler excludedClient) {
        if (message == null) return;

        DatabaseManager.saveMessageAsync(message);

        for (ClientHandler client : clients.values()) {
            if (client != excludedClient) {
                client.sendMessage(message);
            }
        }
    }

    /**
     * Returns a snapshot list of currently online usernames.
     */
    public static List<String> getOnlineUsernames() {
        List<String> usernames = new ArrayList<>(clients.keySet());
        usernames.sort(String.CASE_INSENSITIVE_ORDER);
        return usernames;
    }

    /**
     * Gracefully shuts down server resources.
     */
    public static synchronized void shutdown() {
        if (!running) return;
        running = false;

        ServerLogger.logSystem("Initiating server shutdown sequence...");

        // Broadcast server shutdown to all connected clients
        Message shutdownMsg = Message.system("Server is shutting down. Goodbye!");
        for (ClientHandler client : clients.values()) {
            client.sendMessage(shutdownMsg);
            client.close();
        }
        clients.clear();

        // Close server socket
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {}
        }

        // Shutdown thread pool
        clientPool.shutdown();
        try {
            if (!clientPool.awaitTermination(3, TimeUnit.SECONDS)) {
                clientPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            clientPool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        // Shutdown database persistence executor
        DatabaseManager.shutdown();

        ServerLogger.logSystem("Server shutdown complete.");
    }
}

/**
 * Worker task executed by the ExecutorService thread pool.
 * Implements Runnable to decouple task logic from physical OS threads.
 */
class ClientHandler implements Runnable {

    private final Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private String username;
    private boolean registered = false;

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try {
            initializeStreams();

            // Read initial desired username
            String rawUsername = in.readLine();
            if (rawUsername == null) {
                return;
            }

            // Atomically register username in ConcurrentHashMap
            username = ChatServer.registerClient(rawUsername, this);
            registered = true;

            ServerLogger.logConnect(username, socket.getRemoteSocketAddress());
            DatabaseManager.recordUserPresenceAsync(username);

            // Welcome banner
            sendMessage(Message.system("Welcome to the chat server, " + username + "! Type /help for commands."));

            // Replay chat history from database
            replayChatHistory();

            // Broadcast join notification to all other clients
            Message joinMessage = Message.userJoin(username);
            ChatServer.broadcastMessageExcept(joinMessage, this);

            // Command and message handling loop
            String inputLine;
            while ((inputLine = in.readLine()) != null) {
                String trimmed = inputLine.trim();
                if (trimmed.isEmpty()) continue;

                if (trimmed.startsWith("/")) {
                    boolean shouldExit = handleCommand(trimmed);
                    if (shouldExit) break;
                } else {
                    handleChatMessage(trimmed);
                }
            }

        } catch (IOException e) {
            ServerLogger.logDisconnect(username != null ? username : "Unknown", "Connection reset: " + e.getMessage());
        } catch (Exception e) {
            ServerLogger.logError("CLIENT_HANDLER", "Error handling client " + username + ": " + e.getMessage());
        } finally {
            close();
        }
    }

    private void initializeStreams() throws IOException {
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out = new PrintWriter(socket.getOutputStream(), true);
    }

    private void replayChatHistory() {
        List<Message> history = DatabaseManager.getRecentMessages(30);
        if (!history.isEmpty()) {
            sendMessage(Message.system("--- Replaying Recent Chat History (" + history.size() + " messages) ---"));
            for (Message msg : history) {
                sendMessage(Message.history(msg.getSender(), msg.getReceiver(), msg.getContent(), msg.getTimestamp()));
            }
            sendMessage(Message.system("--- End of History ---"));
        }
    }

    private void handleChatMessage(String content) {
        Message chatMessage = Message.publicChat(username, content);
        ServerLogger.logMessage(username, "ALL", content);
        ChatServer.broadcastMessage(chatMessage);
    }

    private boolean handleCommand(String commandInput) {
        String[] parts = commandInput.split("\\s+", 3);
        String command = parts[0].toLowerCase();

        ServerLogger.logCommand(username, commandInput);

        switch (command) {
            case "/help":
                sendMessage(Message.commandResult("Available commands:\n" +
                        "  /help                 - Show this help message\n" +
                        "  /online               - List currently connected users\n" +
                        "  /msg <user> <message> - Send a direct private message\n" +
                        "  /rename <new_name>    - Change your display name\n" +
                        "  /exit                 - Disconnect from chat"));
                return false;

            case "/online":
                List<String> onlineUsers = ChatServer.getOnlineUsernames();
                sendMessage(Message.commandResult("Online users (" + onlineUsers.size() + "): " + String.join(", ", onlineUsers)));
                return false;

            case "/msg":
                if (parts.length < 3 || parts[2].trim().isEmpty()) {
                    sendMessage(Message.commandResult("Usage: /msg <username> <message>"));
                    return false;
                }
                String targetUser = parts[1];
                String privateContent = parts[2].trim();
                sendPrivateMessage(targetUser, privateContent);
                return false;

            case "/rename":
                if (parts.length < 2 || parts[1].trim().isEmpty()) {
                    sendMessage(Message.commandResult("Usage: /rename <new_name>"));
                    return false;
                }
                renameUser(parts[1].trim());
                return false;

            case "/exit":
            case "exit":
                sendMessage(Message.system("Disconnecting... Goodbye!"));
                return true;

            default:
                sendMessage(Message.commandResult("Unknown command: " + command + ". Type /help for available commands."));
                return false;
        }
    }

    private void sendPrivateMessage(String targetUsername, String privateContent) {
        if (targetUsername.equalsIgnoreCase(username)) {
            sendMessage(Message.commandResult("You cannot send a private message to yourself."));
            return;
        }

        ClientHandler targetHandler = ChatServer.findClient(targetUsername);
        if (targetHandler == null) {
            sendMessage(Message.commandResult("User not found or offline: " + targetUsername));
            return;
        }

        Message privateMsg = Message.privateChat(username, targetUsername, privateContent);
        // Persist private message in database
        DatabaseManager.saveMessageAsync(privateMsg);

        // Send to recipient and echo back to sender
        targetHandler.sendMessage(privateMsg);
        sendMessage(privateMsg);
        ServerLogger.logMessage(username, targetUsername, privateContent);
    }

    private void renameUser(String newName) {
        String oldName = this.username;
        if (ChatServer.renameClient(oldName, newName, this)) {
            this.username = newName;
            DatabaseManager.recordUserPresenceAsync(newName);

            sendMessage(Message.commandResult("You are now known as: " + newName));
            Message renameNotice = Message.system(oldName + " changed their name to " + newName);
            ChatServer.broadcastMessageExcept(renameNotice, this);
            ServerLogger.logSystem("User '" + oldName + "' renamed to '" + newName + "'");
        } else {
            sendMessage(Message.commandResult("Username '" + newName + "' is already in use or invalid."));
        }
    }

    public synchronized void sendMessage(Message message) {
        if (out != null && message != null) {
            out.println(message.serialize());
        }
    }

    public void close() {
        if (registered) {
            registered = false;
            ChatServer.removeClient(username, this);
            Message leaveMsg = Message.userLeave(username);
            ChatServer.broadcastMessage(leaveMsg);
            ServerLogger.logDisconnect(username, "Left the chat");
        }

        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {}
    }

    public String getUsername() {
        return username;
    }
}
