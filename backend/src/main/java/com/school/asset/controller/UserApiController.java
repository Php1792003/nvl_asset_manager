// backend/src/main/java/com/school/asset/controller/UserApiController.java
package com.school.asset.controller;

import com.school.asset.dto.UserOptionDto;
import com.school.asset.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * JSON endpoint powering borrower autocomplete in loan issuance forms.
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserApiController {

    private final UserService userService;

    @GetMapping("/search")
    public List<UserOptionDto> searchBorrowers(@RequestParam(value = "q", required = false) String q) {
        return userService.searchActiveBorrowers(q);
    }
}
