# PROJECT HANDOFF — SYSARCH32 Laundry Shop Management System (LSMS)

> Revised 2026-12-20 after checking the actual final-project requirements, the approved SRS (SRS-LSMS-001), and the current state of the repository. Where this document and an earlier handoff disagree, this one wins. Where this document and the official requirements (Section 2) disagree, the official requirements win.

---

## 0. Read this first: time, priorities, decisions already made

- **Deadline: Monday, December 21, 2026, 11:59 PM.** That is roughly one day from when this was written. Treat everything below as a triage plan, not a wish list.
- **What gets graded is four links** (a PDF and three videos), submitted through the Google Form. The code is graded *through* the videos. A feature that isn't working on camera earns nothing. A small, solid system that demos cleanly beats a large, half-working one.
- **Deployment is NOT required.** Everything runs on localhost. The two external integrations must really work, though.
- **Decisions already made. Don't reopen them:**
  1. Frontend: **React (Vite)**. Backend: **Java 21 + Spring Boot 3**, one deployable, organized as a **modular monolith**.
  2. Database: **Firebase Cloud Firestore** (project `laundry-shop-management-22f69`), accessed **only by the Spring Boot backend** through the Firebase Admin SDK for Java. The React app never talks to Firestore directly. Existing PostgreSQL data (`lsms_db`) is migrated once, then PostgreSQL is kept read-only as a backup. See 0.1.
  3. External integration 1: **Google Sign-In (Google OAuth 2.0 / OpenID Connect)**. The backend verifies Google's ID token.
  4. External integration 2: **EmailJS REST API**, called **from the Spring Boot backend** to email the claim receipt.
  5. The Flask app is **reference only**. Don't extend it, and don't delete it.

### 0.1 Database: Firestore (decided by the student on 2026-12-20)

The student chose **Cloud Firestore** as the final database. Don't reopen this. Consequences the AI must handle:

- **SRS deviation to acknowledge in the deck.** The SRS (2.1, 2.3, ERD) describes a relational database. Say on the Architecture or Challenges slide that the persistence layer moved to Firestore, and explain how each SRS guarantee is still met:
  - NFR-006 (atomic order/payment writes): **Firestore transactions** (`firestore.runTransaction`).
  - NFR-004 (no injection, role checks): the backend is the only Firestore client and uses typed SDK queries, not string queries. Every endpoint checks the role.
  - ERD relationships: kept as stored document IDs (e.g. `order.customerId`) plus embedded order items.
