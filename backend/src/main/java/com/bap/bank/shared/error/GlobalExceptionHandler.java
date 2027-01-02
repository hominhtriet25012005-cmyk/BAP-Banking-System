package com.bap.bank.shared.error;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Normalizes framework and unexpected REST errors to the public RFC 9457 contract. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        // Preserve framework headers such as Allow, while replacing potentially sensitive details.
        ServletWebRequest servletRequest = (ServletWebRequest) request;
        ProblemDetail problem = problem(status, URI.create(servletRequest.getRequest().getRequestURI()));
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return super.createResponseEntity(problem, responseHeaders, status, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception exception, HttpServletRequest request) {
        LOG.error("Unexpected API error", exception);
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem(status, URI.create(request.getRequestURI())));
    }

    public static ProblemDetail problem(HttpStatusCode status, URI instance) {
        String code = switch (status.value()) {
            case 400 -> "VALIDATION_ERROR";
            case 401 -> "UNAUTHORIZED";
            case 403 -> "ACCESS_DENIED";
            case 404 -> "RESOURCE_NOT_FOUND";
            case 500 -> "INTERNAL_ERROR";
            default -> "HTTP_" + status.value();
        };
        HttpStatus standardStatus = HttpStatus.resolve(status.value());
        String detail = status.is5xxServerError() ? "The server could not complete the request."
                : standardStatus != null ? standardStatus.getReasonPhrase() : "The request failed.";
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("https://bap-bank.local/problems/"
                + code.toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setInstance(instance);
        problem.setProperty("errorCode", code);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
