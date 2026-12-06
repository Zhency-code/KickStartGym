package kickstartgym.utils;

import javafx.scene.Parent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ThemeManager {

    private ThemeManager() {}

    public static void applyTheme(Parent root) {
        applyTheme(root, "SYSTEM");
    }

    public static void applyTheme(Parent root, String preference) {
        if (root == null) {
            return;
        }

        String theme = normalizeTheme(preference);

        boolean lightMode = switch (theme) {
            case "LIGHT" -> true;
            case "DARK" -> false;
            default -> isSystemLightMode();
        };

        root.getStyleClass().removeAll("light-theme", "dark-theme");

        root.getStyleClass().add(
                lightMode ? "light-theme" : "dark-theme"
        );
    }

    public static String normalizeTheme(String theme) {
        if (theme == null) {
            return "SYSTEM";
        }

        return switch (theme.trim().toUpperCase()) {
            case "LIGHT" -> "LIGHT";
            case "DARK" -> "DARK";
            default -> "SYSTEM";
        };
    }

    public static String getSystemTheme() {
        return isSystemLightMode() ? "LIGHT" : "DARK";
    }

    private static boolean isSystemLightMode() {
        String os = System.getProperty("os.name", "").toLowerCase();

        try {
            if (os.contains("win")) {
                return isWindowsLightMode();
            }

            if (os.contains("mac")) {
                return isMacLightMode();
            }

            if (os.contains("linux")) {
                return isLinuxLightMode();
            }

        } catch (Exception exception) {
            System.err.println(
                    "Could not detect system theme. Using dark mode."
            );
        }

        return false;
    }

    private static boolean isWindowsLightMode()
            throws IOException, InterruptedException {

        Process process = new ProcessBuilder(
                "reg",
                "query",
                "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                "/v",
                "AppsUseLightTheme"
        ).redirectErrorStream(true).start();

        if (!process.waitFor(2, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return false;
        }

        String output = new String(
                process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8
        );

        Matcher matcher = Pattern.compile(
                "AppsUseLightTheme\\s+REG_DWORD\\s+0x([0-9a-fA-F]+)"
        ).matcher(output);

        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1), 16) != 0;
        }

        return false;
    }

    private static boolean isMacLightMode()
            throws IOException, InterruptedException {

        Process process = new ProcessBuilder(
                "defaults",
                "read",
                "-g",
                "AppleInterfaceStyle"
        ).redirectErrorStream(true).start();

        if (!process.waitFor(2, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return false;
        }

        String output = new String(
                process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8
        ).trim();

        if (process.exitValue() != 0) {
            return true;
        }

        return !output.equalsIgnoreCase("Dark");
    }

    private static boolean isLinuxLightMode()
            throws IOException, InterruptedException {

        Process process = new ProcessBuilder(
                "gsettings",
                "get",
                "org.gnome.desktop.interface",
                "color-scheme"
        ).redirectErrorStream(true).start();

        if (!process.waitFor(2, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return false;
        }

        String output = new String(
                process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8
        ).toLowerCase();

        return output.contains("prefer-light");
    }
}