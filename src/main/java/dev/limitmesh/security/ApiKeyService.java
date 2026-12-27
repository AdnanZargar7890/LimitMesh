package dev.limitmesh.security;

import dev.limitmesh.config.SecurityConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class ApiKeyService {

    private final SecurityConfiguration securityConfiguration;

    @Autowired
    public ApiKeyService(SecurityConfiguration securityConfiguration) {
        this.securityConfiguration = securityConfiguration;
    }

    /**
     * Validates an API key if API key authentication is enabled
     * @param apiKey the API key to validate
     * @return true if the API key is valid or if API key authentication is disabled, false otherwise
     */
    public boolean isValidApiKey(String apiKey) {
        return !securityConfiguration.getApiKeys().isEnabled()
            || StringUtils.hasText(apiKey)
            && securityConfiguration.getApiKeys().getValidKeys().contains(apiKey);
    }

    /**
     * Checks if API key authentication is required
     * @return true if API key authentication is enabled
     */
    public boolean isApiKeyRequired() {
        return securityConfiguration.getApiKeys().isEnabled();
    }
}
