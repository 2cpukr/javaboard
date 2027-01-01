package com.javaboard.security.social;

import com.javaboard.security.SignedInWith;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * All {@link SocialProvider} beans, in their {@code @Order}, and the client registrations of those that are enabled:
 * configured (credentials set) and allowed by administrators ({@link SocialLoginSettings}). Spring Security's OAuth2
 * login reads them here, so a provider turned off cannot start or finish a sign-in. Templates list the buttons with
 * {@code ${@socialProviders.enabled()}}; with no provider enabled there are none and the SNS section is hidden.
 */
@Component("socialProviders")
public class SocialProviders implements ClientRegistrationRepository {

    private final List<SocialProvider> providers;
    private final SocialLoginSettings settings;

    public SocialProviders(List<SocialProvider> providers, SocialLoginSettings settings) {
        this.providers = List.copyOf(providers);
        this.settings = settings;
    }

    /** The providers people can sign in with now (configured and allowed). */
    public List<SocialProvider> enabled() {
        return providers.stream().filter(this::isEnabled).toList();
    }

    /** Any known provider by id, enabled or not (an existing link stays listed after its provider is turned off). */
    public Optional<SocialProvider> find(String id) {
        return providers.stream().filter(provider -> provider.id().equals(id)).findFirst();
    }

    /** The name shown for a provider id; the id itself for one that no longer exists. */
    public String label(String id) {
        return find(id).map(SocialProvider::label).orElse(id);
    }

    /** What a member signed in with, as shown: "아이디" or the SNS's name; {@code null} when it was not kept ({@link SignedInWith}). */
    public String signInLabel(String method) {
        return method == null ? null : SignedInWith.USERNAME.equals(method) ? "아이디" : label(method);
    }

    @Override
    public ClientRegistration findByRegistrationId(String registrationId) {
        return find(registrationId).filter(this::isEnabled).flatMap(SocialProvider::registration).orElse(null);
    }

    private boolean isEnabled(SocialProvider provider) {
        return provider.registration().isPresent() && settings.allows(provider.id());
    }
}
