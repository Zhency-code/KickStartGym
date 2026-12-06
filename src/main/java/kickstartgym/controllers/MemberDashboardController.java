package kickstartgym.controllers;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Side;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

import kickstartgym.database.DatabaseConnection;
import kickstartgym.services.UserPreferencesService;
import kickstartgym.utils.LanguageManager;
import kickstartgym.utils.ScreenReloader;
import kickstartgym.utils.ThemeManager;

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.MessageFormat;
import java.util.Objects;

public class MemberDashboardController {

    @FXML private BorderPane root;

    @FXML private Button accountButton;

    @FXML private StackPane avatarContainer;
    @FXML private ImageView profileImage;
    @FXML private Label avatarFallback;

    @FXML private Label welcomeLabel;
    @FXML private Label membershipStatusLabel;
    @FXML private Label membershipTypeLabel;
    @FXML private Label attendanceCountLabel;
    @FXML private Label paymentStatusLabel;
    @FXML private Label membershipExpiryLabel;
    @FXML private Label recentActivityLabel;
    @FXML private Label statusLabel;

    private int userId;
    private String userRole;
    private String savedTheme = "SYSTEM";
    private String memberName = "Member";

    private String text(String key, Object... arguments) {
        return MessageFormat.format(
                LanguageManager.getString(key),
                arguments
        );
    }

    @FXML
    public void initialize() {

        ThemeManager.applyTheme(root);

        profileImage.setClip(new Circle(21, 21, 21));

        avatarContainer.setMinSize(42, 42);
        avatarContainer.setPrefSize(42, 42);
        avatarContainer.setMaxSize(42, 42);

        showDefaultAvatar("C");
    }

    // =========================================
    // USER SESSION
    // =========================================

    public void setUserSession(int userId, String role) {

        this.userId = userId;
        this.userRole = role == null ? "member" : role;

        if (userId <= 0) {
            statusLabel.setText(text("dashboard.error.session"));
            return;
        }

        try {

            savedTheme = UserPreferencesService.getTheme(userId);

            ThemeManager.applyTheme(root, savedTheme);

            loadDashboardData();

        } catch (SQLException e) {

            e.printStackTrace();

            statusLabel.setText(
                    text("dashboard.error.load")
            );
        }
    }

    // =========================================
    // DASHBOARD DATA
    // =========================================

    private void loadDashboardData() throws SQLException {

        loadMemberInformation();
        loadProfilePicture();
        loadMembershipInformation();
        loadAttendanceInformation();
        loadPaymentInformation();
    }

