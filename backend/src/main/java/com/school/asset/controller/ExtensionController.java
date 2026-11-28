// backend/src/main/java/com/school/asset/controller/ExtensionController.java
package com.school.asset.controller;

import com.school.asset.entity.LoanExtensionRequest;
import com.school.asset.entity.enums.ExtensionStatus;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.LoanExtensionRequestRepository;
import com.school.asset.service.ExtensionService;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class ExtensionController {

    private final ExtensionService extensionService;
    private final LoanExtensionRequestRepository extensionRequestRepository;

    @GetMapping("/extensions")
    public String listExtensions(@RequestParam(required = false) ExtensionStatus status,
                                 @RequestParam(defaultValue = "0") int page,
                                 Model model) {
        Page<LoanExtensionRequest> requestsPage = extensionService.findRequests(status, page);
        model.addAttribute("requestsPage", requestsPage);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", ExtensionStatus.values());
        model.addAttribute("today", AppConstants.today());
        return "extensions/list";
    }

    @PostMapping("/loans/{loanId}/extend-request")
    public String submitExtensionRequest(@PathVariable Long loanId,
                                         @RequestParam int requestedDays,
                                         @RequestParam(required = false) String reason,
                                         RedirectAttributes redirectAttributes) {
        try {
            LoanExtensionRequest created = extensionService.submitExtensionRequest(loanId, requestedDays, reason);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gửi yêu cầu gia hạn thêm " + created.getRequestedDays()
                            + " ngày. Vui lòng chờ Quản lý thiết bị phê duyệt.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/my-loans";
    }

    @PostMapping({"/extensions/{id}/approve", "/loans/{id}/extend-approve"})
    public String approveExtension(@PathVariable Long id,
                                   @RequestParam(required = false) Long requestId,
                                   @RequestParam(required = false) String reviewNote,
                                   RedirectAttributes redirectAttributes) {
        try {
            Long targetRequestId = resolveRequestId(id, requestId);
            LoanExtensionRequest approved = extensionService.approveRequest(targetRequestId, reviewNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã duyệt gia hạn cho thiết bị " + approved.getLoan().getAsset().getAssetCode()
                            + " đến ngày " + approved.getRequestedDueDate().format(AppConstants.DATE_FORMATTER) + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/extensions";
    }

    @PostMapping({"/extensions/{id}/reject", "/loans/{id}/extend-reject"})
    public String rejectExtension(@PathVariable Long id,
                                  @RequestParam(required = false) Long requestId,
                                  @RequestParam(required = false) String reviewNote,
                                  RedirectAttributes redirectAttributes) {
        try {
            Long targetRequestId = resolveRequestId(id, requestId);
            LoanExtensionRequest rejected = extensionService.rejectRequest(targetRequestId, reviewNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã từ chối yêu cầu gia hạn cho thiết bị " + rejected.getLoan().getAsset().getAssetCode() + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/extensions";
    }

    private Long resolveRequestId(Long pathId, Long explicitRequestId) {
        if (explicitRequestId != null) {
            return explicitRequestId;
        }
        if (extensionRequestRepository.existsById(pathId)) {
            return pathId;
        }
        return extensionRequestRepository.findByLoanIdOrderByCreatedAtDesc(pathId).stream()
                .filter(r -> r.getStatus() == ExtensionStatus.PENDING)
                .findFirst()
                .map(LoanExtensionRequest::getId)
                .orElse(pathId);
    }
}
