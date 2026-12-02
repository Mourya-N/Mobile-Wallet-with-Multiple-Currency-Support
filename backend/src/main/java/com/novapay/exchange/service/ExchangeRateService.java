package com.novapay.exchange.service;

import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.exchange.entity.ExchangeRate;
import com.novapay.exchange.repository.ExchangeRateRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class ExchangeRateService {

    public record RateResult(
            String baseCurrency,
            String targetCurrency,
            BigDecimal rate,
            String source,
            Instant fetchedAt
    ) {}

    private static final String SUPPORTED_SYMBOLS = "USD,EUR,GBP,INR,JPY";

    private final ExchangeRateRepository rateRepository;
    private final FixerClient fixerClient;
    private final boolean redisEnabled;
    private final StringRedisTemplate redisTemplate;
    private final long cacheTtlSeconds;
    private final boolean allowDevFallback;

    public ExchangeRateService(
            ExchangeRateRepository rateRepository,
            FixerClient fixerClient,
            @Value("${novapay.integrations.redis.enabled:false}") boolean redisEnabled,
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            @Value("${novapay.integrations.fixer.cache-ttl-seconds:300}") long cacheTtlSeconds,
            @Value("${novapay.integrations.fixer.allow-dev-fallback:true}") boolean allowDevFallback) {
        this.rateRepository = rateRepository;
        this.fixerClient = fixerClient;
        this.redisEnabled = redisEnabled;
        this.redisTemplate = redisTemplate;
        this.cacheTtlSeconds = cacheTtlSeconds;
        this.allowDevFallback = allowDevFallback;
    }

    public RateResult getRate(String sourceCurrency, String targetCurrency) {
        CurrencyCode src = CurrencyCode.fromCode(sourceCurrency);
        CurrencyCode tgt = CurrencyCode.fromCode(targetCurrency);
        if (src == tgt) {
            return new RateResult(src.name(), tgt.name(), BigDecimal.ONE.setScale(8, RoundingMode.HALF_EVEN), "IDENTITY", Instant.now());
        }

        // Check Redis cache first
        String cacheKey = "novapay:fx:" + src.name() + ":" + tgt.name();
        if (redisEnabled && redisTemplate != null) {
            try {
                String cached = redisTemplate.opsForValue().get(cacheKey);
                if (cached != null) {
                    String[] parts = cached.split("\\|");
                    if (parts.length == 3) {
                        return new RateResult(
                                src.name(),
                                tgt.name(),
                                new BigDecimal(parts[0]),
                                parts[1],
                                Instant.parse(parts[2])
                        );
                    }
                }
            } catch (Exception ignored) {}
        }

        // Try Fixer if configured
        if (fixerClient.isConfigured()) {
            Optional<Map<String, BigDecimal>> fixerRatesOpt = fixerClient.fetchLatestRates(SUPPORTED_SYMBOLS);
            if (fixerRatesOpt.isPresent()) {
                Map<String, BigDecimal> eurRates = fixerRatesOpt.get();
                BigDecimal eurToUsd = eurRates.get("USD");
                if (eurToUsd != null && eurToUsd.compareTo(BigDecimal.ZERO) > 0) {
                    persistUsdBaseRatesFromEur(eurRates, eurToUsd);
                }
            }
        }

        // Direct pair or cross via USD
        Optional<ExchangeRate> direct = rateRepository.findByBaseCurrencyAndTargetCurrency(src.name(), tgt.name());
        if (direct.isPresent()) {
            ExchangeRate er = direct.get();
            validateFallbackAllowed(er.getSource());
            RateResult res = new RateResult(src.name(), tgt.name(), er.getRate(), er.getSource(), er.getFetchedAt());
            cacheRate(cacheKey, res);
            return res;
        }

        ExchangeRate usdToSrc = getUsdToCurrencyOrThrow(src.name());
        ExchangeRate usdToTgt = getUsdToCurrencyOrThrow(tgt.name());

        BigDecimal crossRate = usdToTgt.getRate().divide(usdToSrc.getRate(), 8, RoundingMode.HALF_EVEN);
        String source = "ADMIN_OVERRIDE".equals(usdToTgt.getSource()) || "ADMIN_OVERRIDE".equals(usdToSrc.getSource())
                ? "ADMIN_OVERRIDE"
                : usdToTgt.getSource();
        Instant fetchedAt = usdToTgt.getFetchedAt().isBefore(usdToSrc.getFetchedAt())
                ? usdToTgt.getFetchedAt() : usdToSrc.getFetchedAt();

        RateResult res = new RateResult(src.name(), tgt.name(), crossRate, source, fetchedAt);
        cacheRate(cacheKey, res);
        return res;
    }

    public List<RateResult> listRates(String baseCurrency) {
        CurrencyCode base = CurrencyCode.fromCode(baseCurrency != null ? baseCurrency : "USD");
        List<RateResult> list = new ArrayList<>();
        for (CurrencyCode target : CurrencyCode.values()) {
            list.add(getRate(base.name(), target.name()));
        }
        return list;
    }

    public BigDecimal convertToUsdEquivalent(BigDecimal amount, String currency) {
        CurrencyCode cc = CurrencyCode.fromCode(currency);
        if (cc == CurrencyCode.USD) {
            return amount;
        }
        RateResult toUsd = getRate(cc.name(), "USD");
        return amount.multiply(toUsd.rate(), MathContext.DECIMAL128).setScale(4, RoundingMode.HALF_EVEN);
    }

    @Transactional
    public RateResult updateRateOverride(String baseCurrency, String targetCurrency, BigDecimal newRate) {
        CurrencyCode base = CurrencyCode.fromCode(baseCurrency);
        CurrencyCode tgt = CurrencyCode.fromCode(targetCurrency);
        if (newRate == null || newRate.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Exchange rate must be positive");
        }
        ExchangeRate er = rateRepository.findByBaseCurrencyAndTargetCurrency(base.name(), tgt.name())
                .orElseGet(ExchangeRate::new);
        er.setBaseCurrency(base.name());
        er.setTargetCurrency(tgt.name());
        er.setRate(newRate.setScale(8, RoundingMode.HALF_EVEN));
        er.setSource("ADMIN_OVERRIDE");
        er.setFetchedAt(Instant.now());
        rateRepository.save(er);
        evictCache(base.name(), tgt.name());
        return new RateResult(er.getBaseCurrency(), er.getTargetCurrency(), er.getRate(), er.getSource(), er.getFetchedAt());
    }

    private ExchangeRate getUsdToCurrencyOrThrow(String currency) {
        ExchangeRate er = rateRepository.findByBaseCurrencyAndTargetCurrency("USD", currency)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.EXCHANGE_RATE_UNAVAILABLE,
                        "Exchange rate unavailable for USD -> " + currency
                ));
        validateFallbackAllowed(er.getSource());
        return er;
    }

    private void validateFallbackAllowed(String source) {
        if ("DEV_SEED".equals(source) && !allowDevFallback) {
            throw new BusinessException(
                    ErrorCode.EXCHANGE_RATE_UNAVAILABLE,
                    "Live exchange rate provider is unavailable and development fallback is disabled"
            );
        }
    }

    @Transactional
    protected void persistUsdBaseRatesFromEur(Map<String, BigDecimal> eurRates, BigDecimal eurToUsd) {
        Instant now = Instant.now();
        for (CurrencyCode cc : CurrencyCode.values()) {
            BigDecimal eurToTarget = eurRates.get(cc.name());
            if (eurToTarget == null) continue;
            BigDecimal usdToTarget = cc == CurrencyCode.USD
                    ? BigDecimal.ONE.setScale(8, RoundingMode.HALF_EVEN)
                    : eurToTarget.divide(eurToUsd, 8, RoundingMode.HALF_EVEN);

            ExchangeRate er = rateRepository.findByBaseCurrencyAndTargetCurrency("USD", cc.name())
                    .orElseGet(ExchangeRate::new);
            if (!"ADMIN_OVERRIDE".equals(er.getSource())) {
                er.setBaseCurrency("USD");
                er.setTargetCurrency(cc.name());
                er.setRate(usdToTarget);
                er.setSource("FIXER_API");
                er.setFetchedAt(now);
                rateRepository.save(er);
            }
        }
    }

    private void cacheRate(String key, RateResult result) {
        if (redisEnabled && redisTemplate != null) {
            try {
                String value = result.rate().toPlainString() + "|" + result.source() + "|" + result.fetchedAt().toString();
                redisTemplate.opsForValue().set(key, value, Duration.ofSeconds(cacheTtlSeconds));
            } catch (Exception ignored) {}
        }
    }

    private void evictCache(String base, String target) {
        if (redisEnabled && redisTemplate != null) {
            try {
                redisTemplate.delete("novapay:fx:" + base + ":" + target);
                redisTemplate.delete("novapay:fx:" + target + ":" + base);
            } catch (Exception ignored) {}
        }
    }
}
