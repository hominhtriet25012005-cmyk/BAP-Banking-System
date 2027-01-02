package com.bap.bank.shared.error;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Chuẩn hóa lỗi của framework và lỗi REST ngoài dự kiến theo định dạng công khai RFC 9457. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BapDomainException.class)
    ResponseEntity<ProblemDetail> handleDomain(BapDomainException exception, HttpServletRequest request) {
        return ResponseEntity.status(exception.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem(exception.getStatus(), URI.create(request.getRequestURI()),
                        exception.getErrorCode(), exception.getDetail()));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // Thông báo kiểm tra dữ liệu có thể chèn giá trị bị từ chối, kể cả thông tin đăng nhập.
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), "Invalid value."));
        ServletWebRequest servletRequest = (ServletWebRequest) request;
        ProblemDetail problem = problem(status, URI.create(servletRequest.getRequest().getRequestURI()));
        problem.setProperty("errors", errors);
        return createResponseEntity(problem, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        // Giữ các tiêu đề phản hồi của framework như Allow và thay phần chi tiết có thể chứa dữ liệu nhạy cảm.
        ServletWebRequest servletRequest = (ServletWebRequest) request;
        ProblemDetail problem = body instanceof ProblemDetail candidate && candidate.getProperties() != null
                && candidate.getProperties().containsKey("errorCode") ? candidate
                : problem(status, URI.create(servletRequest.getRequest().getRequestURI()));
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return super.createResponseEntity(problem, responseHeaders, status, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception exception, HttpServletRequest request) {
        // Để Spring Security gửi phản hồi và ghi nhật ký cho yêu cầu bị từ chối ở cấp controller hoặc phương thức.
        if (exception instanceof AccessDeniedException denied) {
            throw denied;
        }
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
        return problem(status, instance, code, detail);
    }

    private static ProblemDetail problem(HttpStatusCode status, URI instance, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("https://bap-bank.local/problems/"
                + code.toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setInstance(instance);
        problem.setProperty("errorCode", code);
        problem.setProperty("timestamp", Instant.now().toString());
        return problem;
    }
}
