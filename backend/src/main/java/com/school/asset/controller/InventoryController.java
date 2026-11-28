// backend/src/main/java/com/school/asset/controller/InventoryController.java
package com.school.asset.controller;

import com.school.asset.dto.InventoryScanResponse;
import com.school.asset.entity.InventoryItem;
import com.school.asset.entity.InventorySession;
import com.school.asset.entity.enums.InventoryResult;
import com.school.asset.exception.BusinessException;
import com.school.asset.service.InventoryService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Controller
@RequestMapping("/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping
    public String listSessions(@RequestParam(defaultValue = "0") int page, Model model) {
        Page<InventorySession> sessionsPage = inventoryService.findSessions(page);
        model.addAttribute("sessionsPage", sessionsPage);
        model.addAttribute("locations", inventoryService.findAllLocations());
        return "inventory/list";
    }

    @PostMapping
    public String startSession(@RequestParam Long locationId,
                               @RequestParam(required = false) String name,
                               @RequestParam(required = false) String note,
                               RedirectAttributes redirectAttributes) {
        try {
            InventorySession session = inventoryService.startSession(locationId, name, note);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã khởi tạo phiên kiểm kê " + session.getCode() + " tại " + session.getLocation().getName()
                            + " (" + session.getExpectedCount() + " thiết bị dự kiến).");
            return "redirect:/inventory/" + session.getId();
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/inventory";
        }
    }

    @GetMapping("/{id}")
    public String sessionDetail(@PathVariable Long id,
                                @RequestParam(required = false) InventoryResult result,
                                Model model) {
        InventorySession session = inventoryService.getSession(id);
        List<InventoryItem> items = inventoryService.getSessionItems(id, result);
        long pendingCount = inventoryService.getSessionItems(id, InventoryResult.PENDING).size();

        model.addAttribute("invSession", session);
        model.addAttribute("items", items);
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("selectedResult", result);
        model.addAttribute("results", InventoryResult.values());
        return "inventory/detail";
    }

    @PostMapping("/{id}/scan")
    @ResponseBody
    public ResponseEntity<InventoryScanResponse> scanAsset(@PathVariable Long id,
                                                           @RequestParam("code") String code) {
        InventoryScanResponse response = inventoryService.scanAsset(id, code);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/complete")
    public String completeSession(@PathVariable Long id,
                                  @RequestParam(required = false) String note,
                                  RedirectAttributes redirectAttributes) {
        try {
            InventorySession completed = inventoryService.completeSession(id, note);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã hoàn tất kiểm kê " + completed.getCode() + ": Đủ " + completed.getPresentCount()
                            + ", Thiếu " + completed.getMissingCount()
                            + ", Sai vị trí " + completed.getWrongLocationCount()
                            + ", Thừa " + completed.getExtraCount() + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/inventory/" + id;
    }

    @PostMapping("/{id}/cancel")
    public String cancelSession(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            inventoryService.cancelSession(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy phiên kiểm kê.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/inventory";
    }

    @GetMapping("/{id}/export.xlsx")
    public ResponseEntity<byte[]> exportExcel(@PathVariable Long id) {
        InventorySession session = inventoryService.getSession(id);
        byte[] xlsx = inventoryService.exportSessionExcel(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("bien-ban-kiem-ke-" + session.getCode() + ".xlsx", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(xlsx);
    }
}
