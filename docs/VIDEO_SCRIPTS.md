# LSMS: Video scripts

Use these as speaking notes, not something to read word for word. Keep your face visible in the presentation video. In every video, **never show `.env`, `credentials/`, `demo-credentials.local.txt`, passwords, keys or tokens**. In DevTools, **do not open the login request and do not expand the `Authorization` header**.

Before you record anything:

1. Start the backend: `cd backend && JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn spring-boot:run`
2. Start the frontend: `cd frontend && npm run dev`, then open http://localhost:5173
3. Fill in `GOOGLE_CLIENT_ID` (backend `.env`) and `VITE_GOOGLE_CLIENT_ID` (frontend `.env`), plus the 4 `EMAILJS_*` values. See README → "Google Sign-In setup" and "EmailJS setup".
4. Give one test customer the Gmail address you will sign in with (Customers → Edit → Email).
5. Close every other tab and app window, and turn off notifications.

---

## 1. Presentation (5–7 min, face visible), file `LSMS-Godinez-AntoineFederico-<SECTION>-Presentation.mp4`

Go through the pitch deck PDF. Target time is noted on each slide.

| Slide | ~Time | What to say |
|---|---|---|
| Title | 0:15 | Name, section, system: "a web system for small laundry shops". |
| Problem | 0:35 | Paper logbooks and carbon claim slips; lost slips; math errors on kilos and partial payments; garments released unpaid; owner tallies sales by hand. |
| Solution / roles | 0:35 | Three roles. Manager: prices, staff, reports. Attendant: orders, payments, stages, inventory. Customer: tracks orders, signs in with Google. |
| Core feature | 0:35 | Order intake → claim receipt → email. Minimum quantity billing, one transaction, 6 stages, can't claim with a balance. |
| Architecture | 0:50 | React → Spring Boot modular monolith → Firestore, plus Google OAuth and EmailJS. **Decision:** modular monolith. **Alternative considered:** microservices (one service per module). **Trade-off:** we give up independent scaling and deploys; in return we get one simple deploy, no network calls between modules, and real database transactions across order + payment. The modules have clear boundaries, so one could be split out later. |
| Modules | 0:30 | Each module owns its collections. Modules call each other only through service classes. Orders gives notifications a ReceiptEmail DTO, so there is no circular dependency. |
| Google | 0:25 | ID token from the browser; the backend verifies it with Google tokeninfo (aud, iss, expiry); Google sign-in only ever gives the CUSTOMER role. |
| EmailJS | 0:25 | Called from the backend so the keys never reach the browser. Show the JSON body and the response mapping. |
| Sequence | 0:30 | Walk steps 1–14. Stress step 7 (commit) happening **before** step 9 (email). |
| Resilience | 0:35 | Timeouts 3 s/5 s, one retry only on timeout/5xx, commit-first, every attempt logged, friendly messages, 503 if Firestore is down. |
| Tech stack | 0:15 | One line per column. |
| Screenshots | 0:20 | Point at the dashboard, live price, access denied, tracking. |
| Challenges | 0:35 | **Integration problem:** EmailJS browser SDK vs. backend (keys exposed, not traceable) → moved to the REST API from Spring. Also: Firebase key confusion, half-migrated users, PBKDF2 → BCrypt. |
| Future | 0:15 | SMS, GCash/PayMongo, auto deduction of consumables, cloud deploy + CI. |

Close with: "Thank you. The user demo and code demo show each of these working."

---

## 2. User-level demo (5–8 min, no code), file `…-Demo-User.mp4`

Show only the browser. Log in by typing the password with the field masked, and don't say it aloud.

