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
import db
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
        if (user.get("role") or "").strip().lower() not in ("manager", "shop manager / owner", "shop manager"): 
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


@app.route("/logout", methods=["GET", "POST"])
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




# ---------------- SRS EXPANSION: INVENTORY, REPORTS & CUSTOMER LOOKUP ----------------
import csv
import io
from datetime import datetime, timedelta
from flask import Response, make_response

def _ensure_consumables_seeded():
    rows = db.query_all("SELECT COUNT(*) AS cnt FROM consumable_item")
    if rows and (rows[0]["cnt"] or 0) == 0:
        defaults = [
            ("Liquid Detergent", "liters", 20.0, 5.0),
            ("Fabric Softener", "liters", 15.0, 4.0),
            ("Stain Remover", "bottles", 8.0, 2.0),
            ("Garment Hangers", "pieces", 100.0, 25.0),
            ("Packaging Bags", "pieces", 120.0, 30.0),
        ]
        for name, unit, qty, reorder in defaults:
            db.execute(
                """
                INSERT INTO consumable_item (item_name, unit, stock_qty, reorder_level, updated_at)
                VALUES (%s, %s, %s, %s, CURRENT_TIMESTAMP)
                """,
                (name, unit, qty, reorder),
            )

@app.route("/inventory", methods=["GET", "POST"])
@login_required
def inventory_manage():
    _ensure_consumables_seeded()
    user = get_current_user()
    role_lower = (user.get("role") or "").strip().lower()
    is_manager = role_lower in ("manager", "shop manager / owner", "shop manager")

    if request.method == "POST":
        action = request.form.get("action", "adjust").strip()
        if action == "add_item":
            if not is_manager:
                flash("Only a Shop Manager can add new consumable items.", "error")
                return redirect(url_for("inventory_manage"))
            name = request.form.get("item_name", "").strip()
            unit = request.form.get("unit", "").strip()
            try:
                qty = float(request.form.get("stock_qty", 0))
                reorder = float(request.form.get("reorder_level", 0))
            except ValueError:
                flash("Stock quantity and reorder level must be valid numbers.", "error")
                return redirect(url_for("inventory_manage"))
            if not name or not unit or qty < 0 or reorder < 0:
                flash("Enter a valid item name, unit, and non-negative quantities.", "error")
                return redirect(url_for("inventory_manage"))
            db.execute(
                """
                INSERT INTO consumable_item (item_name, unit, stock_qty, reorder_level, updated_at)
                VALUES (%s, %s, %s, %s, CURRENT_TIMESTAMP)
                """,
                (name, unit, qty, reorder),
            )
            flash(f"Added consumable item '{name}'.", "success")
            return redirect(url_for("inventory_manage"))

        try:
            item_id = int(request.form.get("item_id", 0))
            delta = float(request.form.get("delta_qty", 0))
        except ValueError:
            flash("Enter a valid numeric quantity.", "error")
            return redirect(url_for("inventory_manage"))

        if delta <= 0:
            flash("Quantity must be greater than zero.", "error")
            return redirect(url_for("inventory_manage"))

        item = db.query_one("SELECT * FROM consumable_item WHERE item_id = %s", (item_id,))
        if not item:
            flash("Consumable item not found.", "error")
            return redirect(url_for("inventory_manage"))

        current_qty = float(item["stock_qty"] or 0)
        if action == "restock":
            new_qty = current_qty + delta
            msg = f"Restocked +{delta:.2f} {item['unit']} of {item['item_name']}."
        elif action == "usage":
            if delta > current_qty:
                flash(f"Cannot deduct {delta:.2f} {item['unit']}; only {current_qty:.2f} available.", "error")
                return redirect(url_for("inventory_manage"))
            new_qty = current_qty - delta
            msg = f"Logged usage -{delta:.2f} {item['unit']} of {item['item_name']}."
        else:
            flash("Invalid inventory action.", "error")
            return redirect(url_for("inventory_manage"))

        db.execute(
            "UPDATE consumable_item SET stock_qty = %s, updated_at = CURRENT_TIMESTAMP WHERE item_id = %s",
            (new_qty, item_id),
        )
        flash(msg, "success")
        return redirect(url_for("inventory_manage"))

    items = db.query_all("SELECT * FROM consumable_item ORDER BY item_name ASC")
    for it in items:
        it["is_low"] = float(it["stock_qty"] or 0) <= float(it["reorder_level"] or 0)

    return render_template("inventory.html", items=items, is_manager=is_manager)

