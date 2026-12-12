package at.jku.ce.scheduler.ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** Platzhalter: InputView/ResultView/MainController kommen hierher (Präsentationsschicht). */
public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
        stage.setTitle("Smarter Energie-Scheduler");
        stage.setScene(new Scene(new StackPane(new Label("Smarter Energie-Scheduler")), 800, 500));
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
