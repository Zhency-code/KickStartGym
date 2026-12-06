# KickStartGym

**KickStartGym** is a desktop-based gym management application developed using JavaFX. It provides a centralized interface for managing member accounts, profiles, memberships, attendance, and payment-related information.

The application is designed with a modern black-and-red interface, with support for English and Filipino languages.

## Features

- **User Authentication** – Login and account registration.
- **Email Verification** – Email verification during account registration.
- **Password Recovery** – Forgot password functionality.
- **Member Dashboard** – Displays membership information, attendance, payment status, and recent activity.
- **Profile Management** – View and update personal information and profile pictures.
- **Membership Information** – View membership type, status, and expiration details.
- **Attendance Tracking** – Display member attendance records and counts.
- **Payment Information** – View payment status.
- **Settings Management** – Configure application preferences, including theme and language.
- **Language Support** – Switch between English and Filipino.
- **Theme Support** – Customize the application's appearance.

## Technologies Used

| Technology | Purpose |
|---|---|
| Java 27 | Primary programming language |
| JavaFX 27 | Desktop graphical user interface |
| Maven | Project and dependency management |
| SQLite | Local database management |
| FXML | User interface structure |
| CSS | Application styling |
| Jakarta Mail | Email communication and verification |

## Requirements

Before running the application, make sure you have:

- JDK 27 or compatible configured Java environment
- IntelliJ IDEA
- Maven
- Internet connection for email-related functionality

## Installation and Setup

### 1. Clone the Repository

```bash
git clone <repository-url>
```

### 2. Open the Project

1. Open IntelliJ IDEA.
2. Select **Open**.
3. Locate the cloned `KickStartGym` project folder.
4. Allow IntelliJ IDEA to load and synchronize the Maven dependencies.

### 3. Configure the Project

Make sure your Project SDK is configured to use JDK 27.

Wait for Maven to finish downloading the required dependencies.

### 4. Run the Application

Run the main JavaFX application through IntelliJ IDEA's Maven configuration.

Alternatively, if the JavaFX Maven plugin is configured, use:

```bash
mvn javafx:run
```

## Project Structure

```text
KickStartGym/
├── src/
│   └── main/
│       ├── java/
│       │   └── kickstartgym/
│       │       ├── controllers/
│       │       ├── services/
│       │       ├── utils/
│       │       └── ...
│       │
│       └── resources/
│           ├── fxml/
│           │   └── user/
│           ├── i18n/
│           │   ├── messages_en.properties
│           │   └── messages_fil.properties
│           ├── css/
│           └── ...
│
├── pom.xml
└── README.md
```

*Note: The folder structure above is a simplified representation of the application.*

## Database

KickStartGym uses SQLite for local data storage.

The application works with data related to:

- User accounts
- Email verification
- Memberships
- Attendance
- Payments
- User preferences

Database initialization is handled by the application.

## Localization

The application supports two languages:

- English
- Filipino

Language resources are stored in the `i18n` resource directory using Java properties files. The selected language can be changed through the application's settings.

## Development

KickStartGym follows a modular development approach, separating user interface files, application logic, services, and utility classes.

FXML is used to define the interface, while Java controllers handle user interactions and application behavior.

## License

This project is developed for educational and development purposes.
