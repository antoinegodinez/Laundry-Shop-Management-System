# Laundry Shop Management System (LSMS)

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