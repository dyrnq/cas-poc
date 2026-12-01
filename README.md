# Solon CAS SSO PoC

A runnable proof of concept for Central Authentication Service (CAS) authentication and single sign-on (SSO) using Solon and pac4j.

The Docker Compose environment starts four services:

| Service        | URL or port                        | Purpose                                        |
| -------------- | ---------------------------------- | ---------------------------------------------- |
| MySQL          | `localhost:3306`                   | Stores CAS users and BCrypt password hashes    |
| CAS Server     | `http://localhost:12388/cas/login` | Authenticates users and issues service tickets |
| Solon client 1 | `http://localhost:18080/login`     | First CAS-protected web application            |
| Solon client 2 | `http://localhost:28080/login`     | Second application used to demonstrate SSO     |

CAS authenticates against MySQL. The default demonstration credentials are:

```text
Username: casuser
Password: Mellon
```

## Technology Stack

- Java 17 bytecode
- Solon 4.2.0
- pac4j-cas 6.7.0
- JCasbin 1.99.0
- JCasbin JDBC Adapter 2.13.0
- MySQL Connector/J 9.7.0
- Spotless Maven Plugin 3.12.0 with Google Java Format 2.0.0
- Apereo CAS 6.2.4 with JDBC authentication
- MySQL 8.0
- Maven multi-module build
- Docker Compose

CAS runs over HTTP for local demonstration purposes. Do not use this configuration in production.

## Project Structure

```text
.
├── pom.xml                         # Parent POM and shared dependency management
├── mvnw / mvnw.cmd                 # Maven Wrapper launchers
├── .mvn/wrapper/                   # Maven 3.9.9 distribution configuration
├── .github/workflows/e2e.yml       # GitHub Actions E2E pipeline
├── scripts/e2e_test.py             # Browser-equivalent CAS and SSO checks
├── cas-poc-web/
│   ├── pom.xml                     # Solon web module
│   └── src/                        # Solon application and pac4j adapters
├── Dockerfile                      # Multi-stage Solon image build
├── docker-compose.yml              # MySQL, CAS, and two Solon clients
└── docker/
    ├── cas/
    │   ├── Dockerfile              # CAS image with JSON registry and JDBC support
    │   ├── config/cas.properties   # HTTP, TGC, registry, and JDBC settings
    │   ├── services/               # Registered CAS client callbacks
    │   └── ui/                     # Custom CAS login template and stylesheet
    └── mysql/init/
        ├── 01-cas-users.sql        # User table and initial demonstration account
        └── 02-casbin-rules.sql     # Casbin rule table and initial RBAC policies
```

The same Solon image is used for both clients. Each container has its own port, callback URL, and session cookie name.

## Start the Environment

Requirements:

- Docker Engine
- Docker Compose v2

Run:

```bash
docker compose up -d --build
docker compose ps
```

Compose waits for the MySQL health check before starting CAS. The first startup may take some time while MySQL initializes its data volume and the CAS image downloads its additional modules. Follow the logs if necessary:

```bash
docker compose logs -f mysql cas
```

Open the following URL after CAS is ready:

```text
http://localhost:18080/login
```

## Customize the CAS Login Page

The CAS image replaces the original CAS 6.2.4 `templates/casLoginView.html` template with a Solon-branded version and adds `static/css/poc.css`. The source files are under `docker/cas/ui/WEB-INF/classes/`. The original login form fragment and its hidden workflow fields remain unchanged.

After changing the template or stylesheet, rebuild CAS:

```bash
docker compose up -d --build cas
```

Open `http://localhost:12388/cas/login` to see the custom branding. The E2E suite checks both the rendered template and the stylesheet before testing authentication.

## Verify CAS Authentication

1. Open `http://localhost:18080/login`.
2. Select **使用 CAS 登录**.
3. Enter `casuser` as the username and `Mellon` as the password.
4. CAS queries the `cas_users` table in MySQL and verifies the password with BCrypt.
5. CAS redirects back to `http://localhost:18080/callback` with a service ticket.
6. The Solon application validates the ticket through `http://cas:12388/cas` inside the Docker network.
7. The application stores the pac4j profile in its local Solon session and opens `/index`.

The current profile is available at:

```text
http://localhost:18080/api/profile
```

## Verify SSO Between Two Applications

Use the same browser for both clients:

