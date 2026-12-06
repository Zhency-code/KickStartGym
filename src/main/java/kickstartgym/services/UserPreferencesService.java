package kickstartgym.services;

import kickstartgym.database.DatabaseConnection;
import kickstartgym.utils.ThemeManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class UserPreferencesService {

    private UserPreferencesService() {}

    // =========================================
    // NOTIFICATION PREFERENCES
    // =========================================

    public record NotificationPreferences(
            boolean membership,
            boolean payment,
            boolean attendance
    ) {}

    // =========================================
    // GET THEME
    // =========================================

    public static String getTheme(int userId) throws SQLException {

        String sql = """
                SELECT theme
                FROM user_preferences
                WHERE user_id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return ThemeManager.normalizeTheme(
                            result.getString("theme")
                    );
                }
            }
        }

        return "SYSTEM";
    }

    // =========================================
    // SAVE THEME
    // =========================================

    public static void saveTheme(int userId, String theme)
            throws SQLException {

        String normalizedTheme = ThemeManager.normalizeTheme(theme);

        String sql = """
                INSERT INTO user_preferences (user_id, theme)
                VALUES (?, ?)
                ON CONFLICT(user_id)
                DO UPDATE SET
                    theme = excluded.theme,
                    updated_at = CURRENT_TIMESTAMP
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            statement.setString(2, normalizedTheme);
            statement.executeUpdate();
        }
    }

    // =========================================
    // GET LANGUAGE
    // =========================================

    public static String getLanguage(int userId) throws SQLException {

        String sql = """
                SELECT language
                FROM user_preferences
                WHERE user_id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    String language = result.getString("language");

                    if ("Filipino".equalsIgnoreCase(language)) {
                        return "Filipino";
                    }
                }
            }
        }

        return "English";
    }

    // =========================================
    // GET NOTIFICATION PREFERENCES
    // =========================================

    public static NotificationPreferences getNotificationPreferences(
            int userId
    ) throws SQLException {

        String sql = """
                SELECT
                    membership_notifications,
                    payment_notifications,
                    attendance_notifications
                FROM user_preferences
                WHERE user_id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {
                    return new NotificationPreferences(
                            result.getInt("membership_notifications") == 1,
                            result.getInt("payment_notifications") == 1,
                            result.getInt("attendance_notifications") == 1
                    );
                }
            }
        }

        // Default preferences for new users.
        return new NotificationPreferences(true, true, true);
    }

    // =========================================
    // SAVE ALL SETTINGS
    // =========================================

    public static void saveSettings(
            int userId,
            String theme,
            String language,
            boolean membershipNotifications,
            boolean paymentNotifications,
            boolean attendanceNotifications
    ) throws SQLException {

        if (userId <= 0) {
            throw new IllegalArgumentException("Invalid user ID.");
        }

        String normalizedTheme = ThemeManager.normalizeTheme(theme);

        if (language == null ||
                (!language.equals("English") &&
                        !language.equals("Filipino"))) {

            throw new IllegalArgumentException("Invalid language.");
        }

        String sql = """
                INSERT INTO user_preferences (
                    user_id,
                    theme,
                    language,
                    membership_notifications,
                    payment_notifications,
                    attendance_notifications,
                    updated_at
                )
                VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                ON CONFLICT(user_id)
                DO UPDATE SET
                    theme = excluded.theme,
                    language = excluded.language,
                    membership_notifications = excluded.membership_notifications,
                    payment_notifications = excluded.payment_notifications,
                    attendance_notifications = excluded.attendance_notifications,
                    updated_at = CURRENT_TIMESTAMP
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            statement.setString(2, normalizedTheme);
            statement.setString(3, language);

            statement.setInt(4, membershipNotifications ? 1 : 0);
            statement.setInt(5, paymentNotifications ? 1 : 0);
            statement.setInt(6, attendanceNotifications ? 1 : 0);

            statement.executeUpdate();
        }
    }

    // =========================================
    // GET PROFILE PICTURE PATH
    // =========================================

    public static String getProfilePicturePath(int userId)
            throws SQLException {

        String sql = """
                SELECT profile_picture_path
                FROM user_preferences
                WHERE user_id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getString("profile_picture_path");
                }
            }
        }

        return null;
    }

    // =========================================
    // SAVE PROFILE PICTURE PATH
    // =========================================

    public static void saveProfilePicturePath(
            int userId,
            String picturePath
    ) throws SQLException {

        String sql = """
                INSERT INTO user_preferences (
                    user_id,
                    profile_picture_path
                )
                VALUES (?, ?)
                ON CONFLICT(user_id)
                DO UPDATE SET
                    profile_picture_path = excluded.profile_picture_path,
                    updated_at = CURRENT_TIMESTAMP
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            statement.setString(2, picturePath);
            statement.executeUpdate();
        }
    }
}