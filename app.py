import os
import re
import uuid
from datetime import datetime, timedelta
from functools import wraps
from dotenv import load_dotenv
from flask import (
    Flask,
    flash,
    redirect,
    render_template,
    request,
    session,
    url_for,
)
from werkzeug.security import check_password_hash, generate_password_hash
from db import DataStore

load_dotenv()

app = Flask(__name__)
app.secret_key = os.environ.get("FLASK_SECRET_KEY", "lsms-sysarch32-dev-secret-key")
app.permanent_session_lifetime = timedelta(minutes=30)  # NFR-003: 30-min session timeout

store = DataStore()

ORDER_STAGES = [
    "Received",
    "Washing",
    "Drying",
    "Folding/Pressing",
    "Ready for Pickup",
    "Claimed",
]

VALID_ROLES = [
    "Laundry Attendant / Cashier",
    "Shop Manager / Owner",
]


@app.before_request
def enforce_session_timeout():
    session.permanent = True
    if "user_id" in session:
        last_active = session.get("last_active")
        now = datetime.now()
        if last_active:
            elapsed = (now - datetime.fromisoformat(last_active)).total_seconds()
            if elapsed > 1800:
                session.clear()
                flash("Your session expired after 30 minutes of inactivity. Please log in again.", "error")
                return redirect(url_for("login"))
        session["last_active"] = now.isoformat()


def get_current_user():
    uid = session.get("user_id")
    if not uid:
        return None
    return store.get_by_id("user_accounts", uid)


def login_required(fn):
    @wraps(fn)
    def wrapper(*args, **kwargs):
        user = get_current_user()
        if not user or not user.get("is_active", True):
            session.clear()
            flash("Please log in to access that page.", "error")
            return redirect(url_for("login"))
        return fn(*args, **kwargs)

    return wrapper


def manager_required(fn):
    @wraps(fn)
    def wrapper(*args, **kwargs):
        user = get_current_user()
        if not user:
            flash("Please log in first.", "error")
            return redirect(url_for("login"))
        if user.get("role") != "Shop Manager / Owner":
            flash("Access denied: Shop Manager / Owner role required.", "error")
            return redirect(url_for("dashboard"))
        return fn(*args, **kwargs)

    return wrapper


@app.context_processor
def inject_globals():
    return {
        "current_user": get_current_user(),
        "storage_mode": store.mode,
        "order_stages": ORDER_STAGES,
    }


@app.route("/")
def index():
    if get_current_user():
        return redirect(url_for("dashboard"))
    return redirect(url_for("login"))


# ---------------- PART 1: USER ACCOUNTS & AUTHENTICATION ----------------


@app.route("/register", methods=["GET", "POST"])
def register():
    if request.method == "POST":
        full_name = request.form.get("full_name", "").strip()
        username = request.form.get("username", "").strip().lower()
        role = request.form.get("role", "").strip()
        password = request.form.get("password", "")
        confirm_password = request.form.get("confirm_password", "")

        if not full_name or not username or not role or not password:
            flash("All required fields must be filled out.", "error")
            return render_template("register.html", roles=VALID_ROLES)

        if not re.match(r"^[a-z0-9_]{4,20}$", username):
            flash("Username must be 4-20 lowercase letters, numbers, or underscores.", "error")
            return render_template("register.html", roles=VALID_ROLES)

        if role not in VALID_ROLES:
            flash("Invalid role selected.", "error")
            return render_template("register.html", roles=VALID_ROLES)

        if len(password) < 8:
            flash("Password must be at least 8 characters long.", "error")
            return render_template("register.html", roles=VALID_ROLES)

        if password != confirm_password:
            flash("Passwords do not match.", "error")
            return render_template("register.html", roles=VALID_ROLES)

        if store.find_one("user_accounts", "username", username):
            flash("That username is already registered. Choose another username.", "error")
            return render_template("register.html", roles=VALID_ROLES)

        new_id = f"USR-{uuid.uuid4().hex[:6].upper()}"
        store.insert(
            "user_accounts",
            {
                "user_id": new_id,
                "username": username,
                "password_hash": generate_password_hash(password, method="pbkdf2:sha256"),
                "full_name": full_name,
                "role": role,
                "is_active": True,
                "failed_attempts": 0,
                "locked_until": None,
                "last_login_at": None,
                "created_at": datetime.now().isoformat(timespec="seconds"),
            },
            doc_id=new_id,
        )
        flash("Account created successfully! You can now log in.", "success")
        return redirect(url_for("login"))

    return render_template("register.html", roles=VALID_ROLES)


