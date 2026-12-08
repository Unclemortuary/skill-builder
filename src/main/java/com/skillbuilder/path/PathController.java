package com.skillbuilder.path;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The signed-in user's learning path. SecurityConfig requires a session for every /api path. */
@RestController
class PathController {

    private final PathService paths;

    PathController(PathService paths) {
        this.paths = paths;
    }

    @GetMapping("/api/path")
    LearningPath path(@AuthenticationPrincipal Jwt jwt) {
        return paths.find(UUID.fromString(jwt.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no goal yet."));
    }
}
