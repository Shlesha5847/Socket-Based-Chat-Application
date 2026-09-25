import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

/**
 * Terminal Chat Client.
 * Connects to ChatServer, listens asynchronously for structured Message objects,
 * and formats them with ANSI color highlights for optimal terminal readability.
 */
public class ChatClient {

    private static final String SERVER_ADDRESS = "localhost";
    private static final int PORT = 12345;

    // ANSI Color constants for enhanced terminal UI
    private static final boolean USE_COLORS = System.console() != null;
    private static final String RESET = USE_COLORS ? "\u001B[0m" : "";
    private static final String CYAN = USE_COLORS ? "\u001B[36m" : "";
    private static final String GREEN = USE_COLORS ? "\u001B[32m" : "";
    private static final String YELLOW = USE_COLORS ? "\u001B[33m" : "";
    private static final String MAGENTA = USE_COLORS ? "\u001B[35m" : "";
    private static final String RED = USE_COLORS ? "\u001B[31m" : "";

    public static void main(String[] args) {
        try (BufferedReader userInput = new BufferedReader(new InputStreamReader(System.in))) {
            String username = promptUsername(userInput);

            System.out.println("Connecting to chat server at " + SERVER_ADDRESS + ":" + PORT + "...");
            try (Socket socket = new Socket(SERVER_ADDRESS, PORT);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

                // Send initial username to server for registration
                out.println(username);

                // Start background thread to listen for server messages
                Thread listenerThread = createServerListener(in);
                listenerThread.start();

                // Read and dispatch user input in main thread
                handleUserInput(userInput, out);

                socket.shutdownOutput();
                waitForListener(listenerThread);
            }
        } catch (IOException e) {
            System.err.println("Unable to connect to the chat server: " + e.getMessage());
        }
    }

    private static Thread createServerListener(BufferedReader in) {
        return new Thread(() -> {
            try {
                String rawLine;
                while ((rawLine = in.readLine()) != null) {
                    Message msg = Message.deserialize(rawLine);
                    displayMessage(msg);
                }
            } catch (IOException e) {
                System.out.println(RED + "\n[Disconnected from server]" + RESET);
            }
        }, "client-listener");
    }

    private static void displayMessage(Message msg) {
        String formatted = msg.formatForDisplay();
        switch (msg.getType()) {
            case SYSTEM:
            case COMMAND_RESULT:
                System.out.println(CYAN + formatted + RESET);
                break;
            case USER_JOIN:
            case USER_LEAVE:
                System.out.println(GREEN + formatted + RESET);
                break;
            case PRIVATE:
                System.out.println(YELLOW + formatted + RESET);
                break;
            case HISTORY:
                System.out.println(MAGENTA + formatted + RESET);
                break;
            case CHAT:
            default:
                System.out.println(formatted);
                break;
        }
    }

    private static void handleUserInput(BufferedReader userInput, PrintWriter out) throws IOException {
        String input;
        while ((input = userInput.readLine()) != null) {
            String trimmed = input.trim();
            if (trimmed.isEmpty()) continue;

            out.println(trimmed);

            if (isExitCommand(trimmed)) {
                break;
            }
        }
    }

    private static void waitForListener(Thread listener) {
        try {
            listener.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String promptUsername(BufferedReader userInput) throws IOException {
        while (true) {
            System.out.print("Enter your username: ");
            String username = userInput.readLine();

            if (username == null) {
                return "Guest";
            }

            username = username.trim();
            if (!username.isEmpty()) {
                return username;
            }

            System.out.println("Username cannot be blank. Please try again.");
        }
    }

    private static boolean isExitCommand(String input) {
        return "/exit".equalsIgnoreCase(input.trim()) || "exit".equalsIgnoreCase(input.trim());
    }
}