@app.route("/login", methods=["GET", "POST"])
def login():
    if get_current_user():
        return redirect(url_for("dashboard"))

    if request.method == "POST":
        username = request.form.get("username", "").strip().lower()
        password = request.form.get("password", "")

        if not username or not password:
            flash("Please enter both username and password.", "error")
            return render_template("login.html")

        user = store.find_one("user_accounts", "username", username)
        if not user:
            flash("Invalid username or password.", "error")
            return render_template("login.html")

        if not user.get("is_active", True):
            flash("This account is deactivated. Contact the Shop Manager.", "error")
            return render_template("login.html")

        locked_until = user.get("locked_until")
        if locked_until:
            lock_dt = datetime.fromisoformat(locked_until)
            if datetime.now() < lock_dt:
                remaining = int((lock_dt - datetime.now()).total_seconds() // 60) + 1
                flash(f"Account temporarily locked after 5 failed attempts. Try again in {remaining} min.", "error")
                return render_template("login.html")
            store.update("user_accounts", user["id"], {"failed_attempts": 0, "locked_until": None})
            user["failed_attempts"] = 0

        if not check_password_hash(user["password_hash"], password):
            attempts = int(user.get("failed_attempts", 0)) + 1
            updates = {"failed_attempts": attempts}
            if attempts >= 5:
                updates["locked_until"] = (datetime.now() + timedelta(minutes=15)).isoformat()
                flash("Account locked for 15 minutes after 5 consecutive failed login attempts.", "error")
            else:
                flash(f"Invalid username or password ({5 - attempts} attempts remaining).", "error")
            store.update("user_accounts", user["id"], updates)
            return render_template("login.html")

        now = datetime.now().isoformat(timespec="seconds")
        store.update(
            "user_accounts",
            user["id"],
            {"failed_attempts": 0, "locked_until": None, "last_login_at": now},
        )
        session.clear()
        session["user_id"] = user["id"]
        session["role"] = user["role"]
        session["last_active"] = datetime.now().isoformat()
        flash(f"Welcome back, {user['full_name']}!", "success")
        return redirect(url_for("dashboard"))

    return render_template("login.html")


@app.route("/logout", methods=["POST"])
def logout():
    session.clear()
    flash("You have been logged out securely.", "success")
    return redirect(url_for("login"))


@app.route("/dashboard")
@login_required
def dashboard():
    user = get_current_user()
    orders = store.get_all("laundry_orders")
    services = store.get_all("service_types")
    consumables = store.get_all("consumable_items")
    staff = store.get_all("user_accounts")

    active_orders = [o for o in orders if o.get("status") != "Claimed"]
    ready_orders = [o for o in orders if o.get("status") == "Ready for Pickup"]
    unpaid_balance = sum(float(o.get("balance_due", 0)) for o in orders)
    collected_revenue = sum(float(o.get("amount_paid", 0)) for o in orders)
    low_stock_items = [
        c for c in consumables if float(c.get("stock_qty", 0)) <= float(c.get("reorder_level", 0))
    ]

    return render_template(
        "dashboard.html",
        user=user,
        orders=sorted(orders, key=lambda x: x.get("received_at", ""), reverse=True),
        active_count=len(active_orders),
        ready_count=len(ready_orders),
        unpaid_balance=unpaid_balance,
        collected_revenue=collected_revenue,
        low_stock_items=low_stock_items,
        services_count=len(services),
        staff_count=len(staff),
    )


@app.route("/profile", methods=["GET", "POST"])
@login_required
def profile():
    user = get_current_user()
    if request.method == "POST":
        full_name = request.form.get("full_name", "").strip()
        new_password = request.form.get("new_password", "")
        confirm_password = request.form.get("confirm_password", "")

        if not full_name:
            flash("Full name cannot be empty.", "error")
            return render_template("profile.html", user=user)

        updates = {"full_name": full_name}
        if new_password:
            if len(new_password) < 8:
                flash("New password must be at least 8 characters.", "error")
                return render_template("profile.html", user=user)
            if new_password != confirm_password:
                flash("New passwords do not match.", "error")
                return render_template("profile.html", user=user)
            updates["password_hash"] = generate_password_hash(new_password, method="pbkdf2:sha256")

        store.update("user_accounts", user["id"], updates)
        flash("Profile updated successfully.", "success")
        return redirect(url_for("profile"))

    return render_template("profile.html", user=user)


# ---------------- PART 2: CORE FEATURE (ORDER INTAKE, WORKFLOW & BILLING) ----------------


@app.route("/orders")
@login_required
def orders_list():
    q = request.args.get("q", "").strip().lower()
    status_filter = request.args.get("status", "").strip()
    orders = store.get_all("laundry_orders")

    if q:
        orders = [
            o
            for o in orders
            if q in o.get("tracking_code", "").lower()
            or q in o.get("customer_name", "").lower()
            or q in o.get("customer_phone", "").lower()
        ]
    if status_filter:
        orders = [o for o in orders if o.get("status") == status_filter]

    orders = sorted(orders, key=lambda x: x.get("received_at", ""), reverse=True)
    return render_template(
        "orders.html",
        orders=orders,
        q=q,
        status_filter=status_filter,
        now_iso=datetime.now().isoformat(timespec="minutes"),
    )


@app.route("/orders/new", methods=["GET", "POST"])
@login_required
def order_create():
    user = get_current_user()
    customers = store.get_all("customers")
    services = [s for s in store.get_all("service_types") if s.get("is_active", True)]

    if request.method == "POST":
        customer_mode = request.form.get("customer_mode", "existing")
        customer_id = request.form.get("customer_id", "").strip()
        new_cust_name = request.form.get("new_customer_name", "").strip()
        new_cust_phone = request.form.get("new_customer_phone", "").strip()
        new_cust_notes = request.form.get("new_customer_notes", "").strip()
        service_id = request.form.get("service_id", "").strip()
        qty_raw = request.form.get("quantity", "0").strip()
        initial_payment_raw = request.form.get("initial_payment", "0").strip()
        payment_method = request.form.get("payment_method", "Cash").strip()
        special_notes = request.form.get("special_notes", "").strip()

        # Resolve or create customer
        if customer_mode == "new":
            if not new_cust_name or not new_cust_phone:
                flash("New customer full name and contact number are required.", "error")
                return render_template("order_new.html", customers=customers, services=services)
            existing_phone = store.find_one("customers", "phone_number", new_cust_phone)
            if existing_phone:
                customer = existing_phone
            else:
                cid = f"CUST-{uuid.uuid4().hex[:6].upper()}"
                customer = store.insert(
                    "customers",
                    {
                        "customer_id": cid,
                        "full_name": new_cust_name,
                        "phone_number": new_cust_phone,
                        "address_notes": new_cust_notes,
                        "created_at": datetime.now().isoformat(timespec="seconds"),
                    },
                    doc_id=cid,
                )
        else:
            customer = store.get_by_id("customers", customer_id)
            if not customer:
                flash("Please select a valid customer or register a new one.", "error")
                return render_template("order_new.html", customers=customers, services=services)

        service = store.get_by_id("service_types", service_id)
        if not service:
            flash("Please select a valid laundry service.", "error")
            return render_template("order_new.html", customers=customers, services=services)

        try:
            quantity = float(qty_raw)
            initial_payment = float(initial_payment_raw or 0)
        except ValueError:
            flash("Weight/quantity and payment amount must be valid numbers.", "error")
            return render_template("order_new.html", customers=customers, services=services)

        min_qty = float(service.get("min_quantity", 1))
        if quantity < min_qty:
            flash(
                f"Minimum quantity for {service['service_name']} is {min_qty} {service['pricing_unit']}.",
                "error",
            )
            return render_template("order_new.html", customers=customers, services=services)

        unit_rate = float(service["unit_rate"])
        total_amount = round(quantity * unit_rate, 2)

        if initial_payment < 0 or initial_payment > total_amount:
            flash("Initial payment must be between 0.00 and the total order amount.", "error")
            return render_template("order_new.html", customers=customers, services=services)

        balance_due = round(total_amount - initial_payment, 2)
        now_dt = datetime.now()
        now_iso = now_dt.isoformat(timespec="seconds")
        due_iso = (now_dt + timedelta(hours=int(service.get("turnaround_hours", 24)))).isoformat(
            timespec="minutes"
        )
        short_num = uuid.uuid4().hex[:4].upper()
        order_id = f"ORD-{short_num}"
        tracking_code = f"LSMS-{now_dt.year}-{short_num}"

        order_record = store.insert(
            "laundry_orders",
            {
                "order_id": order_id,
                "tracking_code": tracking_code,
                "customer_id": customer["id"],
                "customer_name": customer["full_name"],
                "customer_phone": customer["phone_number"],
                "created_by_user_id": user["id"],
                "created_by_name": user["full_name"],
                "status": "Received",
                "total_amount": total_amount,
                "amount_paid": round(initial_payment, 2),
                "balance_due": balance_due,
                "special_notes": special_notes or customer.get("address_notes", ""),
                "due_at": due_iso,
                "received_at": now_iso,
                "claimed_at": None,
                "stage_logs": [
                    {"stage": "Received", "by": user["full_name"], "at": now_iso}
                ],
            },
            doc_id=order_id,
        )

        item_id = f"ITEM-{uuid.uuid4().hex[:6].upper()}"
        store.insert(
            "order_items",
            {
                "order_item_id": item_id,
                "order_id": order_id,
                "service_id": service["id"],
                "service_name": service["service_name"],
                "pricing_unit": service["pricing_unit"],
                "quantity": quantity,
                "applied_rate": unit_rate,
                "subtotal": total_amount,
            },
            doc_id=item_id,
        )

        if initial_payment > 0:
            pay_id = f"PAY-{uuid.uuid4().hex[:6].upper()}"
            store.insert(
                "payments",
                {
                    "payment_id": pay_id,
                    "order_id": order_id,
                    "received_by_user_id": user["id"],
                    "received_by_name": user["full_name"],
                    "amount": round(initial_payment, 2),
                    "method": payment_method,
                    "paid_at": now_iso,
                },
                doc_id=pay_id,
            )

        flash(f"Order {tracking_code} created successfully!", "success")
        return redirect(url_for("order_detail", order_id=order_record["id"]))

    return render_template("order_new.html", customers=customers, services=services)


@app.route("/orders/<order_id>")
@login_required
def order_detail(order_id):
    order = store.get_by_id("laundry_orders", order_id)
    if not order:
        flash("Order not found.", "error")
        return redirect(url_for("orders_list"))

    items = [i for i in store.get_all("order_items") if i.get("order_id") == order_id]
    payments = [p for p in store.get_all("payments") if p.get("order_id") == order_id]
    current_idx = ORDER_STAGES.index(order["status"]) if order["status"] in ORDER_STAGES else 0
    next_stage = ORDER_STAGES[current_idx + 1] if current_idx + 1 < len(ORDER_STAGES) else None

    return render_template(
        "order_detail.html",
        order=order,
        items=items,
        payments=payments,
        next_stage=next_stage,
    )


@app.route("/orders/<order_id>/advance", methods=["POST"])
@login_required
def order_advance(order_id):
    user = get_current_user()
    order = store.get_by_id("laundry_orders", order_id)
    if not order:
        flash("Order not found.", "error")
        return redirect(url_for("orders_list"))

    current_status = order.get("status")
    if current_status == "Claimed":
        flash("This order is already marked as Claimed.", "error")
        return redirect(url_for("order_detail", order_id=order_id))

    idx = ORDER_STAGES.index(current_status)
    next_stage = ORDER_STAGES[idx + 1]
    override_note = request.form.get("override_note", "").strip()

    # FR-015: Block changing status to Claimed if balance_due > 0 unless Manager override note is provided
    if next_stage == "Claimed" and float(order.get("balance_due", 0)) > 0:
        if user.get("role") != "Shop Manager / Owner" or not override_note:
            flash(
                "Cannot mark order as Claimed while balance due is greater than 0.00 (unless a Shop Manager records an override note).",
                "error",
            )
            return redirect(url_for("order_detail", order_id=order_id))

    now_iso = datetime.now().isoformat(timespec="seconds")
    logs = list(order.get("stage_logs", []))
    entry = {"stage": next_stage, "by": user["full_name"], "at": now_iso}
    if override_note:
        entry["note"] = f"Manager override: {override_note}"
    logs.append(entry)

    updates = {"status": next_stage, "stage_logs": logs}
    if next_stage == "Claimed":
        updates["claimed_at"] = now_iso

    store.update("laundry_orders", order_id, updates)
    flash(f"Order status updated to {next_stage}.", "success")
    return redirect(url_for("order_detail", order_id=order_id))


@app.route("/orders/<order_id>/pay", methods=["POST"])
@login_required
def order_pay(order_id):
    user = get_current_user()
    order = store.get_by_id("laundry_orders", order_id)
    if not order:
        flash("Order not found.", "error")
        return redirect(url_for("orders_list"))

    try:
        amount = round(float(request.form.get("amount", "0")), 2)
    except ValueError:
        flash("Enter a valid payment amount.", "error")
        return redirect(url_for("order_detail", order_id=order_id))

    balance_due = float(order.get("balance_due", 0))
    method = request.form.get("method", "Cash").strip()

    if amount <= 0:
        flash("Payment amount must be greater than 0.00.", "error")
        return redirect(url_for("order_detail", order_id=order_id))

    if amount > balance_due:
        flash(f"Payment cannot exceed remaining balance of {balance_due:.2f}.", "error")
        return redirect(url_for("order_detail", order_id=order_id))

    now_iso = datetime.now().isoformat(timespec="seconds")
    pay_id = f"PAY-{uuid.uuid4().hex[:6].upper()}"
    store.insert(
        "payments",
        {
            "payment_id": pay_id,
            "order_id": order_id,
            "received_by_user_id": user["id"],
            "received_by_name": user["full_name"],
            "amount": amount,
            "method": method,
            "paid_at": now_iso,
        },
        doc_id=pay_id,
    )

    new_paid = round(float(order.get("amount_paid", 0)) + amount, 2)
    new_balance = round(float(order.get("total_amount", 0)) - new_paid, 2)
    store.update(
        "laundry_orders",
        order_id,
        {"amount_paid": new_paid, "balance_due": new_balance},
    )
    flash(f"Payment of PHP {amount:.2f} recorded via {method}.", "success")
    return redirect(url_for("order_detail", order_id=order_id))


@app.route("/orders/<order_id>/delete", methods=["POST"])
@manager_required
def order_delete(order_id):
    order = store.get_by_id("laundry_orders", order_id)
    if not order:
        flash("Order not found.", "error")
        return redirect(url_for("orders_list"))

    if order.get("status") != "Received":
        flash("Only orders still in 'Received' status can be cancelled/deleted.", "error")
        return redirect(url_for("order_detail", order_id=order_id))

    for item in store.get_all("order_items"):
        if item.get("order_id") == order_id:
            store.delete("order_items", item["id"])
    for pay in store.get_all("payments"):
        if pay.get("order_id") == order_id:
            store.delete("payments", pay["id"])
    store.delete("laundry_orders", order_id)

    flash(f"Order {order['tracking_code']} cancelled and removed.", "success")
    return redirect(url_for("orders_list"))


@app.route("/services", methods=["GET", "POST"])
@manager_required
def services_manage():
    if request.method == "POST":
        service_name = request.form.get("service_name", "").strip()
        pricing_unit = request.form.get("pricing_unit", "kg").strip()
        try:
            unit_rate = float(request.form.get("unit_rate", "0"))
            min_quantity = float(request.form.get("min_quantity", "1"))
            turnaround_hours = int(request.form.get("turnaround_hours", "24"))
        except ValueError:
            flash("Rate, minimum quantity, and turnaround hours must be numeric.", "error")
            return redirect(url_for("services_manage"))

        if not service_name or unit_rate <= 0 or min_quantity <= 0:
            flash("Enter a valid service name, positive rate, and positive minimum quantity.", "error")
            return redirect(url_for("services_manage"))

        sid = f"SRV-{uuid.uuid4().hex[:4].upper()}"
        store.insert(
            "service_types",
            {
                "service_id": sid,
                "service_name": service_name,
                "pricing_unit": pricing_unit,
                "unit_rate": round(unit_rate, 2),
                "min_quantity": min_quantity,
                "turnaround_hours": turnaround_hours,
                "is_active": True,
            },
            doc_id=sid,
        )
        flash(f"Service '{service_name}' added.", "success")
        return redirect(url_for("services_manage"))

    services = store.get_all("service_types")
    return render_template("services.html", services=services)


if __name__ == "__main__":
    app.run(debug=True, host="127.0.0.1", port=5000)
