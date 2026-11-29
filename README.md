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
