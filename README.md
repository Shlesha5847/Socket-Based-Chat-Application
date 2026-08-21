# Socket-Based Chat Application

A terminal-based chat application built with Java sockets. It supports multiple clients, public chat messages, private messages, username management, and basic chat commands.

## Features

- Multi-client chat using `ServerSocket` and `Socket`
- One thread per connected client
- Broadcast messages to all connected users
- Private messaging with `/msg`
- Online user list with `/online`
- Duplicate username prevention
- Username changes with `/rename`
- Graceful disconnect with `/exit`
- Timestamped server and chat messages
- Optional ANSI color for server messages on supported terminals
- Basic server-side error handling

## Topics Covered

- Java socket programming
- Client-server architecture
- Multithreading
- Input and output streams
- Thread-safe collections
- Command handling
- Basic error handling
- Object-oriented programming in Java

## Project Structure

```text
src/
  Main.java          Entry point with basic project instructions
  ChatServer.java    Starts the server and handles connected clients
  ChatClient.java    Connects to the server and handles user input
```

## Requirements

- Java JDK 8 or newer
- A terminal or command prompt

Check Java installation:

```powershell
java -version
javac -version
```

## How to Run

Open a terminal in the project folder:

```powershell
cd C:\Socket-Based-Chat-Application
```

Compile the project:

```powershell
javac src\*.java
```

Start the server in one terminal:

```powershell
java -cp src ChatServer
```

Start a client in another terminal:

```powershell
java -cp src ChatClient
```

To test multiple users, open more terminals and run:

```powershell
java -cp src ChatClient
```

## Commands

Use these commands inside the chat client:

```text
/help
/online
/msg <username> <message>
/rename <newName>
/exit
```

Examples:

```text
/online
/msg Alice Hello Alice
/rename Bob
/exit
```

## How It Works

1. `ChatServer` starts on port `12345`.
2. Each `ChatClient` connects to the server using a socket.
3. The server creates a `ClientHandler` thread for each connected client.
4. Public messages are broadcast to all clients.
5. Commands such as `/online`, `/msg`, `/rename`, and `/exit` are handled by the client handler.

## Notes

- Keep the server running while clients are connected.
- If two users choose the same username, the server automatically adds a suffix like `Alex_1`.
- This project uses plain text communication over sockets.
- No external libraries or frameworks are required.
