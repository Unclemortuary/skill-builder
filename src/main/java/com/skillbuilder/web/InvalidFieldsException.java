package com.skillbuilder.web;

import java.util.List;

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
        if (errors.isEmpty()) {
            return;
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Some fields are not valid.");
        problem.setProperty("errors", errors);
        throw new InvalidFieldsException(problem);
    }
}
