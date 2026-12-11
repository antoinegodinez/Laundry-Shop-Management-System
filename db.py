import os
import psycopg2
from psycopg2.extras import RealDictCursor
from dotenv import load_dotenv

load_dotenv()

DATABASE_URL = os.environ.get("DATABASE_URL", "postgresql://agodinez@localhost:5432/lsms_db")


def get_connection():
    return psycopg2.connect(DATABASE_URL, cursor_factory=RealDictCursor)



def _safe_compare_key(val):
    if val is None:
        return ""
    if hasattr(val, "isoformat"):
        return val.isoformat()
    return str(val)

def _normalize_row(row):
    if not row:
        return row
    d = dict(row)
    for pk in ("user_id", "customer_id", "service_id", "order_id", "order_item_id", "payment_id", "item_id"):
        if pk in d and "id" not in d:
            d["id"] = d[pk]
    if "user_id" in d:
        d.setdefault("failed_attempts", 0)
        d.setdefault("locked_until", None)
        d.setdefault("last_login_at", None)
    return d


def query_all(sql, params=None):
    with get_connection() as conn:
        with conn.cursor() as cur:
            cur.execute(sql, params or ())
            return [_normalize_row(r) for r in cur.fetchall()]


def query_one(sql, params=None):
    with get_connection() as conn:
        with conn.cursor() as cur:
            cur.execute(sql, params or ())
            return _normalize_row(cur.fetchone())


def execute(sql, params=None):
    with get_connection() as conn:
        with conn.cursor() as cur:
            cur.execute(sql, params or ())
            conn.commit()


class DataStore:
    TABLE_MAP = {
        "user_accounts": "user_account",
        "customers": "customer",
        "service_types": "service_type",
        "laundry_orders": "laundry_order",
        "order_items": "order_item",
        "payments": "payment",
        "consumable_items": "consumable_item",
    }

    PK_MAP = {
        "user_account": "user_id",
        "customer": "customer_id",
        "service_type": "service_id",
        "laundry_order": "order_id",
        "order_item": "order_item_id",
        "payment": "payment_id",
        "consumable_item": "item_id",
    }

    TABLE_COLS = {
        "user_account": {"user_id", "username", "password_hash", "full_name", "role", "is_active"},
        "customer": {"customer_id", "full_name", "phone_number", "address_notes"},
        "service_type": {"service_id", "service_name", "pricing_unit", "unit_rate", "min_quantity", "turnaround_hours", "is_active"},
        "laundry_order": {"order_id", "customer_id", "created_by_user_id", "tracking_code", "status", "total_amount", "amount_paid", "balance_due", "special_notes", "due_at", "claimed_at"},
        "order_item": {"order_item_id", "order_id", "service_id", "quantity", "applied_rate", "subtotal"},
        "payment": {"payment_id", "order_id", "received_by_user_id", "amount", "method"},
        "consumable_item": {"item_id", "item_name", "unit", "stock_qty", "reorder_level"},
    }

    ALLOWED_COLS = set().union(*TABLE_COLS.values())

    def __init__(self):
        self.mode = "postgres"
        self.conn_factory = get_connection
        self._last_order_id = None

    def _pg_table(self, table):
        return self.TABLE_MAP.get(table, table)

    def find_one(self, table, column, value):
        pg_table = self._pg_table(table)
        col = self.PK_MAP[pg_table] if column == "id" else column
        if col not in self.ALLOWED_COLS:
            raise ValueError(f"Unsupported column: {col}")
        int_cols = {
            "user_id", "customer_id", "service_id", "order_id",
            "order_item_id", "payment_id", "item_id",
            "created_by_user_id", "received_by_user_id"
        }
        if col in int_cols:
            if value is None or str(value).strip() == "":
                return None
            if not str(value).strip().isdigit():
                return None
            value = int(str(value).strip())
        return query_one(f"SELECT * FROM {pg_table} WHERE {col} = %s LIMIT 1", (value,))

    def find_all(self, table):
        pg_table = self._pg_table(table)
        pk_col = self.PK_MAP.get(pg_table, "id")
        return query_all(f"SELECT * FROM {pg_table} ORDER BY {pk_col} DESC")


    def _resolve_order_id(self, explicit_id=None):
        if explicit_id not in (None, ""):
            return explicit_id
        if self._last_order_id not in (None, ""):
            return self._last_order_id
        latest = query_one("SELECT order_id FROM laundry_order ORDER BY order_id DESC LIMIT 1")
        if latest and latest.get("order_id") is not None:
            self._last_order_id = latest["order_id"]
            return self._last_order_id
        return None

    def insert(self, table, data=None, doc_id=None, **kwargs):
        if data is None:
            data = {}
        else:
            data = dict(data)
        if kwargs:
            data.update(kwargs)
        pg_table = self._pg_table(table)
        pk_col = self.PK_MAP.get(pg_table, "id")
        cols = []
        params = []
        if pg_table in ("order_item", "payment") and data.get("order_id") in (None, "") and self._last_order_id is not None:
            data["order_id"] = self._last_order_id
        if pg_table in ("order_item", "payment") and data.get("order_id") in (None, ""):
            if self._last_order_id is None:
                latest = query_one("SELECT order_id FROM laundry_order ORDER BY order_id DESC LIMIT 1")
                if latest:
                    self._last_order_id = latest["order_id"]
            if self._last_order_id is not None:
                data["order_id"] = self._last_order_id
        for k, v in data.items():
            if k in ("id", "failed_attempts", "locked_until", "last_login_at"):
                continue
            valid_cols = self.TABLE_COLS.get(pg_table, self.ALLOWED_COLS)
            if k in valid_cols:
                int_cols = {
                    "user_id", "customer_id", "service_id", "order_id",
                    "order_item_id", "payment_id", "item_id",
                    "created_by_user_id", "received_by_user_id", "turnaround_hours"
                }
                if k in int_cols and isinstance(v, str) and not v.isdigit():
                    continue
                cols.append(k)
                params.append(v)
        placeholders = ", ".join(["%s"] * len(cols))
        sql = f"INSERT INTO {pg_table} ({', '.join(cols)}) VALUES ({placeholders}) RETURNING *"
        row = query_one(sql, tuple(params))
        if pg_table == "laundry_order" and row and row.get("order_id") is not None:
            self._last_order_id = row["order_id"]
        return row

    def update(self, table, row_id, updates):
        if not updates:
            return
        pg_table = self._pg_table(table)
        pk_col = self.PK_MAP.get(pg_table, "id")
        set_parts = []
        params = []
        for k, v in updates.items():
            col = pk_col if k == "id" else k
            if col in ("failed_attempts", "locked_until", "last_login_at"):
                continue
            if col not in self.ALLOWED_COLS:
                continue
            set_parts.append(f"{col} = %s")
            params.append(v)
        if not set_parts:
            return
        params.append(row_id)
        sql = f"UPDATE {pg_table} SET {', '.join(set_parts)} WHERE {pk_col} = %s"
        return execute(sql, tuple(params))

    def delete(self, table, row_id):
        pg_table = self._pg_table(table)
        pk_col = self.PK_MAP.get(pg_table, "id")
        return execute(f"DELETE FROM {pg_table} WHERE {pk_col} = %s", (row_id,))

    def get_by_id(self, table, row_id):
        return self.find_one(table, "id", row_id)

    def get_all(self, table):
        return self.find_all(table)
