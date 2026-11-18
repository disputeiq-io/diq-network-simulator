# diq-network-simulator

- **Role**: Simulated card-network feed intentionally emitting retries and duplicates
- **Port**: 8087
- **Backing Store**: In-memory
- **Publishes**: None (calls diq-gateway)
- **Consumes**: dispute.case.decided.v1
- **Verification**: `.\gradlew.bat check`

Follow `.agents/skills/disputeiq-engineering/SKILL.md`.