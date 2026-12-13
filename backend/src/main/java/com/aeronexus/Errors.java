package com.aeronexus;

import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

class Rejection extends RuntimeException {

    final int status;

    Rejection(int status, String message) {
        super(message);
        this.status = status;
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new Rejection(400, message);
    }

    static void ensure(boolean condition, String message) {
        if (!condition) throw new Rejection(409, message);
    }
}

@RestControllerAdvice
class Errors extends ResponseEntityExceptionHandler {

    @ExceptionHandler(Rejection.class)
    ProblemDetail rejected(Rejection e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(e.status), e.getMessage());
    }

    @ExceptionHandler({ DuplicateKeyException.class, ConcurrencyFailureException.class })
    ProblemDetail conflict(Exception e) {
        return ProblemDetail.forStatusAndDetail(
            HttpStatus.CONFLICT,
            "This record changed. Refresh and try again."
        );
    }
}
