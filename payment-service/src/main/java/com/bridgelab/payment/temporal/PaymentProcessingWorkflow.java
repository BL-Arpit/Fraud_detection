package com.bridgelab.payment.temporal;

import com.bridgelab.payment.model.PaymentRequest;
import com.bridgelab.payment.model.PaymentResult;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Orchestrates: validate request -> fraud check (via Dapr service invocation)
 * -> risk decision -> publish outcome (via Dapr pub/sub).
 * Dapr's Service Invocation and Pub/Sub building blocks are unchanged --
 * they are simply called from inside Temporal activities.
 */
@WorkflowInterface
public interface PaymentProcessingWorkflow {

    @WorkflowMethod
    PaymentResult process(PaymentRequest request);
}
