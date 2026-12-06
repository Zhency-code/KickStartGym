package kickstartgym.controllers;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import kickstartgym.database.DatabaseConnection;
import kickstartgym.services.EmailService;
import kickstartgym.utils.PasswordHasher;
import kickstartgym.utils.ThemeManager;
import kickstartgym.utils.ScreenReloader;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;

public class ForgotUsernameController {

    private static final String PURPOSE = "username_recovery";
    private static final int CODE_EXPIRY_MINUTES = 5;
    private static final int MAX_ATTEMPTS = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    @FXML private StackPane root;

    @FXML private TextField emailField;
    @FXML private TextField verificationCodeField;

    @FXML private VBox verificationPane;
    @FXML private VBox usernameResultPane;

    @FXML private Label usernameResultLabel;
    @FXML private Label statusLabel;

    @FXML private Button sendCodeButton;
    @FXML private Button verifyCodeButton;
    @FXML private Button resendCodeButton;

    private String currentEmail = "";

    @FXML
    public void initialize() {
        ThemeManager.applyTheme(root);

        verificationPane.setVisible(false);
        verificationPane.setManaged(false);

        usernameResultPane.setVisible(false);
        usernameResultPane.setManaged(false);

        verificationCodeField.setTextFormatter(
                new javafx.scene.control.TextFormatter<String>(change ->
                        change.getControlNewText().matches("\\d{0,6}")
                                ? change : null
                )
        );
    }

