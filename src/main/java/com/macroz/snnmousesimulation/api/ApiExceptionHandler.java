package com.macroz.snnmousesimulation.api;

import com.macroz.snnmousesimulation.exception.InvalidConfigNameException;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(FileAlreadyExistsException.class)
    public ProblemDetail configAlreadyExists() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Config already exists.");
    }

    @ExceptionHandler(InvalidConfigNameException.class)
    public ProblemDetail invalidConfigName(InvalidConfigNameException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(SnnParseException.class)
    public ProblemDetail invalidConfig(SnnParseException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Config is invalid.");
        problem.setProperty("errors", e.getErrors());
        return problem;
    }

    @ExceptionHandler(NoSuchFileException.class)
    public ProblemDetail configNotFound() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Config not found.");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail unexpectedError(Exception e) {
        logger.error("Unexpected error", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, e.getMessage());
    }
}
