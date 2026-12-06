package kickstartgym;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import kickstartgym.database.DatabaseInitializer;
import kickstartgym.utils.ScreenReloader;
import kickstartgym.utils.LanguageManager;

import java.util.Objects;

public class Main extends Application {

    @Override
    public void start(Stage stage) throws Exception {

        DatabaseInitializer.initialize();

        // Default language before user login.
        LanguageManager.setLanguage("English");

        String fxmlPath = "/fxml/Login.fxml";

        FXMLLoader loader = new FXMLLoader(
                Objects.requireNonNull(
                        getClass().getResource(fxmlPath),
                        "Login.fxml not found."
                )
        );

        loader.setResources(LanguageManager.getBundle());

        Parent root = loader.load();

        Scene scene = new Scene(root, 1100, 700);

        ScreenReloader.enable(scene, fxmlPath);

        stage.setTitle(
                LanguageManager.getString("app.title")
        );

        stage.setScene(scene);
        stage.setMinWidth(850);
        stage.setMinHeight(600);
        stage.setResizable(true);

        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}