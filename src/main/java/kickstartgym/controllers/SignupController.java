package kickstartgym.controllers;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import kickstartgym.database.DatabaseConnection;
import kickstartgym.services.EmailService;
import kickstartgym.utils.PasswordHasher;
import kickstartgym.utils.ThemeManager;
import kickstartgym.utils.ScreenReloader;
import kickstartgym.utils.TermsDialog;
import kickstartgym.utils.LanguageManager;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.Duration;
import java.util.Objects;
import java.util.regex.Pattern;

public class SignupController {

    @FXML private StackPane root;

    @FXML private ScrollPane signupScroll;
    @FXML private VBox verificationPane;

    @FXML private Label verificationEmailLabel;
    @FXML private TextField verificationCodeField;
    @FXML private Label verificationStatusLabel;

    @FXML private TextField firstNameField;
    @FXML private TextField middleInitialField;
    @FXML private TextField lastNameField;

    @FXML private DatePicker birthdayPicker;
    @FXML private ComboBox<String> genderComboBox;

    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField addressField;
    @FXML private TextField usernameField;

    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;

    @FXML private TextField visiblePasswordField;
    @FXML private TextField visibleConfirmPasswordField;

    @FXML private CheckBox showPasswordCheckBox;

    @FXML private Label statusLabel;

    private static final String PURPOSE = "registration";

    private static final int CODE_EXPIRY_MINUTES = 5;
    private static final int MAX_CODE_ATTEMPTS = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private static final SecureRandom RANDOM = new SecureRandom();