- **Credentials:** the backend uses the existing service account file, `credentials/firebase-service-account.json`, located through an env var. Never print it, open it on camera, or commit it.
- **Firestore security rules:** set them to deny all client access (`allow read, write: if false;`). The Admin SDK bypasses rules, so the backend still works, and nobody can reach the database from a browser with the web API key.
- **Firestore is a cloud dependency.** Put it on the architecture diagram as a managed cloud database, and cover "Firestore unreachable" on the resilience slide (Section 7.3).
- **No Firebase Authentication.** Firestore is only the database. Staff log in with username/password through our own backend (needed for SRS FR-001 and the 5-attempt lockout in FR-003, which Firebase Auth doesn't provide). Customers use Google Sign-In (Section 7.1). This keeps the Firebase web API key out of the project entirely, which avoids the key confusion the student hit before.

### 0.2 Why EmailJS is called from the backend (important for grading)

The Code-Level Demo must show an **Integration Client in the backend** ("RestTemplate, RestClient, WebClient, or Feign, including timeouts and error handling"). The User Demo must show the failure case by putting "a wrong external URL or an invalid key **in your backend**". The usual EmailJS browser SDK (`@emailjs/browser`) would skip the backend, so it would fail both requirements.

So: Spring Boot calls `POST https://api.emailjs.com/api/v1.0/email/send` with `RestClient`. The student must turn on **EmailJS → Account → Security → "Allow EmailJS API for non-browser applications"** and use the **Private Key** (`accessToken`) along with the Public Key (`user_id`).

### 0.3 SRS conflict to acknowledge, not hide

SRS FR-023 (Won't Have) excludes *automated* SMS/email alerts through gateways. To stay consistent:
- Emailing the receipt is a **staff-triggered, on-demand action** ("Email claim receipt" button / checkbox on order creation). It is not an automated alert system.
- In the pitch deck, under Challenges or Future Improvements, state plainly that the final course requirements called for external integrations, so FR-023's scope was refined to allow an on-demand receipt email.

---

## 1. Project identity

| | |
|---|---|
| Project | Laundry Shop Management System (LSMS) |
| Course | SYSARCH32 — System Architecture and Integration |
| Student | Antoine Federico Godinez, University of Cebu – Banilad |
| SRS | SRS-LSMS-001 v1.0 (`~/Downloads/Laundry Shop Management System - Software Requirements Specification.pdf`) |
| Repo | `/Users/agodinez/Documents/Laundry-Shop-Management-System-work` (branch `main`; remote also has `develop`, `feature/*`) |
| Machine | macOS, VS Code, zsh. Java 21.0.13, Maven 3.10.3, Node 22.24, npm 10.9.9, PostgreSQL 16.16. Don't reinstall any of these. |

**Ask the student once for their class section code.** It's needed in every file name (Section 2). Don't guess it.

---

## 2. Official final requirements (source of truth, from the instructor)

Submit four links through https://forms.gle/P36KcZGN6ietADws5, each shared as **"Anyone with the link can VIEW"**, tested in an incognito window.

| # | Deliverable | Length | File name |
|---|---|---|---|
| 1 | System Pitch Deck (PDF) | 10–15 slides | `SystemName-Lastname-Firstname-Section-PitchDeck.pdf` |
| 2 | Video Presentation (face visible **the whole time**) | 5–7 min | `…-Section-Presentation.mp4` |
| 3.1 | User-Level Demo (no code shown) | 5–8 min | `…-Section-Demo-User.mp4` |
| 3.2 | Code-Level Demo | 8–12 min | `…-Section-Demo-Code.mp4` |

Suggested SystemName: `LSMS`, e.g. `LSMS-Godinez-AntoineFederico-<SECTION>-PitchDeck.pdf`.

**Pitch deck must contain:** Title · Problem · Solution and user roles · Core feature · Architecture diagram (React, Spring Boot and its modules, DB, *all* external systems, arrows showing who calls whom, the architectural style named and justified) · Module boundaries and how modules communicate · **One slide per external integration** (what it is, why, endpoints called, data exchanged) · Sequence diagram of the core feature (user, frontend, backend, DB, external) · Integration resilience (timeouts, errors, retry/fallback) · Tech stack · Screenshots · Challenges and lessons (≥1 integration problem and its fix) · Future improvements.

**Presentation video must:** present the deck; explain problem, solution, core feature; walk through the architecture; explain each integration; explain **one decision, the alternative considered, and the trade-off**. Good candidate: "EmailJS called from the backend instead of the browser SDK: keys stay server-side and timeouts/fallback are possible, at the cost of an extra hop." A second option: "Firestore instead of the relational database in the SRS: managed cloud storage with no server to run, at the cost of joins and SQL reporting (we store copied fields and total reports in Java)."

**User demo must:** log in as **each role** and finish the core feature end to end; show **each** integration working inside the app (not Postman); show ≥1 validation error and ≥1 blocked access attempt; show what the user sees when an external system fails (bad key/URL in the backend); show the rest of the system still working during that failure.

**Code demo must trace ONE core action that uses an external system, in this order:** React component and API call → DevTools Network request/response → Controller (endpoint, role check, validation) → Service and cross-module call → Integration client (timeouts, error handling) → mapping the external response to own DTO/entity → DB record saved → configuration via env vars (no values shown).

**All videos:** at least 720p, clear audio, readable font. **Never show secrets**: no `.env` contents, no login request body, no `Authorization` header in DevTools.

---

## 3. Current repository state (verified 2026-12-20)

- **Flask app (`app.py`, 856 lines)** has the full business logic: register/login with PBKDF2 (`werkzeug`, `pbkdf2:sha256`), 5-attempt / 15-min lockout, 30-min session timeout, orders, sequential stage advance, FR-015 claim block with manager override note, payments, services, consumables (seeded list), reports + CSV, public lookup, claim slip. **Use it as the spec for behavior.**
- **It is currently in a broken hybrid state.** Uncommitted edits make `app.py` read *users* from Firestore (`firebase_db.py`, collection `user_accounts`) while everything else goes through `db.py` → PostgreSQL. `db.py` was edited to write `failed_attempts / locked_until / last_login_at`, but those columns are **not** in `schema.sql`. Don't try to fix the Flask app. Leave these files as they are (backups `*.backup` exist) and don't commit them as part of the new work.
- **`lsms_db` (PostgreSQL)** is the source data to migrate: roles in use are `Attendant` and `Manager` (1 user each, PBKDF2 hashes); 3 customers; 23 orders; services: Wash-Dry-Fold (kg, ₱35, min 3), Dry Cleaning (piece, ₱150, min 1), Pressing/Ironing (piece, ₱25, min 1). Tables match `schema.sql` (7 tables, same as the SRS ERD).
- **Firestore today:** only users have been migrated, into collection `user_accounts`, by `migrate_users.py`. **Known inconsistency:** `migrate_users.py` used the **username** as the document ID, but `firebase_db.py` (`get_user_by_id`, `create_user`) assumes the **user_id** is the document ID. The new backend must look users up by the `username` field and must not trust document IDs in `user_accounts`. The new migration (Section 5) rebuilds a clean `users` collection and leaves `user_accounts` untouched.
- **`.env`** currently holds only `FLASK_SECRET_KEY` and `DATABASE_URL`. `credentials/firebase-service-account.json` exists and is the service account the Spring Boot backend will use. Never print it.
- Root `package.json` / `node_modules` (a stray `firebase` dependency) and `venv_old/` are leftovers. Ignore them; don't delete them.
- `.agents/` and `skills-lock.json` are tooling files. Ignore them.

---

## 4. Target architecture

```
React (Vite, :5173)
   │  REST/JSON + Bearer JWT (our own token)
   ▼
Spring Boot modular monolith (:8080)
   ├── auth        login, lockout, JWT, Google sign-in  ──► Google (oauth2.googleapis.com/tokeninfo)
   ├── users       staff accounts (Manager only)
   ├── customers   CRUD + search
   ├── catalog     service types and pricing
   ├── orders      intake, pricing, tracking code, stage workflow, status log, claim rules, receipt
   ├── payments    record partial/full payments, recompute balance
   ├── inventory   consumables, restock/usage, low-stock flag
   ├── reports     daily/weekly/monthly summaries, CSV
   ├── notifications  email claim receipt ─────────────────► EmailJS (api.emailjs.com/api/v1.0/email/send)
   └── common      errors, validation, security config
   │  Firebase Admin SDK (service account, transactions)
   ▼
Cloud Firestore (Google Cloud, project laundry-shop-management-22f69)
```

**Module rules (say this in the deck):** each module owns its Firestore collections (its repository class is the only code that reads or writes them) and exposes a Java service interface. Other modules call that interface and never touch its repositories directly. `orders` calls `PaymentService` and `CatalogService`; `orders` publishes an `OrderCreatedEvent` / calls `NotificationService` *after the DB commit*, so a slow or failing email never rolls back an order. `reports` is read-only.

**Core feature (use it in every video):** *Create laundry order → claim receipt with tracking code → email the receipt to the customer.* It touches customers, catalog, orders, payments, notifications, and EmailJS.

**Customer role (needed so the demo can "log in as each role"):** a customer signs in with **Google**. The backend verifies the ID token, then matches the Google email to `customer.email`. If there's a match, it issues a `CUSTOMER` JWT that can only read *their own* orders. If not, they get a clear "no customer record with this email; ask the counter staff" message. Google sign-in **never** grants Attendant or Manager. Staff keep username/password login (SRS FR-001, FR-003). The SRS's anonymous lookup (tracking code + phone, FR-021) also stays as a public page.

---

## 5. Firestore data model and migration

### 5.1 Collections

Money is stored as **integer centavos** (`long`), e.g. ₱35.00 → `3500`, so totals never have floating-point errors. The API converts to pesos with 2 decimals. Timestamps are Firestore `Timestamp`, in Asia/Manila time when displayed.

| Collection | Document ID | Fields | SRS |
|---|---|---|---|
| `users` | auto ID | `username` (lowercase, unique), `passwordHash`, `fullName`, `role` (`MANAGER`/`ATTENDANT`), `active`, `failedAttempts`, `lockedUntil`, `lastLoginAt`, `createdAt`, `legacyUserId` | FR-001–003 |
| `customers` | auto ID | `customerNo` (int, human-friendly ID for search), `fullName`, `fullNameLower`, `phone`, `email` (optional), `addressNotes`, `createdAt`, `legacyCustomerId` | FR-004, FR-005 |
| `services` | auto ID | `name`, `pricingUnit` (`kg`/`piece`), `unitRateCents`, `minQuantity`, `turnaroundHours`, `active` | FR-006 |
| `orders` | auto ID | `trackingCode` (unique), `customerId`, `customerName` and `customerPhone` (copied, so lists and lookup need no join), `createdByUserId`, `status`, `items[]` = {`serviceId`, `serviceName`, `pricingUnit`, `quantity`, `billedQuantity`, `appliedRateCents`, `subtotalCents`}, `totalCents`, `paidCents`, `balanceCents`, `specialNotes`, `receivedAt`, `dueAt`, `claimedAt`, `legacyOrderId` | FR-008–015 |
| `orders/{orderId}/statusLog` | auto ID | `fromStatus`, `toStatus`, `changedByUserId`, `changedByName`, `note`, `changedAt` | FR-010, FR-015 |
| `payments` | auto ID | `orderId`, `trackingCode`, `amountCents`, `method` (`Cash`/`E-Wallet/Bank Transfer`), `receivedByUserId`, `paidAt` | FR-013, FR-019 |
| `inventory` | auto ID | `name`, `unit`, `stockQty`, `reorderLevel`, `updatedAt` | FR-016, FR-018 |
| `inventoryTransactions` | auto ID | `itemId`, `itemName`, `changeQty`, `reason` (`RESTOCK`/`USAGE`), `userId`, `createdAt` | FR-017 |
| `emailNotifications` | auto ID | `orderId`, `trackingCode`, `recipient`, `status` (`SENT`/`FAILED`), `reason`, `providerStatusCode`, `attemptedAt` | Code demo "DB record saved" |
| `counters` | `customers`, `orders` | `next` (int) | customerNo / tracking code sequence |

Rules for the repository layer:
- **Every order/payment write that changes two documents runs inside one `runTransaction`.** Examples: create order + bump the counter; record payment + update `paidCents`/`balanceCents`; advance status + write the statusLog entry; inventory change + transaction record.
- **Keep queries index-free** so no composite indexes need to be created in the console. Use only single-field equality or range filters (`trackingCode ==`, `receivedAt` between, `paidAt` between, `customerId ==`), and do sorting and extra filtering in Java. The data is small (one shop), so this is fast enough for NFR-001/002.
- Customer search (FR-005): if the term is all digits, match `customerNo` or `phone`; otherwise do a prefix range on `fullNameLower`. As a simpler fallback, load all customers and filter in Java (fine at this size).
- Uniqueness (username, trackingCode) is checked inside the creating transaction.

### 5.2 One-time migration from PostgreSQL

Back up both sides before anything else:
```bash
pg_dump lsms_db > ~/Documents/lsms_db_backup_$(date +%Y%m%d_%H%M).sql
```
(PostgreSQL stays untouched after this and remains the backup.)

Write the migration as a **Spring Boot `CommandLineRunner` that only runs with the profile `migrate`**. Read PostgreSQL with plain JDBC (`spring-boot-starter-jdbc` + the `postgresql` driver, used only by this profile), then write to Firestore with the Admin SDK:
```bash
cd ~/Documents/Laundry-Shop-Management-System-work/backend && mvn spring-boot:run -Dspring-boot.run.profiles=migrate
```
- **Idempotent:** skip any document whose `legacy…Id` already exists, so running it twice creates no duplicates. Don't delete or overwrite existing Firestore data, and leave the old `user_accounts` collection alone.
- Migrates users, customers, services, orders (with items embedded and `customerName`/`customerPhone` copied), payments, consumables. For each existing order, create one `statusLog` entry, "Migrated from PostgreSQL". Set the counters to max + 1.
- Map roles `Manager` → `MANAGER` and `Attendant` → `ATTENDANT`. Convert NUMERIC to centavos.
- Seed consumables if none exist: Detergent, Fabric Softener, Stain Remover, Hangers, Packaging Bags.
- Prints counts only (e.g. `users: 2, customers: 3, orders: 23`), never document contents.
- ✅ Verify: the counts match `psql -d lsms_db -Atc "select count(*) from laundry_order"` and the same check for the other tables.

**Passwords:** the existing hashes are werkzeug `pbkdf2:sha256:<iter>$<salt>$<hex>`. Migrate them as they are and add a small `LegacyWerkzeugPasswordEncoder` inside a Spring `DelegatingPasswordEncoder`. New and changed passwords use BCrypt; a legacy hash is re-hashed to BCrypt on the next successful login. If that runs long, fall back to resetting the two demo accounts to BCrypt. Record the demo credentials in a git-ignored file, never in chat or the README.

---

## 6. Business rules to implement (from SRS and Flask app)

- Stages, strictly sequential: `Received → Washing → Drying → Folding/Pressing → Ready for Pickup → Claimed`. Each change writes an `orders/{id}/statusLog` entry in the same transaction.
- Line subtotal = `max(quantity, service.min_quantity) × unit_rate`. Use the configured service values. **Don't hard-code** the ₱10/kg / 6 kg / 8 kg-machine rules from earlier chats. They aren't in the SRS or the database. If the student wants them, they're just service settings the manager enters (e.g. Wash ₱10/kg min 6, Dry ₱10/kg min 6). Splitting loads of more than 8 kg is **out of scope** unless the student asks for it again. If they do, keep it simple: `loads = ceil(kg/8)`, each billed at `max(loadKg, min)`.
- Tracking code: unique, human-friendly (e.g. `LSMS-20261221-4F7Q`), generated server-side.
- `due_at = received_at + max(turnaround_hours of selected services)`. Active orders past `due_at` are flagged overdue (FR-012).
- Payment: amount > 0 and ≤ balance due; method `Cash` or `E-Wallet/Bank Transfer`. Recalculate `paidCents` and `balanceCents` in the same Firestore transaction that creates the payment (NFR-006).
- Claim is blocked when `balance_due > 0`, unless a **Manager** gives an override note (FR-015). The API returns HTTP 409 with a readable message.
- Inventory: restock adds; usage subtracts and can't go below 0; `low = stock_qty ≤ reorder_level`.
- Reports (Manager only): date range plus a daily/weekly/monthly preset → total orders, completed (claimed) orders, payments collected, unpaid balances; CSV download.
- Sessions: JWT expires after 30 minutes (NFR-003). Lock the account for 15 minutes after 5 failed logins (FR-003).
- Roles: **ATTENDANT** = customers, orders, payments, stage updates, claim, inventory usage/restock. **MANAGER** = everything, plus services/pricing, staff accounts, thresholds, reports, claim override. **CUSTOMER** = own orders only.

---

## 7. Integration specs (these are what get graded)

### 7.1 Google Sign-In
- Frontend: `@react-oauth/google` `<GoogleLogin>` returns an **ID token** (`credential`) → `POST /api/auth/google { idToken }`.
- Backend `GoogleTokenClient` (Spring `RestClient`, connect timeout 3 s, read timeout 5 s): `GET https://oauth2.googleapis.com/tokeninfo?id_token=…`. Check `aud == GOOGLE_CLIENT_ID`, `iss` ∈ {`accounts.google.com`, `https://accounts.google.com`}, `email_verified == true`, and that `exp` is in the future. Map the response to a `GoogleIdentity` record (sub, email, name, picture).
- Failures: invalid or expired token → 401 "Google sign-in could not be verified". Google unreachable or timed out → 503 "Google sign-in is temporarily unavailable — staff can still log in with username and password." Username/password login keeps working, which is the resilience demo.
- Setup the student does in the Google Cloud console (the Firebase project is also a Google Cloud project, so it can be reused): OAuth consent screen (External, Testing, add their own Gmail as a test user), then create an OAuth Client ID of type Web application with Authorized JavaScript origin `http://localhost:5173`. **Only the Client ID is needed. No client secret is used in this flow.**

### 7.2 EmailJS (receipt email)
- Endpoint: `POST https://api.emailjs.com/api/v1.0/email/send`, JSON body `{ service_id, template_id, user_id: <public key>, accessToken: <private key>, template_params: { to_email, customer_name, tracking_code, items_html, total, paid, balance, due_at } }`. Success is HTTP 200 with the text `OK`. Errors come back as 4xx with a text body.
- Backend `EmailJsClient` (`RestClient`, connect timeout 3 s, read timeout 5 s, **one retry** only on timeout/5xx, no retry on 4xx). Map the result to `EmailResult(status, providerStatusCode, message)` and **always** write an `emailNotifications` document.
- Triggered by: the "Email receipt to customer" checkbox on order creation, and an "Email receipt" button on order detail (which also serves as retry).
- **Fallback:** the order is committed *before* the email is attempted. If EmailJS fails, the API still returns 201 with `emailStatus: "FAILED"` and a message. The UI shows a yellow warning: "Order saved. Receipt email could not be sent (EmailJS unavailable). You can print the receipt or retry." Printing the receipt is the fallback.
- Validation: missing or invalid customer email → 400 field error before any call. Missing EmailJS config → the feature reports "Email is not configured" (status `FAILED`, reason `NOT_CONFIGURED`). Never crash.
- Failure demo: set `EMAILJS_PRIVATE_KEY=wrong` (or `EMAILJS_BASE_URL=https://api.emailjs.com/wrong`), restart the backend, create an order → warning shown. Then show that payments, stage updates and reports still work.

### 7.3 Firestore availability (resilience slide; not one of the two "integration" slides)
- Firestore calls use a timeout: wait on the SDK's `ApiFuture` with `get(5, SECONDS)`. The SDK already retries transient errors and transactions.
- A timeout or `UNAVAILABLE`/`DEADLINE_EXCEEDED` error becomes HTTP 503 `{ "error": "Database temporarily unavailable. Please try again." }` through the global exception handler. The UI shows a banner and keeps the form data, so the user can retry without retyping.
- At startup, `/api/health` reports `firestore: UP/DOWN` from a cheap read (`counters/orders`). The dashboard shows a red "Database offline" badge when it's DOWN.
- Honest limitation for the deck: without Firestore the shop can't record new orders. Offline mode is a Future Improvement.

---

## 8. Configuration (environment variables; names only, never print values)

`backend/.env.example` (loaded via `spring.config.import=optional:file:.env[.properties]`, or exported in the shell):
```
FIREBASE_PROJECT_ID=laundry-shop-management-22f69
FIREBASE_CREDENTIALS_PATH=../credentials/firebase-service-account.json
FIRESTORE_TIMEOUT_SECONDS=5
# Only used by the one-time "migrate" profile:
LEGACY_DB_URL=jdbc:postgresql://localhost:5432/lsms_db
LEGACY_DB_USERNAME=
LEGACY_DB_PASSWORD=
JWT_SECRET=            # ≥ 32 random chars
JWT_TTL_MINUTES=30
CORS_ALLOWED_ORIGIN=http://localhost:5173
GOOGLE_CLIENT_ID=
GOOGLE_TOKENINFO_URL=https://oauth2.googleapis.com/tokeninfo
EMAILJS_BASE_URL=https://api.emailjs.com/api/v1.0/email/send
EMAILJS_SERVICE_ID=
EMAILJS_TEMPLATE_ID=
EMAILJS_PUBLIC_KEY=
EMAILJS_PRIVATE_KEY=
```
`frontend/.env.example`:
```
VITE_API_BASE_URL=http://localhost:8080/api
VITE_GOOGLE_CLIENT_ID=
```
Add `backend/.env`, `frontend/.env`, `credentials/` to `.gitignore` (check that they aren't already tracked). When checking config, show names only, e.g. `grep -E '^[A-Z_]+=' backend/.env | cut -d= -f1`.

---

## 9. Implementation plan, in order (stop and verify after each step)

Work on a new branch: `git switch -c feature/spring-react-final` (don't touch the existing uncommitted Flask edits; leave them unstaged).

1. **Backend skeleton** in `backend/`: Spring Boot 3.4.x/3.5.x, Java 21, deps `web, validation, security, com.google.firebase:firebase-admin (9.x), jjwt (0.12.x)`, plus `jdbc` + `postgresql` for the migrate profile only. **No JPA/Hibernate** (it can't talk to Firestore). Packages `com.lsms.{auth,users,customers,catalog,orders,payments,inventory,reports,notifications,common,config}`. `config/FirebaseConfig` builds the `Firestore` bean from `FIREBASE_CREDENTIALS_PATH`. Global `@RestControllerAdvice` → `{ "error": "...", "fields": {...} }`. ✅ Verify: `mvn spring-boot:run` starts and `GET /api/health` returns 200 with `firestore: UP`.
2. **Back up PostgreSQL, set the Firestore rules to deny all client access, then run the migration (Section 5.2).** ✅ Verify: the counts match PostgreSQL and a re-run creates nothing new.
3. **Auth** (login, lockout, JWT filter, roles, `/api/auth/me`). ✅ Verify with `curl`: wrong password ×5 → locked; Attendant calling `/api/reports` → 403.
4. **Customers, catalog, orders, payments, status workflow, claim rule, receipt DTO.** ✅ Verify with `curl` covering the full order lifecycle, including the 409 claim block.
5. **Inventory, reports + CSV.** ✅ Verify that the totals for the migrated date range match the same totals computed in `psql` on `lsms_db`.
6. **Frontend** in `frontend/` (Vite + React + React Router + plain CSS or a light UI library): Login (password + Google), role-aware layout/nav, Dashboard (counts, overdue, low stock), Customers, New Order (with live price preview), Orders list/search, Order Detail (advance stage, pay, claim/override, print receipt, email receipt), Services (Manager), Inventory, Reports + CSV (Manager), Staff accounts (Manager), public Track Order page, Customer "My Orders". An Axios instance adds the JWT and turns 401 into a redirect to login and 403 into an "Access denied" page. Every form shows field errors, a loading state, and success/error toasts. ✅ Verify by clicking through each role in a browser.
7. **Google Sign-In** end to end. ✅ Verify: a matched email logs in as CUSTOMER; an unmatched email shows the message; a bad `GOOGLE_CLIENT_ID` in the backend → 401 handled.
8. **EmailJS** end to end. ✅ Verify: a real email arrives in the student's inbox (ask them to confirm; don't claim it yourself); a wrong key → FAILED row and the warning in the UI; no email → 400.
9. **Docs**: update `README.md` (how to run backend and frontend, env var names, architecture diagram, module table, integration endpoints, test checklist results). Keep the Flask instructions under "Legacy prototype".
10. **Commit** on the feature branch only after the student agrees. Never commit `.env`, `credentials/`, `node_modules/`, `venv*/`, or `target/`.

Run commands, two terminals:
```bash
cd ~/Documents/Laundry-Shop-Management-System-work/backend && mvn spring-boot:run
```
```bash
cd ~/Documents/Laundry-Shop-Management-System-work/frontend && npm install && npm run dev
```

---

## 10. Test checklist (record pass/fail in the README; screenshots go in the deck)

| # | Test | Expected |
|---|---|---|
| 1 | Manager login / Attendant login | Role-specific dashboard |
| 2 | 5 wrong passwords | Account locked for 15 min |
| 3 | Attendant opens `/reports` or calls `GET /api/reports` | Access denied page / 403 |
| 4 | Create customer with blank name or bad phone/email | Field validation errors |
| 5 | Create order (Wash-Dry-Fold, 2 kg, min 3) | Billed as 3 kg; tracking code generated; receipt shown |
| 6 | Partial payment, then overpayment | Balance recalculated; overpayment rejected |
| 7 | Advance stages up to Ready for Pickup | Each step logged with user and time |
| 8 | Claim with balance > 0 (Attendant) | 409 "settle balance first" |
| 9 | Manager claim with override note | Allowed; note logged |
| 10 | Pay in full → claim | Claimed, `claimed_at` set |
| 11 | Inventory usage below 0 / restock / threshold | Rejected / added / low-stock badge |
| 12 | Report for a date range + CSV | Totals match DB; CSV downloads |
| 13 | Public tracking: correct code + phone / wrong phone | Status shown / "not found" |
| 14 | Google sign-in, matched customer | Sees only own orders |
| 15 | Google sign-in, unknown email | Friendly message, no access |
| 16 | Email receipt, valid config | Email arrives (student confirms); `SENT` document in `emailNotifications` |
| 17 | Email receipt, invalid key | Warning in UI; `FAILED` document; rest of the app works |
| 18 | Order emailed with no customer email | 400 field error |
| 19 | Migration run twice | Same counts as PostgreSQL; no duplicates |
| 20 | Wrong `FIREBASE_CREDENTIALS_PATH` / no internet | Health shows `firestore: DOWN`; API returns 503 with a friendly message, not a stack trace |

---

## 11. Submission production (after the system works)

- **Pitch deck:** build the slides in Section 2's order (about 13–14 slides) and export a PDF with the exact file name. Diagrams: architecture (Section 4), sequence diagram of create-order + EmailJS (React → `POST /api/orders` → OrderController → OrderService → CustomerService/CatalogService → Firestore transaction commit → NotificationService → EmailJsClient → EmailJS → `emailNotifications` write → 201 response with `emailStatus`). Add a resilience slide (timeouts, 1 retry, commit-first fallback, print receipt, Google down → password login, Firestore down → 503 banner). In the code demo, the "Database" step is shown in the **Firebase console → Firestore → `orders` and `emailNotifications`**, with no service-account file or keys on screen.
- **Recording scripts:** write a short shot list for each video with the timing (Presentation 6 min, User demo 7 min, Code demo 10 min). In the code demo, show `.env.example` only, and in DevTools open only the `POST /api/orders` request, never the login request or the Authorization header.
- Recording itself (webcam, screen, upload, sharing) is the student's job. Give them a checklist: 720p+, face visible the whole time in the presentation, file names, "Anyone with the link can view", incognito check, submit the form before 11:59 PM.

---

## 12. Working rules for the AI

1. Inspect before changing. Don't repeat inspections already recorded in Section 3 unless something fails.
2. Give complete files or precise patches. Never write "implement the rest yourself".
3. Say exactly where each file goes and whether to replace, append, or edit a section.
4. One meaningful step at a time, each followed by a verification command and its expected output.
5. Never print or commit secrets (`.env` values, service-account JSON, EmailJS private key, JWT secret, passwords). List env var *names* only.
6. Don't delete databases, backups, credentials, the Flask app, or git history. That includes `lsms_db` and the existing Firestore `user_accounts` collection. Back up before migrating. Don't reset or force-push.
7. Don't claim something works until you've run it. For email delivery, ask the student to confirm it arrived.
8. Rubric items come before polish. Keep the UI clean, responsive at 1280×720, and plain. No heavy animation.
9. Keep explanations short and beginner-friendly: what the step does, the command, what success looks like.
10. If a choice comes up that this document doesn't settle, pick the option that's safest for a working demo by the deadline, state it in one line, and continue.
