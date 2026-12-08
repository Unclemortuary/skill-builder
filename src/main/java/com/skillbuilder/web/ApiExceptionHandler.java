package com.skillbuilder.web;

import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns errors thrown by controllers into ProblemDetail responses. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {
}