    @FXML
    private void handleSendCode() {
        String email = emailField.getText() == null
                ? ""
                : emailField.getText().trim().toLowerCase();

        if (email.isEmpty() || !EMAIL_PATTERN.matcher(email).matches()) {
            setStatus("Please enter a valid email address.");
            return;
        }

        try (Connection connection = DatabaseConnection.getConnection()) {

            String userQuery = """
                    SELECT user_id
                    FROM users
                    WHERE email = ?
                    AND email_verified = 1
                    AND account_status = 'active'
                    LIMIT 1
                    """;

            boolean accountExists;

            try (PreparedStatement statement =
                         connection.prepareStatement(userQuery)) {

                statement.setString(1, email);

                try (ResultSet result = statement.executeQuery()) {
                    accountExists = result.next();
                }
            }

            if (!accountExists) {
                setStatus("If an eligible account exists, a verification code will be sent.");
                return;
            }

            String cooldownQuery = """
                    SELECT sent_at
                    FROM email_verifications
                    WHERE email = ?
                    AND purpose = ?
                    ORDER BY verification_id DESC
                    LIMIT 1
                    """;

            try (PreparedStatement statement =
                         connection.prepareStatement(cooldownQuery)) {

                statement.setString(1, email);
                statement.setString(2, PURPOSE);

                try (ResultSet result = statement.executeQuery()) {

                    if (result.next()) {
                        String sentAt = result.getString("sent_at");

                        if (sentAt != null) {
                            Instant lastSent = Instant.parse(sentAt);

                            long secondsPassed = ChronoUnit.SECONDS.between(
                                    lastSent,
                                    Instant.now()
                            );

                            if (secondsPassed < RESEND_COOLDOWN_SECONDS) {
                                long remaining =
                                        RESEND_COOLDOWN_SECONDS - secondsPassed;

                                setStatus("Please wait " + remaining
                                        + " seconds before requesting another code.");
                                return;
                            }
                        }
                    }
                }
            }

            String code = String.format(
                    "%06d",
                    RANDOM.nextInt(1_000_000)
            );

            String codeHash = PasswordHasher.hash(code);

            String expiresAt = Instant.now()
                    .plus(CODE_EXPIRY_MINUTES, ChronoUnit.MINUTES)
                    .toString();

            connection.setAutoCommit(false);

            try {
                String invalidateQuery = """
                        UPDATE email_verifications
                        SET consumed_at = ?
                        WHERE email = ?
                        AND purpose = ?
                        AND consumed_at IS NULL
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(invalidateQuery)) {

                    statement.setString(1, Instant.now().toString());
                    statement.setString(2, email);
                    statement.setString(3, PURPOSE);
                    statement.executeUpdate();
                }

                String insertQuery = """
                        INSERT INTO email_verifications
                        (email, code_hash, expires_at, purpose,
                         attempts, sent_at, consumed_at)
                        VALUES (?, ?, ?, ?, 0, ?, NULL)
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(insertQuery)) {

                    statement.setString(1, email);
                    statement.setString(2, codeHash);
                    statement.setString(3, expiresAt);
                    statement.setString(4, PURPOSE);
                    statement.setString(5, Instant.now().toString());

                    statement.executeUpdate();
                }

                connection.commit();

            } catch (SQLException e) {
                connection.rollback();
                throw e;

            } finally {
                connection.setAutoCommit(true);
            }

            try {
                EmailService.sendVerificationCode(email, code, PURPOSE);

                currentEmail = email;

                verificationPane.setVisible(true);
                verificationPane.setManaged(true);

                usernameResultPane.setVisible(false);
                usernameResultPane.setManaged(false);

                verificationCodeField.clear();
                emailField.setDisable(true);

                setStatus("A verification code has been sent to your email.");

            } catch (Exception emailError) {

                invalidateCode(email);

                setStatus("Unable to send the verification email. Please try again later.");

                emailError.printStackTrace();
            }

        } catch (SQLException | GeneralSecurityException |
                 RuntimeException e) {

            e.printStackTrace();
            setStatus("Something went wrong while requesting your code.");
        }
    }

    @FXML
    private void handleVerifyCode() {

        String code = verificationCodeField.getText() == null
                ? ""
                : verificationCodeField.getText().trim();

        if (currentEmail.isEmpty()) {
            setStatus("Please request a verification code first.");
            return;
        }

        if (!code.matches("\\d{6}")) {
            setStatus("Please enter the six-digit verification code.");
            return;
        }

        String username = null;

        try (Connection connection = DatabaseConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {

                String verificationQuery = """
                        SELECT verification_id, code_hash, expires_at,
                               attempts
                        FROM email_verifications
                        WHERE email = ?
                        AND purpose = ?
                        AND consumed_at IS NULL
                        ORDER BY verification_id DESC
                        LIMIT 1
                        """;

                long verificationId;
                String storedHash;
                String expiresAt;
                int attempts;

                try (PreparedStatement statement =
                             connection.prepareStatement(verificationQuery)) {

                    statement.setString(1, currentEmail);
                    statement.setString(2, PURPOSE);

                    try (ResultSet result = statement.executeQuery()) {

                        if (!result.next()) {
                            connection.rollback();
                            setStatus("No active verification code found. Request a new one.");
                            return;
                        }

                        verificationId =
                                result.getLong("verification_id");

                        storedHash =
                                result.getString("code_hash");

                        expiresAt =
                                result.getString("expires_at");

                        attempts =
                                result.getInt("attempts");
                    }
                }

                if (attempts >= MAX_ATTEMPTS) {
                    connection.rollback();
                    invalidateCode(currentEmail);

                    setStatus("Too many incorrect attempts. Request a new code.");
                    return;
                }

                if (Instant.now().isAfter(Instant.parse(expiresAt))) {
                    connection.rollback();
                    invalidateCode(currentEmail);

                    setStatus("Your verification code has expired. Request a new one.");
                    return;
                }

                boolean validCode =
                        PasswordHasher.verify(code, storedHash);

                if (!validCode) {

                    String updateAttempts = """
                            UPDATE email_verifications
                            SET attempts = attempts + 1
                            WHERE verification_id = ?
                            """;

                    try (PreparedStatement statement =
                                 connection.prepareStatement(updateAttempts)) {

                        statement.setLong(1, verificationId);
                        statement.executeUpdate();
                    }

                    connection.commit();

                    setStatus("Incorrect verification code. Please try again.");
                    return;
                }

                String usernameQuery = """
                        SELECT username
                        FROM users
                        WHERE email = ?
                        AND email_verified = 1
                        AND account_status = 'active'
                        LIMIT 1
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(usernameQuery)) {

                    statement.setString(1, currentEmail);

                    try (ResultSet result = statement.executeQuery()) {

                        if (result.next()) {
                            username = result.getString("username");
                        }
                    }
                }

                if (username == null || username.isBlank()) {
                    connection.rollback();

                    setStatus("No username is associated with this account.");
                    return;
                }

                String consumeCode = """
                        UPDATE email_verifications
                        SET consumed_at = ?
                        WHERE verification_id = ?
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(consumeCode)) {

                    statement.setString(1, Instant.now().toString());
                    statement.setLong(2, verificationId);

                    statement.executeUpdate();
                }

                connection.commit();

            } catch (SQLException | GeneralSecurityException |
                     RuntimeException e) {

                connection.rollback();
                throw e;

            } finally {
                connection.setAutoCommit(true);
            }

            usernameResultLabel.setText(username);

            verificationPane.setVisible(false);
            verificationPane.setManaged(false);

            usernameResultPane.setVisible(true);
            usernameResultPane.setManaged(true);

            setStatus("Your username has been successfully recovered.");

        } catch (SQLException | GeneralSecurityException |
                 RuntimeException e) {

            e.printStackTrace();
            setStatus("Unable to verify your code. Please try again.");
        }
    }

    @FXML
    private void handleResendCode() {
        if (currentEmail.isEmpty()) {
            setStatus("Please enter your email address first.");
            return;
        }

        emailField.setDisable(false);
        handleSendCode();
    }

    private void invalidateCode(String email) {

        String query = """
                UPDATE email_verifications
                SET consumed_at = ?
                WHERE email = ?
                AND purpose = ?
                AND consumed_at IS NULL
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(query)) {

            statement.setString(1, Instant.now().toString());
            statement.setString(2, email);
            statement.setString(3, PURPOSE);

            statement.executeUpdate();

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void handleBackToLogin() {
        loadScreen("/fxml/Login.fxml");
    }

    private void loadScreen(String fxmlPath) {

        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource(fxmlPath)
            );

            Parent page = loader.load();

            Scene scene = new Scene(page, 1100, 700);

            ScreenReloader.enable(scene, fxmlPath);

            Stage stage = (Stage) root.getScene().getWindow();

            stage.setScene(scene);
            stage.setTitle("KickStartGym");

        } catch (Exception e) {
            e.printStackTrace();
            setStatus("Unable to open the requested screen.");
        }
    }

    private void setStatus(String message) {
        if (statusLabel != null) {
            statusLabel.setText(message);
        }
    }
}