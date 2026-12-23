package com.tomato.live.payment.service;

import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.payment.config.PaymentProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;

@Component
@RequiredArgsConstructor
public class PaymentSignatureVerifier {

    private final PaymentProperties paymentProperties;

    public void verify(String signatureHeader, byte[] rawBody) {

        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw invalidSignature();
        }

        String timestampValue = null;
        String signatureValue = null;

        for (String part : signatureHeader.split(",", -1)) {

            String[] pair = part.trim().split("=", 2);

            if (pair.length != 2) {
                throw invalidSignature();
            }

            switch (pair[0]) {
                case "t" -> {
                    if (timestampValue != null) {
                        throw invalidSignature();
                    }
                    timestampValue = pair[1];
                }
                case "v1" -> {
                    if (signatureValue != null) {
                        throw invalidSignature();
                    }
                    signatureValue = pair[1];
                }
                default -> throw invalidSignature();
            }
        }

        if (timestampValue == null
                || signatureValue == null
                || !timestampValue.matches("[0-9]{1,19}")
                || !signatureValue.matches("[a-fA-F0-9]{64}")) {
            throw invalidSignature();
        }

        long timestamp;

        try {
            timestamp = Long.parseLong(timestampValue);
        } catch (NumberFormatException ex) {
            throw invalidSignature();
        }

        long now = Instant.now().getEpochSecond();
        long tolerance =
                paymentProperties.timestampToleranceSeconds();

        if (timestamp < now - tolerance
                || timestamp > now + tolerance) {

            throw new BusinessException(
                    "WEBHOOK_TIMESTAMP_EXPIRED",
                    "Webhook timestamp is outside the allowed window"
            );
        }

        byte[] expectedSignature =
                calculateSignature(timestampValue, rawBody);

        byte[] receivedSignature =
                HexFormat.of().parseHex(signatureValue);

        if (!MessageDigest.isEqual(
                expectedSignature, receivedSignature)) {
            throw invalidSignature();
        }
    }

    private byte[] calculateSignature(
            String timestamp,
            byte[] rawBody) {

        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            SecretKeySpec secretKey = new SecretKeySpec(
                    paymentProperties.webhookSecret()
                            .getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            );

            mac.init(secretKey);

            mac.update(
                    (timestamp + ".")
                            .getBytes(StandardCharsets.UTF_8)
            );

            return mac.doFinal(rawBody);

        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(
                    "Unable to verify payment signature", ex
            );
        }
    }

    private BusinessException invalidSignature() {
        return new BusinessException(
                "INVALID_WEBHOOK_SIGNATURE",
                "Invalid payment webhook signature"
        );
    }
}