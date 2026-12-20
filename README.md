# Laundry Shop Management System (LSMS)

SYSARCH32 final project by Antoine Federico Godinez. A web system that replaces paper logbooks in a laundry shop: customer intake, order workflow, payments and claim receipts, consumable inventory, and sales reports.

**Architecture:** React (Vite) frontend → Spring Boot 3 / Java 21 **modular monolith** → Cloud Firestore, plus two external integrations: **Google Sign-In** (customer login) and **EmailJS** (claim receipt email).

```
React :5173 ──REST/JSON + JWT──► Spring Boot :8080 ──Admin SDK──► Cloud Firestore
                                   ├── auth ──────────────► Google tokeninfo (verify ID token)
                                   └── notifications ─────► EmailJS REST API (send receipt)
```

| Backend module | Responsibility | Firestore collections |
|---|---|---|
| `auth` | Staff login, 5-attempt lockout, JWT (30 min), Google sign-in | — |
| `users` | Staff accounts (manager only) | `users` |
| `customers` | Customer profiles and search | `customers` |
| `catalog` | Services, rates, minimum quantity, turnaround | `services` |
| `orders` | Intake, pricing, tracking codes, workflow, claim rule, receipts | `orders`, `orders/{id}/statusLog` |
| `payments` | Partial/full payments (saved in the same transaction as the order balance) | `payments` |
| `inventory` | Consumables, restock/usage, low-stock flag | `inventory`, `inventoryTransactions` |
| `reports` | Daily/weekly/monthly summaries, CSV, dashboard (read-only) | — |
| `notifications` | EmailJS client + log of every email attempt | `emailNotifications` |

Modules call each other only through service classes (e.g. `OrderService` → `CustomerService`, `CatalogService`, `PaymentService`, `NotificationService`). The receipt email is sent only **after** the order transaction commits, so an EmailJS failure never loses an order.

## Roles
- **Shop Manager (`MANAGER`)**: everything, plus pricing, staff accounts, reports/CSV, and claim override.
- **Attendant / Cashier (`ATTENDANT`)**: customers, orders, payments, stage updates, releasing orders, inventory usage.
- **Customer (`CUSTOMER`)**: signs in with Google (email must match their customer record) and sees only their own orders. Anyone can use the public **Track order** page with a tracking code and phone number.

## First-time setup (macOS)

You need Java 21, Maven, and Node.js (already installed). Run each command from the project folder.

1. Backend settings: copy the example file, then fill in the values (see "External integrations" below).
   ```bash
   cp backend/.env.example backend/.env
   ```
   `JWT_SECRET` must be at least 32 random characters. Generate one with `openssl rand -base64 48`.
   `FIREBASE_CREDENTIALS_PATH` points to `credentials/firebase-service-account.json` (never commit or show this file).
2. Frontend settings:
   ```bash
   cp frontend/.env.example frontend/.env
   ```
3. Install frontend packages:
   ```bash
   npm --prefix frontend install
   ```

## Run the system (two terminals)

Terminal 1 — backend (uses Java 21 even if a newer Java is installed):
```bash
cd backend && JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn spring-boot:run
```
Terminal 2 — frontend:
```bash
npm --prefix frontend run dev
```
Open http://localhost:5173. Health check: http://localhost:8080/api/health shows `{"api":"UP","firestore":"UP"}`.

## External integrations

### Google Sign-In (customers)
1. In Google Cloud Console (project `laundry-shop-management-22f69`): **APIs & Services → OAuth consent screen**: External, Testing; add your Gmail as a test user.
2. **Credentials → Create credentials → OAuth client ID → Web application**. Authorized JavaScript origins: `http://localhost:5173` (and `http://localhost`).
3. Put the Client ID in **both** `backend/.env` (`GOOGLE_CLIENT_ID`) and `frontend/.env` (`VITE_GOOGLE_CLIENT_ID`). No client secret is needed.
4. Give a customer the same email address in the Customers page, then sign in with Google on the login page.

Backend call: `GET https://oauth2.googleapis.com/tokeninfo?id_token=…` (`auth/GoogleTokenClient.java`, 3 s connect / 5 s read timeout). It checks `aud`, `iss`, `email_verified`, and `exp`. Errors: invalid token → 401; Google unreachable → 503 "staff can still log in with username and password".

### EmailJS (claim receipt email)
1. At emailjs.com: add an **Email Service** (e.g. Gmail) → copy the Service ID.
2. Create an **Email Template**. Set "To Email" to `{{to_email}}` and use these variables in the body: `{{to_name}} {{tracking_code}} {{items}} {{total}} {{paid}} {{balance}} {{due_at}} {{status}} {{shop_name}}`. Copy the Template ID.
3. **Account → General**: copy the Public Key and Private Key. **Account → Security**: turn ON "Allow EmailJS API for non-browser applications".
4. Fill `EMAILJS_SERVICE_ID`, `EMAILJS_TEMPLATE_ID`, `EMAILJS_PUBLIC_KEY`, and `EMAILJS_PRIVATE_KEY` in `backend/.env`, then restart the backend.

Backend call: `POST https://api.emailjs.com/api/v1.0/email/send` (`notifications/EmailJsClient.java`, 3 s / 5 s timeouts, one retry on timeout/5xx only). Every attempt is saved in `emailNotifications` (status, reason, provider HTTP code).

**Failure demo:** set `EMAILJS_PRIVATE_KEY=wrong` in `backend/.env` and restart the backend. Creating an order still succeeds, a yellow warning says the email could not be sent, and the receipt can still be printed. Payments, stages, and reports keep working.

