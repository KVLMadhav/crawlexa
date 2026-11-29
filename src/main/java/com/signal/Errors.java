package com.signal;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;

@RestControllerAdvice
public class Errors {
  @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
  ResponseEntity<Map<String, Object>> missingResource(Exception e, HttpServletRequest request) {
    return response(404, "NOT_FOUND", "This resource was not found.", false, request);
  }

  @ExceptionHandler(Failure.class)
  ResponseEntity<Map<String, Object>> failure(Failure e, HttpServletRequest request) {
    return response(e.status, e.code, e.getMessage(), e.retryable, request);
  }

  @ExceptionHandler({
    org.springframework.http.converter.HttpMessageNotReadableException.class,
    org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
    org.springframework.web.bind.MissingRequestHeaderException.class,
    org.springframework.web.bind.MethodArgumentNotValidException.class
  })
  ResponseEntity<Map<String, Object>> invalid(Exception e, HttpServletRequest request) {
    return response(
        400, "MALFORMED_REQUEST", "Check the request fields and required headers.", false, request);
  }

  @ExceptionHandler(org.springframework.dao.DataAccessException.class)
  ResponseEntity<Map<String, Object>> database(Exception e, HttpServletRequest request) {
    return response(
        503,
        "DATABASE_UNAVAILABLE",
        "Storage is temporarily unavailable. Retry with the same submission key.",
        true,
        request);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Map<String, Object>> unexpected(Exception e, HttpServletRequest request) {
    org.slf4j.LoggerFactory.getLogger(Errors.class)
        .error(
            "Request failed; correlation={} classification={}",
            request.getAttribute("correlationId"),
            e.getClass().getSimpleName());
    return response(500, "INTERNAL_ERROR", "The request could not be completed.", false, request);
  }

  private ResponseEntity<Map<String, Object>> response(
      int status, String code, String message, boolean retryable, HttpServletRequest request) {
    var builder = ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON);
    if (retryable) builder.header("Retry-After", "60");
    return builder.body(
        Map.of(
            "status",
            status,
            "code",
            code,
            "message",
            message,
            "correlationId",
            String.valueOf(request.getAttribute("correlationId")),
            "retryable",
            retryable,
            "validation",
            List.of()));
  }

  @Component
  @org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
  static class Correlation extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      String id = UUID.randomUUID().toString();
      request.setAttribute("correlationId", id);
      response.setHeader("X-Correlation-ID", id);
      chain.doFilter(request, response);
    }
  }
}
