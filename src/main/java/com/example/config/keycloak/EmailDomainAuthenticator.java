package com.example.config.keycloak;

import jakarta.ws.rs.core.Response;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.Authenticator;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

public final class EmailDomainAuthenticator implements Authenticator {
    public static final String BLOCKED_DOMAIN = "blocked-domain";

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        UserModel user = context.getUser();
        if (user == null) {
            deny(context, AuthenticationFlowError.UNKNOWN_USER,
                    "The email domain check must run after user identification.");
            return;
        }

        AuthenticatorConfigModel configuration = context.getAuthenticatorConfig();
        String blockedDomain = configuration == null || configuration.getConfig() == null
                ? null : configuration.getConfig().get(BLOCKED_DOMAIN);
        if (blockedDomain == null || blockedDomain.isBlank()) {
            deny(context, AuthenticationFlowError.INTERNAL_ERROR,
                    "The blocked email domain is not configured. Please contact the administrator.");
            return;
        }

        String email = user.getEmail();
        if (email != null) {
            int separator = email.lastIndexOf('@');
            if (separator >= 0 && email.substring(separator + 1).trim()
                    .equalsIgnoreCase(blockedDomain.trim())) {
                deny(context, AuthenticationFlowError.ACCESS_DENIED,
                        "Access with this email domain is not allowed.");
                return;
            }
        }

        context.success();
    }

    private void deny(AuthenticationFlowContext context, AuthenticationFlowError error, String message) {
        Response response = context.form().setError(message).createErrorPage(Response.Status.FORBIDDEN);
        context.failure(error, response);
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        authenticate(context);
    }

    @Override
    public boolean requiresUser() {
        return true;
    }

    @Override
    public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
        return true;
    }

    @Override
    public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {
    }

    @Override
    public void close() {
    }
}