def _build_report_rows(period, start_str, end_str):
    today = datetime.now().date()
    try:
        start_date = datetime.strptime(start_str, "%Y-%m-%d").date() if start_str else (today - timedelta(days=100))
        end_date = datetime.strptime(end_str, "%Y-%m-%d").date() if end_str else today
    except ValueError:
        start_date = today - timedelta(days=100)
        end_date = today

    if start_date > end_date:
        start_date, end_date = end_date, start_date

    if period not in ("daily", "weekly", "monthly"):
        period = "daily"

    trunc_unit = {"daily": "day", "weekly": "week", "monthly": "month"}[period]

    orders = db.query_all(
        """
        SELECT received_at, status, total_amount, amount_paid, balance_due
        FROM laundry_order
        WHERE DATE(received_at) BETWEEN %s AND %s
        ORDER BY received_at ASC
        """,
        (start_date, end_date),
    )

    buckets = {}
    for o in orders:
        dt = o["received_at"]
        if isinstance(dt, str):
            dt = datetime.fromisoformat(dt)
        d = dt.date()
        if trunc_unit == "day":
            key = d.isoformat()
        elif trunc_unit == "week":
            week_start = d - timedelta(days=d.weekday())
            key = f"Week of {week_start.isoformat()}"
        else:
            key = d.strftime("%Y-%m")

        if key not in buckets:
            buckets[key] = {
                "period_label": key,
                "orders_logged": 0,
                "completed_orders": 0,
                "payments_collected": 0.0,
                "unpaid_balance": 0.0,
            }
        b = buckets[key]
        b["orders_logged"] += 1
        if (o.get("status") or "").strip().lower() == "claimed":
            b["completed_orders"] += 1
        b["payments_collected"] += float(o.get("amount_paid") or 0)
        b["unpaid_balance"] += float(o.get("balance_due") or 0)

    rows = [buckets[k] for k in sorted(buckets.keys())]
    totals = {
        "orders_logged": sum(r["orders_logged"] for r in rows),
        "completed_orders": sum(r["completed_orders"] for r in rows),
        "payments_collected": sum(r["payments_collected"] for r in rows),
        "unpaid_balance": sum(r["unpaid_balance"] for r in rows),
    }
    return period, start_date.isoformat(), end_date.isoformat(), rows, totals

@app.route("/reports")
@login_required
@manager_required
def reports_view():
    period = request.args.get("period", "daily").strip().lower()
    start_str = request.args.get("start_date", "").strip()
    end_str = request.args.get("end_date", "").strip()
    period, start_date, end_date, rows, totals = _build_report_rows(period, start_str, end_str)
    return render_template(
        "reports.html",
        period=period,
        start_date=start_date,
        end_date=end_date,
        rows=rows,
        totals=totals,
    )

@app.route("/reports/csv")
@login_required
@manager_required
def reports_csv():
    period = request.args.get("period", "daily").strip().lower()
    start_str = request.args.get("start_date", "").strip()
    end_str = request.args.get("end_date", "").strip()
    period, start_date, end_date, rows, totals = _build_report_rows(period, start_str, end_str)

    buf = io.StringIO()
    writer = csv.writer(buf)
    writer.writerow(["Period", "Orders Logged", "Completed (Claimed) Orders", "Payments Collected (PHP)", "Unpaid Balance (PHP)"])
    for r in rows:
        writer.writerow([
            r["period_label"],
            r["orders_logged"],
            r["completed_orders"],
            f"{r['payments_collected']:.2f}",
            f"{r['unpaid_balance']:.2f}",
        ])
    writer.writerow([
        "TOTAL",
        totals["orders_logged"],
        totals["completed_orders"],
        f"{totals['payments_collected']:.2f}",
        f"{totals['unpaid_balance']:.2f}",
    ])

    resp = make_response(buf.getvalue())
    resp.headers["Content-Type"] = "text/csv; charset=utf-8"
    resp.headers["Content-Disposition"] = f"attachment; filename=lsms-{period}-report-{start_date}-to-{end_date}.csv"
    return resp

