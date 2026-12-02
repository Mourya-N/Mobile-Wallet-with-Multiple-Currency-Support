package com.novapay.payments.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novapay.common.dto.ApiResponse;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.deposits.service.DepositService;
import com.novapay.payments.entity.PaymentWebhookEvent;
import com.novapay.payments.repository.PaymentWebhookEventRepository;
import com.novapay.payments.service.RazorpayService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {

    private final RazorpayService razorpayService;
    private final PaymentWebhookEventRepository webhookRepository;
    private final DepositService depositService;
    private final ObjectMapper objectMapper;

    public WebhookController(
            RazorpayService razorpayService,
            PaymentWebhookEventRepository webhookRepository,
            DepositService depositService,
            ObjectMapper objectMapper) {
        this.razorpayService = razorpayService;
        this.webhookRepository = webhookRepository;
        this.depositService = depositService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/razorpay")
    @Transactional
    public ApiResponse<Map<String, String>> handleRazorpayWebhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventIdHeader,
            @RequestBody String rawPayload) {
        if (!razorpayService.verifyWebhookSignature(rawPayload, signature)) {
            throw new BusinessException(ErrorCode.PAYMENT_VERIFICATION_FAILED, "Invalid webhook signature");
        }

        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            String eventType = root.path("event").asText("unknown");
            String eventId = eventIdHeader != null && !eventIdHeader.isBlank()
                    ? eventIdHeader
                    : root.path("payload").path("payment").path("entity").path("id").asText() + ":" + eventType;

            if (webhookRepository.findByEventId(eventId).isPresent()) {
                return ApiResponse.ok("Duplicate webhook ignored", Map.of("status", "DUPLICATE_IGNORED"));
            }

            PaymentWebhookEvent evt = new PaymentWebhookEvent();
            evt.setProvider("RAZORPAY");
            evt.setEventId(eventId);
            evt.setEventType(eventType);
            evt.setPayload(rawPayload);
            evt.setSignatureVerified(true);
            evt.setStatus("RECEIVED");
            webhookRepository.save(evt);

            JsonNode paymentEntity = root.path("payload").path("payment").path("entity");
            String orderId = paymentEntity.path("order_id").asText(null);
            String paymentId = paymentEntity.path("id").asText(null);

            if ("payment.captured".equals(eventType) && orderId != null) {
                depositService.handleWebhookPaymentCaptured(orderId, paymentId);
            } else if ("payment.failed".equals(eventType) && orderId != null) {
                String reason = paymentEntity.path("error_description").asText("Payment failed");
                depositService.handleWebhookPaymentFailed(orderId, reason);
            }

            evt.setStatus("PROCESSED");
            evt.setProcessedAt(Instant.now());
            webhookRepository.save(evt);

            return ApiResponse.ok("Webhook processed", Map.of("status", "PROCESSED"));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Malformed webhook payload");
        }
    }
}
