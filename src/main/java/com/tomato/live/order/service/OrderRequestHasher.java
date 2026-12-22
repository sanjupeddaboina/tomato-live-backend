package com.tomato.live.order.service;

import com.tomato.live.order.dto.CreateOrderRequest;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
public class OrderRequestHasher {

    public String generateHash(CreateOrderRequest request) {

        StringBuilder canonical = new StringBuilder();

        appendField(
                canonical,
                request.restaurantId().toString()
        );

        appendField(
                canonical,
                normalizeCoordinate(request.drop().lat())
        );

        appendField(
                canonical,
                normalizeCoordinate(request.drop().lng())
        );

        appendField(
                canonical,
                Integer.toString(request.items().size())
        );

        for (CreateOrderRequest.ItemRequest item
                : request.items()) {

            appendField(
                    canonical,
                    item.name().trim()
            );

            appendField(
                    canonical,
                    item.quantity().toString()
            );

            appendField(
                    canonical,
                    item.unitPrice()
                            .stripTrailingZeros()
                            .toPlainString()
            );
        }

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    canonical.toString()
                            .getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException ex) {

            throw new IllegalStateException(
                    "SHA-256 hashing is unavailable",
                    ex
            );
        }
    }

    private void appendField(
            StringBuilder builder,
            String value) {

        builder.append(value.length())
                .append(':')
                .append(value)
                .append(';');
    }

    private String normalizeCoordinate(double value) {

        return Double.toString(
                value == 0.0 ? 0.0 : value
        );
    }
}