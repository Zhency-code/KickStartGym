package kickstartgym.services;

import kickstartgym.database.DatabaseConnection;
import kickstartgym.utils.LanguageManager;
import kickstartgym.utils.PasswordHasher;

import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.MessageFormat;
import java.time.Duration;
import java.time.Instant;

public class AuthService {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration LOCK_DURATION =
            Duration.ofMinutes(5);

    public record LoginResult(
            boolean success,
            String message,
            int userId,
            String role
    ) {
    }

    private static String message(String key, Object... arguments) {
        return MessageFormat.format(
                LanguageManager.getString(key),
                arguments
        );
    }

    public static LoginResult authenticate(
            String identifier,
            String password
    ) throws SQLException, GeneralSecurityException {

        if (identifier == null || identifier.isBlank()
                || password == null || password.isEmpty()) {

            return new LoginResult(
                    false,
                    message("auth.error.required"),
                    -1,
                    null
            );
        }

        String sql = """
                SELECT user_id, password_hash, email_verified,
                       failed_attempts, locked_until, role
                FROM users
                WHERE email = ? COLLATE NOCASE
                   OR username = ? COLLATE NOCASE
                   OR phone = ?
                LIMIT 1
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            String loginIdentifier = identifier.trim();

            statement.setString(1, loginIdentifier);
            statement.setString(2, loginIdentifier);
            statement.setString(3, loginIdentifier);

            int userId;
            String storedHash;
            int emailVerified;
            int failedAttempts;
            String lockedUntil;
            String role;

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    return new LoginResult(
                            false,
                            message("auth.error.invalid"),
                            -1,
                            null
                    );
                }

                userId = result.getInt("user_id");
                storedHash = result.getString("password_hash");
                emailVerified = result.getInt("email_verified");
                failedAttempts = result.getInt("failed_attempts");
                lockedUntil = result.getString("locked_until");
                role = result.getString("role");
            }

            Instant now = Instant.now();

            // CHECK ACCOUNT LOCKOUT
            if (lockedUntil != null && !lockedUntil.isBlank()) {

                try {

                    Instant unlockTime = Instant.parse(lockedUntil);

                    if (now.isBefore(unlockTime)) {

                        long remainingSeconds =
                                Duration.between(now, unlockTime)
                                        .getSeconds();

                        long remainingMinutes =
                                (remainingSeconds + 59) / 60;

                        return new LoginResult(
                                false,
                                message(
                                        "auth.error.locked",
                                        remainingMinutes
                                ),
                                userId,
                                role
                        );
                    }

                } catch (Exception ignored) {
                    // Invalid or expired lock timestamp.
                }

                // RESET EXPIRED LOCKOUT
                resetAttempts(connection, userId);
                failedAttempts = 0;
            }

            // VERIFY PASSWORD
            boolean passwordCorrect =
                    PasswordHasher.verify(password, storedHash);

            if (!passwordCorrect) {

                failedAttempts++;

                if (failedAttempts >= MAX_ATTEMPTS) {

                    Instant unlockTime =
                            now.plus(LOCK_DURATION);

                    String updateSql = """
                            UPDATE users
                            SET failed_attempts = ?,
                                locked_until = ?
                            WHERE user_id = ?
                            """;

                    try (PreparedStatement update =
                                 connection.prepareStatement(updateSql)) {

                        update.setInt(1, failedAttempts);
                        update.setString(2, unlockTime.toString());
                        update.setInt(3, userId);

                        update.executeUpdate();
                    }

                    return new LoginResult(
                            false,
                            message("auth.error.tooMany"),
                            userId,
                            role
                    );
                }

                String updateSql = """
                        UPDATE users
                        SET failed_attempts = ?
                        WHERE user_id = ?
                        """;

                try (PreparedStatement update =
                             connection.prepareStatement(updateSql)) {

                    update.setInt(1, failedAttempts);
                    update.setInt(2, userId);

                    update.executeUpdate();
                }

                int remaining =
                        MAX_ATTEMPTS - failedAttempts;

                return new LoginResult(
                        false,
                        message(
                                "auth.error.remaining",
                                remaining
                        ),
                        userId,
                        role
                );
            }

            // CORRECT PASSWORD: RESET FAILED ATTEMPTS
            resetAttempts(connection, userId);

            // REQUIRE VERIFIED EMAIL
            if (emailVerified != 1) {

                return new LoginResult(
                        false,
                        message("auth.error.verify"),
                        userId,
                        role
                );
            }

            return new LoginResult(
                    true,
                    message("auth.success"),
                    userId,
                    role
            );
        }
    }

    private static void resetAttempts(
            Connection connection,
            int userId
    ) throws SQLException {

        String sql = """
                UPDATE users
                SET failed_attempts = 0,
                    locked_until = NULL
                WHERE user_id = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            statement.executeUpdate();
        }
    }
}