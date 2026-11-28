// backend/src/main/java/com/school/asset/exception/GlobalExceptionHandler.java
package com.school.asset.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

/**
 * Global exception handler returning JSON for API requests and friendly Vietnamese views for HTML pages.
 */
@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({ResourceNotFoundException.class, NoResourceFoundException.class})
    public Object handleNotFound(Exception ex, HttpServletRequest request, Model model) {
        String message = ex instanceof ResourceNotFoundException
                ? ex.getMessage()
                : "Không tìm thấy trang hoặc tài nguyên bạn yêu cầu.";
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "NOT_FOUND", "message", message));
        }
        model.addAttribute("errorMessage", message);
        model.addAttribute("requestUri", request.getRequestURI());
        return "error/404";
    }

    @ExceptionHandler({AccessDeniedException.class, AccessForbiddenException.class})
    public Object handleForbidden(Exception ex, HttpServletRequest request, Model model) {
        String message = ex instanceof AccessForbiddenException
                ? ex.getMessage()
                : "Bạn không có quyền thực hiện thao tác hoặc truy cập chức năng này.";
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "FORBIDDEN", "message", message));
        }
        model.addAttribute("errorMessage", message);
        model.addAttribute("requestUri", request.getRequestURI());
        return "error/403";
    }

    @ExceptionHandler(BusinessException.class)
    public Object handleBusiness(BusinessException ex, HttpServletRequest request, Model model) {
        log.warn("Business rule violation at {}: {}", request.getRequestURI(), ex.getMessage());
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "BUSINESS_ERROR", "message", ex.getMessage()));
        }
        model.addAttribute("errorTitle", "Không thể thực hiện thao tác");
        model.addAttribute("errorMessage", ex.getMessage());
        return "error/500";
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public Object handleOptimisticLock(OptimisticLockingFailureException ex, HttpServletRequest request, Model model) {
        String message = "Dữ liệu vừa được người khác cập nhật cùng lúc. Vui lòng tải lại trang và thử lại.";
        log.warn("Optimistic lock conflict at {}: {}", request.getRequestURI(), ex.getMessage());
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "CONFLICT", "message", message));
        }
        model.addAttribute("errorTitle", "Xung đột cập nhật dữ liệu");
        model.addAttribute("errorMessage", message);
        return "error/500";
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Object handleMaxUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest request, Model model) {
        String message = "Kích thước tệp tải lên vượt quá giới hạn cho phép (tối đa 5MB).";
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "FILE_TOO_LARGE", "message", message));
        }
        model.addAttribute("errorTitle", "Tệp tải lên quá lớn");
        model.addAttribute("errorMessage", message);
        return "error/500";
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public Object handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request, Model model) {
        log.error("Data integrity violation at {}", request.getRequestURI(), ex);
        String message = "Thao tác vi phạm ràng buộc dữ liệu (dữ liệu trùng lặp hoặc đang được tham chiếu).";
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "DATA_INTEGRITY", "message", message));
        }
        model.addAttribute("errorTitle", "Lỗi ràng buộc dữ liệu");
        model.addAttribute("errorMessage", message);
        return "error/500";
    }

    @ExceptionHandler(Exception.class)
    public Object handleGeneric(Exception ex, HttpServletRequest request, Model model) {
        log.error("Unhandled exception at {}", request.getRequestURI(), ex);
        String message = "Đã xảy ra lỗi hệ thống ngoài ý muốn. Vui lòng thử lại sau hoặc liên hệ quản trị viên.";
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "INTERNAL_ERROR", "message", message));
        }
        model.addAttribute("errorTitle", "Lỗi hệ thống");
        model.addAttribute("errorMessage", message);
        return "error/500";
    }

    private boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String accept = request.getHeader("Accept");
        String xRequestedWith = request.getHeader("X-Requested-With");
        return (uri != null && uri.startsWith("/api/"))
                || (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE) && !accept.contains(MediaType.TEXT_HTML_VALUE))
                || "XMLHttpRequest".equalsIgnoreCase(xRequestedWith);
    }
}
