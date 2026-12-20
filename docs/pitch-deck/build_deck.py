"""
Builds the LSMS pitch deck (HTML) and exports it to PDF with Google Chrome.

Usage (from the project folder):
    python3 docs/pitch-deck/build_deck.py            # section shown as "SECTION" (placeholder)
    python3 docs/pitch-deck/build_deck.py G1         # your class section, e.g. G1

Output: docs/pitch-deck/LSMS-Godinez-AntoineFederico-<SECTION>-PitchDeck.pdf
"""
import html
import pathlib
import subprocess
import sys

SECTION = sys.argv[1] if len(sys.argv) > 1 else "SECTION"
HERE = pathlib.Path(__file__).resolve().parent
SHOTS = (HERE.parent / "screenshots").as_uri()
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"

BLUE, DARK, GREEN, AMBER, RED, GREY = "#1d6fb8", "#102a43", "#1e8a4c", "#b26a00", "#c0392b", "#6b7785"


def box(x, y, w, h, title, lines=(), fill="#fff", stroke=BLUE, title_color=DARK, size=15):
    out = [f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="10" fill="{fill}" stroke="{stroke}" stroke-width="2"/>',
           f'<text x="{x + w / 2}" y="{y + 24}" text-anchor="middle" font-weight="700" font-size="{size}" fill="{title_color}">{html.escape(title)}</text>']
    for i, line in enumerate(lines):
        out.append(f'<text x="{x + w / 2}" y="{y + 46 + i * 18}" text-anchor="middle" font-size="12.5" fill="{GREY}">{html.escape(line)}</text>')
    return "\n".join(out)


