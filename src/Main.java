/**
 * Main entry point displaying project details and instructions to run the upgraded Chat Server and Clients.
 */
public class Main {
    public static void main(String[] args) {
        System.out.println("==========================================================");
        System.out.println("  Socket-Based Chat Application (Upgraded Architecture)");
        System.out.println("==========================================================");
        System.out.println("Features included:");
        System.out.println(" 1. Thread Pool (ExecutorService) for high-concurrency scaling");
        System.out.println(" 2. ConcurrentHashMap for thread-safe atomic user registration");
        System.out.println(" 3. Structured Logging ([CONNECT], [MSG], [COMMAND], [DB], [ERROR])");
        System.out.println(" 4. Object-Oriented Message domain model & wire protocol");
        System.out.println(" 5. SQLite Database persistence for user presence & chat history");
        System.out.println("----------------------------------------------------------");
        System.out.println("How to compile and run:");
        System.out.println("  Compile: javac -cp \"src;lib/*\" src/*.java");
        System.out.println("  Server:  java -cp \"src;lib/*\" ChatServer");
        System.out.println("  Client:  java -cp \"src;lib/*\" ChatClient");
        System.out.println("==========================================================");
    }
}
