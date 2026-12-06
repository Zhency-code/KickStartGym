package kickstartgym.services;

public class EmailTest {

    public static void main(String[] args) {

        try {
            EmailService.sendVerificationCode(
                    "chenzbg21@gmail.com",
                    "123456",
                    "registration"
            );

            System.out.println("Email sent successfully!");

        } catch (Exception e) {
            System.out.println("Email sending failed!");
            e.printStackTrace();
        }
    }
}