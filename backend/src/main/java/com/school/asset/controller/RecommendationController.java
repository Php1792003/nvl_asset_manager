// backend/src/main/java/com/school/asset/controller/RecommendationController.java
package com.school.asset.controller;

import com.school.asset.dto.RecommendationSummaryDto;
import com.school.asset.entity.ProcurementRequest;
import com.school.asset.entity.enums.ProcurementStatus;
import com.school.asset.entity.enums.ProcurementType;
import com.school.asset.exception.BusinessException;
import com.school.asset.service.AiClient;
import com.school.asset.service.AssetService;
import com.school.asset.service.HealthScoreService;
import com.school.asset.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

@Controller
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;
    private final HealthScoreService healthScoreService;
    private final AssetService assetService;
    private final AiClient aiClient;

    @GetMapping("/recommendations")
    public String recommendationsPage(@RequestParam(required = false) ProcurementStatus status,
                                      @RequestParam(defaultValue = "0") int page,
                                      Model model) {
        RecommendationSummaryDto summary = recommendationService.buildRecommendations();
        Page<ProcurementRequest> procurementPage = recommendationService.findProcurementRequests(status, page);

        model.addAttribute("summary", summary);
        model.addAttribute("procurementPage", procurementPage);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("procurementStatuses", ProcurementStatus.values());
        model.addAttribute("procurementTypes", ProcurementType.values());
        model.addAttribute("categories", assetService.findAllCategories());
        model.addAttribute("aiHealthy", aiClient.isHealthy());
        return "recommendations/index";
    }

    @PostMapping("/recommendations/recalculate")
    public String recalculateAll(RedirectAttributes redirectAttributes) {
        int updated = healthScoreService.recalculateAllActiveAssets();
        boolean aiUp = aiClient.isHealthy();
        redirectAttributes.addFlashAttribute("successMessage",
                "Đã tính lại điểm sức khỏe cho " + updated + " thiết bị"
                        + (aiUp ? " (kết hợp mô hình AI FastAPI)." : " (dùng công thức quy tắc Lớp 1 do dịch vụ AI ngoại tuyến)."));
        return "redirect:/recommendations";
    }

    @GetMapping("/recommendations/export-training.csv")
    public ResponseEntity<byte[]> exportTrainingCsv() {
        byte[] csv = recommendationService.exportAiTrainingCsv();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv; charset=UTF-8"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("ai-training-assets.csv", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(csv);
    }

    @PostMapping("/procurement")
    public String createProcurement(@RequestParam ProcurementType type,
                                    @RequestParam String title,
                                    @RequestParam(required = false) Long assetId,
                                    @RequestParam(required = false) Long categoryId,
                                    @RequestParam(defaultValue = "1") int quantity,
                                    @RequestParam(required = false) BigDecimal estimatedCost,
                                    @RequestParam(required = false) String reason,
                                    RedirectAttributes redirectAttributes) {
        try {
            ProcurementRequest created = recommendationService.createProcurementRequest(
                    type, title, assetId, categoryId, quantity, estimatedCost, reason);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gửi đề xuất \"" + created.getTitle() + "\" lên Ban giám hiệu xem xét.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/recommendations";
    }

    @PostMapping("/procurement/{id}/approve")
    public String approveProcurement(@PathVariable Long id,
                                     @RequestParam(required = false) String reviewNote,
                                     RedirectAttributes redirectAttributes) {
        try {
            ProcurementRequest approved = recommendationService.approveProcurement(id, reviewNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã phê duyệt đề xuất \"" + approved.getTitle() + "\".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/recommendations";
    }

    @PostMapping("/procurement/{id}/reject")
    public String rejectProcurement(@PathVariable Long id,
                                    @RequestParam(required = false) String reviewNote,
                                    RedirectAttributes redirectAttributes) {
        try {
            ProcurementRequest rejected = recommendationService.rejectProcurement(id, reviewNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã từ chối đề xuất \"" + rejected.getTitle() + "\".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/recommendations";
    }
}
