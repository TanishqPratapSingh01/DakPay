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

## Original Java backend

Java 17, Spring Boot 3.3.5, H2, RSA-OAEP and AES-GCM. Run `mvn spring-boot:run` from the repository root with Maven installed. Open http://localhost:8080. Run `mvn test` for the original tests. The uploaded repository did not contain a Maven wrapper.

The original backend is a local technical demonstration with shared state and unauthenticated endpoints. Do not expose it publicly without additional security and session isolation. The H2 console is disabled by default.
