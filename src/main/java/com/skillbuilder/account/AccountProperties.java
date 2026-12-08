package com.skillbuilder.account;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param appUrl        address that login links point to
 * @param jwtKey        base64 key that signs the session, from JWT_KEY
 * @param secureCookie  whether the browser may send the session cookie over HTTPS only
 * @param loginLinkFile where login links are written for scripts/login-link.sh, if anywhere
 */
@ConfigurationProperties("skillbuilder")
record AccountProperties(
        String appUrl,
        String jwtKey,
        @DefaultValue("true") boolean secureCookie,
        Path loginLinkFile) {
}
