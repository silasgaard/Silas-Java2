package bombastic.controller;

import java.nio.file.Files;
import java.nio.file.Path;

import bombastic.model.AppModel;
import bombastic.view.MainMenuView;
import bombastic.view.SettingsView;
import bombastic.view.ChatView;
import bombastic.view.GameView;
import bombastic.view.LoginView;
import bombastic.game.GameController;
import bombastic.game.arena.Arena;
import bombastic.networking.ChatClient;
import bombastic.networking.Message;

import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.image.Image;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundImage;
import javafx.scene.layout.BackgroundPosition;
import javafx.scene.layout.BackgroundRepeat;
import javafx.scene.layout.BackgroundSize;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;

public class AppController {

    private final AppModel model = new AppModel();

    private final StackPane root = new StackPane();

    private final MainMenuView mainMenuView;
    private final SettingsView settingsView;
    private final ChatView chatView;
    private final GameView gameView;
    private final LoginView loginView;

    private GameController gameController;

    private ChatClient chatClient;
    private int chatSession;

    public AppController() {

        // Set the default background.
        model.setBackground(loadBackground("bg1.png"));

        // Create views and connect their actions.
        mainMenuView = new MainMenuView(
                model,
                this::showGame,
                this::showLogin,
                this::showSettings,
                Platform::exit
        );

        settingsView = new SettingsView(
                model,
                this::selectBackground,
                this::selectArena,
                this::showMainMenu
        );

        chatView = new ChatView(
                model,
                this::sendMessage,
                this::showMainMenu
        );

        loginView = new LoginView(
                model,
                this::login,
                this::showMainMenu
        );

        gameView = new GameView(this::showMainMenu);

        // Show the main menu when the application starts.
        showMainMenu();
    }

    // Provide the application's root to App.java.
    public Parent getRoot() {
        return root;
    }

    // Switch between application views.
    private void showView(Pane view) {
        root.getChildren().setAll(view);
    }

    private void showMainMenu() {

        disconnectChat();

        // Stop the active game before returning to the menu.
        if (gameController != null) {
            gameController.stop();
            gameController = null;
        }

        showView(mainMenuView);
    }

    private void showSettings() {
        showView(settingsView);
    }

    private void showLogin() {
        loginView.setStatus("");
        loginView.setConnecting(false);
        showView(loginView);
    }

    private void showChat() {
        showView(chatView);
    }

    private void showGame() {

        // Create the arena selected in Settings.
        Arena arena = new Arena(model.getSelectedArena());

        // Initialize a fresh game controller and players.
        GameController controller =
                new GameController(gameView, arena);

        gameController = controller;

        showView(gameView);

        // Start only if this is still the active game.
        Platform.runLater(() -> {
            if (gameController == controller) {
                controller.start();
            }
        });
    }

    // Settings actions.
    private void selectBackground(String fileName) {
        model.setBackground(loadBackground(fileName));
    }

    private void selectArena(String arena) {
        model.setSelectedArena(arena);
    }

    // Connect to the chat server.
    private void login() {

        String username = loginView.getUsername();
        String address = loginView.getAddress();

        int port;

        try {
            port = Integer.parseInt(loginView.getPort());

            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }

        } catch (NumberFormatException e) {
            loginView.setStatus("Login failed: Invalid port");
            return;
        }

        if (username.isBlank() || address.isBlank()) {
            loginView.setStatus(
                    "Login failed: Complete all fields"
            );
            return;
        }

        disconnectChat();

        int session = chatSession;

        loginView.setConnecting(true);
        loginView.setStatus("Connecting...");

        chatClient = new ChatClient(
                username,
                address,
                port,

                message -> Platform.runLater(() -> {
                    if (session == chatSession) {
                        handleMessage(message);
                    }
                }),

                reason -> Platform.runLater(() -> {
                    if (session == chatSession) {
                        handleConnectionFailure(reason);
                    }
                })
        );

        chatClient.start();
    }

    // Process messages received from the server.
    private void handleMessage(Message message) {

        switch (message.type()) {

            case LOGIN_SUCCESS -> {
                loginView.setConnecting(false);
                loginView.setStatus("");
                showChat();
            }

            case CHAT -> model.addChatMessage(
                    message.username() + ": " + message.text()
            );

            case USER_LIST ->
                    model.setOnlineUsers(message.users());

            default -> {
            }
        }
    }

    // Handle failed logins and lost connections.
    private void handleConnectionFailure(String reason) {

        boolean wasConnected =
                root.getChildren().contains(chatView);

        disconnectChat();
        showLogin();

        String description = reason == null || reason.isBlank()
                ? "Connection closed"
                : reason;

        loginView.setStatus(
                (wasConnected ? "Disconnected: " : "Login failed: ")
                        + description
        );
    }

    // Send a chat message through the server.
    private void sendMessage(String message) {

        if (chatClient != null) {
            chatClient.sendChat(message);
        }
    }

    // Close the current chat connection.
    private void disconnectChat() {

        chatSession++;

        if (chatClient != null) {
            chatClient.close();
            chatClient = null;
        }

        model.clearChat();
    }

    // Clean up when the application closes.
    public void shutdown() {

        disconnectChat();

        if (gameController != null) {
            gameController.stop();
            gameController = null;
        }
    }

    // Load background images.
    private Background loadBackground(String fileName) {

        Path path = Path.of("src", "resources", fileName);

        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException(
                    "Missing background image: " + path.toAbsolutePath()
            );
        }

        Image image = new Image(path.toUri().toString());

        if (image.isError()) {
            throw new IllegalStateException(
                    "Could not load image: " + path,
                    image.getException()
            );
        }

        BackgroundImage backgroundImage = new BackgroundImage(
                image,
                BackgroundRepeat.NO_REPEAT,
                BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER,
                new BackgroundSize(
                        100, 100,
                        true, true,
                        false, true
                )
        );

        return new Background(backgroundImage);
    }
}