1. Sign in through `http://localhost:18080/login`.
2. Open `http://localhost:28080/login`.
3. Select **使用 CAS 登录**.
4. CAS should not display the credential form again.
5. CAS issues a new service ticket for the second client.
6. The second client validates that ticket and opens its `/index` page.

The second client still validates its own ticket. SSO prevents repeated credential entry; it does not skip service ticket validation.

A successful second login includes the following CAS attribute:

```json
{
  "isFromNewLogin": "false"
}
```

Both clients use the shared CAS Ticket Granting Cookie (TGC), but their application sessions remain independent:

- Client 1 uses `SOLONID_18080`.
- Client 2 uses `SOLONID_28080`.

Signing out of one client removes only that client's local session. It does not sign the user out of the other client or initiate CAS global logout.

## Application Endpoints

| Method | Path                        | Description                                          |
| ------ | --------------------------- | ---------------------------------------------------- |
| GET    | `/login`                    | Login page                                           |
| GET    | `/sf?client_name=casClient` | Starts the CAS redirect flow                         |
| GET    | `/callback`                 | Validates the CAS ticket and creates a local session |
| GET    | `/index`                    | Protected success page                               |
| GET    | `/api/profile`              | Returns the current pac4j profile as JSON            |
| GET    | `/admin`                    | Requires the Casbin `admin` role                     |
| GET    | `/viewer`                   | Requires the Casbin `viewer` role                    |
| POST   | `/logout`                   | Clears the local application session                 |

## Authorization with Casbin

CAS and Casbin handle separate concerns:

- CAS authenticates the user and returns a pac4j profile.
- The Solon application uses the profile ID as the Casbin subject.
- Casbin evaluates the subject, request path, and HTTP method against an RBAC policy.

The integration is implemented in `CasbinConfig` and `CasController`. The effective authorization call is equivalent to:

```java
casbinEnforcer.enforce(profile.getId(), context.path(), context.method());
```

The RBAC model remains a classpath resource at `cas-poc-web/src/main/resources/casbin/model.conf`. Policies are stored in the MySQL `casbin_rule` table and loaded by `org.casbin:jdbc-adapter` when each application starts.

`docker/mysql/init/02-casbin-rules.sql` creates the table and inserts the demonstration policies:

```csv
p, admin, /admin, GET
p, viewer, /viewer, GET
g, casuser, admin
```

Therefore, after CAS authentication:

- `casuser` receives `200 OK` from `/admin` through the `admin` role.
- `casuser` receives `403 Forbidden` from `/viewer` because the `viewer` role is not assigned.
- Anonymous requests to either endpoint receive `401 Unauthorized`.

Inspect the persisted rules with:

```bash
docker compose exec mysql mysql -ucas -pcas-password cas \
  -e "SELECT id, ptype, v0, v1, v2 FROM casbin_rule ORDER BY id"
```

Changes made through the Enforcer API, such as `addPolicy()` and `removePolicy()`, are persisted by the adapter. Each client keeps its own in-memory Enforcer, so database changes made by SQL or another instance are not automatically visible. Call `loadPolicy()` or restart the client to reload them; a production deployment should use an explicit refresh or notification mechanism.

## Configuration

Default Solon settings are in `cas-poc-web/src/main/resources/app.yml`:

```yaml
server.port: 18080

cas:
  login-url: http://localhost:12388/cas/login
  prefix-url: http://localhost:12388/cas
  callback-url: http://localhost:18080/callback

casbin:
  driver-class: com.mysql.cj.jdbc.Driver
  jdbc-url: jdbc:mysql://localhost:3306/cas?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
  username: cas
  password: cas-password
```

Docker Compose overrides these values for each container. In particular, the containers use `http://cas:12388/cas` as the ticket validation prefix because `localhost` inside a container refers to that container itself.

CAS settings are in `docker/cas/config/cas.properties`:

```properties
server.port=12388
server.ssl.enabled=false

cas.server.name=http://localhost:12388
cas.server.prefix=${cas.server.name}/cas
cas.tgc.secure=false
cas.tgc.same-site-policy=Lax
cas.service-registry.json.location=file:/etc/cas/services

cas.authn.accept.users=
cas.authn.jdbc.query[0].driver-class=com.mysql.cj.jdbc.Driver
cas.authn.jdbc.query[0].url=jdbc:mysql://mysql:3306/cas?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
cas.authn.jdbc.query[0].dialect=org.hibernate.dialect.MySQL57Dialect
cas.authn.jdbc.query[0].user=cas
cas.authn.jdbc.query[0].password=cas-password
cas.authn.jdbc.query[0].sql=SELECT password, disabled FROM cas_users WHERE username = ?
cas.authn.jdbc.query[0].field-password=password
cas.authn.jdbc.query[0].field-disabled=disabled
cas.authn.jdbc.query[0].password-encoder.type=BCRYPT
```

