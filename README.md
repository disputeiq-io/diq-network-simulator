# diq-network-simulator

Card-network feed chaos simulator running concurrent duplicate delivery storms on Java 21 Virtual Threads to validate gateway and PostgreSQL idempotency for **DisputeIQ**.

- **Default Port**: `8087`
- **Endpoints**:
  - `POST /api/v1/simulator/duplicate-storm`: Launch `uniqueDisputes × retriesPerDispute` concurrent submissions with shared `Idempotency-Key` headers and verify zero duplicate case creation.
  - `GET /api/v1/system/info`: Service & Java 21 virtual-thread telemetry.

## Build & Verify

```powershell
Set-Location D:\Projects\disputeiq\diq-network-simulator
.\gradlew.bat check --no-daemon
```

## Helm Chart

The `chart/` directory packages `diq-network-simulator` on top of the shared `diq-helm-library` chart (`ServiceAccount`, restricted PSS `Deployment`, `ClusterIP` `Service` on port `8087`, optional `PodDisruptionBudget`, and Istio `AuthorizationPolicy` allowing `cluster.local/ns/diq-apps/sa/diq-gateway`).

Configure downstream gateway connectivity via chart `env` overrides (`DIQ_GATEWAY_URL`, `DIQ_SIMULATOR_TOKEN`) when deploying outside local defaults.

```powershell
Set-Location D:\Projects\disputeiq\diq-network-simulator
helm dependency update chart
helm lint chart
helm template diq-network-simulator chart
```
