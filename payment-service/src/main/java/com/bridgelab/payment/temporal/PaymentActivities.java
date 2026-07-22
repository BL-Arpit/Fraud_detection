package com.bridgelab.payment.temporal;

import com.bridgelab.payment.model.PaymentRequest;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/**
 * Same interface backs both the local activity stub (validateRequest,
 * cheap, in-process, no Dapr call) and the remote activity stubs
 * (checkFraud, publishEvent -- both delegate to Dapr building blocks
 * and therefore get Temporal's retry/timeout policy).
 */
@ActivityInterface
public interface PaymentActivities {

    @ActivityMethod
    void validateRequest(PaymentRequest request);

    @ActivityMethod
    double checkFraud(PaymentRequest request);

    @ActivityMethod
    void publishEvent(PaymentRequest request, String status, double riskScore, String reason);
}
