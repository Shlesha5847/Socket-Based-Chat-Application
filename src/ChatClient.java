import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

public class ChatClient {
    private static final String SERVER_ADDRESS = "localhost";
    private static final int PORT = 12345;
    // Keep colors optional: plain text is used when no interactive console is detected.
    private static final boolean USE_COLORS = System.console() != null;
    private static final String SERVER_COLOR = USE_COLORS ? "\u001B[36m" : "";
    private static final String RESET_COLOR = USE_COLORS ? "\u001B[0m" : "";

    public static void main(String[] args) {
        try (BufferedReader userInput = new BufferedReader(new InputStreamReader(System.in))) {
            String username = readUsername(userInput);

            try (Socket socket = new Socket(SERVER_ADDRESS, PORT);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

                out.println(username);

                System.out.println("Connected to " + SERVER_ADDRESS + ":" + PORT + " as " + username + ".");
                System.out.println("Type /help to view available commands.");

                Thread listener = createServerListener(in);
                listener.start();

                handleUserInput(userInput, out);
                socket.shutdownOutput();
                waitForListener(listener);
            }
        } catch (IOException e) {
            System.out.println("Unable to connect to the chat server: " + e.getMessage());
        }
    }

    private static Thread createServerListener(BufferedReader in) {
        // Keep server output separate so terminal input can continue without blocking.
        return new Thread(() -> {
            try {
                String serverMessage;
                while ((serverMessage = in.readLine()) != null) {
                    if (isServerMessage(serverMessage)) {
                        System.out.println(SERVER_COLOR + serverMessage + RESET_COLOR);
                    } else {
                        System.out.println(serverMessage);
                    }
                }
            } catch (IOException e) {
                System.out.println("Disconnected from the chat server.");
            }
        }, "chat-listener");
    }

    private static void handleUserInput(BufferedReader userInput, PrintWriter out) throws IOException {
        String userMessage;
        while ((userMessage = userInput.readLine()) != null) {
            out.println(userMessage);

            if (isExitCommand(userMessage)) {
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

    private static String readUsername(BufferedReader userInput) throws IOException {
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

            System.out.println("Username cannot be empty.");
        }
    }

    private static boolean isExitCommand(String input) {
        return "/exit".equalsIgnoreCase(input.trim()) || "exit".equalsIgnoreCase(input.trim());
    }

    private static boolean isServerMessage(String message) {
        // Server-formatted messages contain the [Server] tag.
        return message.contains("[Server]");
    }
}
