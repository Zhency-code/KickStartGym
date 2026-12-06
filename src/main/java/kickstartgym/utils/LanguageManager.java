package kickstartgym.utils;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextInputControl;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.WeakHashMap;

public final class LanguageManager {

    private static final String BUNDLE_NAME = "i18n.messages";

    private static final String TEXT_KEY =
            "kickstartgym.localization.text";

    private static final String PROMPT_KEY =
            "kickstartgym.localization.prompt";

    private static final Map<Parent, Boolean> REGISTERED_ROOTS =
            new WeakHashMap<>();

    private static final Map<MenuItem, Boolean> REGISTERED_MENU_ITEMS =
            new WeakHashMap<>();

    private static Locale currentLocale = Locale.ENGLISH;

    private static ResourceBundle bundle =
            ResourceBundle.getBundle(BUNDLE_NAME, currentLocale);

    private LanguageManager() {
    }

    // =========================================
    // LANGUAGE
    // =========================================

    public static void setLanguage(String language) {

        Locale newLocale;

        if ("Filipino".equalsIgnoreCase(language)
                || "fil".equalsIgnoreCase(language)) {

            newLocale = Locale.forLanguageTag("fil");

        } else {

            newLocale = Locale.ENGLISH;
        }

        if (currentLocale.equals(newLocale)) {
            return;
        }

        currentLocale = newLocale;

        bundle = ResourceBundle.getBundle(
                BUNDLE_NAME,
                currentLocale
        );

        refreshRegisteredRoots();
        refreshRegisteredMenuItems();
    }

    public static String getLanguage() {

        return currentLocale.getLanguage().equals("fil")
                ? "Filipino"
                : "English";
    }

    public static ResourceBundle getBundle() {
        return bundle;
    }

    // =========================================
    // TRANSLATIONS
    // =========================================

    public static String getString(String key) {

        if (key == null || key.isBlank()) {
            return "";
        }

        if (!bundle.containsKey(key)) {

            System.err.println(
                    "Missing translation key: " + key
            );

            return key;
        }

        return bundle.getString(key);
    }

    public static String text(String key, Object... arguments) {

        String pattern = getString(key);

        if (arguments == null || arguments.length == 0) {
            return pattern;
        }

        return new MessageFormat(
                pattern,
                currentLocale
        ).format(arguments);
    }

    // =========================================
    // ROOT REGISTRATION
    // =========================================

    public static void registerRoot(Parent root) {

        if (root == null) {
            return;
        }

        REGISTERED_ROOTS.put(root, Boolean.TRUE);

        refresh(root);
    }

    public static void unregisterRoot(Parent root) {

        if (root == null) {
            return;
        }

        REGISTERED_ROOTS.remove(root);
    }

    // =========================================
    // TEXT BINDING
    // =========================================

    public static void bindText(Node node, String key) {

        if (!(node instanceof Labeled labeled)) {

            throw new IllegalArgumentException(
                    "The supplied node must be a Labeled control."
            );
        }

        node.getProperties().put(TEXT_KEY, key);

        labeled.setText(getString(key));
    }

    public static void bindPromptText(
            TextInputControl control,
            String key
    ) {

        if (control == null) {
            return;
        }

        control.getProperties().put(PROMPT_KEY, key);

        control.setPromptText(getString(key));
    }

    // =========================================
    // ROOT REFRESHING
    // =========================================

    public static void refresh(Parent root) {

        if (root == null) {
            return;
        }

        refreshNode(root);

        for (Node child : root.getChildrenUnmodifiable()) {

            if (child instanceof Parent parent) {

                refresh(parent);

            } else {

                refreshNode(child);
            }
        }
    }

    private static void refreshNode(Node node) {

        Object textKey = node.getProperties().get(TEXT_KEY);

        if (textKey instanceof String key
                && node instanceof Labeled labeled) {

            labeled.setText(getString(key));
        }

        Object promptKey = node.getProperties().get(PROMPT_KEY);

        if (promptKey instanceof String key
                && node instanceof TextInputControl control) {

            control.setPromptText(getString(key));
        }
    }

    private static void refreshRegisteredRoots() {

        List<Parent> roots =
                new ArrayList<>(REGISTERED_ROOTS.keySet());

        for (Parent root : roots) {

            if (root != null) {
                refresh(root);
            }
        }
    }

    // =========================================
    // MENU ITEM TRANSLATIONS
    // =========================================

    public static void bindMenuItem(
            MenuItem item,
            String key
    ) {

        if (item == null) {
            return;
        }

        item.setUserData(key);

        REGISTERED_MENU_ITEMS.put(item, Boolean.TRUE);

        item.setText(getString(key));
    }

    public static void refreshMenuItem(MenuItem item) {

        if (item == null) {
            return;
        }

        Object key = item.getUserData();

        if (key instanceof String translationKey) {

            item.setText(getString(translationKey));
        }

        if (item instanceof Menu menu) {

            for (MenuItem child : menu.getItems()) {
                refreshMenuItem(child);
            }
        }
    }

    private static void refreshRegisteredMenuItems() {

        List<MenuItem> items =
                new ArrayList<>(REGISTERED_MENU_ITEMS.keySet());

        for (MenuItem item : items) {

            if (item != null) {
                refreshMenuItem(item);
            }
        }
    }
}
