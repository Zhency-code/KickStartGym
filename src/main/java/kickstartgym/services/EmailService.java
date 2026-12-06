package kickstartgym.services;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.util.Properties;

public class EmailService {

    private static final String GMAIL = System.getenv("KICKSTART_GMAIL");
    private static final String APP_PASSWORD =
            System.getenv("KICKSTART_APP_PASSWORD");

    private EmailService() {}

    public static void sendVerificationCode(
            String recipientEmail,
            String verificationCode,
            String purpose
    ) throws Exception {

        if (GMAIL == null || GMAIL.isBlank()
                || APP_PASSWORD == null || APP_PASSWORD.isBlank()) {
            throw new IllegalStateException(
                    "Gmail environment variables are not configured."
            );
        }

        Properties properties = new Properties();
        properties.put("mail.smtp.auth", "true");
        properties.put("mail.smtp.starttls.enable", "true");
        properties.put("mail.smtp.starttls.required", "true");
        properties.put("mail.smtp.host", "smtp.gmail.com");
        properties.put("mail.smtp.port", "587");

        Session session = Session.getInstance(
                properties,
                new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(GMAIL, APP_PASSWORD);
                    }
                }
        );

        String subject = "KickStartGym - Email Verification";
        String messageText;

        switch (purpose.toLowerCase()) {
            case "registration" ->
                    messageText = "Thank you for registering with KickStartGym.\n\n"
                            + "Your verification code is: " + verificationCode;

            case "password_reset" -> {
                subject = "KickStartGym - Password Reset";
                messageText = "You requested to reset your KickStartGym password.\n\n"
                        + "Your verification code is: " + verificationCode;
            }

            case "username_recovery" -> {
                subject = "KickStartGym - Username Recovery";
                messageText = "You requested to recover your KickStartGym username.\n\n"
                        + "Your verification code is: " + verificationCode;
            }

            default -> throw new IllegalArgumentException(
                    "Invalid email purpose."
            );
        }

        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(GMAIL, "KickStartGym"));
        message.setRecipients(
                Message.RecipientType.TO,
                InternetAddress.parse(recipientEmail)
        );
        message.setSubject(subject);
        message.setText(
                messageText
                        + "\n\nThis code is valid for 5 minutes."
                        + "\nIf you did not request this, you can ignore this email."
                        + "\n\nKickStartGym"
        );

        Transport.send(message);
    }
}