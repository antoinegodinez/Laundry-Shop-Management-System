import json
import os
import uuid
from datetime import datetime, timedelta
from werkzeug.security import generate_password_hash

try:
    import firebase_admin
    from firebase_admin import credentials, firestore
except ImportError:
    firebase_admin = None
    credentials = None
    firestore = None

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DATA_DIR = os.path.join(BASE_DIR, "data")
LOCAL_STORE_PATH = os.path.join(DATA_DIR, "lsms_store.json")


class DataStore:
    """Abstraction layer supporting Firebase Firestore with seamless local JSON fallback."""

    def __init__(self):
        self.mode = "local"
        self.fs = None
        cred_path = os.environ.get(
            "FIREBASE_CREDENTIALS_PATH",
            os.path.join(BASE_DIR, "firebase-service-account.json"),
        )
        if firebase_admin and os.path.exists(cred_path):
            try:
                if not firebase_admin._apps:
                    cred = credentials.Certificate(cred_path)
                    firebase_admin.initialize_app(cred)
                self.fs = firestore.client()
                self.mode = "firebase"
            except Exception as exc:
                print(f"[LSMS] Firebase init failed ({exc}); falling back to local JSON store.")
                self.mode = "local"

        if self.mode == "local":
            os.makedirs(DATA_DIR, exist_ok=True)
            if not os.path.exists(LOCAL_STORE_PATH):
                self._write_local(self._default_collections())

        self._seed_defaults()

    def _default_collections(self):
        return {
            "user_accounts": {},
            "customers": {},
            "service_types": {},
            "laundry_orders": {},
            "order_items": {},
            "payments": {},
            "consumable_items": {},
        }

    def _read_local(self):
        if not os.path.exists(LOCAL_STORE_PATH):
            return self._default_collections()
        with open(LOCAL_STORE_PATH, "r", encoding="utf-8") as f:
            return json.load(f)

    def _write_local(self, data):
        os.makedirs(DATA_DIR, exist_ok=True)
        with open(LOCAL_STORE_PATH, "w", encoding="utf-8") as f:
            json.dump(data, f, indent=2)

    def get_all(self, collection):
        if self.mode == "firebase":
            docs = self.fs.collection(collection).stream()
            items = []
            for d in docs:
                row = d.to_dict()
                row["id"] = d.id
                items.append(row)
            return items
        data = self._read_local()
        col = data.get(collection, {})
        result = []
        for doc_id, row in col.items():
            item = dict(row)
            item["id"] = doc_id
            result.append(item)
        return result

    def get_by_id(self, collection, doc_id):
        if not doc_id:
            return None
        if self.mode == "firebase":
            snap = self.fs.collection(collection).document(str(doc_id)).get()
            if not snap.exists:
                return None
            row = snap.to_dict()
            row["id"] = snap.id
            return row
        data = self._read_local()
        row = data.get(collection, {}).get(str(doc_id))
        if row is None:
            return None
        item = dict(row)
        item["id"] = str(doc_id)
        return item

    def find_one(self, collection, field, value):
        for item in self.get_all(collection):
            if str(item.get(field, "")).lower() == str(value).lower():
                return item
        return None

    def insert(self, collection, payload, doc_id=None):
        record_id = str(doc_id or uuid.uuid4().hex[:12])
        record = dict(payload)
        record["id"] = record_id
        if self.mode == "firebase":
            self.fs.collection(collection).document(record_id).set(record)
            return record
        data = self._read_local()
        data.setdefault(collection, {})[record_id] = record
        self._write_local(data)
        return record

    def update(self, collection, doc_id, updates):
        doc_id = str(doc_id)
        if self.mode == "firebase":
            ref = self.fs.collection(collection).document(doc_id)
            if not ref.get().exists:
                return None
            ref.update(updates)
            row = ref.get().to_dict()
            row["id"] = doc_id
            return row
        data = self._read_local()
        col = data.setdefault(collection, {})
        if doc_id not in col:
            return None
        col[doc_id].update(updates)
        self._write_local(data)
        item = dict(col[doc_id])
        item["id"] = doc_id
        return item

    def delete(self, collection, doc_id):
        doc_id = str(doc_id)
        if self.mode == "firebase":
            self.fs.collection(collection).document(doc_id).delete()
            return True
        data = self._read_local()
        col = data.setdefault(collection, {})
        if doc_id in col:
            del col[doc_id]
            self._write_local(data)
            return True
        return False

    def _seed_defaults(self):
        now = datetime.now().isoformat(timespec="seconds")
        if not self.find_one("user_accounts", "username", "manager1"):
            self.insert(
                "user_accounts",
                {
                    "user_id": "USR-001",
                    "username": "manager1",
                    "password_hash": generate_password_hash("Manager@123", method="pbkdf2:sha256"),
                    "full_name": "Elena Santos",
                    "role": "Shop Manager / Owner",
                    "is_active": True,
                    "failed_attempts": 0,
                    "locked_until": None,
                    "last_login_at": None,
                    "created_at": now,
                },
                doc_id="USR-001",
            )

        if not self.find_one("user_accounts", "username", "attendant1"):
            self.insert(
                "user_accounts",
                {
                    "user_id": "USR-002",
                    "username": "attendant1",
                    "password_hash": generate_password_hash("Attendant@123", method="pbkdf2:sha256"),
                    "full_name": "Marco Reyes",
                    "role": "Laundry Attendant / Cashier",
                    "is_active": True,
                    "failed_attempts": 0,
                    "locked_until": None,
                    "last_login_at": None,
                    "created_at": now,
                },
                doc_id="USR-002",
            )

        if len(self.get_all("service_types")) == 0:
            services = [
                ("SRV-01", "Wash-Dry-Fold (Regular)", "kg", 35.00, 3.0, 24, True),
                ("SRV-02", "Comforter / Bulky Wash", "kg", 55.00, 2.0, 36, True),
                ("SRV-03", "Dry Cleaning (Formal)", "piece", 180.00, 1.0, 48, True),
                ("SRV-04", "Garment Pressing / Ironing", "piece", 25.00, 1.0, 12, True),
            ]
            for sid, name, unit, rate, min_q, hrs, active in services:
                self.insert(
                    "service_types",
                    {
                        "service_id": sid,
                        "service_name": name,
                        "pricing_unit": unit,
                        "unit_rate": rate,
                        "min_quantity": min_q,
                        "turnaround_hours": hrs,
                        "is_active": active,
                    },
                    doc_id=sid,
                )

        if len(self.get_all("customers")) == 0:
            customers = [
                ("CUST-001", "Clarissa Mendoza", "09171234567", "Separate white polos; mild detergent"),
                ("CUST-002", "Rafael Villanueva", "09189876543", "Calls before pickup"),
            ]
            for cid, name, phone, notes in customers:
                self.insert(
                    "customers",
                    {
                        "customer_id": cid,
                        "full_name": name,
                        "phone_number": phone,
                        "address_notes": notes,
                        "created_at": now,
                    },
                    doc_id=cid,
                )

        if len(self.get_all("consumable_items")) == 0:
            consumables = [
                ("CON-01", "Liquid Detergent", "liters", 18.0, 5.0),
                ("CON-02", "Fabric Softener", "liters", 4.0, 5.0),
                ("CON-03", "Stain Remover", "bottles", 6.0, 3.0),
                ("CON-04", "Large Packaging Bags", "packs", 12.0, 4.0),
            ]
            for cid, name, unit, qty, reorder in consumables:
                self.insert(
                    "consumable_items",
                    {
                        "item_id": cid,
                        "item_name": name,
                        "unit": unit,
                        "stock_qty": qty,
                        "reorder_level": reorder,
                        "updated_at": now,
                    },
                    doc_id=cid,
                )

        if len(self.get_all("laundry_orders")) == 0:
            due = (datetime.now() + timedelta(hours=24)).isoformat(timespec="minutes")
            self.insert(
                "laundry_orders",
                {
                    "order_id": "ORD-1001",
                    "tracking_code": "LSMS-2026-1001",
                    "customer_id": "CUST-001",
                    "customer_name": "Clarissa Mendoza",
                    "customer_phone": "09171234567",
                    "created_by_user_id": "USR-002",
                    "created_by_name": "Marco Reyes",
                    "status": "Washing",
                    "total_amount": 175.00,
                    "amount_paid": 100.00,
                    "balance_due": 75.00,
                    "special_notes": "Separate white polos; mild detergent",
                    "due_at": due,
                    "received_at": now,
                    "claimed_at": None,
                    "stage_logs": [
                        {"stage": "Received", "by": "Marco Reyes", "at": now},
                        {"stage": "Washing", "by": "Marco Reyes", "at": now},
                    ],
                },
                doc_id="ORD-1001",
            )
            self.insert(
                "order_items",
                {
                    "order_item_id": "ITEM-1001",
                    "order_id": "ORD-1001",
                    "service_id": "SRV-01",
                    "service_name": "Wash-Dry-Fold (Regular)",
                    "pricing_unit": "kg",
                    "quantity": 5.0,
                    "applied_rate": 35.00,
                    "subtotal": 175.00,
                },
                doc_id="ITEM-1001",
            )
            self.insert(
                "payments",
                {
                    "payment_id": "PAY-1001",
                    "order_id": "ORD-1001",
                    "received_by_user_id": "USR-002",
                    "received_by_name": "Marco Reyes",
                    "amount": 100.00,
                    "method": "Cash",
                    "paid_at": now,
                },
                doc_id="PAY-1001",
            )
