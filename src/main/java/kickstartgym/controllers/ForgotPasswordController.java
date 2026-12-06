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

import kickstartgym.database.DatabaseConnection;
import kickstartgym.services.EmailService;
import kickstartgym.utils.PasswordHasher;
import kickstartgym.utils.ScreenReloader;
import kickstartgym.utils.ThemeManager;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;

public class ForgotPasswordController {

    @FXML
    private StackPane root;

    @FXML
    private TextField emailField;

    @FXML
    private TextField verificationCodeField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private TextField visiblePasswordField;

    @FXML
    private PasswordField confirmPasswordField;

    @FXML
    private TextField visibleConfirmPasswordField;

    @FXML
    private CheckBox showPasswordCheckBox;

    @FXML
    private Label statusLabel;

    private static final String PURPOSE = "password_reset";

    private static final int CODE_EXPIRY_MINUTES = 5;
    private static final int MAX_CODE_ATTEMPTS = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
            );

    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile(
                    "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)"
                            + "(?=.*[^A-Za-z0-9\\s])\\S{8,128}$"
            );

    private boolean codeVerified = false;

    @FXML
    public void initialize() {

        ThemeManager.applyTheme(root);

        visiblePasswordField.textProperty()
                .bindBidirectional(passwordField.textProperty());

        visibleConfirmPasswordField.textProperty()
                .bindBidirectional(confirmPasswordField.textProperty());
    }

    @FXML
    private void handleShowPassword() {

        boolean show = showPasswordCheckBox.isSelected();

        passwordField.setVisible(!show);
        passwordField.setManaged(!show);

        visiblePasswordField.setVisible(show);
        visiblePasswordField.setManaged(show);

        confirmPasswordField.setVisible(!show);
        confirmPasswordField.setManaged(!show);

        visibleConfirmPasswordField.setVisible(show);
        visibleConfirmPasswordField.setManaged(show);
    }

    // =====================================================
    // SEND VERIFICATION CODE
    // =====================================================

    @FXML
    private void handleSendCode() {

        String email = emailField.getText().trim().toLowerCase();

        if (email.isEmpty()) {
            showStatus("Please enter your email address.", true);
            return;
        }

        if (!EMAIL_PATTERN.matcher(email).matches()
                || email.length() > 254) {

            showStatus("Please enter a valid email address.", true);
            return;
        }

        String code = String.format(
                "%06d",
                RANDOM.nextInt(1_000_000)
        );

        Instant now = Instant.now();

        try (Connection connection =
                     DatabaseConnection.getConnection()) {

            // Check that the account exists and has a verified email.
            String accountSql = """
                    SELECT user_id
                    FROM users
                    WHERE email = ? COLLATE NOCASE
                      AND email_verified = 1
                    LIMIT 1
                    """;

            try (PreparedStatement statement =
                         connection.prepareStatement(accountSql)) {

                statement.setString(1, email);

                try (ResultSet result = statement.executeQuery()) {

                    if (!result.next()) {
                        showStatus(
                                "If a verified account exists for this email, "
                                        + "a verification code can be sent.",
                                false
                        );
                        return;
                    }
                }
            }

            // Prevent repeated requests within 60 seconds.
            String cooldownSql = """
                    SELECT sent_at
                    FROM email_verifications
                    WHERE email = ? COLLATE NOCASE
                        AND purpose = ?
                    ORDER BY verification_id DESC
                    LIMIT 1
                    """;

            try (PreparedStatement statement =
                         connection.prepareStatement(cooldownSql)) {

                statement.setString(1, email);
                statement.setString(2, PURPOSE);

                try (ResultSet result = statement.executeQuery()) {

                    if (result.next()) {

                        String sentAt = result.getString("sent_at");

                        if (sentAt != null && !sentAt.isBlank()) {

                            Instant previousSend =
                                    Instant.parse(sentAt);

                            long elapsed = Duration.between(
                                    previousSend,
                                    now
                            ).getSeconds();

                            if (elapsed < RESEND_COOLDOWN_SECONDS) {

                                long remaining =
                                        RESEND_COOLDOWN_SECONDS - elapsed;

                                showStatus(
                                        "Please wait " + remaining
                                                + " second(s) before requesting "
                                                + "another code.",
                                        true
                                );

                                return;
                            }
                        }
                    }
                }
            }

            // Hash the verification code before storing it.
            String codeHash = PasswordHasher.hash(code);

            String expireAt = now
                    .plus(Duration.ofMinutes(CODE_EXPIRY_MINUTES))
                    .toString();

            connection.setAutoCommit(false);

            try {

                // Invalidate older unused reset codes.
                String invalidateSql = """
                        UPDATE email_verifications
                        SET consumed_at = ?
                        WHERE email = ? COLLATE NOCASE
                          AND purpose = ?
                          AND consumed_at IS NULL
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(invalidateSql)) {

                    statement.setString(1, now.toString());
                    statement.setString(2, email);
                    statement.setString(3, PURPOSE);

                    statement.executeUpdate();
                }

                // Save the new verification code.
                String insertSql = """
                        INSERT INTO email_verifications (
                            email,
                            code_hash,
                            expires_at,
                            purpose,
                            attempts,
                            sent_at
                        )
                        VALUES (?, ?, ?, ?, 0, ?)
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(insertSql)) {

                    statement.setString(1, email);
                    statement.setString(2, codeHash);
                    statement.setString(3, expireAt);
                    statement.setString(4, PURPOSE);
                    statement.setString(5, now.toString());

                    statement.executeUpdate();
                }

                connection.commit();

            } catch (SQLException e) {

                connection.rollback();
                throw e;

            } finally {

                connection.setAutoCommit(true);
            }

            // Send the email after saving the verification record.
            try {

                EmailService.sendVerificationCode(
                        email,
                        code,
                        PURPOSE
                );

                codeVerified = false;

                verificationCodeField.clear();
                passwordField.clear();
                confirmPasswordField.clear();

                showStatus(
                        "Verification code sent. Check your email. "
                                + "The code expires in 5 minutes.",
                        false
                );

            } catch (Exception emailError) {

                emailError.printStackTrace();

                // Invalidate the code if email delivery fails.
                invalidateLatestCode(email);

                showStatus(
                        "Unable to send the verification email. "
                                + "Please try again later.",
                        true
                );
            }

        } catch (SQLException | GeneralSecurityException e) {

            e.printStackTrace();

            showStatus(
                    "Unable to process your request. Please try again.",
                    true
            );
        }
    }

    // =====================================================
    // VERIFY CODE
    // =====================================================

    @FXML
    private void handleVerifyCode() {

        String email = emailField.getText().trim().toLowerCase();
        String code = verificationCodeField.getText().trim();

        if (email.isEmpty() || code.isEmpty()) {

            showStatus(
                    "Please enter your email address and verification code.",
                    true
            );

            return;
        }

        if (!code.matches("^\\d{6}$")) {

            showStatus(
                    "The verification code must contain 6 digits.",
                    true
            );

            return;
        }

        String sql = """
                SELECT verification_id, code_hash, expires_at,
                       verified_at, attempts
                FROM email_verifications
                WHERE email = ? COLLATE NOCASE
                  AND purpose = ?
                  AND consumed_at IS NULL
                ORDER BY verification_id DESC
                LIMIT 1
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, email);
            statement.setString(2, PURPOSE);

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {

                    showStatus(
                            "No active verification code found. "
                                    + "Please request a new code.",
                            true
                    );

                    return;
                }

                int verificationId =
                        result.getInt("verification_id");

                String codeHash =
                        result.getString("code_hash");

                String expiresAt =
                        result.getString("expires_at");

                String verifiedAt =
                        result.getString("verified_at");

                int attempts =
                        result.getInt("attempts");

                if (verifiedAt != null && !verifiedAt.isBlank()) {

                    codeVerified = true;

                    showStatus(
                            "Email verification successful. "
                                    + "You can now reset your password.",
                            false
                    );

                    return;
                }

                if (attempts >= MAX_CODE_ATTEMPTS) {

                    invalidateCode(connection, verificationId);

                    showStatus(
                            "Too many incorrect code attempts. "
                                    + "Please request a new code.",
                            true
                    );

                    return;
                }

                if (Instant.now().isAfter(Instant.parse(expiresAt))) {

                    invalidateCode(connection, verificationId);

                    showStatus(
                            "Your verification code has expired. "
                                    + "Please request a new one.",
                            true
                    );

                    return;
                }

                boolean correct = PasswordHasher.verify(
                        code,
                        codeHash
                );

                if (!correct) {

                    attempts++;

                    String updateSql = """
                            UPDATE email_verifications
                            SET attempts = ?,
                                consumed_at = CASE
                                    WHEN ? >= ? THEN ?
                                    ELSE consumed_at
                                END
                            WHERE verification_id = ?
                            """;

                    try (PreparedStatement update =
                                 connection.prepareStatement(updateSql)) {

                        update.setInt(1, attempts);
                        update.setInt(2, attempts);
                        update.setInt(3, MAX_CODE_ATTEMPTS);
                        update.setString(4, Instant.now().toString());
                        update.setInt(5, verificationId);

                        update.executeUpdate();
                    }

                    int remaining = MAX_CODE_ATTEMPTS - attempts;

                    showStatus(
                            remaining > 0
                                    ? "Incorrect verification code. "
                                    + remaining + " attempt(s) remaining."
                                    : "Too many incorrect attempts. "
                                    + "Please request a new code.",
                            true
                    );

                    return;
                }

                // Mark the verification code as verified.
                String verifySql = """
                        UPDATE email_verifications
                        SET verified_at = ?
                        WHERE verification_id = ?
                          AND consumed_at IS NULL
                        """;

                try (PreparedStatement update =
                             connection.prepareStatement(verifySql)) {

                    update.setString(1, Instant.now().toString());
                    update.setInt(2, verificationId);

                    update.executeUpdate();
                }

                codeVerified = true;

                showStatus(
                        "Email verification successful. "
                                + "You can now reset your password.",
                        false
                );
            }

        } catch (SQLException | GeneralSecurityException e) {

            e.printStackTrace();

            showStatus(
                    "Unable to verify the code. Please try again.",
                    true
            );
        }
    }

    // =====================================================
    // RESET PASSWORD
    // =====================================================

    @FXML
    private void handleResetPassword() {

        String email = emailField.getText().trim().toLowerCase();

        String newPassword = passwordField.getText();
        String confirmPassword = confirmPasswordField.getText();

        if (email.isEmpty()) {

            showStatus("Please enter your email address.", true);
            return;
        }

        if (!codeVerified) {

            showStatus(
                    "Please verify your email code before resetting your password.",
                    true
            );

            return;
        }

        if (newPassword.isEmpty() || confirmPassword.isEmpty()) {

            showStatus(
                    "Please enter and confirm your new password.",
                    true
            );

            return;
        }

        if (!PASSWORD_PATTERN.matcher(newPassword).matches()) {

            showStatus(
                    "Password must contain 8-128 characters, "
                            + "an uppercase letter, a lowercase letter, "
                            + "a number, and a special character. "
                            + "Spaces are not allowed.",
                    true
            );

            return;
        }

        if (!newPassword.equals(confirmPassword)) {

            showStatus(
                    "Your passwords do not match.",
                    true
            );

            return;
        }

        try {

            String newHash = PasswordHasher.hash(newPassword);

            try (Connection connection =
                         DatabaseConnection.getConnection()) {

                connection.setAutoCommit(false);

                try {

                    String verificationSql = """
                            SELECT verification_id
                            FROM email_verifications
                            WHERE email = ? COLLATE NOCASE
                              AND purpose = ?
                              AND verified_at IS NOT NULL
                              AND consumed_at IS NULL
                              AND expires_at > ?
                            ORDER BY verification_id DESC
                            LIMIT 1
                            """;

                    int verificationId;

                    try (PreparedStatement statement =
                                 connection.prepareStatement(verificationSql)) {

                        statement.setString(1, email);
                        statement.setString(2, PURPOSE);
                        statement.setString(3, Instant.now().toString());

                        try (ResultSet result = statement.executeQuery()) {

                            if (!result.next()) {

                                connection.rollback();

                                codeVerified = false;

                                showStatus(
                                        "Your verification has expired. "
                                                + "Please request a new code.",
                                        true
                                );

                                return;
                            }

                            verificationId =
                                    result.getInt("verification_id");
                        }
                    }

                    // Update the account password.
                    String updatePasswordSql = """
                            UPDATE users
                            SET password_hash = ?,
                                failed_attempts = 0,
                                locked_until = NULL
                            WHERE email = ? COLLATE NOCASE
                              AND email_verified = 1
                            """;

                    try (PreparedStatement statement =
                                 connection.prepareStatement(updatePasswordSql)) {

                        statement.setString(1, newHash);
                        statement.setString(2, email);

                        int updated = statement.executeUpdate();

                        if (updated != 1) {

                            connection.rollback();

                            showStatus(
                                    "Unable to update the account password.",
                                    true
                            );

                            return;
                        }
                    }

                    // Consume the verification code.
                    String consumeSql = """
                            UPDATE email_verifications
                            SET consumed_at = ?
                            WHERE verification_id = ?
                              AND consumed_at IS NULL
                            """;

                    try (PreparedStatement statement =
                                 connection.prepareStatement(consumeSql)) {

                        statement.setString(1, Instant.now().toString());
                        statement.setInt(2, verificationId);

                        statement.executeUpdate();
                    }

                    connection.commit();

                    codeVerified = false;

                    showStatus(
                            "Your password has been reset successfully. "
                                    + "You can now sign in with your new password.",
                            false
                    );

                    emailField.setDisable(true);
                    verificationCodeField.setDisable(true);
                    passwordField.clear();
                    confirmPasswordField.clear();

                } catch (Exception e) {

                    connection.rollback();
                    throw e;

                } finally {

                    connection.setAutoCommit(true);
                }
            }

        } catch (SQLException | GeneralSecurityException e) {

            e.printStackTrace();

            showStatus(
                    "Unable to reset your password. Please try again.",
                    true
            );

        } catch (Exception e) {

            e.printStackTrace();

            showStatus(
                    "An unexpected error occurred while resetting your password.",
                    true
            );
        }
    }

    // =====================================================
    // DATABASE HELPERS
    // =====================================================

    private void invalidateLatestCode(String email)
            throws SQLException {

        String sql = """
                UPDATE email_verifications
                SET consumed_at = ?
                WHERE verification_id = (
                    SELECT verification_id
                    FROM email_verifications
                    WHERE email = ? COLLATE NOCASE
                      AND purpose = ?
                      AND consumed_at IS NULL
                    ORDER BY verification_id DESC
                    LIMIT 1
                )
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, Instant.now().toString());
            statement.setString(2, email);
            statement.setString(3, PURPOSE);

            statement.executeUpdate();
        }
    }

    private void invalidateCode(
            Connection connection,
            int verificationId
    ) throws SQLException {

        String sql = """
                UPDATE email_verifications
                SET consumed_at = ?
                WHERE verification_id = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, Instant.now().toString());
            statement.setInt(2, verificationId);

            statement.executeUpdate();
        }
    }

    // =====================================================
    // NAVIGATION
    // =====================================================

    @FXML
    private void handleBackToLogin() {

        loadScreen("/fxml/Login.fxml");
    }

    private void showStatus(String message, boolean error) {

        statusLabel.setText(message);

        statusLabel.setStyle(
                error
                        ? "-fx-text-fill: #ff6b6b;"
                        : "-fx-text-fill: #55c98a;"
        );
    }

    private void loadScreen(String fxmlPath) {

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(fxmlPath),
                            "FXML file not found: " + fxmlPath
                    )
            );

            Parent page = loader.load();

            Scene scene = new Scene(page, 1100, 700);

            ScreenReloader.enable(scene, fxmlPath);

            Stage stage = (Stage) root.getScene().getWindow();

            stage.setTitle("KickStartGym");
            stage.setScene(scene);
            stage.show();

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            showStatus(
                    "Unable to open the requested screen.",
                    true
            );
        }
    }
}