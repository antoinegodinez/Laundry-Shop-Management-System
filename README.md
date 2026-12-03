# Laundry Shop Management System (LSMS)

**Student:** Antoine Federico Godinez  
**Course / Section:** SYSARCH32  
**Repository:** https://github.com/antoinegodinez/Laundry-Shop-Management-System  

## Overview
A web-based Laundry Shop Management System (LSMS) built with Python (Flask) and Firebase Firestore (with automatic local JSON persistence fallback when Firebase credentials are not configured). It implements:
1. **Standard Account Module:** User Registration, Login/Logout with salted password hashing, 5-attempt lockout, 30-minute session timeout, Role-Based Dashboards (`Shop Manager / Owner` and `Laundry Attendant / Cashier`), and User Profile management.
2. **Core Feature Vertical Slice (Order Intake, Workflow Tracking & Billing):** Customer registration/search, multi-service order intake with minimum quantity rules and tracking codes, stage progression (`Received` → `Washing` → `Drying` → `Folding/Pressing` → `Ready for Pickup` → `Claimed`), partial/full payments with balance enforcement before release, printable claim receipts, and order cancellation/deletion (Manager-only on `Received` orders).

## Tech Stack
- **Backend:** Python 3, Flask, Werkzeug Security
- **Database:** Firebase Firestore (`firebase-admin`) with local JSON fallback (`data/lsms_store.json`) for immediate offline/local testing
- **Frontend:** HTML5, CSS3, Vanilla JavaScript (Jinja2 templates)

## Setup & Execution
1. Clone the repository:
   ```bash
   git clone https://github.com/antoinegodinez/Laundry-Shop-Management-System.git
   cd Laundry-Shop-Management-System
   ```
2. Create and activate a virtual environment:
   ```bash
   python3 -m venv venv
   source venv/bin/activate
   ```
3. Install dependencies:
   ```bash
   pip install -r requirements.txt
   ```
4. *(Optional)* Configure Firebase Firestore:
   - Place your Firebase Admin SDK service account JSON in the project root as `firebase-service-account.json` (ignored by `.gitignore`) or set `FIREBASE_CREDENTIALS_PATH` in `.env`.
   - If no Firebase key is provided, the app automatically stores all records in `data/lsms_store.json` so you can test every feature immediately.
5. Run the application:
   ```bash
   python3 app.py
   ```
6. Open `http://127.0.0.1:5000` in your browser.

## Default Test Accounts
- **Shop Manager / Owner:** `manager1` / `Manager@123`
- **Laundry Attendant / Cashier:** `attendant1` / `Attendant@123`
