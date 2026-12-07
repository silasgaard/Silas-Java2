package server;

import bombastic.networking.Message;
import bombastic.networking.MessageType;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Server {

    private final Map<String, ClientHandler> clients =
            new LinkedHashMap<>();

    public void start(int port) throws IOException {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("Server listening on port " + port);

            while (true) {
                Socket socket = serverSocket.accept();

                ClientHandler handler =
                        new ClientHandler(this, socket);

                new Thread(handler).start();
            }
        }
    }

    public synchronized boolean register(ClientHandler client) {
        String username = client.getUsername();

        if (clients.containsKey(username)) {
            return false;
        }

        clients.put(username, client);

        client.enqueue(new Message(
                MessageType.LOGIN_SUCCESS,
                username,
                "",
                List.of()
        ));

        broadcastUsers();

        System.out.println(username + " connected");
        return true;
    }

    public synchronized void remove(ClientHandler client) {
        if (clients.remove(client.getUsername(), client)) {
            broadcastUsers();

            System.out.println(
                    client.getUsername() + " disconnected"
            );
        }
    }

    public synchronized void broadcastChat(
            ClientHandler sender, String text) {

        broadcast(new Message(
                MessageType.CHAT,
                sender.getUsername(),
                text,
                List.of()
        ));
    }

    private void broadcastUsers() {
        broadcast(new Message(
                MessageType.USER_LIST,
                "",
                "",
                List.copyOf(clients.keySet())
        ));
    }

    private void broadcast(Message message) {
        for (ClientHandler client : clients.values()) {
            client.enqueue(message);
        }
    }
}