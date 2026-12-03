# Nova Bank

Nova Bank is a portfolio project for practicing online banking workflows with fictional accounts and demo INR. Create an account, sign in, rename your profile, check your balance, send funds to another account, and view incoming and outgoing transfers. Each new account starts with ₹10,000 in demo funds.

Built with Java 21, Spring Boot 3.5, Spring Security, Spring JDBC, MySQL 8.4, Flyway, and plain HTML, CSS and JavaScript. Spring Boot serves the pages and API from the same app through embedded Tomcat.

## 1. Set up MySQL on Windows

1. Install **MySQL Community Server 8.4 LTS** and start its Windows service. MySQL Workbench is a graphical client you can use to run the setup script. Use the MySQL Command Line Client if you prefer.
2. Open Workbench, connect to your local MySQL server as **root**, then open and execute **all** of `database/local-setup.sql` using **File → Open SQL Script**. This creates the `nova_bank` database and the local user `nova_app`. The example local password is `NovaLocal!2026`. You can change it in the SQL before your first run and set Eclipse to the same value.
3. Leave MySQL running. Flyway will create the tables automatically on the first application start.

If you use the MySQL Command Line Client, log in as root and execute the SQL from the file, or type `SOURCE C:/path/to/NovaBank/database/local-setup.sql` using your extracted path.

## 2. Import and run in Eclipse

