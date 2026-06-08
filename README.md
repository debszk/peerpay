# PeerPay

PeerPay is a desktop application for managing shared expenses and financial obligations between friends. It provides role-based authentication, user management, friend requests, transactions, notifications, and a calendar for tracking payment deadlines.

The project is built with Java, uses JavaFX for the graphical interface, and stores its main data in MySQL through Hibernate/JPA.

## Features

### User

- Account registration and authentication
- Personal profile with name, phone number, bank, masked IBAN, and profile picture
- Friend and friend request management
- Creation of financial obligations between users
- Acceptance, rejection, and payment confirmation
- Transaction history
- Monthly and weekly calendar for payment deadlines
- Notifications for requests, payments, and due dates

### Administrator

- View and manage users
- Manage accounts and roles (`ADMIN` / `USER`)
- Manage obligations and update their statuses
- Integrated SQL console
- Local JSON and binary data import/export

## Technologies

- Java 21
- JavaFX 22
- Maven
- MySQL 8
- Hibernate ORM / Jakarta Persistence
- Gson
- JUnit 5

## Requirements

The following tools are required to run the project:

- JDK 21
- Maven 3.9 or a compatible version
- MySQL Server 8
- A Java IDE such as IntelliJ IDEA, Eclipse, or VS Code (optional)

Verify the installations:

```bash
java -version
mvn -version
mysql --version
```

## Database Setup

1. Start the MySQL server.
2. Connect using an account that can create databases and users:

```bash
mysql -u root -p
```

3. For a quick local setup, run:

```sql
CREATE DATABASE IF NOT EXISTS peerpay
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'peerpay_user'@'localhost'
    IDENTIFIED BY 'pass';

GRANT ALL PRIVILEGES ON peerpay.* TO 'peerpay_user'@'localhost';
FLUSH PRIVILEGES;
```

The default configuration is located at:

```text
src/main/resources/application.properties
```

Default values:

```properties
db.url=jdbc:mysql://localhost:3306/peerpay?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
db.user=peerpay_user
db.pass=pass
db.ddl=update
```

Update `application.properties` if you use different database credentials. Hibernate automatically creates or updates the required tables when the application starts.

## Running the Application

From the project's root directory, run:

```bash
mvn clean javafx:run
```

The following administrator account is automatically created on the first launch:

```text
Username: admin
Password: admin
```

Regular users can create an account from the login screen.

## Testing

Run the tests with:

```bash
mvn test
```

The project includes tests for models, validation, packaged resources, and MySQL privileges.

The tests in `DbPrivilegesTest` use dedicated MySQL accounts defined directly in the test class. These accounts must be configured separately for the complete test suite to run.

## Project Structure

```text
peerpay/
|-- src/main/java/com/peerpay/
|   |-- model/          # Domain entities and objects
|   |-- net/            # Client and server used by the SQL console
|   |-- storage/        # JSON, binary, and database persistence
|   |-- ui/             # JavaFX user interface
|   `-- util/           # Configuration and validation utilities
|-- src/main/resources/
|   |-- application.properties
|   |-- peerpay.css
|   `-- roles.sql
|-- src/test/java/      # JUnit tests
`-- pom.xml
```

## Data Persistence

The main application data is stored in MySQL. The application can also save local copies in the `data/` directory:

- `peerpay.json`
- `peerpay.bin`
- `.bak` files created before overwriting existing data

The default directory and storage format can be changed in `application.properties`.

## Security Notes

This project is intended for local development and demonstrations. Before using it in a production environment:

- Change the default `admin` password
- Do not store MySQL passwords in the repository
- Store user passwords as secure hashes
- Restrict the MySQL user's privileges
- Protect or remove the SQL console and the server running on port `5555`

## License

This project does not currently include an explicit license.
