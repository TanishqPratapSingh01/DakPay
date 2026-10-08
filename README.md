# 💸 DakPay — Offline Mesh Payment Prototype

> **A Spring Boot prototype demonstrating encrypted, offline-first payment routing through a device-to-device mesh network.**

DakPay explores a simple question:

**What if a payment could be created when the sender has no internet, travel through nearby devices, and reach the backend when one of those devices eventually reconnects?**

The project simulates that idea on a single computer. A payment is encrypted, placed into a virtual mesh, forwarded between simulated devices, and finally uploaded by an internet-connected bridge node. The backend validates, deduplicates, decrypts, and settles the payment.

> ⚠️ **Important:** DakPay is a learning/portfolio prototype. It is **not a real UPI implementation**, does not connect to NPCI or a bank, and must not be used for real-money transactions.

---

## ✨ Highlights

- 🔐 **Hybrid encryption** — RSA-OAEP wraps an AES-256-GCM session key.
- 🔁 **Mesh forwarding** — packets hop between simulated offline devices.
- 🛡️ **Idempotent settlement** — duplicate deliveries debit the sender only once.
- ⏱️ **Replay/freshness protection** — timestamps and unique nonces.
- 💳 **Atomic settlement** — debit + credit + ledger write in one transaction.
- 🧪 **Concurrency tests** — simultaneous duplicate packet delivery.
- 📊 **Interactive dashboard** — devices, balances, ledger, and activity log.

---

## 🧩 How It Works

```text
Sender
  │  Create payment
  ▼
Encrypt payment  (RSA-OAEP + AES-256-GCM)
  │
  ▼
Offline Mesh
  ├── Virtual Device
  ├── Virtual Device
  └── Bridge Device  ──internet──▶  Spring Boot Backend
                                        ├── SHA-256 packet hash
                                        ├── Idempotency check
                                        ├── Decryption
                                        ├── Freshness validation
                                        └── Transactional settlement
                                               ├── Debit sender
                                               ├── Credit receiver
                                               └── Write ledger
```

The dashboard presents this process visually, so the whole concept can be demonstrated without Bluetooth hardware or multiple phones.

---

## 👥 Demo Users

| Name | VPA |
|---|---|
| **Pratap** | `pratap@demo` |
| **Singh** | `singh@demo` |

Seeded by `DemoService` on startup, along with the sender device `phone-pratap` and bridge device `phone-bridge-42`.

---

## 🛠️ Technology Stack

| Technology | Purpose |
|---|---|
| **Java 17** | Application language |
| **Spring Boot 3.5** | Backend application and REST APIs |
| **Spring Data JPA** | Persistence layer |
| **H2** | In-memory demonstration database |
| **Maven Wrapper** | Build and dependency management |
| **Thymeleaf** | Dashboard serving |
| **HTML / CSS / JavaScript** | Interactive dashboard |
| **RSA-OAEP** | Encryption of the AES session key |
| **AES-256-GCM** | Authenticated payload encryption |
| **SHA-256** | Packet fingerprint / idempotency key |
| **JUnit** | Automated tests |

---

## 🚀 Getting Started

### Prerequisites

- JDK **17 or newer**
- A terminal
- Internet connection for the first dependency download

```bash
java -version
```

No separately installed Maven is required — the repository contains the Maven Wrapper.

### Run on Windows

```powershell
.\mvnw.cmd spring-boot:run
```

### Run on macOS / Linux

```bash
chmod +x mvnw        # first time only
./mvnw spring-boot:run
```

### Open DakPay

Once Spring Boot starts, open:

```text
http://localhost:8080
```

The dashboard automatically refreshes mesh state, balances, ledger, and the activity log.

---

## 🎬 How to Demonstrate DakPay

### Step 1 — Create a payment

```text
Sender   → Pratap
Receiver → Singh
Amount   → ₹500
PIN      → 1234
```

Click **Send to Mesh**. The backend builds a payment instruction (sender, receiver, amount, PIN data, unique nonce, timestamp) and encrypts it before placing it into the virtual mesh.

### Step 2 — Run a gossip round

Click **Run Gossip Round**. The mesh simulator forwards packets between virtual devices. Each hop reduces the packet's TTL — simulating devices carrying a payment until one gets connectivity.

### Step 3 — Upload from the bridge

Click **Bridge Upload**. The simulated bridge phone (now "online") sends the encrypted packet to `POST /api/bridge/ingest`, and the backend runs the validation + settlement pipeline.

### Step 4 — Observe settlement

