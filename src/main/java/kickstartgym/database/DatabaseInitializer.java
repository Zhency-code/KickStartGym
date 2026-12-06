package kickstartgym.database;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseInitializer {

    private DatabaseInitializer() {}

    public static void initialize() {

        String[] tables = {

                // =========================================
                // USERS
                // =========================================

                """
                CREATE TABLE IF NOT EXISTS users (
                    user_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    first_name TEXT NOT NULL,
                    middle_initial TEXT,
                    last_name TEXT NOT NULL,
                    birthday TEXT NOT NULL,
                    gender TEXT NOT NULL,
                    email TEXT NOT NULL UNIQUE COLLATE NOCASE,
                    address TEXT NOT NULL,
                    phone TEXT NOT NULL,
                    password_hash TEXT NOT NULL,
                    role TEXT NOT NULL DEFAULT 'member',
                    email_verified INTEGER NOT NULL DEFAULT 0,
                    failed_attempts INTEGER NOT NULL DEFAULT 0,
                    locked_until TEXT,
                    account_status TEXT NOT NULL DEFAULT 'active',
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """,

                // =========================================
                // EMAIL VERIFICATIONS
                // =========================================

                """
                CREATE TABLE IF NOT EXISTS email_verifications (
                    verification_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    email TEXT NOT NULL COLLATE NOCASE,
                    code_hash TEXT NOT NULL,
                    expires_at TEXT NOT NULL,
                    verified_at TEXT,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """,

                // =========================================
                // MEMBERSHIPS
                // =========================================

                """
                CREATE TABLE IF NOT EXISTS memberships (
                    membership_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id INTEGER NOT NULL,
                    membership_type TEXT NOT NULL,
                    start_date TEXT NOT NULL,
                    end_date TEXT,
                    status TEXT NOT NULL DEFAULT 'pending',
                    amount REAL NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY (user_id)
                        REFERENCES users(user_id) ON DELETE CASCADE
                )
                """,

                // =========================================
                // PAYMENTS
                // =========================================

                """
                CREATE TABLE IF NOT EXISTS payments (
                    payment_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id INTEGER NOT NULL,
                    membership_id INTEGER,
                    amount REAL NOT NULL,
                    payment_method TEXT NOT NULL,
                    reference_number TEXT,
                    payment_status TEXT NOT NULL DEFAULT 'pending',
                    payment_date TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY (user_id)
                        REFERENCES users(user_id) ON DELETE CASCADE,
                    FOREIGN KEY (membership_id)
                        REFERENCES memberships(membership_id) ON DELETE SET NULL
                )
                """,

                // =========================================
                // ATTENDANCE
                // =========================================

                """
                CREATE TABLE IF NOT EXISTS attendance (
                    attendance_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id INTEGER NOT NULL,
                    attendance_date TEXT NOT NULL,
                    check_in_time TEXT NOT NULL,
                    check_out_time TEXT,
                    FOREIGN KEY (user_id)
                        REFERENCES users(user_id) ON DELETE CASCADE
                )
                """,

                // =========================================
                // USER PREFERENCES
                // =========================================

                """
                CREATE TABLE IF NOT EXISTS user_preferences (
                    user_id INTEGER PRIMARY KEY,
                    theme TEXT NOT NULL DEFAULT 'SYSTEM',
                    profile_picture_path TEXT,
                    language TEXT NOT NULL DEFAULT 'English',
                    membership_notifications INTEGER NOT NULL DEFAULT 1,
                    payment_notifications INTEGER NOT NULL DEFAULT 1,
                    attendance_notifications INTEGER NOT NULL DEFAULT 1,
                    updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY (user_id)
                        REFERENCES users(user_id) ON DELETE CASCADE
                )
                """
        };

        try (Connection connection = DatabaseConnection.getConnection();
             Statement statement = connection.createStatement()) {

            // =========================================
            // CREATE TABLES
            // =========================================

            for (String sql : tables) {
                statement.execute(sql);
            }

            // =========================================
            // USERS MIGRATIONS
            // =========================================

            addColumnIfMissing(
                    connection,
                    "users",
                    "username",
                    "TEXT COLLATE NOCASE"
            );

            // =========================================
            // EMAIL VERIFICATION MIGRATIONS
            // =========================================

            addColumnIfMissing(
                    connection,
                    "email_verifications",
                    "purpose",
                    "TEXT NOT NULL DEFAULT 'registration'"
            );

            addColumnIfMissing(
                    connection,
                    "email_verifications",
                    "attempts",
                    "INTEGER NOT NULL DEFAULT 0"
            );

            addColumnIfMissing(
                    connection,
                    "email_verifications",
                    "sent_at",
                    "TEXT"
            );

            addColumnIfMissing(
                    connection,
                    "email_verifications",
                    "consumed_at",
                    "TEXT"
            );

            // =========================================
            // USER PREFERENCES MIGRATIONS
            // =========================================

            addColumnIfMissing(
                    connection,
                    "user_preferences",
                    "language",
                    "TEXT NOT NULL DEFAULT 'English'"
            );

            addColumnIfMissing(
                    connection,
                    "user_preferences",
                    "membership_notifications",
                    "INTEGER NOT NULL DEFAULT 1"
            );

            addColumnIfMissing(
                    connection,
                    "user_preferences",
                    "payment_notifications",
                    "INTEGER NOT NULL DEFAULT 1"
            );

            addColumnIfMissing(
                    connection,
                    "user_preferences",
                    "attendance_notifications",
                    "INTEGER NOT NULL DEFAULT 1"
            );

            // =========================================
            // INDEXES
            // =========================================

            statement.execute("""
                    CREATE INDEX IF NOT EXISTS idx_attendance_user_date
                    ON attendance(user_id, attendance_date)
                    """);

            statement.execute("""
                    CREATE INDEX IF NOT EXISTS idx_payments_user
                    ON payments(user_id)
                    """);

            statement.execute("""
                    CREATE INDEX IF NOT EXISTS idx_memberships_user
                    ON memberships(user_id)
                    """);

            statement.execute("""
                    CREATE INDEX IF NOT EXISTS idx_verifications_email_purpose
                    ON email_verifications(email, purpose)
                    """);

            statement.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS idx_users_username
                    ON users(username COLLATE NOCASE)
                    """);

            // =========================================
            // UNIQUE PHONE INDEX
            // =========================================

            if (!hasDuplicatePhoneNumbers(connection)) {

                statement.execute("""
                        CREATE UNIQUE INDEX IF NOT EXISTS idx_users_phone
                        ON users(phone)
                        """);

            } else {

                System.err.println(
                        "Warning: Duplicate phone numbers exist. "
                                + "The unique phone index was not created."
                );
            }

            System.out.println(
                    "KickStartGym database initialized successfully."
            );

        } catch (Exception e) {

            System.err.println("Database initialization failed:");
            e.printStackTrace();
        }
    }

    // =========================================
    // ADD COLUMN IF MISSING
    // =========================================

    private static void addColumnIfMissing(
            Connection connection,
            String tableName,
            String columnName,
            String columnDefinition
    ) throws SQLException {

        boolean exists = false;

        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "PRAGMA table_info(" + tableName + ")"
             )) {

            while (result.next()) {

                if (columnName.equalsIgnoreCase(
                        result.getString("name")
                )) {

                    exists = true;
                    break;
                }
            }
        }

        if (!exists) {

            String sql = "ALTER TABLE " + tableName
                    + " ADD COLUMN " + columnName
                    + " " + columnDefinition;

            try (Statement statement = connection.createStatement()) {
                statement.execute(sql);
            }

            System.out.println(
                    "Added database column: " + columnName
            );
        }
    }

    // =========================================
    // CHECK DUPLICATE PHONE NUMBERS
    // =========================================

    private static boolean hasDuplicatePhoneNumbers(
            Connection connection
    ) throws SQLException {

        String sql = """
                SELECT phone
                FROM users
                GROUP BY phone
                HAVING COUNT(*) > 1
                LIMIT 1
                """;

        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {

            return result.next();
        }
    }
}