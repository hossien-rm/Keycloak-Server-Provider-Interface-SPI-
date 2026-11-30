package com.example.config.keycloak;

import java.util.List;
import org.keycloak.Config;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel.Requirement;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;

public final class EmailDomainAuthenticatorFactory implements AuthenticatorFactory {
    public static final String PROVIDER_ID = "email-domain-authenticator";
    private static final Authenticator AUTHENTICATOR = new EmailDomainAuthenticator();

    @Override
    public Authenticator create(KeycloakSession session) {
        return AUTHENTICATOR;
    }

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "Email domain check";
    }

    @Override
    public String getHelpText() {
        return "Blocks login when the user's email domain matches the configured domain.";
    }

    @Override
    public String getReferenceCategory() {
        return "email-domain";
    }

    @Override
    public boolean isConfigurable() {
        return true;
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        ProviderConfigProperty property = new ProviderConfigProperty();
        property.setName(EmailDomainAuthenticator.BLOCKED_DOMAIN);
        property.setLabel("Blocked email domain");
        property.setType(ProviderConfigProperty.STRING_TYPE);
        property.setHelpText("One domain without @, for example block.com. Matching is exact and case-insensitive.");
        return List.of(property);
    }

    @Override
    public Requirement[] getRequirementChoices() {
        return new Requirement[]{Requirement.REQUIRED, Requirement.DISABLED};
    }

    @Override
    public boolean isUserSetupAllowed() {
        return false;
    }

    @Override
    public void init(Config.Scope config) {
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
    }

    @Override
    public void close() {
    }
}
