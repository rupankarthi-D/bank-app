# SecureBank / bank-app — Eclipse Maven Setup

## Requirements
- Eclipse IDE for Java Developers (with Maven / m2e support)
- JDK 17 or newer
- Maven dependencies downloaded by Eclipse
- MySQL only if you intend to use the JDBC repository / database schema

## Import into Eclipse
1. Extract this ZIP to a normal folder, for example `C:\\Users\\<you>\\eclipse-workspace\\bank-app`.
2. In Eclipse choose **File → Import → Maven → Existing Maven Projects**.
3. Browse to the extracted `bank-app` folder (the folder containing `pom.xml`).
4. Select the project and click **Finish**.
5. Right-click the project → **Maven → Update Project…** → select **Force Update of Snapshots/Releases** if dependencies do not resolve.
6. Ensure **Project → Properties → Java Compiler** uses Java 17 or newer.
7. Run `src/main/java/com/example/bank/BankWebApplication.java` as **Java Application**.
8. Open `http://localhost:8080/` in your browser.

## Frontend demo
The frontend API client defaults to **mock mode**. This lets you demonstrate the login/dashboard/accounts/transfers/reports UI without a live database. Use the sample login shown in `src/main/resources/static/js/fixtures.js` / the mock login logic (the mock password is `alice123`). Mock-mode changes are held in browser memory and are not saved to MySQL.

## MySQL notes
- The JDBC configuration in `DatabaseConfig.java` connects to `jdbc:mysql://localhost:3306/bank` as user `root` and reads the password from the `DB_PASSWORD` environment variable.
- Create the `bank` database and its base tables before running JDBC-backed code.
- `sql/schema_v4.sql` is an ALTER script, not a complete database creation script; run it only after the base `customer`, `account`, and `transaction` tables exist and after checking that the columns it adds are not already present.
- Do not commit database passwords to source control.

## Troubleshooting
- **Port 8080 is busy:** change `server.port` in `src/main/resources/application.properties`.
- **Maven dependencies are red:** right-click project → Maven → Update Project.
- **Java version error:** set Eclipse's Installed JRE and project compiler to JDK 17+.
- **Blank page / JavaScript errors:** open browser DevTools (F12) → Console and check the error. Open the app through `http://localhost:8080/`, not by double-clicking the HTML file.

## Important scope note
This ZIP preserves your uploaded frontend, Java banking classes, documentation, and SQL schema and makes the Maven setup use Spring Boot 3.3.0 with the standard Spring Web starter. The frontend demo uses mock mode by default; a production-ready live banking integration still requires API controller endpoints, authentication/session handling, schema verification, and security testing. Do not use demo credentials or this sample app for real money or real customer data.