    private String pendingEmail = "";

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
            );

    private static final Pattern NAME_PATTERN =
            Pattern.compile("^[\\p{L}][\\p{L} '-]*$");

    private static final Pattern MIDDLE_NAME_PATTERN =
            Pattern.compile("^[\\p{L}][\\p{L} .'-]*$");

    private static final Pattern USERNAME_PATTERN =
            Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._]{2,19}$");

    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile(
                    "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)"
                            + "(?=.*[^A-Za-z0-9\\s])\\S{8,128}$"
            );

    @FXML
    public void initialize() {

        ThemeManager.applyTheme(root);

        configureInputRestrictions();

        genderComboBox.setItems(
                FXCollections.observableArrayList(
                        "Male",
                        "Female",
                        "Non-binary",
                        "Prefer not to say"
                )
        );

        visiblePasswordField.textProperty().bindBidirectional(
                passwordField.textProperty()
        );

        visibleConfirmPasswordField.textProperty().bindBidirectional(
                confirmPasswordField.textProperty()
        );

        birthdayPicker.setValue(null);

        birthdayPicker.setDayCellFactory(picker ->
                new DateCell() {

                    @Override
                    public void updateItem(LocalDate date, boolean empty) {

                        super.updateItem(date, empty);

                        setDisable(
                                empty || date.isAfter(LocalDate.now())
                        );
                    }
                }
        );
    }

    // ==========================================
    // INPUT RESTRICTIONS
    // ==========================================

    private void configureInputRestrictions() {

        firstNameField.setTextFormatter(
                createFormatter(50, "[\\p{L} '-]*")
        );

        // Accepts D, D., David, De la Cruz, and similar names.
        middleInitialField.setTextFormatter(
                createFormatter(50, "[\\p{L} .'-]*")
        );

        lastNameField.setTextFormatter(
                createFormatter(50, "[\\p{L} '-]*")
        );

        usernameField.setTextFormatter(
                createFormatter(20, "[A-Za-z0-9._]*")
        );

        // Email is checked using EMAIL_PATTERN during submission.
        // This filter prevents whitespace without restricting common symbols.
        emailField.setTextFormatter(
                createFormatter(254, "[^\\s]*")
        );

        phoneField.setTextFormatter(
                createFormatter(16, "\\+?[0-9]*")
        );

        addressField.setTextFormatter(
                createFormatter(150, "[\\p{L}0-9 ,.'#()/-]*")
        );

        passwordField.setTextFormatter(
                createFormatter(128, "[\\s\\S]*")
        );

        confirmPasswordField.setTextFormatter(
                createFormatter(128, "[\\s\\S]*")
        );

        visiblePasswordField.setTextFormatter(
                createFormatter(128, "[\\s\\S]*")
        );

        visibleConfirmPasswordField.setTextFormatter(
                createFormatter(128, "[\\s\\S]*")
        );

        verificationCodeField.setTextFormatter(
                createFormatter(6, "[0-9]*")
        );
    }

    private TextFormatter<String> createFormatter(
            int maxLength,
            String allowedCharacters
    ) {

        return new TextFormatter<>(change -> {

            String newText = change.getControlNewText();

            if (newText.length() > maxLength
                    || !newText.matches(allowedCharacters)) {

                return null;
            }

            return change;
        });
    }

    // ==========================================
    // SHOW / HIDE PASSWORD
    // ==========================================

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

    // ==========================================
    // SIGNUP
    // ==========================================

    @FXML
    private void handleSignUp() {

        if (!validateRegistration()) {
            return;
        }

        boolean agreed = TermsDialog.show();

        if (!agreed) {

            showError(
                    "You must agree to the Terms and Conditions to continue."
            );

            return;
        }

        registerAccount();
    }

    // ==========================================
    // REGISTRATION VALIDATION
    // ==========================================

    private boolean validateRegistration() {

        String firstName = firstNameField.getText().trim();
        String middleInitial = middleInitialField.getText().trim();
        String lastName = lastNameField.getText().trim();

        LocalDate birthday = birthdayPicker.getValue();

        String gender = genderComboBox.getValue();

        String email = emailField.getText().trim();
        String phone = phoneField.getText().trim();
        String address = addressField.getText().trim();
        String username = usernameField.getText().trim();

        String password = passwordField.getText();
        String confirmPassword = confirmPasswordField.getText();

        if (firstName.isEmpty()
                || lastName.isEmpty()
                || birthday == null
                || gender == null
                || email.isEmpty()
                || phone.isEmpty()
                || address.isEmpty()
                || username.isEmpty()
                || password.isEmpty()
                || confirmPassword.isEmpty()) {

            showError("Please complete all required fields.");
            return false;
        }

        // FIRST NAME

        if (firstName.length() > 50
                || !NAME_PATTERN.matcher(firstName).matches()) {

            showError("Please enter a valid first name.");
            return false;
        }

        // MIDDLE NAME OR INITIAL

        if (!middleInitial.isEmpty()
                && (middleInitial.length() > 50
                || !MIDDLE_NAME_PATTERN.matcher(middleInitial).matches())) {

            showError(
                    "Please enter a valid middle name or initial (for example, D. or David)."
            );

            return false;
        }

        // LAST NAME

        if (lastName.length() > 50
                || !NAME_PATTERN.matcher(lastName).matches()) {

            showError("Please enter a valid last name.");
            return false;
        }

        // BIRTHDAY

        if (!birthday.isBefore(LocalDate.now())) {

            showError("Please enter a valid birthday.");
            return false;
        }

        if (Period.between(
                birthday,
                LocalDate.now()
        ).getYears() < 13) {

            showError("You must be at least 13 years old to register.");
            return false;
        }

        // GENDER

        if (!genderComboBox.getItems().contains(gender)) {

            showError("Please select a valid gender.");
            return false;
        }

        // EMAIL

        if (!EMAIL_PATTERN.matcher(email).matches()
                || email.length() > 254) {

            showError("Please enter a valid email address.");
            return false;
        }

        // PHONE

        String normalizedPhone =
                phone.replaceAll("[\\s()-]", "");

        if (!normalizedPhone.matches("^\\+?[0-9]{10,15}$")) {

            showError("Please enter a valid phone number.");
            return false;
        }

        // ADDRESS

        long letterCount = address.chars()
                .filter(Character::isLetter)
                .count();

        if (address.length() < 5
                || address.length() > 150
                || letterCount < 3) {

            showError("Please enter a complete and valid address.");
            return false;
        }

        // USERNAME

        if (!USERNAME_PATTERN.matcher(username).matches()) {

            showError(
                    "Username must be 3-20 characters and may contain "
                            + "letters, numbers, periods, and underscores."
            );

            return false;
        }

        // PASSWORD

        if (!PASSWORD_PATTERN.matcher(password).matches()) {

            showError(
                    "Password must have 8-128 characters, an uppercase "
                            + "letter, a lowercase letter, a number, "
                            + "and a special character. No spaces allowed."
            );

            return false;
        }

        // CONFIRM PASSWORD

        if (!password.equals(confirmPassword)) {

            showError("Passwords do not match.");
            return false;
        }

        return true;
    }

    // ==========================================
    // SAVE REGISTRATION
    // ==========================================

    private void registerAccount() {

        String firstName = firstNameField.getText().trim();
        String middleInitial = middleInitialField.getText().trim();
        String lastName = lastNameField.getText().trim();

        String birthday = birthdayPicker.getValue().toString();
        String gender = genderComboBox.getValue();

        String email = emailField.getText()
                .trim()
                .toLowerCase();

        String phone = phoneField.getText()
                .trim()
                .replaceAll("[\\s()-]", "");

        String address = addressField.getText().trim();

        String username = usernameField.getText().trim();

        String password = passwordField.getText();

        String sql = """
                INSERT INTO users (
                    first_name,
                    middle_initial,
                    last_name,
                    birthday,
                    gender,
                    email,
                    address,
                    phone,
                    username,
                    password_hash,
                    email_verified
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                """;

        try {

            String hashedPassword = PasswordHasher.hash(password);

            try (Connection connection =
                         DatabaseConnection.getConnection()) {

                // CHECK DUPLICATE INFORMATION

                String checkSql = """
                        SELECT
                            CASE
                                WHEN email = ? COLLATE NOCASE
                                    THEN 'email'
                                WHEN username = ? COLLATE NOCASE
                                    THEN 'username'
                                WHEN phone = ?
                                    THEN 'phone'
                            END AS duplicate_field
                        FROM users
                        WHERE email = ? COLLATE NOCASE
                           OR username = ? COLLATE NOCASE
                           OR phone = ?
                        LIMIT 1
                        """;

                try (PreparedStatement check =
                             connection.prepareStatement(checkSql)) {

                    check.setString(1, email);
                    check.setString(2, username);
                    check.setString(3, phone);

                    check.setString(4, email);
                    check.setString(5, username);
                    check.setString(6, phone);

                    try (ResultSet result = check.executeQuery()) {

                        if (result.next()) {

                            String duplicate =
                                    result.getString("duplicate_field");

                            switch (duplicate) {

                                case "email" ->
                                        showError(
                                                "This email address is already registered."
                                        );

                                case "username" ->
                                        showError(
                                                "This username is already taken."
                                        );

                                case "phone" ->
                                        showError(
                                                "This phone number is already registered."
                                        );

                                default ->
                                        showError(
                                                "Some account information is already registered."
                                        );
                            }

                            return;
                        }
                    }
                }

                // INSERT ACCOUNT

                try (PreparedStatement statement =
                             connection.prepareStatement(sql)) {

                    statement.setString(1, firstName);

                    if (middleInitial.isEmpty()) {

                        statement.setNull(2, Types.VARCHAR);

                    } else {

                        statement.setString(2, middleInitial);
                    }

                    statement.setString(3, lastName);
                    statement.setString(4, birthday);
                    statement.setString(5, gender);
                    statement.setString(6, email);
                    statement.setString(7, address);
                    statement.setString(8, phone);
                    statement.setString(9, username);
                    statement.setString(10, hashedPassword);

                    statement.executeUpdate();
                }
            }

            // SWITCH TO VERIFICATION FORM

            pendingEmail = email;

            verificationEmailLabel.setText(email);

            signupScroll.setVisible(false);
            signupScroll.setManaged(false);

            verificationPane.setVisible(true);
            verificationPane.setManaged(true);

            verificationCodeField.clear();

            try {

                sendVerificationCode(email);

                showVerificationStatus(
                        "Verification code sent. Check your inbox."
                );

            } catch (Exception e) {

                e.printStackTrace();

                showVerificationError(
                        "Your account was saved, but the email could not "
                                + "be sent. Please try resending the code."
                );
            }

        } catch (SQLException e) {

            e.printStackTrace();

            showError(
                    "Unable to save your account. Please try again."
            );

        } catch (GeneralSecurityException e) {

            e.printStackTrace();

            showError(
                    "Unable to secure your password. Please try again."
            );
        }
    }

    // ==========================================
    // GENERATE AND SEND VERIFICATION CODE
    // ==========================================

    private void sendVerificationCode(String email)
            throws Exception {

        LocalDateTime now = LocalDateTime.now();

        try (Connection connection =
                     DatabaseConnection.getConnection()) {

            // CHECK RESEND COOLDOWN

            String cooldownSql = """
                    SELECT sent_at
                    FROM email_verifications
                    WHERE email = ?
                      AND purpose = ?
                      AND sent_at IS NOT NULL
                    ORDER BY verification_id DESC
                    LIMIT 1
                    """;

            try (PreparedStatement statement =
                         connection.prepareStatement(cooldownSql)) {

                statement.setString(1, email);
                statement.setString(2, PURPOSE);

                try (ResultSet result = statement.executeQuery()) {

                    if (result.next()) {

                        String sentAtText =
                                result.getString("sent_at");

                        if (sentAtText != null) {

                            LocalDateTime sentAt =
                                    LocalDateTime.parse(sentAtText);

                            LocalDateTime nextAllowed =
                                    sentAt.plusSeconds(
                                            RESEND_COOLDOWN_SECONDS
                                    );

                            if (now.isBefore(nextAllowed)) {

                                long remaining = Duration.between(
                                        now,
                                        nextAllowed
                                ).toSeconds();

                                throw new IllegalStateException(
                                        "Please wait "
                                                + remaining
                                                + " seconds before requesting another code."
                                );
                            }
                        }
                    }
                }
            }

            // GENERATE SIX-DIGIT CODE

            String code = String.format(
                    "%06d",
                    RANDOM.nextInt(1_000_000)
            );

            // HASH CODE

            String codeHash = PasswordHasher.hash(code);

            // INVALIDATE PREVIOUS UNUSED CODES

            String invalidateSql = """
                    UPDATE email_verifications
                    SET consumed_at = ?
                    WHERE email = ?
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

            // SAVE NEW VERIFICATION CODE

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

                statement.setString(
                        3,
                        now.plusMinutes(CODE_EXPIRY_MINUTES).toString()
                );

                statement.setString(4, PURPOSE);
                statement.setString(5, now.toString());

                statement.executeUpdate();
            }

            // SEND EMAIL

            try {

                EmailService.sendVerificationCode(
                        email,
                        code,
                        PURPOSE
                );

            } catch (Exception e) {

                // INVALIDATE CODE IF EMAIL SENDING FAILS

                String invalidateFailedCode = """
                        UPDATE email_verifications
                        SET consumed_at = ?
                        WHERE email = ?
                          AND purpose = ?
                          AND consumed_at IS NULL
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(
                                     invalidateFailedCode
                             )) {

                    statement.setString(
                            1,
                            LocalDateTime.now().toString()
                    );

                    statement.setString(2, email);
                    statement.setString(3, PURPOSE);

                    statement.executeUpdate();
                }

                throw e;
            }
        }
    }

    // ==========================================
    // VERIFY EMAIL
    // ==========================================

    @FXML
    private void handleVerifyEmail() {

        String code = verificationCodeField.getText().trim();

        if (!code.matches("^[0-9]{6}$")) {

            showVerificationError(
                    "Please enter a valid six-digit verification code."
            );

            return;
        }

        String selectSql = """
                SELECT
                    verification_id,
                    code_hash,
                    expires_at,
                    attempts
                FROM email_verifications
                WHERE email = ?
                  AND purpose = ?
                  AND consumed_at IS NULL
                ORDER BY verification_id DESC
                LIMIT 1
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection()) {

            long verificationId;
            String codeHash;
            LocalDateTime expiresAt;
            int attempts;

            // GET LATEST ACTIVE CODE

            try (PreparedStatement statement =
                         connection.prepareStatement(selectSql)) {

                statement.setString(1, pendingEmail);
                statement.setString(2, PURPOSE);

                try (ResultSet result = statement.executeQuery()) {

                    if (!result.next()) {

                        showVerificationError(
                                "No active verification code found. "
                                        + "Please request a new one."
                        );

                        return;
                    }

                    verificationId =
                            result.getLong("verification_id");

                    codeHash =
                            result.getString("code_hash");

                    expiresAt = LocalDateTime.parse(
                            result.getString("expires_at")
                    );

                    attempts = result.getInt("attempts");
                }
            }

            // CHECK ATTEMPTS

            if (attempts >= MAX_CODE_ATTEMPTS) {

                invalidateCode(connection, verificationId);

                showVerificationError(
                        "Too many incorrect attempts. "
                                + "Please request a new code."
                );

                return;
            }

            // CHECK EXPIRATION

            if (LocalDateTime.now().isAfter(expiresAt)) {

                invalidateCode(connection, verificationId);

                showVerificationError(
                        "Your verification code has expired. "
                                + "Please request a new one."
                );

                return;
            }

            // CHECK CODE

            if (!PasswordHasher.verify(code, codeHash)) {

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

                showVerificationError(
                        "Incorrect verification code. Please try again."
                );

                return;
            }

            // SUCCESSFUL VERIFICATION

            connection.setAutoCommit(false);

            try {

                String verifyUser = """
                        UPDATE users
                        SET email_verified = 1
                        WHERE email = ? COLLATE NOCASE
                          AND email_verified = 0
                        """;

                try (PreparedStatement statement =
                             connection.prepareStatement(verifyUser)) {

                    statement.setString(1, pendingEmail);

                    if (statement.executeUpdate() != 1) {

                        throw new SQLException(
                                "Unable to verify the registered account."
                        );
                    }
                }

                String consumeCode = """
                        UPDATE email_verifications
                        SET verified_at = ?,
                            consumed_at = ?
                        WHERE verification_id = ?
                        """;

                String now = LocalDateTime.now().toString();

                try (PreparedStatement statement =
                             connection.prepareStatement(consumeCode)) {

                    statement.setString(1, now);
                    statement.setString(2, now);
                    statement.setLong(3, verificationId);

                    statement.executeUpdate();
                }

                connection.commit();

                showVerificationStatus(
                        "Your email has been verified successfully. "
                                + "You can now sign in."
                );

                verificationCodeField.setDisable(true);

            } catch (Exception e) {

                connection.rollback();

                throw e;

            } finally {

                connection.setAutoCommit(true);
            }

        } catch (GeneralSecurityException e) {

            e.printStackTrace();

            showVerificationError(
                    "Unable to verify the code. Please try again."
            );

        } catch (Exception e) {

            e.printStackTrace();

            showVerificationError(
                    "Something went wrong while verifying your email."
            );
        }
    }

    // ==========================================
    // INVALIDATE VERIFICATION CODE
    // ==========================================

    private void invalidateCode(
            Connection connection,
            long verificationId
    ) throws SQLException {

        String sql = """
                UPDATE email_verifications
                SET consumed_at = ?
                WHERE verification_id = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(
                    1,
                    LocalDateTime.now().toString()
            );

            statement.setLong(2, verificationId);

            statement.executeUpdate();
        }
    }

    // ==========================================
    // RESEND VERIFICATION CODE
    // ==========================================

    @FXML
    private void handleResendCode() {

        if (pendingEmail.isBlank()) {

            showVerificationError(
                    "No registration email was found."
            );

            return;
        }

        if (verificationCodeField.isDisabled()) {

            showVerificationError(
                    "This email has already been verified."
            );

            return;
        }

        try {

            sendVerificationCode(pendingEmail);

            verificationCodeField.clear();

            showVerificationStatus(
                    "A new verification code has been sent."
            );

        } catch (Exception e) {

            e.printStackTrace();

            showVerificationError(
                    e.getMessage() == null
                            ? "Unable to resend the verification code."
                            : e.getMessage()
            );
        }
    }

    // ==========================================
    // NAVIGATION
    // ==========================================

    @FXML
    private void handleBackToLogin() {

        loadScreen("/fxml/Login.fxml");
    }

    private void loadScreen(String path) {

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(path),
                            "FXML file not found: " + path
                    )
            );

            // Apply the currently selected language before loading FXML.
            loader.setResources(LanguageManager.getBundle());

            Parent page = loader.load();

            Scene scene = new Scene(page, 1100, 700);

            ScreenReloader.enable(scene, path);

            Stage stage =
                    (Stage) root.getScene().getWindow();

            stage.setTitle(LanguageManager.getString("app.title"));
            stage.setScene(scene);
            stage.show();

        } catch (IOException | NullPointerException e) {

            e.printStackTrace();

            showError(
                    "Unable to open the requested page."
            );
        }
    }

    // ==========================================
    // STATUS MESSAGES
    // ==========================================

    private void showError(String message) {

        statusLabel.setStyle(
                "-fx-text-fill: #ff6868;"
        );

        statusLabel.setText(message);
    }

    private void showVerificationError(String message) {

        verificationStatusLabel.setStyle(
                "-fx-text-fill: #ff6868;"
        );

        verificationStatusLabel.setText(message);
    }

    private void showVerificationStatus(String message) {

        verificationStatusLabel.setStyle(
                "-fx-text-fill: #55c98a;"
        );

        verificationStatusLabel.setText(message);
    }
}
