package com.bridgelab.payment.temporal;

import com.bridgelab.payment.model.PaymentRequest;
import com.bridgelab.payment.model.PaymentResult;
import io.temporal.activity.ActivityOptions;
import io.temporal.activity.LocalActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Workflow;

import java.time.Duration;
import java.time.Instant;

public class PaymentProcessingWorkflowImpl implements PaymentProcessingWorkflow {

    // Local activity: in-process, zero network hop, short duration.
    private final PaymentActivities localActivities = Workflow.newLocalActivityStub(
            PaymentActivities.class,
            LocalActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(2))
                    .build()
    );

    // Remote activity: calls Fraud Service through Dapr Service Invocation.
    // Fixed scoring rule responds almost instantly, so 5s is generous;
    // 3 attempts with exponential backoff covers transient Fraud Service blips.
    private final PaymentActivities fraudCheckActivity = Workflow.newActivityStub(
            PaymentActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(5))
                    .setRetryOptions(RetryOptions.newBuilder()
                            .setInitialInterval(Duration.ofSeconds(1))
                            .setBackoffCoefficient(2)
                            .setMaximumAttempts(3)
                            .build())
                    .build()
    );

    // Remote activity: publishes to payment-events via Dapr Pub/Sub (Redis).
    private final PaymentActivities publishActivity = Workflow.newActivityStub(
            PaymentActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(3))
                    .setRetryOptions(RetryOptions.newBuilder()
                            .setInitialInterval(Duration.ofSeconds(1))
                            .setBackoffCoefficient(2)
                            .setMaximumAttempts(3)
                            .build())
                    .build()
    );

    private static final double HIGH_RISK_THRESHOLD = 0.8;

    @Override
    public PaymentResult process(PaymentRequest request) {
        localActivities.validateRequest(request);

        double riskScore;
        try {
            riskScore = fraudCheckActivity.checkFraud(request);
        } catch (ActivityFailure e) {
            // Fraud check retries exhausted: fail safe (deny-by-default) rather
            // than silently approving, and still publish so Notification
            // Service records the outcome -- Scenario 3's audit guarantee
            // must hold even during an infra failure.
            publishActivity.publishEvent(request, "BLOCKED", -1, "FRAUD_SERVICE_UNAVAILABLE");
            return new PaymentResult(
                    request.getTransactionId(),
                    "BLOCKED",
                    -1,
                    "FRAUD_SERVICE_UNAVAILABLE",
                    nowAsIsoString()
            );
        }

        boolean highRisk = riskScore > HIGH_RISK_THRESHOLD;
        String status = highRisk ? "BLOCKED" : "APPROVED";
        String reason = highRisk ? "HIGH_RISK" : null;

        publishActivity.publishEvent(request, status, riskScore, reason);

        return new PaymentResult(request.getTransactionId(), status, riskScore, reason, nowAsIsoString());
    }

    /** Workflow.currentTimeMillis() is deterministic/replay-safe; Instant.now() is not. */
    private String nowAsIsoString() {
        return Instant.ofEpochMilli(Workflow.currentTimeMillis()).toString();
    }
}
