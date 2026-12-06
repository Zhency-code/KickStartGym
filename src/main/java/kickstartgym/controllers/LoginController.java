package kickstartgym.controllers;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import kickstartgym.services.AuthService;
import kickstartgym.services.UserPreferencesService;
import kickstartgym.utils.LanguageManager;
import kickstartgym.utils.ThemeManager;
import kickstartgym.utils.ScreenReloader;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.sql.SQLException;
import java.util.Objects;

public class LoginController {

    @FXML
    private StackPane root;

    @FXML
    private TextField emailField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private TextField visiblePasswordField;

    @FXML
    private CheckBox showPasswordCheckBox;

    @FXML
    private Label statusLabel;

    @FXML
    public void initialize() {

        ThemeManager.applyTheme(root);

        visiblePasswordField.textProperty()
                .bindBidirectional(passwordField.textProperty());
    }

    // =========================================
    // SHOW / HIDE PASSWORD
    // =========================================

    @FXML
    private void handleShowPassword() {

        boolean showPassword = showPasswordCheckBox.isSelected();

        passwordField.setVisible(!showPassword);
        passwordField.setManaged(!showPassword);

        visiblePasswordField.setVisible(showPassword);
        visiblePasswordField.setManaged(showPassword);
    }

    // =========================================
    // LOGIN
    // =========================================

    @FXML
    private void handleLogin() {

        String identifier = emailField.getText().trim();
        String password = passwordField.getText();

        if (identifier.isEmpty()) {
            statusLabel.setText(
                    LanguageManager.getString("login.error.identifier")
            );
            return;
        }

        if (password == null || password.isBlank()) {
            statusLabel.setText(
                    LanguageManager.getString("login.error.password")
            );
            return;
        }

        try {

            AuthService.LoginResult result =
                    AuthService.authenticate(identifier, password);

            if (!result.success()) {

                // AuthService messages will be localized separately.
                statusLabel.setText(result.message());
                return;
            }

            openDashboard(result.userId(), result.role());

        } catch (SQLException e) {

            e.printStackTrace();

            statusLabel.setText(
                    LanguageManager.getString("login.error.database")
            );

        } catch (GeneralSecurityException e) {

            e.printStackTrace();

            statusLabel.setText(
                    LanguageManager.getString("login.error.security")
            );
        }
    }

    // =========================================
    // OPEN DASHBOARD
    // =========================================

    private void openDashboard(int userId, String role) {

        if (role == null) {
            statusLabel.setText(
                    LanguageManager.getString("login.error.role")
            );
            return;
        }

        if (role.equalsIgnoreCase("member")) {
            openMemberDashboard(userId, role);
            return;
        }

        if (role.equalsIgnoreCase("admin")) {

            statusLabel.setText(
                    LanguageManager.getString("login.error.admin")
            );
            return;
        }

        statusLabel.setText(
                LanguageManager.getString("login.error.invalid.role")
        );
    }

    // =========================================
    // MEMBER DASHBOARD
    // =========================================

    private void openMemberDashboard(int userId, String role) {

        String fxmlPath = "/fxml/user/MemberDashboard.fxml";

        try {

            // Load the user's saved language.
            String savedLanguage =
                    UserPreferencesService.getLanguage(userId);

            LanguageManager.setLanguage(savedLanguage);

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(fxmlPath),
                            "MemberDashboard.fxml was not found."
                    )
            );

            // Apply the selected translation bundle.
            loader.setResources(LanguageManager.getBundle());

            Parent dashboard = loader.load();

            MemberDashboardController controller =
                    loader.getController();

            controller.setUserSession(userId, role);

            Scene scene = new Scene(dashboard, 1100, 700);

            ScreenReloader.enable(
                    scene,
                    fxmlPath,
                    reloadedController ->
                            ((MemberDashboardController) reloadedController)
                                    .setUserSession(userId, role)
            );

            Stage stage = (Stage) root.getScene().getWindow();

            stage.setTitle(
                    LanguageManager.getString("dashboard.window.title")
            );

            stage.setScene(scene);

            stage.setMinWidth(1000);
            stage.setMinHeight(650);
            stage.setResizable(true);

            stage.centerOnScreen();
            stage.show();

        } catch (SQLException e) {

            e.printStackTrace();

            statusLabel.setText(
                    LanguageManager.getString("login.error.preferences")
            );

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            statusLabel.setText(
                    LanguageManager.getString("login.error.dashboard")
            );
        }
    }

    // =========================================
    // FORGOT PASSWORD
    // =========================================

    @FXML
    private void handleForgotPassword() {

        openScreen(
                "/fxml/ForgotPassword.fxml",
                "forgot.password.window.title",
                "login.error.forgot.password"
        );
    }

    // =========================================
    // FORGOT USERNAME
    // =========================================

    @FXML
    private void handleForgotUsername() {

        openScreen(
                "/fxml/ForgotUsername.fxml",
                "forgot.username.window.title",
                "login.error.forgot.username"
        );
    }

    // =========================================
    // SIGN UP
    // =========================================

    @FXML
    private void handleSignUp() {

        openScreen(
                "/fxml/Signup.fxml",
                "signup.window.title",
                "login.error.signup"
        );
    }

    // =========================================
    // OPEN OTHER SCREENS
    // =========================================

    private void openScreen(
            String fxmlPath,
            String titleKey,
            String errorKey
    ) {

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(fxmlPath),
                            "FXML file not found: " + fxmlPath
                    )
            );

            loader.setResources(LanguageManager.getBundle());

            Parent page = loader.load();

            Scene scene = new Scene(page, 1100, 700);

            ScreenReloader.enable(scene, fxmlPath);

            Stage stage = (Stage) root.getScene().getWindow();

            stage.setTitle(
                    LanguageManager.getString(titleKey)
            );

            stage.setScene(scene);
            stage.show();

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            statusLabel.setText(
                    LanguageManager.getString(errorKey)
            );
        }
    }
}