package com.skillbuilder.web;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** A 400 problem detail that lists the failing fields under "errors". */
public class InvalidFieldsException extends ErrorResponseException {

    public record FieldError(String field, String message) {
    }

    private InvalidFieldsException(ProblemDetail problem) {
        super(HttpStatus.BAD_REQUEST, problem, null);
    }

    public static void throwIfAny(List<FieldError> errors) {
        if (!errors.isEmpty()) {
            throw of(errors, Map.of());
        }
    }

    /** @param details further properties of the problem */
    public static InvalidFieldsException of(List<FieldError> errors, Map<String, Object> details) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Some fields are not valid.");
        problem.setProperty("errors", errors);
        details.forEach(problem::setProperty);
        return new InvalidFieldsException(problem);
    }
}
