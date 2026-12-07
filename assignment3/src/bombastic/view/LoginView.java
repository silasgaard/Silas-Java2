package bombastic.view;

import bombastic.model.AppModel;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public class LoginView extends StackPane {

    private final TextField username = new TextField();
    private final TextField address = new TextField("localhost");
    private final TextField port = new TextField("8888");

    private final Label status = new Label();
    private final Button loginButton = new Button("Login");

    public LoginView(
            AppModel model,
            Runnable onLogin,
            Runnable onBack) {

        backgroundProperty().bind(model.backgroundProperty());

        Label title = new Label("CHAT LOGIN");

        title.setStyle(
                "-fx-font-size: 32px;" +
                "-fx-font-weight: bold;" +
                "-fx-text-fill: white;"
        );

        username.setPromptText("Username");
        address.setPromptText("Server address");
        port.setPromptText("Port");

        status.setStyle("-fx-text-fill: white;");
        status.setWrapText(true);

        loginButton.setOnAction(event -> onLogin.run());

        Button backButton = new Button("Main Menu");
        backButton.setOnAction(event -> onBack.run());

        VBox layout = new VBox(
                15,
                title,
                username,
                address,
                port,
                loginButton,
                status,
                backButton
        );

        layout.setAlignment(Pos.CENTER);
        layout.setMaxWidth(350);

        layout.setStyle(
                "-fx-background-color: rgba(0,0,0,0.55);" +
                "-fx-padding: 30;" +
                "-fx-background-radius: 12;"
        );

        getChildren().add(layout);
    }

    public String getUsername() {
        return username.getText().strip();
    }

    public String getAddress() {
        return address.getText().strip();
    }

    public String getPort() {
        return port.getText().strip();
    }

    public void setStatus(String message) {
        status.setText(message);
    }

    public void setConnecting(boolean connecting) {
        loginButton.setDisable(connecting);
    }
}