package com.example.keycloak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.config.keycloak.EmailDomainAuthenticator;
import com.example.config.keycloak.EmailDomainAuthenticatorFactory;
import jakarta.ws.rs.core.Response;
import java.util.Map;
import java.util.ServiceLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.UserModel;

class EmailDomainAuthenticatorTest {
    private final EmailDomainAuthenticator authenticator = new EmailDomainAuthenticator();
    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);
    private final UserModel user = mock(UserModel.class);
    private final LoginFormsProvider form = mock(LoginFormsProvider.class);
    private final Response response = mock(Response.class);

    @BeforeEach
    void setUp() {
        when(context.getUser()).thenReturn(user);
        when(context.form()).thenReturn(form);
        when(form.setError(anyString())).thenReturn(form);
        when(form.createErrorPage(Response.Status.FORBIDDEN)).thenReturn(response);
        configureDomain("block.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"user@block.com", "user@BLOCK.COM", " user@block.com "})
    void rejectsBlockedDomain(String email) {
        when(user.getEmail()).thenReturn(email);

        authenticator.authenticate(context);

        verify(context).failure(AuthenticationFlowError.ACCESS_DENIED, response);
        verify(form).setError("Access with this email domain is not allowed.");
        verify(context, never()).success();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"user@example.com", "user@sub.block.com", "user@notblock.com",
            "user@block.com.example.com", "block.com@example.com", "no-domain"})
    void allowsOtherDomainsAndMissingEmail(String email) {
        when(user.getEmail()).thenReturn(email);

        authenticator.authenticate(context);

        verify(context).success();
        verify(context, never()).failure(any(), any());
    }

    @Test
    void usesAdminConfiguration() {
        configureDomain(" EXAMPLE.COM ");
        when(user.getEmail()).thenReturn("user@example.com");

        authenticator.authenticate(context);

        verify(context).failure(AuthenticationFlowError.ACCESS_DENIED, response);
    }

    @Test
    void readsConfigurationAgainOnNextLogin() {
        when(user.getEmail()).thenReturn("user@block.com");
        authenticator.authenticate(context);
        configureDomain("example.com");

        authenticator.authenticate(context);

        verify(context).failure(AuthenticationFlowError.ACCESS_DENIED, response);
        verify(context).success();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void rejectsMissingOrBlankConfiguration(String domain) {
        if (domain == null) {
            when(context.getAuthenticatorConfig()).thenReturn(null);
        } else {
            configureDomain(domain);
        }

        authenticator.authenticate(context);

        verify(context).failure(AuthenticationFlowError.INTERNAL_ERROR, response);
        verify(context, never()).success();
    }

    @Test
    void rejectsMissingConfigurationKey() {
        AuthenticatorConfigModel configuration = new AuthenticatorConfigModel();
        configuration.setConfig(Map.of());
        when(context.getAuthenticatorConfig()).thenReturn(configuration);

        authenticator.authenticate(context);

        verify(context).failure(AuthenticationFlowError.INTERNAL_ERROR, response);
    }

    @Test
    void rejectsMissingUser() {
        when(context.getUser()).thenReturn(null);

        authenticator.authenticate(context);

        verify(context).failure(AuthenticationFlowError.UNKNOWN_USER, response);
        verify(context, never()).success();
    }

    @Test
    void registersFactoryAndExposesConfiguration() {
        AuthenticatorFactory factory = ServiceLoader.load(AuthenticatorFactory.class).stream()
                .filter(provider -> provider.type() == EmailDomainAuthenticatorFactory.class)
                .findFirst().orElseThrow().get();

        assertEquals("email-domain-authenticator", factory.getId());
        assertTrue(factory.isConfigurable());
        assertEquals(EmailDomainAuthenticator.BLOCKED_DOMAIN, factory.getConfigProperties().getFirst().getName());
        assertSame(factory.create(null), factory.create(null));
        assertTrue(factory.create(null).requiresUser());
    }

    private void configureDomain(String domain) {
        AuthenticatorConfigModel configuration = new AuthenticatorConfigModel();
        configuration.setConfig(Map.of(EmailDomainAuthenticator.BLOCKED_DOMAIN, domain));
        when(context.getAuthenticatorConfig()).thenReturn(configuration);
    }
}