The empty `cas.authn.accept.users` setting disables CAS's built-in static demonstration account. The `mysql` hostname resolves through the Compose network; port `3306` is also published to the host for database inspection.

The registered service definition in `docker/cas/services/SolonCasPoc-10001.json` allows callbacks for both `18080` and `28080`.

## MySQL Authentication and Users

The database connection uses these demonstration settings:

```text
Host: localhost
Port: 3306
Database: cas
Username: cas
Password: cas-password
```

The MySQL root password is `root-password`. These credentials are intentionally simple and must not be reused in production.

`docker/mysql/init/01-cas-users.sql` creates this table:

```sql
CREATE TABLE cas_users (
    username VARCHAR(64) PRIMARY KEY,
    password VARCHAR(100) NOT NULL,
    disabled TINYINT(1) NOT NULL DEFAULT 0
);
```

The initial `casuser` row contains a BCrypt hash of `Mellon`. To inspect the row, run:

```bash
docker compose exec mysql mysql -ucas -pcas-password cas \
  -e "SELECT username, password, disabled FROM cas_users"
```

To add or modify users, insert rows with BCrypt password hashes directly into `cas_users`. Setting `disabled` to `1` prevents that account from authenticating. No CAS restart is needed for ordinary row changes.

MySQL initialization scripts run only when the data directory is empty. Editing the SQL file does not update the existing `mysql-data` volume. For a clean local reset only, the following command deletes all project containers and the database volume:

```bash
docker compose down -v
docker compose up -d --build
```

After changing `docker/cas/config/cas.properties`, restart CAS with `docker compose restart cas`. After changing `docker/cas/Dockerfile`, rebuild it with `docker compose up -d --build cas`.

## Code Formatting

Java sources are formatted with Spotless and Google Java Format. Apply the standard formatting before committing:

```bash
./mvnw spotless:apply
```

Run the format check without changing files:

```bash
./mvnw spotless:check
```

The check is also bound to Maven's `verify` phase and runs in GitHub Actions before the Docker E2E suite.

## End-to-End Tests and CI

Start the Compose environment and run the browser-equivalent E2E suite:

```bash
docker compose up -d --build
python3 scripts/e2e_test.py
```

The script uses only the Python standard library and the Docker Compose CLI. It waits for all HTTP services, checks the persisted Casbin rules in MySQL, and verifies:

- Anonymous, unknown-client, missing-ticket, invalid-ticket, and wrong-password responses.
- JDBC login through CAS on client 18080.
- SSO on client 28080 without a second credential form.
- Database-backed Casbin authorization on both clients.
- Independent local sessions after logging out of one client.

The GitHub Actions workflow in `.github/workflows/e2e.yml` runs `./mvnw clean verify` and then the same E2E suite on every push, pull request, and manual dispatch. It builds all images from scratch, prints container logs on failure, and removes the demonstration containers and database volume after the run.

## Build Without Docker

A local build requires JDK 17 or later. The included Maven Wrapper downloads Maven 3.9.9 automatically, so a separate Maven installation is not required. Use `./mvnw` on Linux/macOS or `mvnw.cmd` on Windows:

```bash
./mvnw clean verify
java -jar cas-poc-web/target/cas-poc-web-1.0.0-SNAPSHOT.jar
```

The application expects CAS at `http://localhost:12388/cas` and MySQL at `localhost:3306` unless the configuration is overridden. Apply both SQL files in `docker/mysql/init` before starting the local JAR.

To add another Maven module, create a child directory with its own `pom.xml` and register the module in the root `pom.xml`.

## Container Operations

```bash
# Show service status
docker compose ps

# Follow all logs
docker compose logs -f

# Restart all services
docker compose restart

# Stop and remove the project containers; MySQL data remains in the named volume
docker compose down

# Inspect MySQL data
docker compose exec mysql mysql -ucas -pcas-password cas
```

## Production Considerations

This project intentionally uses HTTP, demonstration database credentials, local in-memory sessions, and a minimal CAS registry. Before using CAS in production, enable HTTPS, replace the demonstration database credentials, use a suitable shared session or token strategy, protect CAS signing keys, and configure local and global logout according to the application's requirements.
