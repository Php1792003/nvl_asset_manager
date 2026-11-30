// backend/src/main/java/com/school/asset/controller/LocationController.java
package com.school.asset.controller;

import com.school.asset.dto.LocationForm;
import com.school.asset.entity.Location;
import com.school.asset.exception.BusinessException;
import com.school.asset.service.LocationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/locations")
@RequiredArgsConstructor
public class LocationController {

    private final LocationService locationService;

    @GetMapping
    public String listLocations(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String building,
                                Model model) {
        List<Location> allLocations = locationService.findAllLocations();
        List<Location> filteredLocations = locationService.findLocations(keyword, building);
        Map<Long, Long> assetCountMap = locationService.countActiveAssetsPerLocation();
        List<String> existingBuildings = locationService.findExistingBuildings();

        long totalAssignedAssets = assetCountMap.values().stream().mapToLong(Long::longValue).sum();
        long emptyLocationCount = allLocations.stream()
                .filter(loc -> assetCountMap.getOrDefault(loc.getId(), 0L) == 0L)
                .count();

        model.addAttribute("locations", filteredLocations);
        model.addAttribute("assetCountMap", assetCountMap);
        model.addAttribute("existingBuildings", existingBuildings);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedBuilding", building);

        model.addAttribute("totalLocations", allLocations.size());
        model.addAttribute("totalBuildings", existingBuildings.size());
        model.addAttribute("totalAssignedAssets", totalAssignedAssets);
        model.addAttribute("emptyLocationCount", emptyLocationCount);
        return "locations/list";
    }

    @GetMapping("/new")
    public String newLocationForm(@RequestParam(required = false) String returnTo, Model model) {
        model.addAttribute("form", new LocationForm());
        model.addAttribute("isEdit", false);
        model.addAttribute("returnTo", sanitizeReturnTo(returnTo));
        model.addAttribute("buildingSuggestions", locationService.findBuildingSuggestions());
        return "locations/form";
    }

    @PostMapping("/new")
    public String createLocation(@Valid @ModelAttribute("form") LocationForm form,
                                 BindingResult bindingResult,
                                 @RequestParam(required = false) String returnTo,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        String safeReturnTo = sanitizeReturnTo(returnTo);
        if (bindingResult.hasErrors()) {
            model.addAttribute("isEdit", false);
            model.addAttribute("returnTo", safeReturnTo);
            model.addAttribute("buildingSuggestions", locationService.findBuildingSuggestions());
            return "locations/form";
        }
        try {
            Location created = locationService.createLocation(form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã tạo phòng học / vị trí \"" + created.getDisplayName()
                            + "\". Vị trí mới đã sẵn sàng để gán thiết bị và kiểm kê.");
            if ("/assets/new".equals(safeReturnTo)) {
                return "redirect:/assets/new?locationId=" + created.getId();
            }
            if (safeReturnTo != null) {
                return "redirect:" + safeReturnTo;
            }
            return "redirect:/locations";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("isEdit", false);
            model.addAttribute("returnTo", safeReturnTo);
            model.addAttribute("buildingSuggestions", locationService.findBuildingSuggestions());
            return "locations/form";
        }
    }

    @GetMapping("/{id}/edit")
    public String editLocationForm(@PathVariable Long id, Model model) {
        Location location = locationService.getById(id);
        model.addAttribute("form", LocationForm.fromEntity(location));
        model.addAttribute("isEdit", true);
        model.addAttribute("buildingSuggestions", locationService.findBuildingSuggestions());
        return "locations/form";
    }

    @PostMapping("/{id}/edit")
    public String updateLocation(@PathVariable Long id,
                                 @Valid @ModelAttribute("form") LocationForm form,
                                 BindingResult bindingResult,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        form.setId(id);
        if (bindingResult.hasErrors()) {
            model.addAttribute("isEdit", true);
            model.addAttribute("buildingSuggestions", locationService.findBuildingSuggestions());
            return "locations/form";
        }
        try {
            Location updated = locationService.updateLocation(id, form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật phòng học / vị trí \"" + updated.getDisplayName() + "\".");
            return "redirect:/locations";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("isEdit", true);
            model.addAttribute("buildingSuggestions", locationService.findBuildingSuggestions());
            return "locations/form";
        }
    }

    @PostMapping("/{id}/delete")
    public String deleteLocation(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            locationService.deleteLocation(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa phòng học / vị trí thành công.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/locations";
    }

    private String sanitizeReturnTo(String returnTo) {
        if (returnTo == null || returnTo.isBlank()) {
            return null;
        }
        String trimmed = returnTo.trim();
        if (trimmed.equals("/assets/new") || trimmed.equals("/inventory") || trimmed.equals("/assets")) {
            return trimmed;
        }
        return null;
    }
}
