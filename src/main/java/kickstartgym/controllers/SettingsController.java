package kickstartgym.controllers;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

import kickstartgym.services.UserPreferencesService;
import kickstartgym.services.UserPreferencesService.NotificationPreferences;
import kickstartgym.utils.LanguageManager;
import kickstartgym.utils.ScreenReloader;
import kickstartgym.utils.ThemeManager;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Objects;

public class SettingsController {

    @FXML private BorderPane root;

    @FXML private ComboBox<String> themeComboBox;
    @FXML private ComboBox<String> languageComboBox;

    @FXML private CheckBox membershipNotifications;
    @FXML private CheckBox paymentNotifications;
    @FXML private CheckBox attendanceNotifications;

    @FXML private Label statusLabel;

    private int userId;
    private String userRole = "member";

    private String savedTheme = "SYSTEM";
    private String savedLanguage = "English";

    private static final String SETTINGS_FXML =
            "/fxml/user/Settings.fxml";

    @FXML
    public void initialize() {

        updateThemeOptions();

        languageComboBox.getItems().setAll(
                "English",
                "Filipino"
        );

        themeComboBox.getSelectionModel().select(0);
        languageComboBox.setValue(LanguageManager.getLanguage());

        membershipNotifications.setSelected(true);
        paymentNotifications.setSelected(true);
        attendanceNotifications.setSelected(true);

        ThemeManager.applyTheme(root);
    }

    // =========================================
    // THEME OPTIONS
    // =========================================

    private void updateThemeOptions() {

        themeComboBox.getItems().setAll(
                LanguageManager.getString("settings.theme.system"),
                LanguageManager.getString("settings.theme.dark"),
                LanguageManager.getString("settings.theme.light")
        );
    }

    private int getThemeIndex(String theme) {

        return switch (theme == null ? "SYSTEM" : theme.toUpperCase()) {
            case "DARK" -> 1;
            case "LIGHT" -> 2;
            default -> 0;
        };
    }

    private String getNormalizedTheme(int selectedIndex) {

        return switch (selectedIndex) {
            case 1 -> "DARK";
            case 2 -> "LIGHT";
            default -> "SYSTEM";
        };
    }

    // =========================================
    // USER SESSION
    // =========================================

    public void setUserSession(int userId, String role) {

        this.userId = userId;
        this.userRole = role == null ? "member" : role;

        if (userId <= 0) {
            showStatus(
                    LanguageManager.getString(
                            "settings.status.invalidSession"
                    ),
                    true
            );
            return;
        }

        loadPreferences();
    }

    // =========================================
    // LOAD PREFERENCES
    // =========================================

    private void loadPreferences() {

        try {

            savedTheme = UserPreferencesService.getTheme(userId);
            savedLanguage = UserPreferencesService.getLanguage(userId);

            NotificationPreferences notifications =
                    UserPreferencesService.getNotificationPreferences(userId);

            LanguageManager.setLanguage(savedLanguage);

            updateThemeOptions();

            themeComboBox.getSelectionModel().select(
                    getThemeIndex(savedTheme)
            );

            languageComboBox.setValue(savedLanguage);

            membershipNotifications.setSelected(
                    notifications.membership()
            );

            paymentNotifications.setSelected(
                    notifications.payment()
            );

            attendanceNotifications.setSelected(
                    notifications.attendance()
            );

            ThemeManager.applyTheme(root, savedTheme);

            showStatus(
                    LanguageManager.getString("settings.status.loaded"),
                    false
            );

        } catch (SQLException e) {

            e.printStackTrace();

            showStatus(
                    LanguageManager.getString("settings.status.loadError"),
                    true
            );
        }
    }

    // =========================================
    // SAVE PREFERENCES
    // =========================================

