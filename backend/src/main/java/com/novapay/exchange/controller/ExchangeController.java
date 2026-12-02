package com.novapay.exchange.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.exchange.service.ExchangeRateService;
import com.novapay.exchange.service.ExchangeRateService.RateResult;
import com.novapay.exchange.service.ExchangeService;
import com.novapay.exchange.service.ExchangeService.*;
import com.novapay.identity.security.NovapayUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/exchange")
public class ExchangeController {

    private final ExchangeRateService rateService;
    private final ExchangeService exchangeService;

    public ExchangeController(ExchangeRateService rateService, ExchangeService exchangeService) {
        this.rateService = rateService;
        this.exchangeService = exchangeService;
    }

    @GetMapping("/rates")
    public ApiResponse<List<RateResult>> getRates(@RequestParam(defaultValue = "USD") String base) {
        return ApiResponse.ok(rateService.listRates(base));
    }

    @PostMapping("/quotes")
    public ApiResponse<QuoteView> createQuote(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody CreateQuoteRequest request) {
        return ApiResponse.ok("Exchange quote generated", exchangeService.createQuote(principal.userId(), request));
    }

    @PostMapping("/convert")
    public ApiResponse<ConversionView> convert(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ExecuteConversionRequest request) {
        return ApiResponse.ok("Currency conversion completed",
                exchangeService.executeConversion(principal.userId(), idempotencyKey, request));
    }
}
