package com.bridgelab.payment.temporal;

import com.bridgelab.payment.model.PaymentRequest;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.dapr.client.DaprClient;
import io.dapr.client.DaprClientBuilder;
import io.dapr.client.domain.HttpExtension;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class PaymentActivitiesImpl implements PaymentActivities {

    // Unchanged Dapr identifiers -- same app-id/topic/component names as the
    // original assignment. Nothing here differs from a non-Temporal build.
    private static final String FRAUD_APP_ID = "fraud-service";
    private static final String FRAUD_METHOD = "fraud/check";
    private static final String PUBSUB_NAME = "payment-pubsub";
    private static final String TOPIC = "payment-events";

    private final DaprClient daprClient = new DaprClientBuilder().build();

    @Override
    public void validateRequest(PaymentRequest request) {
        if (request.getAmount() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        if (request.getCurrency() == null || request.getCurrency().isBlank()) {
            throw new IllegalArgumentException("Currency is required");
        }
        if (request.getFromAccount() == null || request.getToAccount() == null) {
            throw new IllegalArgumentException("from_account and to_account are required");
        }
    }

    @Override
    public double checkFraud(PaymentRequest request) {
        Map<String, Object> body = new HashMap<>();
        body.put("amount", request.getAmount());

        FraudResponse response = daprClient.invokeMethod(
                FRAUD_APP_ID,
                FRAUD_METHOD,
                body,
                HttpExtension.POST,
                FraudResponse.class
        ).block();

        return response.getRiskScore();
    }

    @Override
    public void publishEvent(PaymentRequest request, String status, double riskScore, String reason) {
        Map<String, Object> event = new HashMap<>();
        event.put("transaction_id", request.getTransactionId());
        event.put("status", status);
        event.put("risk_score", riskScore);
        event.put("amount", request.getAmount());
        if (reason != null) {
            event.put("reason", reason);
        }

        daprClient.publishEvent(PUBSUB_NAME, TOPIC, event).block();
    }

    /** Response shape returned by the Fraud Service's /fraud/check endpoint. */
    public static class FraudResponse {
        @JsonProperty("riskScore")
        private double riskScore;

        public double getRiskScore() {
            return riskScore;
        }

        public void setRiskScore(double riskScore) {
            this.riskScore = riskScore;
        }
    }
}
