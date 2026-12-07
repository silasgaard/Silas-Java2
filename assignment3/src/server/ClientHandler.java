package server;

import bombastic.networking.Message;
import bombastic.networking.MessageType;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class ClientHandler implements Runnable {

    private final Server server;
    private final Socket socket;

    private final BlockingQueue<Message> outgoing =
            new LinkedBlockingQueue<>();

    private String username;
    private ObjectOutputStream output;

    public ClientHandler(Server server, Socket socket) {
        this.server = server;
        this.socket = socket;
    }

    public String getUsername() {
        return username;
    }

    public void enqueue(Message message) {
        outgoing.add(message);
    }

    @Override
    public void run() {
        Thread writer = null;

        try (Socket connection = socket) {
            connection.setSoTimeout(5000);

            output = new ObjectOutputStream(
                    connection.getOutputStream()
            );
            output.flush();

            ObjectInputStream input = new ObjectInputStream(
                    connection.getInputStream()
            );

            Object first = input.readObject();

            if (!(first instanceof Message login)
                    || login.type() != MessageType.LOGIN
                    || login.username() == null
                    || login.username().isBlank()) {

                rejectLogin("Invalid login");
                return;
            }

            username = login.username().strip();

            connection.setSoTimeout(0);

            if (!server.register(this)) {
                rejectLogin("Username already in use");
                return;
            }

            writer = new Thread(this::writeMessages);
            writer.start();

            while (true) {
                Object received = input.readObject();

                if (received instanceof Message message
                        && message.type() == MessageType.CHAT
                        && message.text() != null
                        && !message.text().isBlank()) {

                    server.broadcastChat(this, message.text());
                }
            }

        } catch (IOException | ClassNotFoundException e) {
            System.out.println("Connection ended: " + e.getMessage());
        } finally {
            server.remove(this);

            if (writer != null) {
                writer.interrupt();
            }
        }
    }

    private void rejectLogin(String reason) throws IOException {
        send(new Message(
                MessageType.LOGIN_FAILED,
                "",
                reason,
                List.of()
        ));
    }

    private void writeMessages() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                send(outgoing.take());
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

        } catch (IOException e) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void send(Message message) throws IOException {
        output.writeObject(message);
        output.reset();
        output.flush();
    }
}