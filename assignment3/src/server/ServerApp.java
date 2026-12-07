package server;

import java.io.IOException;

public class ServerApp {

    public static void main(String[] args) {
        Server server = new Server();

        try {
            server.start(8888);
        } catch (IOException e) {
            System.err.println("Server failed: " + e.getMessage());
        }
    }
}