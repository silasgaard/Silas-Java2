package bombastic.networking;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public class ChatClient {

    private final String username;
    private final String host;
    private final int port;

    private final Socket socket = new Socket();

    private final Consumer<Message> onMessage;
    private final Consumer<String> onFailure;

    private final BlockingQueue<Message> outgoing =
            new LinkedBlockingQueue<>();

    private final AtomicBoolean closed = new AtomicBoolean(false);

    private volatile Thread writer;

    public ChatClient(
            String username,
            String host,
            int port,
            Consumer<Message> onMessage,
            Consumer<String> onFailure) {

        this.username = username;
        this.host = host;
        this.port = port;
        this.onMessage = onMessage;
        this.onFailure = onFailure;
    }

    public void start() {
        new Thread(this::connectAndReceive).start();
    }

    private void connectAndReceive() {
        try {
            socket.connect(new InetSocketAddress(host, port), 5000);
            socket.setSoTimeout(5000);

            ObjectOutputStream output = new ObjectOutputStream(
                    socket.getOutputStream()
            );
            output.flush();

            ObjectInputStream input = new ObjectInputStream(
                    socket.getInputStream()
            );

            send(output, new Message(
                    MessageType.LOGIN,
                    username,
                    "",
                    List.of()
            ));

            Message response = readMessage(input);

            if (response.type() == MessageType.LOGIN_FAILED) {
                throw new IOException(response.text());
            }

            if (response.type() != MessageType.LOGIN_SUCCESS) {
                throw new IOException("Unexpected login response");
            }

            socket.setSoTimeout(0);

            writer = new Thread(() -> writeMessages(output));
            writer.start();

            onMessage.accept(response);

            while (!closed.get()) {
                onMessage.accept(readMessage(input));
            }

        } catch (IOException | ClassNotFoundException
                 | IllegalArgumentException e) {

            if (stop()) {
                onFailure.accept(e.getMessage());
            }

        } finally {
            close();
        }
    }

    public void sendChat(String text) {
        if (!closed.get() && text != null && !text.isBlank()) {
            outgoing.offer(new Message(
                    MessageType.CHAT,
                    username,
                    text,
                    List.of()
            ));
        }
    }

    private void writeMessages(ObjectOutputStream output) {
        try {
            while (!closed.get()) {
                send(output, outgoing.take());
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

        } catch (IOException e) {
            closeSocket();
        }
    }

    private void send(ObjectOutputStream output, Message message)
            throws IOException {

        output.writeObject(message);
        output.reset();
        output.flush();
    }

    private Message readMessage(ObjectInputStream input)
            throws IOException, ClassNotFoundException {

        Object received = input.readObject();

        if (received instanceof Message message) {
            return message;
        }

        throw new IOException("Invalid message received");
    }

    public void close() {
        stop();
    }

    private boolean stop() {
        if (!closed.compareAndSet(false, true)) {
            return false;
        }

        closeSocket();

        if (writer != null) {
            writer.interrupt();
        }

        return true;
    }

    private void closeSocket() {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}