1. Extract `NovaBank.zip`. Look for the **NovaBank** folder containing `pom.xml`.
2. Install **JDK 21**. In Eclipse, choose **Window → Preferences → Java → Installed JREs → Add → Standard VM** and select the JDK 21 folder. Under **Installed JREs → Execution Environments**, select **JavaSE-21** and associate the installed JDK. Eclipse itself can keep using its existing Java installation.
3. Choose **File → Import → Maven → Existing Maven Projects**. Select **NovaBank** as the root directory, tick `pom.xml`, and click **Finish**. Wait for Maven to download the dependencies. If imports stay red, right-click the project and choose **Maven → Update Project**.
4. Open `src/main/java/com/novabank/NovaBankApplication.java`. Choose **Run → Run Configurations → Java Application → New**. Select project `nova-bank` (or the imported project name) and main class `com.novabank.NovaBankApplication`. In the **JRE** tab, select JDK 21 if the configuration uses another Java version.
5. In **Environment**, click **New**. Set the name to `DB_PASSWORD` and the value to `NovaLocal!2026` or your chosen local password. If your MySQL host or port differs from the default, also add `DB_URL` with a value such as `jdbc:mysql://localhost:3307/nova_bank`. The default `DB_USER` is `nova_app`.
6. Click **Apply → Run**. When the console shows `Started NovaBankApplication`, open [http://localhost:8080](http://localhost:8080). The same run configuration will appear in Eclipse's **Run** history.

Use the address above to open the frontend through Spring Boot. The Eclipse Servers view and your separately installed Tomcat are unnecessary for this project. You can edit the HTML, CSS, and JavaScript in `src/main/resources/static/`. Save changes and refresh the browser. If Eclipse has automatic building disabled, use **Project → Build Project** or restart the app to copy the new resources.

### Common setup errors

| What you see | What to check |
| --- | --- |
| Maven reports `release version 21 not supported` | Use a full JDK 21 in Eclipse and the run configuration. From a terminal, check which JDK `mvn -v` uses. |
| `Communications link failure` | Start MySQL and confirm its port. |
| `Access denied for user 'nova_app'` | Verify `DB_PASSWORD`, run the local setup SQL as root, and confirm the MySQL user exists. `CREATE USER IF NOT EXISTS` preserves the password of an existing user. |
| `Unknown database 'nova_bank'` | Run the local setup script before starting Java. |
| Port 8080 is already in use | Stop the other app or add `PORT=8081` in the same Environment tab and open [http://localhost:8081](http://localhost:8081). |
| Startup works but the browser cannot reach the app | Use the port shown in the Eclipse console. `/api/health` should return `{"status":"up"}`. |
| Flyway prints an upgrade recommendation for MySQL 8.4 | Check that the migration succeeds and the application starts. The environment used to verify this project ran MySQL 8.4. |

## 3. Try it end to end

1. In a normal browser window, register **Alice** with `alice@example.test` and a fictional password of at least 12 characters. Sign in.
2. In a private browser window, register and sign in as **Bala** with `bala@example.test` and a different fictional password. Copy Bala's 12-digit account number, including leading zeroes.
3. From Alice's account, send **250.25** to Bala. Alice should have **₹9,749.75** and a **Sent** entry. Refresh Bala's page to see **₹10,250.25** and a **Received** entry.
4. Try sending more than Alice's balance. The request should be rejected, and both balances and histories should remain the same. Sign out and confirm the dashboard closes.
5. If the browser loses the connection while sending, the button changes to **Retry transfer**. Retrying the same request can return the existing receipt without moving the funds twice.

## 4. Deploy the portfolio demo on Railway

The included Dockerfile builds and runs the same app you launched in Eclipse. You need a Railway account and a GitHub repository for the steps below.

1. Push the extracted **contents of NovaBank** to a GitHub repository. Put `pom.xml` and `Dockerfile` in the repository root. Keep your own database passwords out of Git.
2. Create a Railway project with a **MySQL** service and a service for your **GitHub repository**. Use MySQL 8.4 LTS. The frontend and backend deploy together in the GitHub service.
3. Open **Variables** on the GitHub service and add the following. The references assume the database service is named `MySQL`. Use the correct service name if yours is different.

   | Variable | Value |
   | --- | --- |
   | `DB_URL` | `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}` |
   | `DB_USER` | `${{MySQL.MYSQLUSER}}` |
   | `DB_PASSWORD` | `${{MySQL.MYSQLPASSWORD}}` |
   | `SECURE_COOKIE` | `true` |

4. Set the app's healthcheck path to `/api/health`. Apply changes and deploy. Leave the database private. The app uses Railway's injected `PORT`, and Flyway creates the tables in the provisioned database.
5. In the **app service**, open **Settings → Networking → Public Networking → Generate Domain**. Use the resulting **HTTPS** link. Open `/api/health` on that domain and repeat the two-account walkthrough before adding the portfolio link to your résumé.

Use fictional information and demo funds. The app uses in-memory sessions on a single app instance, and a restart will require users to sign in again. The included Dockerfile and setup instructions target a portfolio demo.

Provider docs: [MySQL](https://docs.railway.com/databases/mysql) · [Variables](https://docs.railway.com/variables) · [Dockerfiles](https://docs.railway.com/builds/dockerfiles) · [Healthchecks](https://docs.railway.com/deployments/healthchecks) · [Public networking](https://docs.railway.com/networking/public-networking)

## 5. Source map for the learning phase

| Where | What to trace |
| --- | --- |
| `api/BankController.java` | Request validation and how Spring passes the signed-in user's identity into banking APIs. |
| `service/BankService.java` | Transfer rules, exact money math using `BigDecimal`, and the transaction that commits or rolls back all three changes together. |
| `repository/BankRepository.java` | Bound SQL parameters, ordered row locks, and indexed transaction history. |
| `security/SecurityConfig.java` | Password hashing, session-based login, route access, and CSRF protection. |
| `db/migration/V1__create_banking_tables.sql` | Foreign keys, uniqueness, positive transfer amounts, and nonnegative balances. |
| `static/app.js` | Fetch calls, CSRF headers, and reuse of a transfer request ID when retrying. |

Start with `POST /api/transfers`. Trace it from the transfer form to the controller, then to the service and repository. Watch how the sender is taken from the session, how both accounts are locked before money moves, and how MySQL rolls back the changes if a later statement fails.

### REST API

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/health` | Check app and database readiness |
| GET | `/api/csrf` | Obtain a CSRF header name and token |
| POST | `/api/register` | Register with JSON containing `displayName`, `email`, and `password` |
| POST | `/api/login` | Start a session using URL-encoded `email` and `password` |
| POST | `/api/logout` | End the session |
| GET | `/api/account` | View the signed-in customer's account and balance |
| PATCH | `/api/account` | Update the signed-in customer's `displayName` |
| POST | `/api/transfers` | Transfer demo funds using `recipientAccount`, `amount`, and a client-generated UUID `requestId` |
| GET | `/api/transfers` | List the signed-in account's latest transfers, with optional `beforeId` for the next page |

If you use Postman, send each write with the current CSRF header and the corresponding session cookie. Fetch a new token after sign-in. Account and transfer endpoints use the signed-in customer's session to identify the account.