- **Account Balances** — sender debited, receiver credited.
- **Transaction Ledger** — transaction ID, sender, receiver, amount, status, bridge node, hop count, settlement time.

---

## 🏗️ Project Architecture

```text
DakPay
│
├── src/main/java/com/demo/upimesh/
│   ├── model/          Account.java
│   │                   MeshPacket.java
│   │                   PaymentInstruction.java
│   │                   PaymentTransaction.java
│   ├── repo/           AccountRepository.java
│   │                   TransactionRepository.java
│   ├── service/        DemoService.java
│   │                   HybridCryptoService.java
│   │                   IdempotencyService.java
│   │                   MeshSimulatorService.java
│   │                   SettlementService.java
│   │                   ActivityLog.java
│   ├── web/            DashboardController.java
│   │                   ApiController.java
│   │                   BridgeController.java
│   │                   ApiExceptionHandler.java
│   └── UpiMeshApplication.java
│
├── src/main/resources/
│   ├── templates/dashboard.html
│   └── application.properties
│
├── src/test/java/com/demo/upimesh/
│   ├── HybridCryptoServiceTest.java
│   └── IdempotencyConcurrencyTest.java
│
├── .gitignore
├── mvnw / mvnw.cmd
├── pom.xml
└── README.md
```

---

## 📁 Important Components

| Component | Responsibility |
|---|---|
| **DemoService** | Seeds demo accounts/devices; builds and injects sender-side payment packets. |
| **HybridCryptoService** | RSA-OAEP key wrapping, AES-256-GCM payload encryption, SHA-256 packet hashing. |
| **MeshSimulatorService** | Simulates the offline mesh: device ring, gossip rounds, TTL, bridge flush. |
| **IdempotencyService** | Claims a packet hash atomically (`ConcurrentHashMap`) so only the first delivery proceeds. |
| **SettlementService** | Transactional debit + credit + ledger insert, with optimistic locking on accounts. |
| **ActivityLog** | Keeps the in-memory activity feed shown on the dashboard. |
| **BridgeController** | Public ingestion endpoint used by "online" devices (`/api/bridge/ingest`). |
| **ApiController** | JSON API for the dashboard (accounts, transactions, mesh state, demo actions). |
| **DashboardController** | Serves the Thymeleaf dashboard at `/`. |

---

## 🌐 REST API

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/` | DakPay dashboard |
| `GET` | `/api/server-key` | Server RSA public key |
| `GET` | `/api/accounts` | Account balances |
| `GET` | `/api/transactions` | Recent transactions |
| `GET` | `/api/mesh/state` | Current virtual mesh state |
| `POST` | `/api/demo/send` | Create and inject a demo payment |
| `POST` | `/api/mesh/gossip` | Execute a mesh gossip round |
| `POST` | `/api/mesh/flush` | Upload packets held by bridge nodes |
| `POST` | `/api/mesh/reset` | Reset mesh and idempotency state |
| `POST` | `/api/bridge/ingest` | Receive an encrypted bridge packet |
| `GET` | `/h2-console` | H2 database console |

### Bridge ingestion request

```http
POST /api/bridge/ingest
Content-Type: application/json
X-Bridge-Node-Id: phone-bridge-42
X-Hop-Count: 3
```

```json
{
  "packetId": "550e8400-e29b-41d4-a716-446655440000",
  "ttl": 2,
  "createdAt": 1730000000000,
  "ciphertext": "base64-encoded-encrypted-payload"
}
```

Possible outcomes: `SETTLED`, `DUPLICATE_DROPPED`, `INVALID`.

---

## 🔐 Security Design

### 1. Hybrid encryption

```text
Payment JSON ──▶ AES-256-GCM ──▶ Encrypted payload
AES key      ──▶ RSA-OAEP (server public key) ──▶ Encrypted AES key
```

RSA protects the random AES key; AES-GCM encrypts the actual payment. GCM also provides integrity and authentication — if anyone modifies the ciphertext in the mesh, decryption fails. The mesh therefore only ever carries an opaque encrypted packet.

### 2. Idempotency

Offline networks deliver the same packet more than once:

```text
Bridge A ──┐
Bridge B ──┼── same packet ──▶ Backend
Bridge C ──┘