@app.route("/lookup", methods=["GET", "POST"])
def order_lookup():
    result = None
    tracking_code = ""
    phone_number = ""
    if request.method == "POST":
        tracking_code = request.form.get("tracking_code", "").strip().upper()
        phone_number = request.form.get("phone_number", "").strip()
        if not tracking_code or not phone_number:
            flash("Please enter both your tracking code and registered phone number.", "error")
        else:
            result = db.query_one(
                """
                SELECT o.tracking_code, o.status, o.total_amount, o.amount_paid, o.balance_due,
                       o.due_at, o.received_at, o.claimed_at, c.full_name AS customer_name
                FROM laundry_order o
                JOIN customer c ON o.customer_id = c.customer_id
                WHERE UPPER(o.tracking_code) = %s AND c.phone_number = %s
                """,
                (tracking_code, phone_number),
            )
            if not result:
                flash("No order found matching that tracking code and phone number.", "error")

    return render_template(
        "lookup.html",
        result=result,
        tracking_code=tracking_code,
        phone_number=phone_number,
    )

@app.route("/orders/new", methods=["GET", "POST"])
@login_required
def order_create():
    user = get_current_user()
    customers = db.query_all("SELECT * FROM customer ORDER BY customer_id DESC")
    services = db.query_all("SELECT * FROM service_type WHERE is_active = TRUE ORDER BY service_id ASC")

    if request.method == "POST":
        customer_mode = request.form.get("customer_mode", "existing").strip()
        customer_id_raw = request.form.get("customer_id", "").strip()
        new_name = request.form.get("new_customer_name", "").strip()
        new_phone = request.form.get("new_customer_phone", "").strip()
        new_notes = request.form.get("new_customer_notes", "").strip()

        if customer_mode == "new" or not customer_id_raw:
            if not new_name or not new_phone:
                flash("Please enter a customer name and contact number.", "error")
                return render_template("order_new.html", customers=customers, services=services)
            cust = db.query_one(
                "INSERT INTO customer (full_name, phone_number, address_notes) VALUES (%s, %s, %s) RETURNING *",
                (new_name, new_phone, new_notes),
            )
            customer_id = int(cust["customer_id"])
        else:
            customer_id = int(customer_id_raw)

        service_id = int(request.form.get("service_id"))
        svc = db.query_one("SELECT * FROM service_type WHERE service_id = %s", (service_id,))
        if not svc:
            flash("Selected service was not found.", "error")
            return render_template("order_new.html", customers=customers, services=services)

        try:
            qty = float(request.form.get("quantity", "0") or 0)
            initial_payment = float(request.form.get("initial_payment", "0") or 0)
        except ValueError:
            flash("Enter valid numbers for quantity and payment.", "error")
            return render_template("order_new.html", customers=customers, services=services)

        min_qty = float(svc.get("min_quantity") or 0)
        if qty <= 0 or qty < min_qty:
            flash(f"Minimum quantity for {svc['service_name']} is {min_qty} {svc['pricing_unit']}.", "error")
            return render_template("order_new.html", customers=customers, services=services)

        rate = float(svc.get("unit_rate") or 0)
        total_amount = round(qty * rate, 2)
        if initial_payment < 0 or initial_payment > total_amount:
            flash("Initial payment must be between 0.00 and the total amount.", "error")
            return render_template("order_new.html", customers=customers, services=services)

        balance_due = round(total_amount - initial_payment, 2)
        method = request.form.get("payment_method", "Cash").strip() or "Cash"
        special_notes = request.form.get("special_notes", "").strip()
        tracking_code = f"LSMS-{datetime.now().strftime('%Y%m%d')}-{uuid.uuid4().hex[:5].upper()}"
        due_at = datetime.now() + timedelta(hours=int(svc.get("turnaround_hours") or 24))
        uid = int(user.get("user_id") or user.get("id"))

        created = db.query_one(
            """
            INSERT INTO laundry_order (
                customer_id, created_by_user_id, tracking_code, status,
                total_amount, amount_paid, balance_due, special_notes, due_at
            )
            VALUES (%s, %s, %s, 'Received', %s, %s, %s, %s, %s)
            RETURNING *
            """,
            (customer_id, uid, tracking_code, total_amount, round(initial_payment, 2), balance_due, special_notes, due_at),
        )
        oid = int(created["order_id"])

        db.execute(
            "INSERT INTO order_item (order_id, service_id, quantity, applied_rate, subtotal) VALUES (%s, %s, %s, %s, %s)",
            (oid, service_id, qty, rate, total_amount),
        )

        if initial_payment > 0:
            db.execute(
                "INSERT INTO payment (order_id, received_by_user_id, amount, method) VALUES (%s, %s, %s, %s)",
                (oid, uid, round(initial_payment, 2), method),
            )

        flash(f"Order {tracking_code} created successfully.", "success")
        return redirect(url_for("order_detail", order_id=oid))

    return render_template("order_new.html", customers=customers, services=services)


if __name__ == "__main__":
    app.run(debug=True, host="127.0.0.1", port=5000)
