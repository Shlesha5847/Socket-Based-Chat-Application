import java.net.SocketAddress;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Structured diagnostic logger for the chat server.
 * Standardizes server logs into structured tags: [CONNECT], [DISCONNECT], [MSG], [COMMAND], [DB], [ERROR], [SYSTEM].
 */
public class ServerLogger {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static String timestamp() {
        return LocalTime.now().format(TIME_FORMAT);
    }

    public static void logSystem(String message) {
        System.out.println(String.format("[%s] [SYSTEM] %s", timestamp(), message));
    }

    public static void logConnect(String username, SocketAddress remoteAddress) {
        System.out.println(String.format("[%s] [CONNECT] User '%s' connected from %s", timestamp(), username, remoteAddress));
    }

    public static void logDisconnect(String username, String reason) {
        System.out.println(String.format("[%s] [DISCONNECT] User '%s' left (%s)", timestamp(), username, reason));
    }

    public static void logMessage(String sender, String receiver, String content) {
        System.out.println(String.format("[%s] [MSG] %s -> %s: %s", timestamp(), sender, receiver, content));
    }

    public static void logCommand(String username, String command) {
        System.out.println(String.format("[%s] [COMMAND] %s executed: %s", timestamp(), username, command));
    }

    public static void logDatabase(String operation, String details) {
        System.out.println(String.format("[%s] [DB] %s - %s", timestamp(), operation, details));
    }

    public static void logError(String context, String errorMessage) {
        System.err.println(String.format("[%s] [ERROR] %s: %s", timestamp(), context, errorMessage));
    }

    public static void logError(String context, Throwable throwable) {
        String msg = throwable != null ? throwable.getMessage() : "Unknown exception";
        System.err.println(String.format("[%s] [ERROR] %s: %s", timestamp(), context, msg));
    }
}
