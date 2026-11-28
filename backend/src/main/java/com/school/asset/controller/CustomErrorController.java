// backend/src/main/java/com/school/asset/controller/CustomErrorController.java
package com.school.asset.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Renders friendly Vietnamese error pages for servlet-level 403, 404 and 500 responses.
 */
@Controller
public class CustomErrorController implements ErrorController {

    @RequestMapping("/error")
    public String handleError(HttpServletRequest request, Model model) {
        Object statusCode = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        Object requestUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        model.addAttribute("requestUri", requestUri);

        if (statusCode != null) {
            int status = Integer.parseInt(statusCode.toString());
            if (status == HttpStatus.FORBIDDEN.value()) {
                model.addAttribute("errorMessage", "Bạn không có quyền truy cập trang này.");
                return "error/403";
            }
            if (status == HttpStatus.NOT_FOUND.value()) {
                model.addAttribute("errorMessage", "Trang bạn tìm kiếm không tồn tại hoặc đã bị di chuyển.");
                return "error/404";
            }
        }
        model.addAttribute("errorTitle", "Lỗi hệ thống");
        model.addAttribute("errorMessage", "Đã có sự cố xảy ra trong quá trình xử lý yêu cầu.");
        return "error/500";
    }

    @GetMapping("/error/403")
    public String accessDenied(Model model) {
        model.addAttribute("errorMessage", "Bạn không có quyền truy cập chức năng này.");
        return "error/403";
    }

    @GetMapping("/error/404")
    public String notFound(Model model) {
        model.addAttribute("errorMessage", "Không tìm thấy trang bạn yêu cầu.");
        return "error/404";
    }
}
