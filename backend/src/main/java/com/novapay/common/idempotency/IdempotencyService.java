package com.novapay.common.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class IdempotencyService {

    private final IdempotencyRecordRepository repository;
    private final ObjectMapper objectMapper;

    public IdempotencyService(IdempotencyRecordRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public <T> T executeIdempotent(
            UUID userId,
            String operation,
            String idempotencyKey,
            Object requestPayload,
            Class<T> responseType,
            Supplier<IdempotentResult<T>> action
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Idempotency-Key header is required");
        }
        String key = idempotencyKey.trim();
        if (key.length() > 150) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Idempotency-Key exceeds maximum length of 150");
        }

        String fingerprint = computeFingerprint(requestPayload);
        Optional<IdempotencyRecord> existingOpt = repository.findByUserIdAndOperationAndIdempotencyKey(userId, operation, key);
        if (existingOpt.isPresent()) {
            IdempotencyRecord existing = existingOpt.get();
            if (!existing.getRequestFingerprint().equals(fingerprint)) {
                throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT,
                        "Idempotency-Key was already used with a different request payload");
            }
            if ("COMPLETED".equals(existing.getStatus()) && existing.getResponseBody() != null) {
                try {
                    return objectMapper.readValue(existing.getResponseBody(), responseType);
                } catch (JsonProcessingException e) {
                    throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to deserialize cached idempotent response");
                }
            }
            if ("IN_PROGRESS".equals(existing.getStatus())) {
                throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT, "Request with this Idempotency-Key is currently in progress");
            }
        }

        IdempotencyRecord record = existingOpt.orElseGet(IdempotencyRecord::new);
        record.setUserId(userId);
        record.setOperation(operation);
        record.setIdempotencyKey(key);
        record.setRequestFingerprint(fingerprint);
        record.setStatus("IN_PROGRESS");
        record.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        repository.saveAndFlush(record);

        try {
            IdempotentResult<T> result = action.get();
            record.setStatus("COMPLETED");
            record.setResponseStatus(200);
            record.setTransactionReference(result.transactionReference());
            record.setResponseBody(objectMapper.writeValueAsString(result.payload()));
            repository.save(record);
            return result.payload();
        } catch (BusinessException ex) {
            record.setStatus("FAILED");
            repository.save(record);
            throw ex;
        } catch (JsonProcessingException e) {
            record.setStatus("FAILED");
            repository.save(record);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to serialize idempotent response");
        }
    }

    private String computeFingerprint(Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to hash request payload");
        }
    }

    public record IdempotentResult<T>(T payload, String transactionReference) {}
}
