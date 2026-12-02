# Keycloak email domain authenticator

A small Java SPI that rejects browser logins when the user's email domain matches an administrator-configured domain. The demo blocks `block.com`. The domain is stored in Keycloak's authenticator configuration, not in the Java code.

Keycloak includes a range of different authentication mechanisms: kerberos, password, otp and others. These mechanisms may not meet all of your requirements and you may want to plug in your own custom ones. Keycloak provides an authentication SPI that you can use to write new plugins. The Admin Console supports applying, ordering, and configuring these new mechanisms.

# Implementing an SPI

To implement an SPI you need to implement its ProviderFactory and Provider interfaces. You also need to create a service configuration file.

## Requirements

- JDK 21 or newer, Maven 4
- Keycloak is version to **26.8.2**
- Port 8080 available.

## Build and run

```sh
mvn clean verify
docker compose up -d
docker compose logs -f keycloak
```

The build creates `target/email-domain-authenticator.jar`. Compose mounts this file read-only at `/opt/keycloak/providers/email-domain-authenticator.jar`. Build before starting Docker; Compose intentionally fails if the JAR is missing. `start-dev` discovers the provider at startup. No Spring Boot application or executable/fat JAR is needed; Keycloak supplies the SPI dependencies.

This Compose setup does not import a realm JSON file. Create the realm, users, flow, and authenticator configuration from the Admin Console using the steps below.

The file `docker/email-domain-demo-realm.json` is a reference only; Compose does not mount or import it. Existing realms and users remain in the named volume after a restart. If you previously imported the demo, select the existing realm and edit its users and flow instead of creating duplicates.


## Test in the browser

1. Open `http://localhost:8080/realms/email-domain-demo/account/` in a browser.
2. After creating the accounts below in the Admin Console, sign in using the passwords you assigned.

| Username | Email | Expected result |
| --- | --- | --- |
| `blocked` | `blocked@block.com` | HTTP 403 error page: "Access with this email domain is not allowed." |
| `allowed` | `allowed@example.com` | Account console opens successfully |

Use a fresh private window or log out between accounts so an existing session does not select the previous user. Invalid passwords are still rejected by Keycloak before this provider runs.

## Configure everything from Admin Console

1. Build and start Keycloak with `mvn package` and `docker compose up -d --force-recreate keycloak`.
2. Open `http://localhost:8080/admin/` and sign in with `admin` / `admin`.
3. Click **Create realm**, enter `email-domain-demo`, and save.
4. In the **email-domain-demo** realm, open **Users → Add user**. Enter username `blocked`, email `blocked@block.com`, and first and last names. Save the user and ensure it is enabled. Under **Credentials → Set password**, enter and confirm a password, turn off **Temporary**, and save. Repeat for username `allowed` with email `allowed@example.com`, including names and a password.
5. Open **Authentication → Flows**. Use **Create flow**, choose **Basic flow**, and name it `browser-email-domain`.
6. Open the new flow. Use **Add sub-flow**, create a **Basic flow** named `identify-user`, and set it to **Required**. Inside it, add **Cookie** as **Alternative** and add a second **Basic flow** named `login-form` as **Alternative**. Open `login-form`, add **Username Password Form**, and set it to **Required**.
7. Return to `browser-email-domain`, choose **Add execution**, search for **Email domain check**, add it, and set it to **Required**.
8. Open the execution's settings menu, choose **Configure**, enter `block.com` in **Blocked email domain**, and save.
9. On the `browser-email-domain` flow page, open **Action → Bind flow**, select **Browser flow**, and save.
10. Test from a private window at `http://localhost:8080/realms/[realm-name]/account/`. The blocked user must be rejected; the allowed user must sign in.

If the UI labels differ slightly, the required structure is: a required user-identification sub-flow containing Cookie and Username Password Form alternatives, followed by the required **Email domain check** execution. The provider appears only after Keycloak starts with the built JAR mounted in `/opt/keycloak/providers`.

## Change the domain in Admin Console

1. Open `http://localhost:8080/admin/` and sign in with `admin` / `admin`.
2. Select the **[realm-name]** realm.
3. Go to **Authentication → Flows → [ flow-name ]**.
4. On the **Email domain check** execution, open its configuration using the settings/action menu.
5. Edit **Blocked email domain** (for example, `example.com`) and save.
6. Start a new login. Now `allowed` is rejected and `blocked` can sign in. No rebuild or restart is required.

Enter a single domain without `@`, a URL, or a comma-separated list. Matching ignores case and surrounding whitespace, but is exact: blocking `block.com` does not block `sub.block.com` or `notblock.com`.

To test SSO, first sign in as `allowed`, change the blocked domain to `example.com`, then initiate another login in the same browser. The check also runs after the Cookie authenticator identifies the user. An already-issued token or already-open application session is not revoked by this provider.

## How the browser flow works

```text
browser-email-domain
├── identify-user                         REQUIRED
│   ├── Cookie                           ALTERNATIVE
│   └── login-form                       ALTERNATIVE
│       └── Username Password Form       REQUIRED
└── Email domain check                   REQUIRED
```

The user must be identified before reading their email. Grouping the cookie and form alternatives inside a required subflow ensures the final required domain check runs for both password and SSO logins. Do not put the check only inside the password form subflow, or mix it as a required execution beside top-level cookie alternatives.


## Implementation and error handling

- `EmailDomainAuthenticator` reads the identified `UserModel` and `AuthenticatorConfigModel` from `AuthenticationFlowContext`. Matching domains terminate authentication with an access-denied error and a readable HTTP 403 page; other domains call `context.success()`.
- A missing user or missing/blank domain configuration returns a readable error and denies login instead of silently bypassing the check. Users without an email pass because there is no matching domain; Keycloak remains responsible for email/profile validation.
- `EmailDomainAuthenticatorFactory` exposes the domain as a `ProviderConfigProperty`. Its stateless authenticator can be shared safely; no session or user data is cached. The `KeycloakSession` supplied by the factory is not retained; request data comes from the flow context.
- `META-INF/services/org.keycloak.authentication.AuthenticatorFactory` registers the factory for Keycloak discovery.

## Rebuild, stop, and reset

After changing Java code, run `docker compose stop keycloak`, `mvn clean verify`, then `docker compose up -d --force-recreate keycloak` to load the new JAR.

`docker compose down` stops the server and preserves its named data volume. Editing the reference JSON does not change your realm; manage users and flows in the Admin Console.

For a clean demo, run `docker compose down -v` and then `docker compose up -d`. **This deletes all data in this Compose project's Keycloak volume.**

If Docker reports `bind source path does not exist` for the provider JAR, run `mvn package` and then `docker compose up -d --force-recreate keycloak`. Docker needs the host JAR on every startup. `mvn clean` removes it, use `mvn package` to recreate it.

If the provider is missing from the console, check the startup logs and confirm the JAR was built before Compose started. If login reports a missing configuration, configure the required execution in the selected realm. If port 8080 is occupied, change the host port in Compose and use that port in browser URLs.


## References

- Service Provider Interfaces: `https://www.keycloak.org/docs/latest/server_development/` (Authenticator SPI and packaging).
- Configuring providers: `https://www.keycloak.org/server/configuration-provider` (configuration keycloak).
- Sample SPI: `https://github.com/DanieleSalvalaglio/Keycloak-custom-auth-spi` (Example of SPI in github).


