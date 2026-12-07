import bombastic.controller.AppController;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {

    private AppController controller;

    @Override
    public void start(Stage stage) {

        // Create the application controller.
        controller = new AppController();

        // The application owns the window and scene.
        Scene scene = new Scene(controller.getRoot(), 960, 600);

        stage.setTitle("Bombastic");
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {

        if (controller != null) {
            controller.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}