    private void loadMemberInformation() throws SQLException {

        String sql = """
                SELECT first_name, middle_initial, last_name
                FROM users
                WHERE user_id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {

                    String firstName = result.getString("first_name");
                    String middleInitial = result.getString("middle_initial");
                    String lastName = result.getString("last_name");

                    if (firstName == null || firstName.isBlank()) {
                        firstName = LanguageManager.getString("dashboard.member");
                    }

                    StringBuilder name = new StringBuilder(firstName);

                    if (middleInitial != null && !middleInitial.isBlank()) {
                        name.append(" ").append(middleInitial);
                    }

                    if (lastName != null && !lastName.isBlank()) {
                        name.append(" ").append(lastName);
                    }

                    memberName = name.toString();

                    welcomeLabel.setText(
                            text("dashboard.welcome", firstName)
                    );

                    accountButton.setText(firstName + "  ▾");

                    showDefaultAvatar(firstName.substring(0, 1));
                }
            }
        }
    }

    // =========================================
    // PROFILE PICTURE
    // =========================================

    private void loadProfilePicture() throws SQLException {

        String picturePath =
                UserPreferencesService.getProfilePicturePath(userId);

        if (picturePath == null || picturePath.isBlank()) {
            showDefaultAvatar(getMemberInitial());
            return;
        }

        File imageFile = new File(picturePath);

        if (!imageFile.isAbsolute()) {
            imageFile = new File(
                    System.getProperty("user.dir"),
                    picturePath
            );
        }

        if (!imageFile.isFile()) {
            showDefaultAvatar(getMemberInitial());
            return;
        }

        try {

            Image image = new Image(
                    imageFile.toURI().toString(),
                    false
            );

            if (image.isError()) {
                showDefaultAvatar(getMemberInitial());
                return;
            }

            profileImage.setImage(image);
            profileImage.setVisible(true);
            profileImage.setManaged(true);

            avatarFallback.setVisible(false);
            avatarFallback.setManaged(false);

        } catch (Exception e) {

            e.printStackTrace();
            showDefaultAvatar(getMemberInitial());
        }
    }

    private void showDefaultAvatar(String initial) {

        profileImage.setImage(null);
        profileImage.setVisible(false);
        profileImage.setManaged(false);

        avatarFallback.setText(
                initial == null || initial.isBlank()
                        ? "C"
                        : initial.substring(0, 1).toUpperCase()
        );

        avatarFallback.setVisible(true);
        avatarFallback.setManaged(true);
    }

    private String getMemberInitial() {

        if (memberName == null || memberName.isBlank()) {
            return "C";
        }

        return memberName.substring(0, 1);
    }

    // =========================================
    // MEMBERSHIP INFORMATION
    // =========================================

    private void loadMembershipInformation() throws SQLException {

        String sql = """
                SELECT
                    membership_type,
                    status,
                    end_date,
                    CASE
                        WHEN LOWER(status) = 'active'
                             AND end_date IS NOT NULL
                             AND date(end_date) < date('now')
                        THEN 'expired'
                        ELSE status
                    END AS display_status
                FROM memberships
                WHERE user_id = ?
                ORDER BY membership_id DESC
                LIMIT 1
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {

                    String membershipType =
                            result.getString("membership_type");

                    String status =
                            result.getString("display_status");

                    String endDate =
                            result.getString("end_date");

                    membershipStatusLabel.setText(
                            translateStatus(status)
                    );

                    membershipTypeLabel.setText(
                            membershipType == null
                                    ? LanguageManager.getString("dashboard.membership")
                                    : translateMembershipType(membershipType)
                    );

                    membershipExpiryLabel.setText(
                            endDate == null || endDate.isBlank()
                                    ? LanguageManager.getString("dashboard.notSpecified")
                                    : endDate
                    );

                } else {

                    membershipStatusLabel.setText(
                            LanguageManager.getString("dashboard.none")
                    );

                    membershipTypeLabel.setText(
                            LanguageManager.getString("dashboard.noMembership")
                    );

                    membershipExpiryLabel.setText(
                            LanguageManager.getString("dashboard.notAvailable")
                    );
                }
            }
        }
    }

    // =========================================
    // ATTENDANCE INFORMATION
    // =========================================

    private void loadAttendanceInformation() throws SQLException {

        String countSql = """
                SELECT COUNT(*)
                FROM attendance
                WHERE user_id = ?
                """;

        String recentSql = """
                SELECT attendance_date, check_in_time
                FROM attendance
                WHERE user_id = ?
                ORDER BY attendance_date DESC, check_in_time DESC
                LIMIT 1
                """;

        try (Connection connection = DatabaseConnection.getConnection()) {

            try (PreparedStatement statement =
                         connection.prepareStatement(countSql)) {

                statement.setInt(1, userId);

                try (ResultSet result = statement.executeQuery()) {

                    if (result.next()) {
                        attendanceCountLabel.setText(
                                String.valueOf(result.getInt(1))
                        );
                    }
                }
            }

            try (PreparedStatement statement =
                         connection.prepareStatement(recentSql)) {

                statement.setInt(1, userId);

                try (ResultSet result = statement.executeQuery()) {

                    if (result.next()) {

                        String date = result.getString("attendance_date");
                        String time = result.getString("check_in_time");

                        recentActivityLabel.setText(
                                text("dashboard.lastVisit", date, time)
                        );

                    } else {

                        recentActivityLabel.setText(
                                LanguageManager.getString("dashboard.noAttendance")
                        );
                    }
                }
            }
        }
    }

    // =========================================
    // PAYMENT INFORMATION
    // =========================================

    private void loadPaymentInformation() throws SQLException {

        String sql = """
                SELECT payment_status, amount
                FROM payments
                WHERE user_id = ?
                ORDER BY payment_id DESC
                LIMIT 1
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {

                    String paymentStatus =
                            result.getString("payment_status");

                    double amount = result.getDouble("amount");

                    paymentStatusLabel.setText(
                            translateStatus(paymentStatus)
                                    + " - ₱"
                                    + String.format("%.2f", amount)
                    );

                } else {

                    paymentStatusLabel.setText(
                            LanguageManager.getString("dashboard.noPayments")
                    );
                }
            }
        }
    }

    // =========================================
    // TRANSLATION HELPERS
    // =========================================

    private String translateStatus(String value) {

        if (value == null || value.isBlank()) {
            return LanguageManager.getString("dashboard.unknown");
        }

        return switch (value.trim().toLowerCase()) {
            case "active" ->
                    LanguageManager.getString("dashboard.status.active");
            case "expired" ->
                    LanguageManager.getString("dashboard.status.expired");
            case "pending" ->
                    LanguageManager.getString("dashboard.status.pending");
            case "paid" ->
                    LanguageManager.getString("dashboard.status.paid");
            case "unpaid" ->
                    LanguageManager.getString("dashboard.status.unpaid");
            case "completed" ->
                    LanguageManager.getString("dashboard.status.completed");
            case "failed" ->
                    LanguageManager.getString("dashboard.status.failed");
            default -> value;
        };
    }

    private String translateMembershipType(String value) {

        if (value == null || value.isBlank()) {
            return LanguageManager.getString("dashboard.membership");
        }

        return switch (value.trim().toLowerCase()) {
            case "daily" ->
                    LanguageManager.getString("dashboard.membership.daily");
            case "monthly" ->
                    LanguageManager.getString("dashboard.membership.monthly");
            default -> value;
        };
    }

    // =========================================
    // ACCOUNT MENU
    // =========================================

    @FXML
    private void handleAccountMenu() {

        ContextMenu accountMenu = new ContextMenu();

        MenuItem editProfile = new MenuItem(
                LanguageManager.getString("dashboard.menu.editProfile")
        );

        MenuItem settings = new MenuItem(
                LanguageManager.getString("dashboard.menu.settings")
        );

        MenuItem logout = new MenuItem(
                LanguageManager.getString("dashboard.menu.logout")
        );

        editProfile.setOnAction(event -> handleEditProfile());
        settings.setOnAction(event -> handleSettings());
        logout.setOnAction(event -> handleLogout());

        accountMenu.getItems().addAll(
                editProfile,
                settings,
                new SeparatorMenuItem(),
                logout
        );

        accountMenu.show(
                accountButton,
                Side.BOTTOM,
                0,
                5
        );
    }

    // =========================================
    // EDIT PROFILE
    // =========================================

    private void handleEditProfile() {
        openEditProfileScreen();
    }

    private void openEditProfileScreen() {

        String fxmlPath = "/fxml/user/EditProfile.fxml";

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(fxmlPath),
                            "EditProfile.fxml not found."
                    )
            );

            loader.setResources(LanguageManager.getBundle());

            Parent page = loader.load();

            EditProfileController controller = loader.getController();
            controller.setUserSession(userId);

            Scene scene = new Scene(page, 1100, 700);

            ScreenReloader.enable(
                    scene,
                    fxmlPath,
                    reloadedController ->
                            ((EditProfileController) reloadedController)
                                    .setUserSession(userId)
            );

            Stage stage = (Stage) root.getScene().getWindow();

            stage.setTitle(
                    LanguageManager.getString("editProfile.window.title")
            );

            stage.setScene(scene);
            stage.show();

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            showError(
                    LanguageManager.getString("dashboard.error.editProfile")
            );
        }
    }

    // =========================================
    // SETTINGS
    // =========================================

    private void handleSettings() {

        String fxmlPath = "/fxml/user/Settings.fxml";

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(fxmlPath),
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
                    fxmlPath,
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

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            showError(
                    LanguageManager.getString("dashboard.error.settings")
            );
        }
    }

    // =========================================
    // LOGOUT
    // =========================================

    private void handleLogout() {

        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);

        confirmation.setTitle(
                LanguageManager.getString("dashboard.logout.title")
        );

        confirmation.setHeaderText(
                LanguageManager.getString("dashboard.logout.header")
        );

        confirmation.setContentText(
                LanguageManager.getString("dashboard.logout.message")
        );

        confirmation.initOwner(root.getScene().getWindow());

        confirmation.showAndWait().ifPresent(response -> {

            if (response == ButtonType.OK) {
                openLoginScreen();
            }
        });
    }

    private void openLoginScreen() {

        String fxmlPath = "/fxml/Login.fxml";

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(fxmlPath),
                            "Login.fxml not found."
                    )
            );

            loader.setResources(LanguageManager.getBundle());

            Parent loginPage = loader.load();

            Scene scene = new Scene(loginPage, 1100, 700);

            // Login does not need an existing user session.
            ScreenReloader.enable(scene, fxmlPath);

            Stage stage = (Stage) root.getScene().getWindow();

            stage.setTitle(
                    LanguageManager.getString("app.title")
            );

            stage.setScene(scene);
            stage.show();

            userId = 0;
            userRole = null;

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            showError(
                    LanguageManager.getString("dashboard.error.login")
            );
        }
    }

    // =========================================
    // HELPERS
    // =========================================

    private void showError(String message) {

        Alert alert = new Alert(Alert.AlertType.ERROR);

        alert.setTitle(
                LanguageManager.getString("app.title")
        );

        alert.setHeaderText(null);
        alert.setContentText(message);

        if (root.getScene() != null) {
            alert.initOwner(root.getScene().getWindow());
        }

        alert.showAndWait();
    }

    // =========================================
    // SIDEBAR NAVIGATION
    // =========================================

    @FXML
    private void handleOverview() {

        statusLabel.setText(
                LanguageManager.getString("dashboard.navigation.overview")
        );
    }

    @FXML
    private void handleMembership() {

        statusLabel.setText(
                LanguageManager.getString("dashboard.navigation.membership")
        );
    }

    @FXML
    private void handleAttendance() {

        statusLabel.setText(
                LanguageManager.getString("dashboard.navigation.attendance")
        );
    }

    @FXML
    private void handlePayments() {

        statusLabel.setText(
                LanguageManager.getString("dashboard.navigation.payments")
        );
    }
}