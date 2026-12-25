package com.javaboard.exception;

import com.javaboard.security.UncaughtErrorFilter;
import com.javaboard.service.attachment.AttachmentLimits;
import org.jspecify.annotations.Nullable;
import com.javaboard.service.errorlog.NotFoundCounter;
import com.javaboard.service.errorlog.ServerErrorLog;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.context.request.ServletWebRequest;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class RestExceptionHandler extends ResponseEntityExceptionHandler {

    private final ServerErrorLog serverErrors;
    private final NotFoundCounter notFound;
    private final AttachmentLimits attachmentLimits;

    public RestExceptionHandler(ServerErrorLog serverErrors, NotFoundCounter notFound, AttachmentLimits attachmentLimits) {
        this.serverErrors = serverErrors;
        this.notFound = notFound;
        this.attachmentLimits = attachmentLimits;
    }

    /** A file over the fixed multipart top (UploadSizeFilter refuses most before): 413 with the limit in words, not Spring's English. */
    @Override
    protected @Nullable ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var detail = attachmentLimits.fileTooLarge();
        return handleExceptionInternal(exception, ProblemDetail.forStatusAndDetail(status, detail), headers, status, request);
    }

    /** An address no page or file answers (crawlers probing for weak spots): counted per client address. */
    @Override
    protected @Nullable ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (request instanceof ServletWebRequest servlet) {
            notFound.count(servlet.getRequest());
        }
        return super.handleNoResourceFoundException(exception, headers, status, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            String message = error.getDefaultMessage();
            errors.computeIfAbsent(error.getField(), field -> new ArrayList<>())
                    .add(message != null ? message : "유효하지 않은 값입니다.");
        }

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "요청 필드 검증에 실패했습니다.");
        return handleExceptionInternal(exception, invalid(problem, errors), headers, status, request);
    }

    /** A value of the wrong kind in the address ({@code ?page=abc}), or an address value left out. */
    @Override
    protected @Nullable ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var name = exception instanceof MethodArgumentTypeMismatchException argument ? argument.getName()
                : exception.getPropertyName();
        return wrongValue(exception, name, "값이 올바르지 않습니다.", headers, status, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return wrongValue(exception, exception.getParameterName(), "값이 없습니다.", headers, status, request);
    }

    private @Nullable ResponseEntity<Object> wrongValue(Exception exception, @Nullable String name, String reason,
                                                        HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var problem = ProblemDetail.forStatusAndDetail(status, name == null ? "요청 " + reason : name + " " + reason);
        if (name != null && status.value() == HttpStatus.BAD_REQUEST.value()) {
            invalid(problem, Map.of(name, List.of(reason)));
        }
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "잘못된 요청 본문 형식입니다.");
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "지원하지 않는 Content-Type입니다.");
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    private static ProblemDetail invalid(ProblemDetail problem, Map<String, List<String>> errors) {
        problem.setProperty(ProblemCode.NAME, ProblemCode.INVALID_FIELDS);
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public @Nullable ResponseEntity<Object> handleDataIntegrityViolation(
            DataIntegrityViolationException exception, WebRequest request) {
        HttpStatus status = HttpStatus.CONFLICT;
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "데이터 무결성 제약조건 위반 또는 동시성 충돌이 발생했습니다.");
        return handleExceptionInternal(exception, problem, HttpHeaders.EMPTY, status, request);
    }

    @ExceptionHandler(BusinessException.class)
    public @Nullable ResponseEntity<Object> handleBusinessException(BusinessException exception, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(exception.getStatus(), exception.getMessage());
        problem.setProperty(ProblemCode.NAME, exception.getCode());
        if (!exception.getErrors().isEmpty()) {
            problem.setProperty("errors", exception.getErrors());
        }
        return handleExceptionInternal(exception, problem, HttpHeaders.EMPTY, exception.getStatus(), request);
    }

    @ExceptionHandler(Exception.class)
    public @Nullable ResponseEntity<Object> handleUnexpectedException(Exception exception, WebRequest request) throws Exception {
        // Let Spring Security translate authentication and authorization failures.
        if (exception instanceof AuthenticationException || exception instanceof AccessDeniedException) {
            throw exception;
        }
        // A request that cannot be decoded (?q=%ff) is the request's fault: 400, without an error record or an alert.
        int fault = UncaughtErrorFilter.requestFault(exception);
        if (fault != 0) {
            var status = HttpStatus.valueOf(fault);
            return handleExceptionInternal(exception, ProblemDetail.forStatusAndDetail(status, "요청을 읽을 수 없습니다."),
                    HttpHeaders.EMPTY, status, request);
        }
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(
            Exception exception, @Nullable Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.value() == HttpStatus.INTERNAL_SERVER_ERROR.value()) {
            if (request instanceof ServletWebRequest servlet) {
                serverErrors.record(servlet.getRequest(), exception, status.value());
            }
            body = ProblemDetail.forStatusAndDetail(status, "서버 내부 오류가 발생했습니다.");
        }
        if (request instanceof ServletWebRequest servlet && servlet.getResponse() != null
                && !servlet.getResponse().isCommitted() && PageErrors.asksForPage(servlet.getRequest())) {
            return showPage(exception, status, servlet);
        }
        return super.handleExceptionInternal(exception, body, headers, status, request);
    }

    /** A browser opening a page gets the error page, with the words of a refusal written for people. */
    private static @Nullable ResponseEntity<Object> showPage(Exception exception, HttpStatusCode status, ServletWebRequest request) {
        if (exception instanceof BusinessException refusal && !status.is5xxServerError()) {
            PageErrors.say(request.getRequest(), refusal.getMessage());
        }
        try {
            request.getResponse().sendError(status.value());
        } catch (IOException gone) {
            // The browser went away; nobody is left to answer.
        }
        return null;
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            @Nullable Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            if (problem.getProperties() == null || !problem.getProperties().containsKey(ProblemCode.NAME)) {
                problem.setProperty(ProblemCode.NAME, ProblemCode.of(status));
            }
            // Since Spring Boot 4.2 "instance" is no longer filled in by itself; clients read the failed path from it.
            if (problem.getInstance() == null && request instanceof ServletWebRequest servlet) {
                problem.setInstance(URI.create(servlet.getRequest().getRequestURI()));
            }
            HttpHeaders problemHeaders = new HttpHeaders();
            problemHeaders.putAll(headers);
            problemHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
            headers = problemHeaders;
        }
        return super.createResponseEntity(body, headers, status, request);
    }
}
