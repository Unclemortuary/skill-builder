package com.skillbuilder.account;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import static java.nio.file.StandardOpenOption.APPEND;
import static java.nio.file.StandardOpenOption.CREATE;

/**
 * No email is sent. With the "local" profile the link is added to a file,
 * which scripts/login-link.sh reads.
 */
@Component
class LoginLinkSender {

    private static final Logger log = LoggerFactory.getLogger(LoginLinkSender.class);

    private final Path file;

    LoginLinkSender(AccountProperties properties) {
        this.file = properties.loginLinkFile();
    }

    void send(String email, URI loginLink) {
        if (file == null) {
            log.warn("Login link not delivered: links are only written with the local profile");
            return;
        }
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, email + "\t" + loginLink + "\n", CREATE, APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write the login link to " + file, e);
        }
    }
}