1. **Manager login (0:30).** Log in as the manager. Show the dashboard: active orders, overdue (red), low stock, money collected today.
2. **Validation error (0:30).** Customers → New customer → leave the name empty, type the phone `abc` → submit → red field errors. Fix them and save.
3. **Core feature (1:30).** New order → pick the customer → Wash-Dry-Fold **2.5 kg**. Point out "billed as 3 kg (minimum)" and ₱105. Type ₱200 as the down payment → error "Payment cannot be more than the total". Change it to ₱50, tick **Email receipt**, then Create. Show the green "Receipt emailed" banner and the claim receipt (tracking code, balance ₱55).
4. **Integration 1: EmailJS (0:30).** Open Gmail on the customer's inbox (a phone held up to the camera, or a second tab) and show the receipt email.
5. **Workflow (0:45).** Move it through Washing → Drying → Folding/Pressing → Ready. Try Mark claimed → blocked: "balance must be paid". Pay full balance → claim works.
6. **Inventory + reports (0:45).** Record 1 L detergent usage. Reports → Daily → Export CSV.
7. **Attendant login + blocked access (0:40).** Log out, log in as the attendant. The menu has no Reports or Staff. Type `/reports` in the address bar → **Access denied**. Point out "money collected" is hidden on the dashboard.
8. **Customer + Integration 2: Google (0:45).** Log out → **Sign in with Google** → choose the Gmail → "My orders" shows only this customer's orders. Also show the public **Track order** page with the tracking code + phone.
9. **External failure (1:00).** Stop the backend. In `backend/.env`, change `EMAILJS_BASE_URL` to `https://api.emailjs.com/api/v1.0/email/send-broken`. **Do not show the file on screen**: cut the recording or turn the screen away, then say what you changed. Restart, log in as the attendant, open an order → **Email receipt** → yellow banner "could not be sent… print or retry". Show that you can still **advance the stage, record a payment and print the receipt**. The order detail's Receipt emails list shows FAILED. Restore the URL afterwards.

---

## 3. Code-level demo (8–12 min), file `…-Demo-Code.mp4`

**Action traced:** *Create order with "Email receipt" ticked* (uses EmailJS).

Use the IDE plus the browser. Keep `.env` closed.

1. **UI (0:45).** In the browser, fill the new order form and tick Email receipt. Open DevTools → Network **before** you click Create.
2. **Network (1:00).** Click `orders` (POST). Show the **Payload** tab (customerId, items, downPayment, sendEmail) and the **Response** tab (`order.trackingCode`, `email.status`). *Do not click Headers or expand Authorization.*
3. **React (1:00).** Open [frontend/src/pages/NewOrderPage.jsx](../frontend/src/pages/NewOrderPage.jsx): client validation around line 72; `api.post('/orders', body)` around line 92; the email banner handling. Mention `api/client.js` adds the JWT and maps 401.
4. **Controller (1:00).** Open [backend/.../orders/OrderController.java](../backend/src/main/java/com/lsms/orders/OrderController.java): `@PreAuthorize` on the class (role check, 403 otherwise); `@PostMapping` + `@Valid @RequestBody` at line 24–26; DTO constraints in `OrderDtos.CreateOrderRequest`. Validation errors go through `common/GlobalExceptionHandler` → 400 `{error, fields}`.
5. **Service and modules (2:00).** Open [OrderService.create](../backend/src/main/java/com/lsms/orders/OrderService.java) (line ~67). It calls `CustomerService` (customer exists), `CatalogService` (active services, `billedQuantity`, `subtotalCents`), and money is in centavos. `fs.transaction(...)` (~line 107) increments the counter, writes the order, the first statusLog entry and the payment through `PaymentService.addToTransaction` in **one** Firestore transaction. Then (~line 137) `notifications.sendReceipt(receiptOf(order))` runs **after** the commit.
6. **Integration client (2:00).** Open [notifications/EmailJsClient.java](../backend/src/main/java/com/lsms/notifications/EmailJsClient.java): connect/read timeouts (lines 47–48); `isConfigured()`; request body `service_id, template_id, user_id, accessToken, template_params` (~line 62–72); retry loop `maxAttempts` (~line 75), retrying only on timeout/5xx; mapping to `EmailResult`: 4xx → `REJECTED`, 5xx → `PROVIDER_ERROR`, no answer → `TIMEOUT_OR_UNREACHABLE` (~lines 88–92).
7. **Mapping and DB record (1:00).** Open [NotificationService.sendReceipt](../backend/src/main/java/com/lsms/notifications/NotificationService.java) (line 29): it turns the result into a user message and saves the `emailNotifications` doc (line 56). Show that doc in the **Firebase console → Firestore → emailNotifications** (fields orderId, trackingCode, recipient, status, reason, providerStatusCode, attemptedAt). Also show the new `orders` doc + `statusLog` + `payments`.
8. **Config (0:45).** Open [application.properties](../backend/src/main/resources/application.properties) lines 30–37: the `${EMAILJS_*}` placeholders, timeouts, max attempts. Then open **`.env.example`** (names only), never `.env`. Explain that secrets live only in `.env`, which is git-ignored.
9. **Wrap-up (0:30).** Recap the path: React → POST → Controller → Service → Firestore transaction → EmailJsClient → EmailResult → emailNotifications → response → banner.
