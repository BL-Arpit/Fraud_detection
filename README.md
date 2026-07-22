# Temporal + Dapr fraud detection POC

Wraps the Payment Service's internal flow (validate → fraud check → risk
decision → publish event) in a Temporal workflow. Dapr Service Invocation
and Pub/Sub are unchanged — they're called from inside Temporal activities.
Fraud Service and Notification Service are untouched from the original
assignment.

## Layout

```
temporal-dapr-poc/
├── docker-compose.yml          # postgres, temporal, temporal-ui, redis, 3 services + Dapr sidecars
├── dapr/components/pubsub.yaml # Redis pub/sub component (unchanged)
├── payment-service/            # Temporal workflow + activities + REST controller
├── fraud-service/               # unchanged: fixed scoring rule, Dapr Service Invocation target
├── notification-service/        # unchanged: Dapr Pub/Sub subscriber
└── test-script.sh
```

## What's actually new

Only `payment-service/src/main/java/com/bridgelab/payment/temporal/`:

- `PaymentProcessingWorkflow` / `PaymentProcessingWorkflowImpl` — the workflow.
- `PaymentActivities` / `PaymentActivitiesImpl` — validate (local activity),
  fraud check (remote activity, calls Dapr Service Invocation), publish
  event (remote activity, calls Dapr Pub/Sub).
- `TemporalWorkerConfig` — starts the Temporal worker alongside the Spring
  Boot app.

`PaymentController` now starts the workflow instead of doing the three
steps inline, but the REST contract (`POST /v1/payments`) is unchanged.

## Running it

```bash
docker compose up --build
```

Wait until `temporal` and all three app containers report healthy/running
(first boot pulls a few images and runs Temporal's schema setup — give it
30–60s). Then:

```bash
chmod +x test-script.sh
./test-script.sh
```

Check the results:

- **Notification Service logs** (audit trail): `docker compose logs notification-service`
- **Temporal UI** (workflow execution history, retries, timing): http://localhost:8233
- **Temporal frontend gRPC**: localhost:7233 (used by payment-service internally)

## Known simplifications (POC scope, called out deliberately)

- `PaymentResult` unifies `processed_at`/`blocked_at` from the original spec
  into a single `timestamp` field. Trivial to split back into two field
  names if a downstream consumer needs the exact original contract.
- No Dapr State Store / idempotency check yet — that's the assignment's own
  "Challenges (After Session)" item and slots in naturally as a follow-up:
  the workflow's `publishEvent` failure path is exactly where you'd check/set
  an idempotency key.
- No CloudEvents schema enforcement on the pub/sub payload — same as the
  base assignment, listed as a later challenge there too.
- The Kafka + Signal + `Workflow.await` pattern from the Temporal Flow deck
  (async fraud scoring across separate pods) isn't implemented — it's the
  natural phase-2 if Fraud Service ever stops being a fast synchronous call.

## Not built/tested in-sandbox

This was written directly to file, not compiled or run here — the sandbox's
network allowlist doesn't include Maven Central, so `mvn package` can't
resolve dependencies in this environment. Everything is written against
Spring Boot 3.2.5 / Temporal Java SDK 1.24.1 / Dapr Java SDK 1.11.0 APIs,
but run `docker compose up --build` locally as the real verification step.
If a version pin causes a resolution issue, bumping `temporal.version` or
`dapr.version` in the two `pom.xml` files is the first thing to try.
