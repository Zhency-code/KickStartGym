package kickstartgym.controllers;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import kickstartgym.database.DatabaseConnection;
import kickstartgym.services.UserPreferencesService;
import kickstartgym.utils.LanguageManager;
import kickstartgym.utils.ScreenReloader;
import kickstartgym.utils.ThemeManager;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Period;
import java.util.Locale;
import java.util.Objects;

public class EditProfileController {

    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;

    @FXML private BorderPane root;

    @FXML private ImageView profileImage;
    @FXML private Label avatarFallback;

    @FXML private TextField firstNameField;
    @FXML private TextField middleNameField;
    @FXML private TextField lastNameField;
    @FXML private DatePicker birthdayPicker;
    @FXML private ComboBox<String> genderComboBox;

    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField addressField;

    @FXML private Label statusLabel;

    private int userId;
    private String savedTheme = "SYSTEM";
    private String originalEmail;

    private File selectedImageFile;
    private String existingPicturePath;

    private boolean removePicture = false;

    @FXML
    public void initialize() {
        loadGenderOptions();
        ThemeManager.applyTheme(root);
    }

    private void loadGenderOptions() {
        genderComboBox.getItems().setAll(
                LanguageManager.getString("editProfile.gender.male"),
                LanguageManager.getString("editProfile.gender.female"),
                LanguageManager.getString("editProfile.gender.other"),
                LanguageManager.getString("editProfile.gender.preferNotToSay")
        );
    }

    private String toDisplayGender(String gender) {
        if (gender == null || gender.isBlank()) {
            return null;
        }

        return switch (gender.trim().toLowerCase(Locale.ROOT)) {
            case "male" ->
                    LanguageManager.getString("editProfile.gender.male");
            case "female" ->
                    LanguageManager.getString("editProfile.gender.female");
            case "other" ->
                    LanguageManager.getString("editProfile.gender.other");
            case "prefer not to say" ->
                    LanguageManager.getString("editProfile.gender.preferNotToSay");
            default -> gender;
        };
    }

    private String toStoredGender(String gender) {
        if (gender == null || gender.isBlank()) {
            return null;
        }

        if (gender.equals(LanguageManager.getString("editProfile.gender.male"))) {
            return "Male";
        }

        if (gender.equals(LanguageManager.getString("editProfile.gender.female"))) {
            return "Female";
        }

        if (gender.equals(LanguageManager.getString("editProfile.gender.other"))) {
            return "Other";
        }

        if (gender.equals(LanguageManager.getString("editProfile.gender.preferNotToSay"))) {
            return "Prefer not to say";
        }

        return gender;
    }

    public void setUserSession(int userId) {
        this.userId = userId;

        if (userId <= 0) {
            setStatus("editProfile.status.invalidSession");
            return;
        }

        try {
            savedTheme = UserPreferencesService.getTheme(userId);

            ThemeManager.applyTheme(root, savedTheme);

            loadProfileInformation();

        } catch (SQLException e) {
            e.printStackTrace();
            setStatus("editProfile.status.loadError");
        }
    }

