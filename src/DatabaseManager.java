import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages SQLite database persistence for users and chat messages using JDBC.
 * Includes asynchronous write operations to avoid blocking socket I/O.
 */
public class DatabaseManager {

    private static final String DB_URL = "jdbc:sqlite:chat.db";
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();
    private static boolean initialized = false;

    public static synchronized void initialize() {
        if (initialized) return;

        try {
            // Ensure SQLite driver is loaded
            Class.forName("org.sqlite.JDBC");

            try (Connection conn = getConnection();
                 Statement stmt = conn.createStatement()) {

                // Create users table
                stmt.execute(
                        "CREATE TABLE IF NOT EXISTS users (" +
                        "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "  username TEXT UNIQUE NOT NULL," +
                        "  first_seen TEXT NOT NULL," +
                        "  last_seen TEXT NOT NULL" +
                        ");"
                );

                // Create messages table
                stmt.execute(
                        "CREATE TABLE IF NOT EXISTS messages (" +
                        "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "  type TEXT NOT NULL," +
                        "  sender TEXT NOT NULL," +
                        "  receiver TEXT NOT NULL," +
                        "  content TEXT NOT NULL," +
                        "  timestamp TEXT NOT NULL" +
                        ");"
                );

                // Create index on timestamp for fast history retrieval
                stmt.execute(
                        "CREATE INDEX IF NOT EXISTS idx_messages_id ON messages(id DESC);"
                );

                initialized = true;
                ServerLogger.logDatabase("INIT", "Database connected and tables initialized (chat.db)");
            }
        } catch (ClassNotFoundException e) {
            ServerLogger.logError("DATABASE_INIT", "SQLite JDBC driver not found on classpath. Running without persistence.");
        } catch (SQLException e) {
            ServerLogger.logError("DATABASE_INIT", "SQL error during initialization: " + e.getMessage());
        }
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    /**
     * Saves a message to the database asynchronously.
     */
    public static void saveMessageAsync(Message message) {
        if (!initialized || message == null) return;

        dbExecutor.submit(() -> {
            String sql = "INSERT INTO messages (type, sender, receiver, content, timestamp) VALUES (?, ?, ?, ?, ?)";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, message.getType().name());
                pstmt.setString(2, message.getSender());
                pstmt.setString(3, message.getReceiver());
                pstmt.setString(4, message.getContent());
                pstmt.setString(5, message.getTimestamp().format(ISO_FORMATTER));

                pstmt.executeUpdate();
                ServerLogger.logDatabase("SAVE_MSG", String.format("Persisted %s message from '%s'", message.getType(), message.getSender()));
            } catch (SQLException e) {
                ServerLogger.logError("SAVE_MESSAGE", "Failed to persist message: " + e.getMessage());
            }
        });
    }

    /**
     * Records or updates a user's presence in the database.
     */
    public static void recordUserPresenceAsync(String username) {
        if (!initialized || username == null || username.trim().isEmpty()) return;

        dbExecutor.submit(() -> {
            String now = LocalDateTime.now().format(ISO_FORMATTER);
            String upsertSql = "INSERT INTO users (username, first_seen, last_seen) VALUES (?, ?, ?) " +
                    "ON CONFLICT(username) DO UPDATE SET last_seen = excluded.last_seen;";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(upsertSql)) {

                pstmt.setString(1, username);
                pstmt.setString(2, now);
                pstmt.setString(3, now);
                pstmt.executeUpdate();
                ServerLogger.logDatabase("USER_UPSERT", "Updated presence for user: " + username);
            } catch (SQLException e) {
                ServerLogger.logError("USER_UPSERT", "Failed to update user presence: " + e.getMessage());
            }
        });
    }

    /**
     * Retrieves the most recent public messages to display as chat history on login.
     */
    public static List<Message> getRecentMessages(int limit) {
        if (!initialized || limit <= 0) return Collections.emptyList();

        List<Message> history = new ArrayList<>();
        String sql = "SELECT type, sender, receiver, content, timestamp FROM messages " +
                     "WHERE receiver = 'ALL' AND type IN ('CHAT', 'SYSTEM', 'USER_JOIN', 'USER_LEAVE') " +
                     "ORDER BY id DESC LIMIT ?";

        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, limit);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Message.MessageType type = Message.MessageType.valueOf(rs.getString("type"));
                    String sender = rs.getString("sender");
                    String receiver = rs.getString("receiver");
                    String content = rs.getString("content");
                    LocalDateTime timestamp = LocalDateTime.parse(rs.getString("timestamp"), ISO_FORMATTER);

                    history.add(new Message(type, sender, receiver, content, timestamp));
                }
            }
            // Reverse so messages are returned in chronological order
            Collections.reverse(history);
            ServerLogger.logDatabase("FETCH_HISTORY", "Retrieved " + history.size() + " messages for history replay");
        } catch (SQLException e) {
            ServerLogger.logError("FETCH_HISTORY", "Failed to fetch history: " + e.getMessage());
        }

        return history;
    }

    public static void shutdown() {
        dbExecutor.shutdown();
        ServerLogger.logDatabase("SHUTDOWN", "Database executor service shut down");
    }
}