## Data migration (already done on 2026-12-21)
Existing PostgreSQL data (`lsms_db`) was copied to Firestore by a one-time Spring profile. PostgreSQL was only read, and a backup was taken first (`~/Documents/lsms_db_backup_20261221_0001.sql`). Re-running it is safe because already-migrated rows are skipped:
```bash
cd backend && JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn spring-boot:run -Dspring-boot.run.profiles=migrate
```
Demo staff accounts `demo.manager` and `demo.attendant` exist. Their passwords are in `backend/demo-credentials.local.txt` (git-ignored; never show it on screen). Migrated accounts keep their old passwords and are upgraded to BCrypt on first login.

## Test results (2026-12-21)
- **API checks:** 50/50 passed (scripted against the running backend). Covered: login, legacy password upgrade, 5-attempt lockout, 401/403 role blocking, customer validation and search, pricing with minimum quantity, tracking code, down payment limit, partial/full payments, overpayment rejection, sequential stages with status log, claim blocked with balance (409), manager override with note, inventory usage/restock/negative-stock rejection, reports, CSV, public tracking (right/wrong phone), and Google sign-in not configured (503).
- **Report totals** match PostgreSQL exactly (orders, claimed, payments collected, outstanding balance).
- **EmailJS failure:** a real call with an invalid key was rejected by EmailJS (HTTP 400). The order was kept, a `FAILED` record was saved, and the next stage update still worked.
- **Firestore unreachable** (wrong credentials path): health shows `firestore: DOWN` and the API returns a friendly 503.
- **Browser:** login validation, wrong password, attendant blocked from Reports, new order with live price preview and payment validation, order detail with email fallback, manager reports page. No console errors.
- **Not yet tested:** a successful Google sign-in and a successfully delivered email. Both need the keys above.

## Legacy prototype
The original Flask + PostgreSQL prototype (`app.py`, `db.py`, `templates/`, `schema.sql`) is kept for reference only. It is not part of the final architecture.

---

# Legacy README (Flask prototype)

A web-based Laundry Shop Management System built for **SYSARCH32** to replace manual paper logbooks and spreadsheets with centralized order intake, stage tracking, billing/receipts, consumable inventory monitoring, and operational reporting[cite: 5].

## Overview & Roles

LSMS supports three user roles defined in `SRS-LSMS-001`[cite: 5]:
- **Laundry Attendant / Cashier:** Registers customers, creates laundry orders, records payments, advances order stages, releases claimed orders, and logs consumable usage.
- **Shop Manager / Owner:** Manages staff accounts and service pricing, monitors overdue orders and low-stock consumables, and reviews sales/order reports.
- **Customer:** Drops off laundry, receives a claim receipt with a tracking code, checks order status, and settles any remaining balance at pickup.

## Key Features & SRS Alignment

- **Authentication & Role-Based Access Control (`FR-001`–`FR-003`, `NFR-003`–`NFR-004`):** Login/logout, role-based dashboards and route guards, salted password hashing (`pbkdf2:sha256` on macOS Python 3.9 / LibreSSL), session handling, and account lockout after failed attempts.
- **Customer & Service Management (`FR-004`–`FR-006`):** Customer profile creation/search and service rate setup (per-kg or per-piece pricing, minimum quantity rules, turnaround hours).
- **Order Intake, Workflow & Billing (`FR-008`–`FR-015`):** Automatic tracking code generation, cost calculation, sequential workflow stages (`Received` → `Washing` → `Drying` → `Folding/Pressing` → `Ready for Pickup` → `Claimed`), partial/full payments, balance-due pickup guards, and printable claim receipts.
- **Consumable Inventory (`FR-016`–`FR-018` — Planned/In Progress):** Track supplies (detergent, fabric softener, stain remover, hangers, packaging bags), restocks/usage deductions, and reorder-threshold low-stock flags.
- **Sales & Order Reporting (`FR-019`–`FR-020` — Planned/In Progress):** Daily, weekly, and monthly summaries of logged/claimed orders, collected payments, and unpaid balances, with CSV export.

> **Out of Scope (`FR-022`–`FR-024`):** Direct hardware/scale integration, automated SMS/email gateways, and delivery routing or multi-branch consolidation are excluded from this release[cite: 5].

## Project Structure

```text
Laundry-Shop-Management-System/
├── app.py              # Flask application routes, auth, and workflow logic
├── db.py               # Database / data store layer
├── requirements.txt    # Python dependencies
├── .env.example        # Environment variable template
├── .gitignore          # Ignored files (venv/, .env, local data store)
├── static/             # CSS and frontend assets
├── templates/          # Jinja2 HTML templates
└── docs/               # Project documentation (e.g., SRS PDF)
```

## Setup & Running Locally (macOS / VS Code)

1. **Open the project folder in VS Code** (`~/Laundry-Shop-Management-System`) and open a terminal (**`Control + ` ``**).

2. **Activate the virtual environment and install dependencies:**
   ```bash
   python3 -m venv venv
   source venv/bin/activate
   pip install -r requirements.txt
   ```

3. **Configure environment variables:**
   Copy `.env.example` to `.env` (if present) and set your secret/database values before running the app.

4. **Start the Flask server:**
   ```bash
   python3 app.py
   ```
   Open **`http://127.0.0.1:5000`** in your browser.

## Git Branching Workflow

- `main`: Production/baseline branch (updated via Pull Request from `develop`).
- `develop`: Integration branch for completed features.
- `feature/*`: Individual feature branches created from `develop`, merged into `develop` via Pull Request (keeping merged branches undeleted), then promoted to `main` via Pull Request.

## Documentation

- **SRS Document:** `SYSARCH32_Godinez_AntoineFederico_LaundryShopManagementSystem_SRS.pdf` (Version 1.0, Approved Baseline, November 30, 2026)[cite: 5].