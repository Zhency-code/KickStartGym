package kickstartgym.utils;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Consumer;

public final class ScreenReloader {

    private ScreenReloader() {
    }

    /**
     * Enables Ctrl + R without additional session initialization.
     * Use this for screens that do not require a user session.
     */
    public static void enable(Scene scene, String fxmlPath) {
        enable(scene, fxmlPath, null);
    }

    /**
     * Enables Ctrl + R and restores controller session data.
     *
     * @param scene the current scene
     * @param fxmlPath the FXML resource path
     * @param controllerInitializer initializes the newly loaded controller
     */
    public static void enable(
            Scene scene,
            String fxmlPath,
            Consumer<Object> controllerInitializer
    ) {

        if (scene == null || fxmlPath == null || fxmlPath.isBlank()) {
            throw new IllegalArgumentException(
                    "Scene and FXML path are required."
            );
        }

        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {

            if (event.isControlDown() &&
                    event.getCode() == KeyCode.R) {

                event.consume();

                if (!(scene.getWindow() instanceof Stage stage)) {
                    return;
                }

                try {

                    FXMLLoader loader = new FXMLLoader(
                            Objects.requireNonNull(
                                    ScreenReloader.class.getResource(fxmlPath),
                                    "FXML file not found: " + fxmlPath
                            )
                    );

                    loader.setResources(LanguageManager.getBundle());

                    Parent root = loader.load();

                    // Restore the session before displaying the screen.
                    if (controllerInitializer != null) {
                        controllerInitializer.accept(
                                loader.getController()
                        );
                    }

                    Scene newScene = new Scene(
                            root,
                            scene.getWidth(),
                            scene.getHeight()
                    );

                    stage.setScene(newScene);

                    // Keep the same session initializer after every reload.
                    enable(
                            newScene,
                            fxmlPath,
                            controllerInitializer
                    );

                    System.out.println(
                            "Screen reloaded: " + fxmlPath
                    );

                } catch (IOException | NullPointerException |
                         IllegalArgumentException e) {

                    e.printStackTrace();
                }
            }
        });
    }
}
