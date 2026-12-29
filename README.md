# DakPay

An educational offline payment routing prototype. No real money, UPI or bank integration.

## Public browser demo

Open the `frontend` folder using a local HTTP server (for example `python -m http.server 5500` from that folder), then visit http://localhost:5500. The demo uses browser AES-GCM encryption, simulated device forwarding and an in-memory ledger. Refreshing resets the demo. Each visitor has independent balances. It does not call the Java backend.

### Try duplicate delivery

1. Select **Reset demo**. Alice starts with ₹5,000 and Bob with ₹1,000.
2. Choose **Bob**, enter **500** and select **Send offline payment**. Wait for `SETTLED` in the payment history. Alice now has ₹4,500 and Bob has ₹1,500.
3. Select **Replay last packet**. The history adds a `DUPLICATE_DROPPED` entry and both balances stay the same.

Replay delivers the same payment ID again. Selecting **Send offline payment** a second time creates a new ID, so the same amount can settle again.

### Deploy on Vercel

Import this repository, select `frontend` as the Root Directory, choose Other as the framework, leave build command empty and use `.` as the output directory. Deploy. No environment variables are needed.

### Tests

From `frontend`, run `npm test` with Node.js 22 or later.

## Java backend

[![Payment checks](https://github.com/TanishqPratapSingh01/DakPay/actions/workflows/ci.yml/badge.svg)](https://github.com/TanishqPratapSingh01/DakPay/actions/workflows/ci.yml)

Java 17, Spring Boot 3.3.5, H2, RSA-OAEP and AES-GCM. Run `mvn spring-boot:run` from the repository root with Maven installed. Open http://localhost:8080. Run `mvn verify` for the backend or `mvn -Dtest=PaymentRecoveryTest test` to focus on the ledger. GitHub Actions runs the backend and browser tests on pushes and pull requests to `main`.

### What happens when payments overlap?

| Scenario | Expected result |
| --- | --- |
| Two transfers of ₹4,000 compete for ₹5,000 | One settles. The other is recorded as rejected. ₹1,000 remains. |
| Two different packets send the same amount | Both settle if funds are available. The amount alone never identifies a duplicate. |
| Two payments move in opposite directions | Both acquire account locks in the same order. |
| The ledger insert fails | The database rolls back both balance changes. Two simultaneous retries of the same packet settle once. |
| The duplicate cache is cleared | The existing ledger entry prevents a second transfer. |

The retry test forces an insert failure with a temporary constraint in an isolated H2 database. Recovery here means retrying the **same encrypted packet** while the database is running. This demo uses in-memory data and does not recover balances across server restarts.

The original backend is a local technical demonstration with shared state and unauthenticated endpoints. Do not expose it publicly without additional security and session isolation. The H2 console is disabled by default.
