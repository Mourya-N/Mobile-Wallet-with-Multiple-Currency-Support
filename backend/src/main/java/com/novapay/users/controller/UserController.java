package com.novapay.users.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.users.dto.UserDtos.*;
import com.novapay.users.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ApiResponse<ProfileResponse> getProfile(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        return ApiResponse.ok(userService.getProfile(principal.userId()));
    }

    @PutMapping("/me")
    public ApiResponse<ProfileResponse> updateProfile(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.ok("Profile updated", userService.updateProfile(principal.userId(), request));
    }

    @PatchMapping("/me/preferences")
    public ApiResponse<ProfileResponse> updatePreferences(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody UpdatePreferencesRequest request) {
        return ApiResponse.ok("Preferences updated", userService.updatePreferences(principal.userId(), request));
    }

    @PostMapping("/me/password")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(principal.userId(), request);
        return ApiResponse.ok("Password changed successfully", null);
    }

    @PostMapping("/me/deactivate")
    public ApiResponse<Void> deactivate(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        userService.deactivateAccount(principal.userId());
        return ApiResponse.ok("Account deactivated", null);
    }

    @GetMapping("/lookup")
    public ApiResponse<UserLookupResponse> lookupUser(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestParam String email) {
        return ApiResponse.ok(userService.lookupByEmail(principal.userId(), email));
    }
}