def arrow(x1, y1, x2, y2, label="", color=DARK, dashed=False, lx=None, ly=None, anchor="middle"):
    dash = ' stroke-dasharray="6 4"' if dashed else ""
    s = f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}" stroke="{color}" stroke-width="2"{dash} marker-end="url(#arr)"/>'
    if label:
        lx = (x1 + x2) / 2 if lx is None else lx
        ly = (y1 + y2) / 2 - 6 if ly is None else ly
        s += f'<text x="{lx}" y="{ly}" text-anchor="{anchor}" font-size="12" fill="{color}" font-weight="600">{html.escape(label)}</text>'
    return s


DEFS = f'<defs><marker id="arr" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0,0 L10,5 L0,10 z" fill="{DARK}"/></marker></defs>'


def architecture_svg():
    p = [f'<svg viewBox="0 -34 1180 554" xmlns="http://www.w3.org/2000/svg" font-family="system-ui, sans-serif">', DEFS]
    # Users
    p.append(box(20, 30, 190, 120, "Users (browser)", ["Shop Manager", "Attendant / Cashier", "Customer"], fill="#f4f6f9", stroke=GREY))
    # React
    p.append(box(20, 220, 190, 150, "React frontend", ["Vite, React Router", "Axios + JWT", "Google Sign-In button", "localhost:5173"]))
    p.append(arrow(115, 150, 115, 218, "uses", lx=135, anchor="start"))
    # Spring Boot container
    p.append(f'<rect x="290" y="20" width="560" height="480" rx="14" fill="#e8f1fb" stroke="{BLUE}" stroke-width="2.5"/>')
    p.append(f'<text x="570" y="48" text-anchor="middle" font-weight="800" font-size="17" fill="{DARK}">Spring Boot 3 / Java 21 — modular monolith (localhost:8080)</text>')
    mods = [("customers", "profiles, search"), ("users", "staff accounts"), ("auth", "login, lockout, JWT"),
            ("catalog", "services, pricing"), ("orders", "intake, workflow, claim"), ("payments", "partial / full"),
            ("inventory", "consumables"), ("reports", "summaries, CSV"), ("notifications", "receipt email")]
    for i, (name, desc) in enumerate(mods):
        cx, cy = 310 + (i % 3) * 180, 70 + (i // 3) * 95
        stroke = AMBER if name in ("auth", "notifications") else BLUE
        p.append(box(cx, cy, 160, 75, name, [desc], stroke=stroke, size=14))
    p.append(f'<text x="570" y="372" text-anchor="middle" font-size="13" fill="{DARK}">Modules talk only through Java service interfaces</text>')
    p.append(f'<text x="570" y="392" text-anchor="middle" font-size="13" fill="{DARK}">(OrderService → CustomerService, CatalogService, PaymentService, NotificationService)</text>')
    p.append(box(330, 410, 480, 70, "common + config", ["Spring Security filter (JWT + roles) · validation · global error handler · FirestoreProvider"], stroke=GREY, size=13))
    p.append(arrow(212, 295, 288, 295, "REST/JSON + Bearer JWT", lx=250, ly=285))
    p.append(arrow(288, 320, 212, 320, "JSON (DTOs)", dashed=True, lx=250, ly=338))
    # Externals
    p.append(box(940, 30, 220, 120, "Google OAuth 2.0", ["oauth2.googleapis.com", "GET /tokeninfo", "verify ID token"], stroke=AMBER))
    p.append(box(940, 190, 220, 120, "EmailJS", ["api.emailjs.com", "POST /api/v1.0/email/send", "claim receipt email"], stroke=AMBER))
    p.append(box(940, 350, 220, 130, "Cloud Firestore", ["Google Cloud (managed DB)", "Firebase Admin SDK", "transactions"], stroke=GREEN))
    p.append(arrow(830, 100, 938, 90, ""))
    p.append(f'<text x="1050" y="170" text-anchor="middle" font-size="12" font-weight="600" fill="{DARK}">RestClient · 3s / 5s timeout</text>')
    p.append(arrow(830, 290, 938, 260, ""))
    p.append(f'<text x="1050" y="330" text-anchor="middle" font-size="12" font-weight="600" fill="{DARK}">RestClient · timeout + 1 retry</text>')
    p.append(arrow(852, 445, 938, 420, "gRPC", lx=890, ly=420))
    p.append(f'<path d="M 115 30 V -14 H 1050 V 26" fill="none" stroke="{AMBER}" stroke-width="1.8" stroke-dasharray="5 4" marker-end="url(#arr)"/>')
    p.append(f'<text x="580" y="-20" text-anchor="middle" font-size="12.5" font-weight="600" fill="{AMBER}">Google Sign-In popup: the browser gets a Google ID token, then sends it to the backend</text>')
    p.append("</svg>")
    return "\n".join(p)


def sequence_svg():
    cols = [("Attendant", 70), ("React\nNewOrderPage", 250), ("OrderController\n+ OrderService", 470),
            ("Cloud\nFirestore", 690), ("NotificationService\nEmailJsClient", 880), ("EmailJS\nAPI", 1080)]
    p = [f'<svg viewBox="0 0 1160 590" xmlns="http://www.w3.org/2000/svg" font-family="system-ui, sans-serif">', DEFS]
    for name, x in cols:
        lines = name.split("\n")
        p.append(f'<rect x="{x - 80}" y="8" width="160" height="46" rx="8" fill="{DARK}"/>')
        for i, l in enumerate(lines):
            p.append(f'<text x="{x}" y="{28 + i * 16 - (8 if len(lines) == 1 else 0) + (8 if len(lines) == 1 else 0)}" text-anchor="middle" fill="#fff" font-size="13" font-weight="700">{html.escape(l)}</text>')
        p.append(f'<line x1="{x}" y1="54" x2="{x}" y2="585" stroke="#c5ced8" stroke-width="2" stroke-dasharray="5 5"/>')
    X = dict((n.split("\n")[0], x) for n, x in cols)
    a, r, c, f, n, e = X["Attendant"], X["React"], X["OrderController"], X["Cloud"], X["NotificationService"], X["EmailJS"]
    steps = [
        (a, r, "1. fill form, click Create order", False),
        (r, c, "2. POST /api/orders  (Bearer JWT)", False),
        (c, c, "3. role check + @Valid validation", False),
        (c, f, "4. read customer + services", False),
        (f, c, "5. documents", True),
        (c, f, "6. runTransaction: counter, order, statusLog, payment", False),
        (f, c, "7. committed", True),
        (c, n, "8. sendReceipt(ReceiptEmail)", False),
        (n, e, "9. POST /api/v1.0/email/send", False),
        (e, n, "10. 200 OK  (or 4xx / timeout)", True),
        (n, f, "11. save emailNotifications {SENT|FAILED}", False),
        (n, c, "12. EmailResult", True),
        (c, r, "13. 201 {order, email: {status, message}}", True),
        (r, a, "14. receipt + green / yellow email banner", True),
    ]
    y = 84
    for x1, x2, label, dashed in steps:
        if x1 == x2:
            p.append(f'<path d="M {x1} {y - 4} h 40 v 16 h -38" fill="none" stroke="{DARK}" stroke-width="2" marker-end="url(#arr)"/>')
            p.append(f'<text x="{x1 + 48}" y="{y + 10}" font-size="14" fill="{DARK}" font-weight="600">{html.escape(label)}</text>')
        else:
            color = AMBER if e in (x1, x2) else (GREEN if f in (x1, x2) else DARK)
            d = 1 if x2 > x1 else -1
            dash = ' stroke-dasharray="6 4"' if dashed else ""
            p.append(f'<line x1="{x1}" y1="{y}" x2="{x2 - d * 10}" y2="{y}" stroke="{color}" stroke-width="2.2"{dash}/>')
            p.append(f'<polygon points="{x2},{y} {x2 - d * 12},{y - 6} {x2 - d * 12},{y + 6}" fill="{color}"/>')
            p.append(f'<text x="{(x1 + x2) / 2}" y="{y - 7}" text-anchor="middle" font-size="14" font-weight="600" fill="{color}">{html.escape(label)}</text>')
        y += 36
    p.append("</svg>")
    return "\n".join(p)


def shot(name, caption):
    return f'<figure><img src="{SHOTS}/{name}" alt=""><figcaption>{html.escape(caption)}</figcaption></figure>'


SLIDES = []


def slide(title, body, kicker=""):
    k = f'<div class="kicker">{kicker}</div>' if kicker else ""
    SLIDES.append(f'<section class="slide">{k}<h1>{title}</h1>{body}<footer>LSMS · Godinez, Antoine Federico · {html.escape(SECTION)}</footer></section>')


# 1 Title
SLIDES.append(f"""<section class="slide title">
  <img class="logo" src="{(HERE.parents[1] / 'frontend/public/favicon.svg').as_uri()}" alt="">
  <h1>Laundry Shop Management System</h1>
  <p class="sub">Order intake, laundry workflow, billing, inventory and reports — in one web system</p>
  <p class="who"><strong>Antoine Federico Godinez</strong><br>SYSARCH32 — System Architecture and Integration<br>Section: {html.escape(SECTION)} · University of Cebu – Banilad</p>
</section>""")

# 2 Problem
slide("Problem", """
<div class="two"><div>
<p class="lead">Small laundry shops still run on handwritten logbooks, carbon claim slips and separate spreadsheets.</p>
<ul>
<li><b>Who:</b> counter attendants/cashiers and the shop owner</li>
<li>Smudged or lost paper slips, arithmetic mistakes on weights and partial payments</li>
<li>Staff cannot quickly tell a customer which stage an order is in</li>
<li>Garments released while a balance is still unpaid</li>
<li>Owner spends hours tallying daily sales and checking supplies</li>
</ul></div>
<div class="callout"><h3>Why it matters</h3><p>Every lost slip or wrong total is lost money and a lost customer. The owner has no reliable picture of revenue, unpaid balances or low supplies.</p></div></div>""", "1 · The problem")

# 3 Solution & roles
slide("Solution and user roles", """
<p class="lead">LSMS is a web system that replaces the logbook: every order, payment, stage change and stock movement is recorded once, with who did it and when.</p>
<div class="cards3">
<div class="card"><h3>👩‍💼 Shop Manager</h3><p>Sets service prices and minimums, manages staff accounts, reviews daily/weekly/monthly reports and CSV, monitors overdue orders and low stock, may override release of unpaid orders with a note.</p></div>
<div class="card"><h3>🧺 Attendant / Cashier</h3><p>Registers customers, creates orders, records partial and full payments, moves orders through the six stages, releases claimed orders, records detergent and supply usage.</p></div>
<div class="card"><h3>🙋 Customer</h3><p>Receives a claim receipt (printed or emailed) with a tracking code, checks status on the public tracking page or by signing in with Google to see only their own orders.</p></div>
</div>""", "2 · The solution")

# 4 Core feature
slide("Core feature: order intake → claim receipt → email", f"""
<div class="two"><div>
<ol class="steps">
<li>Attendant picks or registers the customer</li>
<li>Enters weight / pieces per service — the price is computed live, with the service minimum (e.g. 2.5 kg billed as 3 kg)</li>
<li>Optional down payment (Cash or E-Wallet/Bank Transfer)</li>
<li>Backend saves order + tracking code + first status + payment in <b>one Firestore transaction</b></li>
<li>Claim receipt is printed and, if ticked, <b>emailed through EmailJS</b></li>
<li>Order then moves Received → Washing → Drying → Folding/Pressing → Ready → Claimed; it cannot be claimed with a balance</li>
</ol>
<p class="note">Why core: every other module (payments, workflow, reports, inventory) starts from an order. It also uses an external system (EmailJS).</p>
</div>{shot('04-order-detail.jpg', 'Order detail: billed quantity, balance, stages, email log')}</div>""", "3 · Core feature")

# 5 Architecture
slide("System architecture", f"""
<div class="diagram">{architecture_svg()}</div>
<p class="note"><b>Style: modular monolith.</b> One Spring Boot application (one deploy, one process, simple to run on localhost) whose code is split into modules with strict boundaries. Chosen because a single shop has low load and one developer — microservices would add network calls, separate deploys and distributed transactions with no benefit, while the module boundaries still let us split a module out later.</p>""", "4 · Architecture")

# 6 Module boundaries
slide("Module boundaries and communication", """
<table class="grid">
<tr><th>Module</th><th>Responsible for</th><th>Owns (Firestore)</th></tr>
<tr><td>auth</td><td>Staff login, 5-attempt lockout, JWT (30 min), Google sign-in</td><td>—</td></tr>
<tr><td>users</td><td>Staff accounts and roles (manager only)</td><td>users</td></tr>
<tr><td>customers</td><td>Customer profiles, search by name / phone / customer #</td><td>customers</td></tr>
<tr><td>catalog</td><td>Services, rate per kg/piece, minimum quantity, turnaround</td><td>services</td></tr>
<tr><td>orders</td><td>Intake, pricing, tracking code, stage workflow, claim rule, receipt</td><td>orders, statusLog</td></tr>
<tr><td>payments</td><td>Partial / full payments, joins the order's transaction</td><td>payments</td></tr>
<tr><td>inventory</td><td>Consumables, restock / usage, low-stock flag</td><td>inventory, inventoryTransactions</td></tr>
<tr><td>reports</td><td>Daily/weekly/monthly summaries, CSV, dashboard (read-only)</td><td>—</td></tr>
<tr><td>notifications</td><td>EmailJS client, log of every email attempt</td><td>emailNotifications</td></tr>
</table>
<p class="note"><b>How they communicate:</b> synchronous calls through Spring service classes (constructor injection). Only a module's own service touches its collections. Orders hands notifications a <code>ReceiptEmail</code> DTO, so notifications never reads orders — no circular dependency.</p>""", "5 · Modules")

# 7 Google
slide("External integration 1: Google Sign-In (OAuth 2.0 / OpenID Connect)", """
<div class="two"><div>
<h3>What and why</h3>
<p>Customers sign in with their Google account — no new password to remember. The backend <b>verifies</b> the token with Google and maps the Google email to the customer record; Google sign-in can only ever give the <b>CUSTOMER</b> role.</p>
<h3>Endpoints</h3>
<ul><li>Browser: Google Identity Services popup → returns an <b>ID token</b></li>
<li>React → backend: <code>POST /api/auth/google {idToken}</code></li>
<li>Backend → Google: <code>GET https://oauth2.googleapis.com/tokeninfo?id_token=…</code></li></ul>
</div><div>
<h3>Data exchanged</h3>
<ul><li><b>Sent:</b> the ID token only</li>
<li><b>Received:</b> <code>aud, iss, sub, email, email_verified, name, exp</code></li>
<li>Checked: aud = our Client ID, iss = accounts.google.com, email verified, not expired</li>
<li>Mapped to our own <code>GoogleIdentity</code> record → customer lookup by email → our own JWT</li></ul>
<h3>Code</h3><p><code>auth/GoogleTokenClient.java</code> (Spring RestClient, 3 s connect / 5 s read timeout)</p>
</div></div>""", "6 · Integrations")

# 8 EmailJS
slide("External integration 2: EmailJS (claim receipt email)", """
<div class="two"><div>
<h3>What and why</h3>
<p>EmailJS sends transactional email through the shop's own mailbox without running a mail server. Staff tick "Email receipt" (or click it later) so the customer gets the tracking code and balance in their inbox.</p>
<h3>Endpoint</h3>
<p><code>POST https://api.emailjs.com/api/v1.0/email/send</code><br>called from the <b>backend</b> (keys never reach the browser)</p>
<h3>Code</h3><p><code>notifications/EmailJsClient.java</code>, <code>NotificationService.java</code></p>
</div><div>
<h3>Data exchanged</h3>
<pre>{ "service_id": "…", "template_id": "…",
  "user_id": "&lt;public key&gt;", "accessToken": "&lt;private key&gt;",
  "template_params": { "to_email", "to_name",
    "tracking_code", "items", "total", "paid",
    "balance", "due_at", "status" } }</pre>
<p><b>Response:</b> <code>200 "OK"</code> or 4xx/5xx text → mapped to our <code>EmailResult(SENT|FAILED, code, reason)</code> and saved in <code>emailNotifications</code>.</p>
</div></div>""", "6 · Integrations")

# 9 Sequence
slide("Integration flow: create order and email the receipt", f'<div class="diagram tall">{sequence_svg()}</div>', "7 · Sequence diagram")

# 10 Resilience
slide("Integration resilience", """
<table class="grid">
<tr><th>Situation</th><th>What the system does</th><th>What the user sees</th></tr>
<tr><td>EmailJS slow</td><td>3 s connect / 5 s read timeout, <b>1 retry</b> on timeout or 5xx only</td><td>Waits at most ~10 s, then a warning</td></tr>
<tr><td>EmailJS down / wrong key</td><td>4xx is not retried; order is <b>already committed</b> before the email call; attempt saved as FAILED</td><td>Yellow banner: "Order saved. Receipt email could not be sent… print or retry". Print still works</td></tr>
<tr><td>Email not configured</td><td>No call made, reason NOT_CONFIGURED; dashboard warning</td><td>"Email is not set up… print the receipt"</td></tr>
<tr><td>Google unreachable</td><td>Timeout → HTTP 503</td><td>"Google sign-in is temporarily unavailable — staff can still log in with username and password"</td></tr>
<tr><td>Invalid / expired Google token</td><td>Rejected (aud / iss / exp checks) → 401</td><td>"Google sign-in could not be verified"</td></tr>
<tr><td>Firestore unreachable</td><td>Every call has a 5 s limit; global handler → 503; health shows DOWN</td><td>"Database temporarily unavailable" banner, no crash, form data kept</td></tr>
</table>
<p class="note">Principle: <b>commit first, notify second</b> — an external failure can never lose an order or payment.</p>""", "8 · Resilience")

# 11 Tech stack
slide("Technology stack", """
<div class="cards3">
<div class="card"><h3>Frontend</h3><ul><li>ReactJS 19 + Vite</li><li>React Router</li><li>Axios (JWT interceptor)</li><li>@react-oauth/google</li><li>Plain CSS, printable receipt</li></ul></div>
<div class="card"><h3>Backend</h3><ul><li>Java 21, Spring Boot 3.5</li><li>Spring Web, Validation, Security</li><li>JJWT (30-min tokens), BCrypt</li><li>Spring RestClient for external APIs</li><li>Maven</li></ul></div>
<div class="card"><h3>Data and external</h3><ul><li>Cloud Firestore (Firebase Admin SDK)</li><li>Google OAuth 2.0 tokeninfo</li><li>EmailJS REST API</li><li>PostgreSQL (legacy, migrated once)</li><li>Git + GitHub (feature branches)</li></ul></div>
</div>""", "9 · Stack")

# 12-13 Screenshots
slide("Screenshots: running system", f"""<div class="shots">
{shot('02-dashboard-manager.jpg', 'Manager dashboard: stages, overdue, low stock')}
{shot('09-new-order-validation.jpg', 'New order: live price + validation error')}
{shot('05-reports.jpg', 'Reports with CSV export (manager only)')}
{shot('06-inventory.jpg', 'Consumables with restock / usage history')}
</div>""", "10 · Screenshots")
slide("Screenshots: access control and customers", f"""<div class="shots">
{shot('07-access-denied.jpg', 'Attendant blocked from Reports (also 403 from API)')}
{shot('08-track-order.jpg', 'Public tracking: code + phone number')}
{shot('03-orders.jpg', 'Orders list with overdue highlighting')}
{shot('01-login.jpg', 'Staff login + Google sign-in for customers')}
</div>""", "10 · Screenshots")

# 14 Challenges
slide("Challenges and lessons learned", """
<div class="two"><div>
<h3>Integration problems we hit</h3>
<ul>
<li><b>EmailJS from the browser vs. the backend.</b> The browser SDK would expose keys and could not be traced through the backend. <i>Fix:</i> call the EmailJS REST API from Spring with the private key and enable "non-browser applications".</li>
<li><b>Firebase key confusion.</b> Web API key (public) vs. service-account key (secret). <i>Fix:</i> only the backend uses the service account; Firestore rules deny all browser access.</li>
<li><b>Half-migrated users.</b> Old script stored users by username, code read them by ID. <i>Fix:</i> idempotent migration with legacy IDs; lookups by username field.</li>
</ul></div><div>
<h3>Other challenges</h3>
<ul>
<li>Moving from Flask + PostgreSQL to Spring Boot + Firestore without losing data (backup first, re-runnable migration, totals verified)</li>
<li>Old PBKDF2 password hashes → verified in Java, upgraded to BCrypt on next login</li>
<li>Maven picked Java 27 — pinned Java 21</li>
<li>Time zones: all reports bucketed in Asia/Manila</li>
</ul>
<h3>Lessons</h3>
<p>Save first, call external systems second; set timeouts on every outbound call; keep secrets server-side; test the failure path, not just the happy path. The SRS listed email alerts as "Won't Have"; the final requirements needed integrations, so email became an on-demand receipt.</p>
</div></div>""", "11 · Lessons")

# 15 Future
slide("Future improvements", """
<div class="cards3">
<div class="card"><h3>For customers</h3><ul><li>SMS status alerts (e.g. Semaphore)</li><li>Online payment (GCash / PayMongo)</li><li>Customer self-registration and pickup booking</li></ul></div>
<div class="card"><h3>For the shop</h3><ul><li>Automatic consumable deduction per kg washed</li><li>Discounts and loyalty credits (SRS FR-007)</li><li>Machine load planning (8 kg per washer)</li><li>Offline mode when the internet is down</li></ul></div>
<div class="card"><h3>For the system</h3><ul><li>Deploy to the cloud (Cloud Run + Firebase Hosting)</li><li>Automated tests in CI (GitHub Actions)</li><li>Outbox + background retry for emails</li><li>Multi-branch support</li></ul></div>
</div>""", "12 · What's next")

CSS = f"""
@page {{ size: 1280px 720px; margin: 0; }}
* {{ box-sizing: border-box; }}
body {{ margin: 0; font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; color: {DARK}; }}
.slide {{ width: 1280px; height: 720px; padding: 44px 60px 50px; position: relative; overflow: hidden; page-break-after: always; background: #fff; }}
.slide h1 {{ font-size: 34px; margin: 0 0 18px; }}
.kicker {{ color: {BLUE}; font-weight: 700; text-transform: uppercase; letter-spacing: .08em; font-size: 13px; margin-bottom: 6px; }}
footer {{ position: absolute; bottom: 16px; left: 60px; right: 60px; font-size: 12px; color: {GREY}; border-top: 1px solid #e3e8ee; padding-top: 8px; }}
.title {{ background: linear-gradient(140deg, {DARK} 0%, {BLUE} 100%); color: #fff; display: flex; flex-direction: column; justify-content: center; padding: 80px; }}
.title h1 {{ font-size: 52px; margin: 16px 0 10px; }}
.title .sub {{ font-size: 22px; opacity: .9; margin: 0 0 40px; }}
.title .who {{ font-size: 19px; line-height: 1.6; }}
.logo {{ width: 84px; height: 84px; }}
.lead {{ font-size: 21px; line-height: 1.45; margin: 0 0 18px; }}
ul, ol {{ font-size: 17px; line-height: 1.5; padding-left: 22px; margin: 6px 0 12px; }}
li {{ margin-bottom: 5px; }}
h3 {{ font-size: 18px; margin: 10px 0 6px; color: {BLUE}; }}
p {{ font-size: 16px; line-height: 1.45; }}
.two {{ display: grid; grid-template-columns: 1fr 1fr; gap: 36px; align-items: start; }}
.callout {{ background: #e8f1fb; border-left: 6px solid {BLUE}; padding: 18px 24px; border-radius: 10px; }}
.callout p {{ font-size: 18px; }}
.cards3 {{ display: grid; grid-template-columns: repeat(3, 1fr); gap: 20px; }}
.card {{ border: 1px solid #dde3ea; border-radius: 12px; padding: 16px 20px; background: #f8fafc; }}
.card p, .card li {{ font-size: 15.5px; }}
.note {{ font-size: 15px; background: #f4f6f9; border-radius: 8px; padding: 10px 14px; margin-top: 10px; }}
.steps li {{ font-size: 16px; }}
figure {{ margin: 0; }}
figure img {{ width: 100%; border: 1px solid #dde3ea; border-radius: 8px; box-shadow: 0 4px 14px rgba(16,42,67,.10); }}
figcaption {{ font-size: 13px; color: {GREY}; margin-top: 4px; text-align: center; }}
.shots {{ display: grid; grid-template-columns: 1fr 1fr; gap: 14px 28px; }}
.shots img {{ height: 232px; object-fit: cover; object-position: top left; }}
.diagram {{ text-align: center; }}
.diagram svg {{ width: 100%; height: auto; max-height: 468px; }}
.diagram.tall svg {{ max-height: 575px; }}
table.grid {{ width: 100%; border-collapse: collapse; font-size: 15px; }}
table.grid th, table.grid td {{ border-bottom: 1px solid #dde3ea; padding: 7px 10px; text-align: left; vertical-align: top; }}
table.grid th {{ background: {DARK}; color: #fff; }}
table.grid td:first-child {{ font-weight: 700; white-space: nowrap; }}
code, pre {{ font-family: Menlo, monospace; font-size: 13px; background: #f1f4f8; border-radius: 4px; padding: 1px 4px; }}
pre {{ padding: 10px 12px; line-height: 1.45; white-space: pre-wrap; }}
"""

doc = f"<!doctype html><html><head><meta charset='utf-8'><title>LSMS Pitch Deck</title><style>{CSS}</style></head><body>{''.join(SLIDES)}<script>if(location.hash){{var n=+location.hash.slice(1);document.querySelectorAll('.slide').forEach(function(s,i){{if(i+1!==n)s.style.display='none'}})}}</script></body></html>"
html_path = HERE / "deck.html"
html_path.write_text(doc, encoding="utf-8")
pdf_path = HERE / f"LSMS-Godinez-AntoineFederico-{SECTION}-PitchDeck.pdf"
subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--no-pdf-header-footer", "--allow-file-access-from-files",
                f"--print-to-pdf={pdf_path}", html_path.as_uri()], check=True, capture_output=True)
print(f"{len(SLIDES)} slides -> {pdf_path}")
