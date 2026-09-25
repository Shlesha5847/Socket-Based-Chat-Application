import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * Domain entity representing messages exchanged across the chat network
 * and stored in the database.
 */
public class Message {

    public enum MessageType {
        CHAT,           // Public broadcast chat
        PRIVATE,        // Direct user-to-user message
        SYSTEM,         // Server broadcast/notifications
        HISTORY,        // Past message replay on login
        USER_JOIN,      // User joined notification
        USER_LEAVE,     // User left notification
        COMMAND_RESULT  // Direct response to client commands
    }

    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    private MessageType type;
    private String sender;
    private String receiver;
    private String content;
    private LocalDateTime timestamp;

    public Message(MessageType type, String sender, String receiver, String content, LocalDateTime timestamp) {
        this.type = type != null ? type : MessageType.CHAT;
        this.sender = sender != null ? sender : "Anonymous";
        this.receiver = receiver != null ? receiver : "ALL";
        this.content = content != null ? content : "";
        this.timestamp = timestamp != null ? timestamp : LocalDateTime.now();
    }

    public Message(MessageType type, String sender, String receiver, String content) {
        this(type, sender, receiver, content, LocalDateTime.now());
    }

    // Factory methods for clean OOP construction
    public static Message publicChat(String sender, String content) {
        return new Message(MessageType.CHAT, sender, "ALL", content);
    }

    public static Message privateChat(String sender, String receiver, String content) {
        return new Message(MessageType.PRIVATE, sender, receiver, content);
    }

    public static Message system(String content) {
        return new Message(MessageType.SYSTEM, "Server", "ALL", content);
    }

    public static Message commandResult(String content) {
        return new Message(MessageType.COMMAND_RESULT, "Server", "USER", content);
    }

    public static Message history(String sender, String receiver, String content, LocalDateTime timestamp) {
        return new Message(MessageType.HISTORY, sender, receiver, content, timestamp);
    }

    public static Message userJoin(String username) {
        return new Message(MessageType.USER_JOIN, "Server", "ALL", username + " joined the chat.");
    }

    public static Message userLeave(String username) {
        return new Message(MessageType.USER_LEAVE, "Server", "ALL", username + " left the chat.");
    }

    // Getters and Setters
    public MessageType getType() {
        return type;
    }

    public void setType(MessageType type) {
        this.type = type;
    }

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getReceiver() {
        return receiver;
    }

    public void setReceiver(String receiver) {
        this.receiver = receiver;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    public String getFormattedTime() {
        return timestamp.format(TIME_FORMATTER);
    }

    /**
     * Serializes the message into a safe wire-protocol string:
     * Format: TYPE|SENDER|RECEIVER|ISO_TIMESTAMP|ESCAPED_CONTENT
     */
    public String serialize() {
        String escapedContent = escape(content);
        return String.format("%s|%s|%s|%s|%s",
                type.name(),
                escape(sender),
                escape(receiver),
                timestamp.format(ISO_FORMATTER),
                escapedContent
        );
    }

    /**
     * Deserializes a wire-protocol line into a Message object.
     * Gracefully handles legacy or plain-text input.
     */
    public static Message deserialize(String line) {
        if (line == null || line.trim().isEmpty()) {
            return new Message(MessageType.CHAT, "System", "ALL", "");
        }

        String[] parts = line.split("\\|", 5);
        if (parts.length == 5) {
            try {
                MessageType type = MessageType.valueOf(parts[0]);
                String sender = unescape(parts[1]);
                String receiver = unescape(parts[2]);
                LocalDateTime timestamp = LocalDateTime.parse(parts[3], ISO_FORMATTER);
                String content = unescape(parts[4]);
                return new Message(type, sender, receiver, content, timestamp);
            } catch (Exception ignored) {
                // Fallback to plain text chat if parsing fails
            }
        }

        // Legacy / plain text fallback
        return new Message(MessageType.CHAT, "Guest", "ALL", line);
    }

    /**
     * Human-readable formatted string for client terminal display.
     */
    public String formatForDisplay() {
        String timeStr = getFormattedTime();
        switch (type) {
            case CHAT:
                return "[" + timeStr + "] " + sender + ": " + content;
            case PRIVATE:
                return "[" + timeStr + "] [Private from " + sender + "] " + content;
            case SYSTEM:
            case USER_JOIN:
            case USER_LEAVE:
            case COMMAND_RESULT:
                return "[" + timeStr + "] [Server] " + content;
            case HISTORY:
                return "[" + timeStr + "] [History] " + sender + ": " + content;
            default:
                return "[" + timeStr + "] " + content;
        }
    }

    private static String escape(String input) {
        if (input == null) return "";
        return input.replace("\\", "\\\\").replace("|", "\\p").replace("\n", "\\n").replace("\r", "");
    }

    private static String unescape(String input) {
        if (input == null) return "";
        return input.replace("\\p", "|").replace("\\n", "\n").replace("\\\\", "\\");
    }

    @Override
    public String toString() {
        return "Message{" +
                "type=" + type +
                ", sender='" + sender + '\'' +
                ", receiver='" + receiver + '\'' +
                ", content='" + content + '\'' +
                ", timestamp=" + timestamp +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Message)) return false;
        Message message = (Message) o;
        return type == message.type &&
                Objects.equals(sender, message.sender) &&
                Objects.equals(receiver, message.receiver) &&
                Objects.equals(content, message.content) &&
                Objects.equals(timestamp, message.timestamp);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, sender, receiver, content, timestamp);
    }
}
