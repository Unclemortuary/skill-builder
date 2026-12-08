package com.skillbuilder.account;

import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AccountController {

    private final JwtCookie jwtCookie;

    AccountController(JwtCookie jwtCookie) {
        this.jwtCookie = jwtCookie;
    }

    @GetMapping("/api/account")
    Account currentAccount(@AuthenticationPrincipal Jwt jwt) {
        return new Account(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("email"));
    }

    @DeleteMapping("/api/session")
    ResponseEntity<Void> logOut() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, jwtCookie.clear().toString())
                .build();
    }

    /** Valid requests are answered by Spring Security (see SecurityConfig) and never get here. */
    @PostMapping("/api/login-links")
    void rejectInvalidEmail() {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid email address.");
    }
}
