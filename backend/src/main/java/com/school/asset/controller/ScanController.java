// backend/src/main/java/com/school/asset/controller/ScanController.java
package com.school.asset.controller;

import com.school.asset.config.AiProperties;
import com.school.asset.config.AppProperties;
import com.school.asset.dto.LoanIssueForm;
import com.school.asset.dto.LoanReturnForm;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Loan;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.DamageCause;
import com.school.asset.entity.enums.DamageSeverity;
import com.school.asset.entity.enums.DamagedReturnAction;
import com.school.asset.entity.enums.ExtensionStatus;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.LoanExtensionRequestRepository;
import com.school.asset.service.AssetService;
import com.school.asset.service.LoanService;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.Optional;

@Controller
@RequestMapping("/scan")
@RequiredArgsConstructor
public class ScanController {

    private final AssetService assetService;
    private final AssetRepository assetRepository;
    private final LoanService loanService;
    private final LoanExtensionRequestRepository extensionRequestRepository;
    private final AppProperties appProperties;
    private final AiProperties aiProperties;

    @GetMapping
    public String scanPage() {
        return "scan/index";
    }

    /**
     * Resolves manual input (asset code like TB-2026-00001, raw QR token UUID, or full scan URL)
     * and redirects to {@code /scan/{qrToken}}.
     */
    @GetMapping("/lookup")
    public String lookup(@RequestParam("code") String rawInput, RedirectAttributes redirectAttributes) {
        if (!StringUtils.hasText(rawInput)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng nhập mã thiết bị hoặc quét mã QR.");
            return "redirect:/scan";
        }
        String candidate = extractTokenOrCode(rawInput);

        Optional<Asset> byToken = assetRepository.findByQrTokenAndDeletedFalse(candidate);
        if (byToken.isPresent()) {
            return "redirect:/scan/" + byToken.get().getQrToken();
        }
        Optional<Asset> byCode = assetRepository.findByAssetCodeIgnoreCaseAndDeletedFalse(candidate);
        if (byCode.isPresent()) {
            return "redirect:/scan/" + byCode.get().getQrToken();
        }

        redirectAttributes.addFlashAttribute("errorMessage",
                "Không tìm thấy thiết bị ứng với mã \"" + rawInput.trim() + "\".");
        return "redirect:/scan";
    }

    @GetMapping("/{qrToken}")
    public String scanAssetAction(@PathVariable String qrToken, Model model) {
        Asset asset = assetService.getActiveByQrToken(qrToken);
        LocalDate today = AppConstants.today();
        Loan activeLoan = loanService.findActiveLoanForAsset(asset.getId()).orElse(null);

        int defaultLoanDays = asset.getCategory() != null && asset.getCategory().getDefaultLoanDays() != null
                ? asset.getCategory().getDefaultLoanDays()
                : 7;
        int maxLoanDays = appProperties.getLoan().getMaxLoanDays();

        LoanIssueForm issueForm = new LoanIssueForm();
        issueForm.setAssetId(asset.getId());
        issueForm.setDueDate(today.plusDays(Math.min(defaultLoanDays, maxLoanDays)));
        issueForm.setConditionOnIssue(asset.getConditionLevel());

        LoanReturnForm returnForm = new LoanReturnForm();
        returnForm.setConditionOnReturn(asset.getConditionLevel());

        boolean hasPendingExtension = activeLoan != null
                && extensionRequestRepository.existsByLoanIdAndStatus(activeLoan.getId(), ExtensionStatus.PENDING);

        model.addAttribute("asset", asset);
        model.addAttribute("activeLoan", activeLoan);
        model.addAttribute("today", today);
        model.addAttribute("minDueDate", today);
        model.addAttribute("maxDueDate", today.plusDays(maxLoanDays));
        model.addAttribute("defaultLoanDays", defaultLoanDays);
        model.addAttribute("maxExtensions", appProperties.getLoan().getMaxExtensions());
        model.addAttribute("maxExtensionDays", appProperties.getLoan().getMaxExtensionDays());
        model.addAttribute("blockIfOverdue", appProperties.getLoan().isBlockIfOverdue());
        model.addAttribute("aiImageEnabled", aiProperties.isImageClassificationEnabled());
        model.addAttribute("hasPendingExtension", hasPendingExtension);
        model.addAttribute("issueForm", issueForm);
        model.addAttribute("returnForm", returnForm);
        model.addAttribute("conditions", ConditionLevel.values());
        model.addAttribute("damageSeverities", DamageSeverity.values());
        model.addAttribute("damageCauses", DamageCause.values());
        model.addAttribute("damagedActions", DamagedReturnAction.values());
        model.addAttribute("quickStatuses", new AssetStatus[]{
                AssetStatus.AVAILABLE, AssetStatus.MAINTENANCE, AssetStatus.BROKEN, AssetStatus.RETIRED
        });
        return "scan/action";
    }

    @PostMapping("/{qrToken}/status")
    public String updateStatusFromScan(@PathVariable String qrToken,
                                       @RequestParam AssetStatus status,
                                       @RequestParam(required = false) ConditionLevel conditionLevel,
                                       @RequestParam(required = false) String note,
                                       RedirectAttributes redirectAttributes) {
        Asset asset = assetService.getActiveByQrToken(qrToken);
        try {
            assetService.updateStatusQuick(asset.getId(), status, conditionLevel, note);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật trạng thái thiết bị " + asset.getAssetCode() + " thành \"" + status.getLabel() + "\".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/scan/" + qrToken;
    }

    private String extractTokenOrCode(String rawInput) {
        String trimmed = rawInput.trim();
        int scanIdx = trimmed.indexOf("/scan/");
        if (scanIdx >= 0) {
            String after = trimmed.substring(scanIdx + "/scan/".length());
            int q = after.indexOf('?');
            if (q >= 0) {
                after = after.substring(0, q);
            }
            int slash = after.indexOf('/');
            if (slash >= 0) {
                after = after.substring(0, slash);
            }
            return after.trim();
        }
        return trimmed;
    }
}