    @FXML
    private void handleSave() {

        if (userId <= 0) {
            showStatus(
                    LanguageManager.getString(
                            "settings.status.invalidSession"
                    ),
                    true
            );
            return;
        }

        int selectedThemeIndex =
                themeComboBox.getSelectionModel().getSelectedIndex();

        String selectedLanguage = languageComboBox.getValue();

        if (selectedThemeIndex < 0 || selectedLanguage == null) {

            showStatus(
                    LanguageManager.getString(
                            "settings.status.selectRequired"
                    ),
                    true
            );
            return;
        }

        String normalizedTheme =
                getNormalizedTheme(selectedThemeIndex);

        boolean languageChanged =
                !savedLanguage.equalsIgnoreCase(selectedLanguage);

        try {

            UserPreferencesService.saveSettings(
                    userId,
                    normalizedTheme,
                    selectedLanguage,
                    membershipNotifications.isSelected(),
                    paymentNotifications.isSelected(),
                    attendanceNotifications.isSelected()
            );

            savedTheme = normalizedTheme;
            savedLanguage = selectedLanguage;

            ThemeManager.applyTheme(root, savedTheme);

            if (languageChanged) {

                LanguageManager.setLanguage(selectedLanguage);

                reloadSettingsScreen();

            } else {

                showStatus(
                        LanguageManager.getString("settings.status.saved"),
                        false
                );
            }

        } catch (SQLException | IllegalArgumentException e) {

            e.printStackTrace();

            showStatus(
                    LanguageManager.getString(
                            "settings.status.saveError"
                    ),
                    true
            );
        }
    }

    // =========================================
    // RELOAD SETTINGS WITH NEW LANGUAGE
    // =========================================

    private void reloadSettingsScreen() {

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(SETTINGS_FXML),
                            "Settings.fxml not found."
                    )
            );

            loader.setResources(LanguageManager.getBundle());

            Parent page = loader.load();

            SettingsController controller = loader.getController();

            controller.setUserSession(userId, userRole);

            Scene scene = new Scene(page, 1100, 700);

            ScreenReloader.enable(
                    scene,
                    SETTINGS_FXML,
                    reloadedController ->
                            ((SettingsController) reloadedController)
                                    .setUserSession(userId, userRole)
            );

            Stage stage = (Stage) root.getScene().getWindow();

            stage.setTitle(
                    LanguageManager.getString("settings.window.title")
            );

            stage.setScene(scene);
            stage.show();

            controller.showStatus(
                    LanguageManager.getString("settings.status.saved"),
                    false
            );

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            showStatus(
                    LanguageManager.getString(
                            "settings.status.reloadError"
                    ),
                    true
            );
        }
    }

    // =========================================
    // BACK TO DASHBOARD
    // =========================================

    @FXML
    private void handleBack() {

        String fxmlPath = "/fxml/user/MemberDashboard.fxml";

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(fxmlPath),
                            "MemberDashboard.fxml not found."
                    )
            );

            loader.setResources(LanguageManager.getBundle());

            Parent dashboard = loader.load();

            MemberDashboardController controller =
                    loader.getController();

            controller.setUserSession(userId, userRole);

            Scene scene = new Scene(dashboard, 1100, 700);

            ScreenReloader.enable(
                    scene,
                    fxmlPath,
                    reloadedController ->
                            ((MemberDashboardController) reloadedController)
                                    .setUserSession(userId, userRole)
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

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            showAlert(
                    Alert.AlertType.ERROR,
                    "settings.alert.navigation.title",
                    "settings.alert.navigation.message"
            );
        }
    }

    // =========================================
    // CHANGE PASSWORD
    // =========================================

    @FXML
    private void handleChangePassword() {

        showAlert(
                Alert.AlertType.INFORMATION,
                "settings.alert.password.title",
                "settings.alert.password.message"
        );
    }

    // =========================================
    // STATUS
    // =========================================

    private void showStatus(String message, boolean error) {

        statusLabel.setText(message);

        statusLabel.getStyleClass().removeAll(
                "settings-status-success",
                "settings-status-error"
        );

        statusLabel.getStyleClass().add(
                error
                        ? "settings-status-error"
                        : "settings-status-success"
        );
    }

    // =========================================
    // ALERT
    // =========================================

    private void showAlert(
            Alert.AlertType type,
            String titleKey,
            String messageKey
    ) {

        Alert alert = new Alert(type);

        alert.setTitle(LanguageManager.getString(titleKey));
        alert.setHeaderText(null);
        alert.setContentText(LanguageManager.getString(messageKey));

        if (root.getScene() != null) {
            alert.initOwner(root.getScene().getWindow());
        }

        alert.showAndWait();
    }
}
