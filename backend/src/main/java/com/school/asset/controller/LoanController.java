package com.school.asset.controller;

import com.school.asset.config.AppProperties;
import com.school.asset.dto.LoanIssueForm;
import com.school.asset.dto.LoanReturnForm;
import com.school.asset.dto.LoanReturnResult;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Loan;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.DamagedReturnAction;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.exception.BusinessException;
import com.school.asset.service.AssetService;
import com.school.asset.service.LoanService;
import com.school.asset.util.AppConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class LoanController {

    private final LoanService loanService;
    private final AssetService assetService;
    private final AppProperties appProperties;

    @GetMapping("/loans")
    public String listLoans(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) LoanStatus status,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        Page<Loan> loansPage = loanService.searchLoans(keyword, status, null, page);
        model.addAttribute("loansPage", loansPage);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", LoanStatus.values());
        model.addAttribute("today", AppConstants.today());
        return "loans/list";
    }

    @GetMapping("/loans/issue")
    public String issueFormPage(@RequestParam(required = false) Long assetId, Model model) {
        LocalDate today = AppConstants.today();
        int maxDays = appProperties.getLoan().getMaxLoanDays();
        List<Asset> issuableAssets = loanService.findIssuableAssets();

        LoanIssueForm form = new LoanIssueForm();
        int defaultDays = 7;
        if (assetId != null) {
            Asset preselected = assetService.getActiveById(assetId);
            form.setAssetId(preselected.getId());
            form.setConditionOnIssue(preselected.getConditionLevel());
            if (preselected.getCategory() != null && preselected.getCategory().getDefaultLoanDays() != null) {
                defaultDays = preselected.getCategory().getDefaultLoanDays();
            }
        }
        form.setDueDate(today.plusDays(Math.min(defaultDays, maxDays)));

        model.addAttribute("form", form);
        model.addAttribute("issuableAssets", issuableAssets);
        model.addAttribute("conditions", ConditionLevel.values());
        model.addAttribute("minDueDate", today);
        model.addAttribute("maxDueDate", today.plusDays(maxDays));
        model.addAttribute("blockIfOverdue", appProperties.getLoan().isBlockIfOverdue());
        return "loans/issue";
    }

    @PostMapping("/loans/issue")
    public String issueLoan(@Valid @ModelAttribute("form") LoanIssueForm form,
            BindingResult bindingResult,
            @RequestParam(required = false) String redirectToScan,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            if (redirectToScan != null && !redirectToScan.isBlank()) {
                String firstErr = bindingResult.getAllErrors().get(0).getDefaultMessage();
                redirectAttributes.addFlashAttribute("errorMessage", firstErr);
                return "redirect:/scan/" + redirectToScan;
            }
            populateIssuePage(model);
            return "loans/issue";
        }
        try {
            Loan created = loanService.issueLoan(form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Cấp phát thành công thiết bị " + created.getAsset().getAssetCode()
                            + " cho " + created.getBorrower().getFullName() + ".");
            return "redirect:/loans/" + created.getId();
        } catch (BusinessException ex) {
            if (redirectToScan != null && !redirectToScan.isBlank()) {
                redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
                return "redirect:/scan/" + redirectToScan;
            }
            model.addAttribute("errorMessage", ex.getMessage());
            populateIssuePage(model);
            return "loans/issue";
        }
    }

    @GetMapping("/loans/{id}")
    public String loanDetail(@PathVariable Long id, Model model) {
        Loan loan = loanService.getLoanDetails(id);
        model.addAttribute("loan", loan);
        model.addAttribute("damageReport", loanService.findDamageReportForLoan(id).orElse(null));
        model.addAttribute("today", AppConstants.today());
        model.addAttribute("maxExtensions", appProperties.getLoan().getMaxExtensions());
        model.addAttribute("maxExtensionDays", appProperties.getLoan().getMaxExtensionDays());
        return "loans/detail";
    }

    @PostMapping("/loans/{id}/return")
    public String returnLoan(@PathVariable Long id,
            @Valid @ModelAttribute("returnForm") LoanReturnForm form,
            BindingResult bindingResult,
            @RequestParam(value = "returnImageFile", required = false) MultipartFile returnImageFile,
            @RequestParam(required = false) String redirectTo,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    bindingResult.getAllErrors().get(0).getDefaultMessage());
            return resolveRedirect(redirectTo, "/loans/" + id);
        }
        try {
            LoanReturnResult result = loanService.returnLoanWithOutcome(id, form, returnImageFile);
            Loan returned = result.loan();
            StringBuilder msg = new StringBuilder("Đã nhận trả thiết bị ")
                    .append(returned.getAsset().getAssetCode()).append(".");
            if (returned.isLateReturn()) {
                msg.append(" Ghi nhận trả trễ ").append(returned.getLateDays()).append(" ngày.");
            }
            if (returned.getConditionOnReturn() == ConditionLevel.DAMAGED) {
                msg.append(" Đã khóa trạng thái Hỏng và mở phiếu báo hỏng #")
                        .append(result.damageReport() != null ? result.damageReport().getId() : "")
                        .append(".");
                if (result.disposalRequest() != null) {
                    msg.append(" Đã tự động lập đề xuất Thanh lý trình Ban giám hiệu.");
                }
                if (result.notifiedAdmins()) {
                    msg.append(" Đã gửi cảnh báo cho Ban giám hiệu.");
                }
            }
            redirectAttributes.addFlashAttribute("successMessage", msg.toString());

            if (result.actionTaken() == DamagedReturnAction.CREATE_REPAIR && result.damageReport() != null) {
                return "redirect:/maintenance/new?damageReportId=" + result.damageReport().getId();
            }
            return "redirect:/loans/" + returned.getId();
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return resolveRedirect(redirectTo, "/loans/" + id);
        }
    }

    @PostMapping("/loans/{id}/extend-direct")
    public String extendLoanDirect(@PathVariable Long id,
            @RequestParam int days,
            @RequestParam(required = false) String note,
            @RequestParam(required = false) String redirectTo,
            RedirectAttributes redirectAttributes) {
        try {
            Loan extended = loanService.extendLoanDirect(id, days, note);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gia hạn phiếu mượn " + extended.getAsset().getAssetCode()
                            + " đến ngày " + extended.getDueDate().format(AppConstants.DATE_FORMATTER) + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return resolveRedirect(redirectTo, "/loans/" + id);
    }

    @GetMapping("/loans/{id}/slip.pdf")
    public ResponseEntity<byte[]> downloadLoanSlip(@PathVariable Long id) {
        byte[] pdf = loanService.generateLoanSlipPdf(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.inline()
                .filename("phieu-cap-phat-" + id + ".pdf", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }

    @GetMapping("/loans/{id}/return-report.pdf")
    public ResponseEntity<byte[]> downloadReturnReport(@PathVariable Long id) {
        byte[] pdf = loanService.generateReturnReportPdf(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.inline()
                .filename("bien-ban-thu-hoi-" + id + ".pdf", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }

    @GetMapping("/my-loans")
    public String myLoans(@RequestParam(defaultValue = "0") int page, Model model) {
        LocalDate today = AppConstants.today();
        model.addAttribute("activeLoans", loanService.findMyActiveLoans());
        model.addAttribute("historyPage", loanService.findMyLoanHistory(page));
        model.addAttribute("today", today);
        model.addAttribute("maxExtensions", appProperties.getLoan().getMaxExtensions());
        model.addAttribute("maxExtensionDays", appProperties.getLoan().getMaxExtensionDays());
        return "loans/my-loans";
    }

    private void populateIssuePage(Model model) {
        LocalDate today = AppConstants.today();
        int maxDays = appProperties.getLoan().getMaxLoanDays();
        model.addAttribute("issuableAssets", loanService.findIssuableAssets());
        model.addAttribute("conditions", ConditionLevel.values());
        model.addAttribute("minDueDate", today);
        model.addAttribute("maxDueDate", today.plusDays(maxDays));
        model.addAttribute("blockIfOverdue", appProperties.getLoan().isBlockIfOverdue());
    }

    private String resolveRedirect(String redirectTo, String fallback) {
        if (redirectTo != null && redirectTo.startsWith("/") && !redirectTo.startsWith("//")) {
            return "redirect:" + redirectTo;
        }
        return "redirect:" + fallback;
    }
}
