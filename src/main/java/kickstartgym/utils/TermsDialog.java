package kickstartgym.utils;

import javafx.scene.control.*;
import javafx.scene.layout.VBox;

import java.util.Optional;

public class TermsDialog {

    public static boolean show() {

        Dialog<Boolean> dialog = new Dialog<>();

        dialog.setTitle("KickStartGym - Terms and Conditions");
        dialog.setHeaderText("Terms and Conditions");

        ButtonType agreeButton = new ButtonType(
                "Agree & Continue",
                ButtonBar.ButtonData.OK_DONE
        );

        dialog.getDialogPane().getButtonTypes().addAll(
                agreeButton,
                ButtonType.CANCEL
        );

        Label introduction = new Label(
                "Please read the following terms carefully before creating your account."
        );
        introduction.setWrapText(true);

        TextArea termsText = new TextArea("""
                KICKSTARTGYM
                TERMS AND CONDITIONS

                1. ACCOUNT INFORMATION
                You must provide accurate and truthful personal information
                when creating your KickStartGym account.

                2. ACCOUNT SECURITY
                You are responsible for keeping your account credentials
                private. Do not share your password with other people.

                3. MEMBERSHIP
                Membership plans, fees, and validity periods are subject
                to the selected membership agreement.

                4. PAYMENTS
                All payments must be made through the accepted payment
                methods provided by KickStartGym. Payment details must
                be accurate and valid.

                5. GYM RULES AND CONDUCT
                Members must follow gym policies, respect other members,
                and use gym equipment responsibly.

                6. HEALTH AND SAFETY
                Members should exercise within their abilities and follow
                applicable gym safety instructions.

                7. PERSONAL INFORMATION
                KickStartGym will use your submitted information for
                account management, membership services, and attendance
                records. Personal information must be handled in
                accordance with applicable privacy laws.

                8. ACCOUNT SUSPENSION
                Accounts may be suspended for violations of gym policies,
                misuse of the system, or fraudulent activity.

                9. CHANGES TO TERMS
                KickStartGym may update these terms when necessary.
                Users will be informed of significant changes.

                10. AGREEMENT
                By selecting "Agree & Continue", you confirm that you
                have read, understood, and agreed to these terms.
                """);

        termsText.setEditable(false);
        termsText.setWrapText(true);
        termsText.setPrefHeight(300);
        termsText.setStyle(
                "-fx-control-inner-background: #171717;" +
                        "-fx-text-fill: white;" +
                        "-fx-font-size: 12px;"
        );

        CheckBox agreementCheckBox = new CheckBox(
                "I have read and agree to the Terms and Conditions."
        );

        Button agree = (Button) dialog.getDialogPane()
                .lookupButton(agreeButton);

        agree.setDisable(true);

        agreementCheckBox.selectedProperty().addListener(
                (observable, oldValue, newValue) ->
                        agree.setDisable(!newValue)
        );

        VBox content = new VBox(
                12,
                introduction,
                termsText,
                agreementCheckBox
        );

        content.setPrefWidth(480);
        content.setStyle("-fx-padding: 10;");

        dialog.getDialogPane().setContent(content);

        dialog.setResultConverter(button -> {
            if (button == agreeButton) {
                return agreementCheckBox.isSelected();
            }
            return false;
        });

        Optional<Boolean> result = dialog.showAndWait();

        return result.orElse(false);
    }
}