    private void loadProfileInformation() throws SQLException {

        String sql = """
                SELECT first_name, middle_initial, last_name,
                       birthday, gender, email, phone, address
                FROM users
                WHERE user_id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    setStatus("editProfile.status.accountNotFound");
                    return;
                }

                firstNameField.setText(result.getString("first_name"));
                middleNameField.setText(result.getString("middle_initial"));
                lastNameField.setText(result.getString("last_name"));

                String birthday = result.getString("birthday");

                if (birthday != null && !birthday.isBlank()) {
                    birthdayPicker.setValue(LocalDate.parse(birthday));
                }

                String gender = result.getString("gender");

                if (gender != null && !gender.isBlank()) {
                    genderComboBox.setValue(toDisplayGender(gender));
                }

                originalEmail = result.getString("email");
                emailField.setText(originalEmail);

                phoneField.setText(result.getString("phone"));
                addressField.setText(result.getString("address"));
            }
        }

        existingPicturePath =
                UserPreferencesService.getProfilePicturePath(userId);

        loadExistingPicture();
    }

    private void loadExistingPicture() {

        if (existingPicturePath == null || existingPicturePath.isBlank()) {
            showDefaultAvatar();
            return;
        }

        try {
            Path picturePath = Path.of(existingPicturePath);

            if (!picturePath.isAbsolute()) {
                picturePath = Path.of("")
                        .toAbsolutePath()
                        .resolve(picturePath);
            }

            if (!Files.exists(picturePath)) {
                showDefaultAvatar();
                return;
            }

            Image image = new Image(
                    picturePath.toUri().toString(),
                    120,
                    120,
                    false,
                    true
            );

            if (image.isError()) {
                showDefaultAvatar();
                return;
            }

            profileImage.setImage(image);
            profileImage.setVisible(true);
            avatarFallback.setVisible(false);

        } catch (Exception e) {
            showDefaultAvatar();
        }
    }

    @FXML
    private void handleChoosePhoto() {

        FileChooser chooser = new FileChooser();

        chooser.setTitle(
                LanguageManager.getString("editProfile.photo.chooserTitle")
        );

        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(
                        LanguageManager.getString("editProfile.photo.fileType"),
                        "*.png",
                        "*.jpg",
                        "*.jpeg"
                )
        );

        File selected = chooser.showOpenDialog(
                root.getScene().getWindow()
        );

        if (selected == null) {
            return;
        }

        try {
            if (Files.size(selected.toPath()) > MAX_IMAGE_SIZE) {
                setStatus("editProfile.status.imageTooLarge");
                return;
            }

            String extension = getImageExtension(selected);

            if (!extension.equals("png")
                    && !extension.equals("jpg")
                    && !extension.equals("jpeg")) {

                setStatus("editProfile.status.invalidImageFormat");
                return;
            }

            Image preview = new Image(
                    selected.toURI().toString(),
                    120,
                    120,
                    false,
                    true
            );

            if (preview.isError()) {
                setStatus("editProfile.status.invalidImage");
                return;
            }

            selectedImageFile = selected;
            removePicture = false;

            profileImage.setImage(preview);
            profileImage.setVisible(true);
            avatarFallback.setVisible(false);

            setStatus("editProfile.status.photoSelected");

        } catch (IOException e) {
            e.printStackTrace();
            setStatus("editProfile.status.imageReadError");
        }
    }

    @FXML
    private void handleRemovePhoto() {

        selectedImageFile = null;
        removePicture = true;

        showDefaultAvatar();

        setStatus("editProfile.status.photoRemoved");
    }

    private void showDefaultAvatar() {
        profileImage.setImage(null);
        profileImage.setVisible(false);
        avatarFallback.setVisible(true);
    }

    private String getImageExtension(File file) {

        String name = file.getName();
        int dot = name.lastIndexOf('.');

        if (dot < 0) {
            return "";
        }

        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    @FXML
    private void handleSave() {

        String firstName = firstNameField.getText().trim();
        String middleName = middleNameField.getText().trim();
        String lastName = lastNameField.getText().trim();

        String email = emailField.getText().trim();
        String phone = phoneField.getText().trim();
        String address = addressField.getText().trim();

        LocalDate birthday = birthdayPicker.getValue();
        String selectedGender = genderComboBox.getValue();

        if (firstName.isEmpty()
                || lastName.isEmpty()
                || email.isEmpty()
                || phone.isEmpty()
                || address.isEmpty()) {

            setStatus("editProfile.validation.required");
            return;
        }

        if (!firstName.matches("^[\\p{L}][\\p{L} .'-]*$")) {
            setStatus("editProfile.validation.firstName");
            return;
        }

        if (!middleName.isEmpty()
                && !middleName.matches("^[\\p{L}][\\p{L} .'-]*$")) {

            setStatus("editProfile.validation.middleName");
            return;
        }

        if (!lastName.matches("^[\\p{L}][\\p{L} .'-]*$")) {
            setStatus("editProfile.validation.lastName");
            return;
        }

        if (birthday == null) {
            setStatus("editProfile.validation.birthdayRequired");
            return;
        }

        if (birthday.isAfter(LocalDate.now())) {
            setStatus("editProfile.validation.birthdayFuture");
            return;
        }

        if (Period.between(birthday, LocalDate.now()).getYears() < 13) {
            setStatus("editProfile.validation.minimumAge");
            return;
        }

        if (selectedGender == null || selectedGender.isBlank()) {
            setStatus("editProfile.validation.gender");
            return;
        }

        if (!email.matches(
                "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
        )) {
            setStatus("editProfile.validation.email");
            return;
        }

        if (!phone.matches("^(09\\d{9}|\\+639\\d{9})$")) {
            setStatus("editProfile.validation.phone");
            return;
        }

        if (address.length() < 5 || address.length() > 250) {
            setStatus("editProfile.validation.address");
            return;
        }

        // Email changes require a separate verification process.
        if (originalEmail == null
                || !email.equalsIgnoreCase(originalEmail)) {

            setStatus("editProfile.validation.emailVerification");
            return;
        }

        try {
            if (hasDuplicateEmail(email)) {
                setStatus("editProfile.validation.duplicateEmail");
                return;
            }

            if (hasDuplicatePhone(phone)) {
                setStatus("editProfile.validation.duplicatePhone");
                return;
            }

            String picturePath = getPicturePathForSaving();
            String storedGender = toStoredGender(selectedGender);

            saveProfile(
                    firstName,
                    middleName,
                    lastName,
                    birthday,
                    storedGender,
                    email,
                    phone,
                    address,
                    picturePath
            );

            existingPicturePath = picturePath;
            selectedImageFile = null;
            removePicture = false;

            showInformation(
                    "editProfile.alert.success.title",
                    "editProfile.alert.success.message"
            );

            openDashboard();

        } catch (SQLException e) {
            e.printStackTrace();
            setStatus("editProfile.status.saveError");

        } catch (IOException e) {
            e.printStackTrace();
            setStatus("editProfile.status.pictureSaveError");
        }
    }

    private boolean hasDuplicateEmail(String email) throws SQLException {

        String sql = """
                SELECT COUNT(*)
                FROM users
                WHERE email = ? COLLATE NOCASE
                  AND user_id != ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, email);
            statement.setInt(2, userId);

            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt(1) > 0;
            }
        }
    }

    private boolean hasDuplicatePhone(String phone) throws SQLException {

        String sql = """
                SELECT COUNT(*)
                FROM users
                WHERE phone = ?
                  AND user_id != ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, phone);
            statement.setInt(2, userId);

            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt(1) > 0;
            }
        }
    }

    private String getPicturePathForSaving() throws IOException {

        if (removePicture) {
            return null;
        }

        if (selectedImageFile == null) {
            return existingPicturePath;
        }

        String extension = getImageExtension(selectedImageFile);

        Path imageDirectory = Path.of("profile-images");

        Files.createDirectories(imageDirectory);

        String fileName = "member_" + userId + "." + extension;

        Path destination = imageDirectory.resolve(fileName);

        Files.copy(
                selectedImageFile.toPath(),
                destination,
                StandardCopyOption.REPLACE_EXISTING
        );

        return destination.toString().replace("\\", "/");
    }

    private void saveProfile(
            String firstName,
            String middleName,
            String lastName,
            LocalDate birthday,
            String gender,
            String email,
            String phone,
            String address,
            String picturePath
    ) throws SQLException {

        String userSql = """
                UPDATE users
                SET first_name = ?,
                    middle_initial = ?,
                    last_name = ?,
                    birthday = ?,
                    gender = ?,
                    email = ?,
                    phone = ?,
                    address = ?
                WHERE user_id = ?
                """;

        String preferenceSql = """
                INSERT INTO user_preferences (user_id, profile_picture_path)
                VALUES (?, ?)
                ON CONFLICT(user_id)
                DO UPDATE SET
                    profile_picture_path = excluded.profile_picture_path,
                    updated_at = CURRENT_TIMESTAMP
                """;

        try (Connection connection = DatabaseConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                try (PreparedStatement statement =
                             connection.prepareStatement(userSql)) {

                    statement.setString(1, firstName);
                    statement.setString(
                            2,
                            middleName.isBlank() ? null : middleName
                    );
                    statement.setString(3, lastName);
                    statement.setString(4, birthday.toString());
                    statement.setString(5, gender);
                    statement.setString(6, email);
                    statement.setString(7, phone);
                    statement.setString(8, address);
                    statement.setInt(9, userId);

                    int updated = statement.executeUpdate();

                    if (updated != 1) {
                        throw new SQLException(
                                "Member account was not updated."
                        );
                    }
                }

                try (PreparedStatement statement =
                             connection.prepareStatement(preferenceSql)) {

                    statement.setInt(1, userId);
                    statement.setString(2, picturePath);
                    statement.executeUpdate();
                }

                connection.commit();

            } catch (SQLException e) {
                connection.rollback();
                throw e;

            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    @FXML
    private void handleCancel() {
        openDashboard();
    }

    private void openDashboard() {

        String fxmlPath = "/fxml/user/MemberDashboard.fxml";

        try {

            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource(fxmlPath),
                            "MemberDashboard.fxml not found."
                    )
            );

            loader.setResources(LanguageManager.getBundle());

            Parent page = loader.load();

            MemberDashboardController controller =
                    loader.getController();

            controller.setUserSession(userId, "member");

            Scene scene = new Scene(page, 1100, 700);

            ScreenReloader.enable(
                    scene,
                    fxmlPath,
                    reloadedController ->
                            ((MemberDashboardController) reloadedController)
                                    .setUserSession(userId, "member")
            );

            Stage stage = (Stage) root.getScene().getWindow();

            stage.setTitle(
                    LanguageManager.getString("dashboard.window.title")
            );

            stage.setScene(scene);
            stage.show();

        } catch (IOException | RuntimeException e) {

            e.printStackTrace();

            showError("editProfile.alert.navigationError");
        }
    }

    private void setStatus(String key) {
        statusLabel.setText(LanguageManager.getString(key));
    }

    private void showInformation(String titleKey, String messageKey) {

        Alert alert = new Alert(Alert.AlertType.INFORMATION);

        alert.setTitle(LanguageManager.getString(titleKey));
        alert.setHeaderText(null);
        alert.setContentText(LanguageManager.getString(messageKey));
        alert.initOwner(root.getScene().getWindow());

        alert.showAndWait();
    }

    private void showError(String messageKey) {

        Alert alert = new Alert(Alert.AlertType.ERROR);

        alert.setTitle(LanguageManager.getString("app.title"));
        alert.setHeaderText(null);
        alert.setContentText(LanguageManager.getString(messageKey));

        if (root.getScene() != null) {
            alert.initOwner(root.getScene().getWindow());
        }

        alert.showAndWait();
    }
}