Without idempotency: ₹500 × 3 deliveries = ₹1500 debit  ❌
```

DakPay hashes the ciphertext (SHA-256) and claims it atomically:

```java
Instant previous = seen.putIfAbsent(packetHash, now);
return previous == null;   // only the first delivery continues
```

Later deliveries become `DUPLICATE_DROPPED`.

### 3. Replay protection

- **Freshness timestamp** — the timestamp lives *inside* the authenticated payload; packets outside the accepted window are rejected.
- **Unique nonce** — every payment instruction gets a new nonce, so `Pratap → Singh ₹500` twice = two distinct payments, while a byte-identical replay is caught by the ciphertext hash.

### 4. Transactional settlement

```text
Debit sender ──▶ Credit receiver ──▶ Write ledger
```

All three happen inside one database transaction; the `Account` entity uses optimistic locking (`@Version`) as extra protection against concurrent updates.

---

## 🧪 Testing

```powershell
.\mvnw.cmd test          # Windows
./mvnw test              # macOS / Linux
```

Coverage:

| Test | What it proves |
|---|---|
| **Encryption round trip** | Encrypted data decrypts back to the original payment. |
| **Tampered ciphertext** | Any modification makes AES-GCM authentication fail → `INVALID`. |
| **Concurrent duplicate delivery** | 3 bridges deliver the same packet simultaneously → **1 × SETTLED, 2 × DUPLICATE_DROPPED**, one debit. |

---

## 🗄️ H2 Database

Configuration lives in `src/main/resources/application.properties`. Typical development values:

```properties
spring.datasource.url=jdbc:h2:mem:upimesh
spring.h2.console.enabled=true
```

- Console: `http://localhost:8080/h2-console`
- Username: `sa` / empty password

Development/demo inspection only — never expose the H2 console in production.

---

## ⚠️ What Is Simulated?

| Prototype | Production equivalent |
|---|---|
| H2 in-memory database | PostgreSQL / MySQL |
| `ConcurrentHashMap` idempotency | Redis / distributed idempotency store |
| Startup-generated RSA keypair | HSM / KMS / secure key management |
| Virtual device mesh | Bluetooth Low Energy / Wi-Fi Direct |
| Demo accounts | Real authenticated / KYC accounts |
| Local settlement service | Bank / payment-network integration |
| Simple bridge endpoint | Authenticated bridge infrastructure |
| Local dashboard | Production monitoring / admin system |

---

## 🚧 Limitations

DakPay should be presented honestly as a **mesh-routed deferred-settlement prototype**, not production-ready offline UPI.

1. **Offline balance verification** — without a trusted offline wallet, the receiver cannot independently prove the sender had sufficient funds when the payment was created.
2. **Offline double spending** — a malicious sender can create multiple payment instructions before reconnecting; the backend can reject later conflicting settlements, but that is not equivalent to a funded offline wallet.
3. **Real Bluetooth networking** — the mesh is software-simulated. Production needs discovery, pairing, storage, retries, battery management, and platform-specific BLE behavior.
4. **Authentication** — no real device identity, KYC, fraud detection, or authorization infrastructure.
5. **Regulatory integration** — no NPCI, UPI, banks, real accounts, or real-money settlement.

---

## 🔮 Future Enhancements

- Android client (Kotlin) with real BLE mesh
- Signed device identities + mutual TLS for bridge nodes
- Redis distributed idempotency, PostgreSQL persistence
- Hardware-backed key storage (KMS/secure enclave)
- Offline wallet / pre-funded balance model
- Rate limiting, fraud detection, packet expiry & retry policies
- Structured logs, metrics, Docker + cloud deployment
- Production-grade security audit

---

## 🎯 Why This Project Is Interesting

DakPay is more than a CRUD app — it combines Spring Boot, REST APIs, JPA, database transactions, cryptography, concurrency, idempotency, distributed-systems thinking, and network simulation.

The core idea: **an unreliable delivery path does not have to result in duplicate financial settlement.**

---

## 🔧 Troubleshooting

**Java is not recognized** → `java -version`; install JDK 17+ and set `JAVA_HOME`.

**Port 8080 in use** → change `server.port` in `src/main/resources/application.properties` and open the new port.

**PowerShell won't run the wrapper** → use `.\mvnw.cmd spring-boot:run`.

**Compilation error about `MGF1ParameterSpec`** → it must be imported from `java.security.spec`, not `javax.crypto.spec`.

**Dashboard loads but payment fails** → confirm seed VPAs are exactly `pratap@demo` / `singh@demo` and device `phone-pratap` exists.

**Config changes ignored** → confirm the file is named `application.properties` (not `applications.properties`).

---

## 📜 License

Educational, demonstration, and portfolio purposes. No separate open-source license is specified.

---

**DakPay — Offline Mesh Payment Prototype**
*Offline payment routing • Cryptography • Idempotency • Distributed systems • Spring Boot*
