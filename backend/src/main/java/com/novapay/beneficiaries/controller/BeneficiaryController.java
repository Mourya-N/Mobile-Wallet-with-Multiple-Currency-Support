package com.novapay.beneficiaries.controller;

import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.dto.ApiResponse;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.beneficiaries.entity.Beneficiary;
import com.novapay.beneficiaries.repository.BeneficiaryRepository;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.users.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/beneficiaries")
public class BeneficiaryController {

    public record BeneficiaryRequest(
            @NotBlank @Size(max = 100) String nickname,
            @NotBlank @Email String email,
            @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String preferredCurrency
    ) {}

    public record BeneficiaryView(
            UUID id,
            String nickname,
            String email,
            String preferredCurrency,
            boolean registeredUser,
            Instant createdAt
    ) {}

    private final BeneficiaryRepository repository;
    private final UserRepository userRepository;

    public BeneficiaryController(BeneficiaryRepository repository, UserRepository userRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
    }

    @GetMapping
    public ApiResponse<List<BeneficiaryView>> list(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestParam(required = false) String search) {
        var list = repository.findByUserIdOrderByNicknameAsc(principal.userId()).stream()
                .filter(b -> search == null || search.isBlank()
                        || b.getNickname().toLowerCase().contains(search.trim().toLowerCase())
                        || b.getEmail().toLowerCase().contains(search.trim().toLowerCase()))
                .map(this::toView)
                .toList();
        return ApiResponse.ok(list);
    }

    @PostMapping
    @Transactional
    public ApiResponse<BeneficiaryView> create(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody BeneficiaryRequest request) {
        String email = request.email().trim().toLowerCase();
        if (repository.findByUserIdAndEmailIgnoreCase(principal.userId(), email).isPresent()) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Beneficiary with this email already exists");
        }
        Beneficiary b = new Beneficiary();
        b.setUserId(principal.userId());
        b.setNickname(request.nickname().trim());
        b.setEmail(email);
        b.setPreferredCurrency(request.preferredCurrency() != null
                ? CurrencyCode.fromCode(request.preferredCurrency()).name() : "USD");
        userRepository.findByEmailIgnoreCase(email).ifPresent(u -> b.setBeneficiaryUserId(u.getId()));
        repository.save(b);
        return ApiResponse.ok("Beneficiary added", toView(b));
    }

    @PutMapping("/{id}")
    @Transactional
    public ApiResponse<BeneficiaryView> update(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody BeneficiaryRequest request) {
        Beneficiary b = repository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Beneficiary not found"));
        if (!b.getUserId().equals(principal.userId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Access denied");
        }
        b.setNickname(request.nickname().trim());
        b.setEmail(request.email().trim().toLowerCase());
        if (request.preferredCurrency() != null) {
            b.setPreferredCurrency(CurrencyCode.fromCode(request.preferredCurrency()).name());
        }
        repository.save(b);
        return ApiResponse.ok("Beneficiary updated", toView(b));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID id) {
        Beneficiary b = repository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Beneficiary not found"));
        if (!b.getUserId().equals(principal.userId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Access denied");
        }
        repository.delete(b);
        return ApiResponse.ok("Beneficiary removed", null);
    }

    private BeneficiaryView toView(Beneficiary b) {
        return new BeneficiaryView(
                b.getId(), b.getNickname(), b.getEmail(), b.getPreferredCurrency(),
                b.getBeneficiaryUserId() != null, b.getCreatedAt()
        );
    }
}
