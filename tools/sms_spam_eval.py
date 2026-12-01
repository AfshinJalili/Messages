#!/usr/bin/env python3
"""
Reliable, zero-skip SMS spam labeling and evaluation pipeline.

Workflow:
  1. export-adb  Export SMS from an ADB-connected phone to ~/.cache/afsh-messages/
  2. prepare     Filter received SMS (excluding +989xx.../09xx... mobile numbers) into SQLite
  3. classify    Classify all pending pairs via OpenAI-compatible strict JSON schema + bisection
  4. audit       Re-judge borderline scores and RuleBasedFilter disagreements with a stronger model
  5. export-eval Assert 0 pending/failed and write personal_eval.jsonl for PersonalSmsEvalTest
  6. summary     Show label/category counts and top spam senders
"""

from __future__ import annotations

import argparse
import concurrent.futures
import datetime as dt
import hashlib
import json
import os
import re
import sqlite3
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

DEFAULT_CACHE_DIR = Path.home() / ".cache" / "afsh-messages"
DEFAULT_DB_PATH = DEFAULT_CACHE_DIR / "sms_eval.sqlite3"
DEFAULT_EVAL_PATH = DEFAULT_CACHE_DIR / "personal_eval.jsonl"
DEFAULT_BASE_URL = "https://1xai.ir/v1"
DEFAULT_MODEL = "gemini-2.5-flash-lite"
DEFAULT_AUDIT_MODEL = "claude-haiku-4-5"

SPAM_CATEGORIES = {
    "promo_marketing",
    "loan_finance_ad",
    "scam_phishing",
    "newsletter_bulk",
}

HAM_CATEGORIES = {
    "otp_auth",
    "bank_transaction",
    "delivery_service",
    "personal_other",
}

CATEGORIES = list(SPAM_CATEGORIES) + list(HAM_CATEGORIES)

# Iranian personal mobile numbers (+989xxxxxxxxx or 09xxxxxxxxx).
# Shortcodes such as +9890002403 or +98988965 are 8-10 digits and are intentionally NOT excluded.
MOBILE_CONTACT_RE = re.compile(r"^(?:\+989\d{9}|09\d{9})$")

ADB_META_COLS = [
    "_id",
    "thread_id",
    "date",
    "date_sent",
    "type",
    "read",
    "seen",
    "status",
    "locked",
    "protocol",
    "service_center",
    "error_code",
    "sub_id",
    "sim_slot",
    "creator",
    "spam_report",
    "favorite",
    "hidden",
]

ADB_INT_COLS = set(ADB_META_COLS) - {"protocol", "service_center", "creator"}

SYSTEM_PROMPT = """You are an expert Iranian (Persian + English) SMS spam classifier building a gold evaluation dataset.

Rules:
1. Classify every SMS strictly as "spam" or "ham".
2. MUST-NOT-BLOCK HAM (label="ham", must_not_block=true, spam_score<=20):
   - otp_auth: login/verification codes, 2FA, dynamic passwords (کد تایید، رمز پویا، رمز یکبار مصرف، OTP).
   - bank_transaction: withdrawals, deposits, balances, card-to-card, payment receipts (برداشت، واریز، موجودی، تراکنش، رسید پرداخت).
   - delivery_service: active order/parcel/ride/ticket/appointment/utility/medical lab alerts triggered by the user (کد پیگیری، مرسوله، نوبت، جواب آزمایش، قبض، صدور بیمه، تمدید سرویس).
   - CRITICAL: Iranian service/OTP/bank SMS often end with "لغو11" or "لغو ۱۱" and may contain a link. That does NOT make them spam!
3. SPAM (label="spam", must_not_block=false, spam_score>=60):
   - promo_marketing: unsolicited sales, discounts (تخفیف، حراج), store/clinic/restaurant/concert/event promos, shopping blasts, Digikala/Snapp marketing promos (not active order tracking).
   - loan_finance_ad: unsolicited loan, credit, installment, crypto/forex/gold signal ads (وام فوری، اقساط، ثبت نام وام).
   - scam_phishing: suspicious links, fake court/subsidy/gift/prize notices, impersonation (برنده شدید، جایزه، یارانه، ثنا جعلی).
   - newsletter_bulk: unsolicited bulk reminders, horoscopes, mass religious/greeting/charity blasts, or promotional surveys.
4. personal_other (ham, must_not_block=false or true if urgent personal alert): legitimate non-promo messages that are not OTP/bank/delivery.
5. Category/label consistency: promo_marketing, loan_finance_ad, scam_phishing, newsletter_bulk MUST have label="spam". otp_auth, bank_transaction, delivery_service, personal_other MUST have label="ham".
6. Output ONLY valid JSON matching the schema. Every input item id MUST appear exactly once. Never set label="spam" and must_not_block=true together."""


def normalize_address(addr: str | None) -> str:
    return re.sub(r"[\s\-()]", "", (addr or "").strip())


def is_mobile_contact(addr: str | None) -> bool:
    return bool(MOBILE_CONTACT_RE.match(normalize_address(addr)))


def make_pair_id(address: str, body: str) -> str:
    h = hashlib.sha256(f"{address}\0{body}".encode("utf-8")).hexdigest()
    return h[:24]


def open_db(db_path: Path) -> sqlite3.Connection:
    db_path.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(str(db_path), timeout=60.0, check_same_thread=False)
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA synchronous=NORMAL")
    conn.executescript(
        """
        CREATE TABLE IF NOT EXISTS pairs (
            pair_id TEXT PRIMARY KEY,
            address TEXT NOT NULL,
            body TEXT NOT NULL,
            occurrence_count INTEGER NOT NULL DEFAULT 1,
            status TEXT NOT NULL DEFAULT 'pending',
            pass1_label TEXT,
            pass1_score INTEGER,
            pass1_category TEXT,
            pass1_must_not_block INTEGER,
            pass1_reason TEXT,
            pass1_model TEXT,
            audit_label TEXT,
            audit_score INTEGER,
            audit_category TEXT,
            audit_must_not_block INTEGER,
            audit_reason TEXT,
            audit_model TEXT,
            final_label TEXT,
            final_score INTEGER,
            final_category TEXT,
            final_must_not_block INTEGER,
            final_reason TEXT,
            error TEXT,
            updated_at TEXT
        );
        CREATE TABLE IF NOT EXISTS messages (
            msg_key TEXT PRIMARY KEY,
            pair_id TEXT NOT NULL,
            raw_id INTEGER,
            address TEXT NOT NULL,
            body TEXT NOT NULL,
            date_ms INTEGER,
            sms_type INTEGER NOT NULL
        );
        CREATE INDEX IF NOT EXISTS idx_pairs_status ON pairs(status);
        CREATE INDEX IF NOT EXISTS idx_messages_pair ON messages(pair_id);
        """
    )
    return conn


# ---------------------------------------------------------------------------
# Subcommand: export-adb
# ---------------------------------------------------------------------------


def detect_physical_adb_serial(explicit_serial: str | None) -> str:
    if explicit_serial:
        return explicit_serial
    out = subprocess.check_output(["adb", "devices"], text=True)
    candidates = []
    for line in out.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device" and not parts[0].startswith("emulator-"):
            candidates.append(parts[0])
    if len(candidates) == 1:
        return candidates[0]
    if not candidates:
        raise SystemExit("No physical ADB device attached. Connect USB or enable Wireless Debugging and run 'adb devices'.")
    raise SystemExit(f"Multiple physical ADB devices attached ({candidates}); pass --serial.")


def adb_content_query(serial: str, projection: str) -> str:
    cmd = [
        "adb",
        "-s",
        serial,
        "exec-out",
        "content",
        "query",
        "--user",
        "0",
        "--uri",
        "content://sms",
        "--projection",
        projection,
        "--sort",
        "_id ASC",
    ]
    return subprocess.check_output(cmd).decode("utf-8", errors="replace")


def parse_single_text_col(raw: str, col: str) -> dict[int, str | None]:
    pattern = re.compile(rf"(?:^|\n)Row: (\d+) _id=(\d+), {re.escape(col)}=")
    matches = list(pattern.finditer(raw))
    out: dict[int, str | None] = {}
    for i, m in enumerate(matches):
        row_idx = int(m.group(1))
        if row_idx != i:
            raise ValueError(f"Row discontinuity in {col}: expected {i}, got {row_idx}")
        msg_id = int(m.group(2))
        start = m.end()
        end = matches[i + 1].start() if i + 1 < len(matches) else len(raw)
        val = raw[start:end]
        if i == len(matches) - 1 and val.endswith("\n"):
            val = val[:-1]
        out[msg_id] = None if val == "NULL" else val
    return out


def parse_adb_metadata(raw: str) -> dict[int, dict[str, Any]]:
    parts = [r"^Row: (\d+) "]
    for idx, col in enumerate(ADB_META_COLS):
        sep = ", " if idx < len(ADB_META_COLS) - 1 else "$"
        parts.append(rf"{re.escape(col)}=(.*?){sep}")
    line_re = re.compile("".join(parts))

    rows: dict[int, dict[str, Any]] = {}
    for expected_idx, line in enumerate(raw.splitlines()):
        if not line:
            continue
        m = line_re.match(line)
        if not m:
            raise ValueError(f"Failed to parse metadata line {expected_idx}: {line!r}")
        if int(m.group(1)) != expected_idx:
            raise ValueError(f"Metadata row index mismatch at {expected_idx}")
        record: dict[str, Any] = {}
        for col_i, col in enumerate(ADB_META_COLS):
            val = m.group(col_i + 2)
            if val == "NULL":
                record[col] = None
            elif col in ADB_INT_COLS:
                record[col] = int(val)
            else:
                record[col] = val
        rows[record["_id"]] = record
    return rows


def cmd_export_adb(args: argparse.Namespace) -> None:
    serial = detect_physical_adb_serial(args.serial)
    out_path = Path(args.out) if args.out else (DEFAULT_CACHE_DIR / f"Messages_{dt.date.today().isoformat()}.json")
    out_path.parent.mkdir(parents=True, exist_ok=True)

    print(f"Exporting SMS from {serial}...", file=sys.stderr)
    records = parse_adb_metadata(adb_content_query(serial, ":".join(ADB_META_COLS)))
    print(f"  metadata: {len(records)} rows", file=sys.stderr)
    for col in ("address", "subject", "body"):
        col_map = parse_single_text_col(adb_content_query(serial, f"_id:{col}"), col)
        print(f"  {col}: {len(col_map)} rows", file=sys.stderr)
        for msg_id, rec in records.items():
            rec[col] = col_map.get(msg_id)

    ordered = sorted(records.values(), key=lambda r: (r["date"] or 0, r["_id"]))
    with out_path.open("w", encoding="utf-8") as f:
        json.dump(ordered, f, ensure_ascii=False, indent=2)
    print(f"Wrote {len(ordered)} SMS records to {out_path}")


# ---------------------------------------------------------------------------
# Subcommand: prepare
# ---------------------------------------------------------------------------


def cmd_prepare(args: argparse.Namespace) -> None:
    db_path = Path(args.db)
    conn = open_db(db_path)

    total_rows = 0
    received_rows = 0
    excluded_mobile = 0
    excluded_empty = 0
    kept_rows = 0
    pair_counts: dict[str, int] = {}
    pair_samples: dict[str, tuple[str, str]] = {}
    msg_rows: list[tuple[str, str, int | None, str, str, int | None, int]] = []

    for input_file in args.inputs:
        with Path(input_file).open("r", encoding="utf-8") as f:
            records = json.load(f)
        for idx, rec in enumerate(records):
            total_rows += 1
            sms_type = rec.get("type")
            if sms_type != 1:
                continue
            received_rows += 1
            addr_raw = rec.get("address") or ""
            body_raw = (rec.get("body") or "").strip()
            if not body_raw:
                excluded_empty += 1
                continue
            if not args.include_mobile and is_mobile_contact(addr_raw):
                excluded_mobile += 1
                continue

            addr_norm = normalize_address(addr_raw)
            pair_id = make_pair_id(addr_norm, body_raw)
            raw_id = rec.get("_id")
            date_ms = rec.get("date")
            msg_key = (
                f"id:{raw_id}"
                if raw_id is not None
                else hashlib.sha256(f"{Path(input_file).name}:{idx}:{addr_norm}:{date_ms}:{body_raw}".encode("utf-8")).hexdigest()[:24]
            )
            kept_rows += 1
            pair_counts[pair_id] = pair_counts.get(pair_id, 0) + 1
            pair_samples.setdefault(pair_id, (addr_raw.strip(), body_raw))
            msg_rows.append((msg_key, pair_id, raw_id, addr_raw.strip(), body_raw, date_ms, sms_type))

    with conn:
        conn.executemany(
            """
            INSERT OR IGNORE INTO messages (msg_key, pair_id, raw_id, address, body, date_ms, sms_type)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            msg_rows,
        )
        for pair_id, (addr, body) in pair_samples.items():
            conn.execute(
                """
                INSERT INTO pairs (pair_id, address, body, occurrence_count, status)
                VALUES (?, ?, ?, ?, 'pending')
                ON CONFLICT(pair_id) DO UPDATE SET
                    occurrence_count = (SELECT COUNT(*) FROM messages WHERE messages.pair_id = pairs.pair_id)
                """,
                (pair_id, addr, body, pair_counts[pair_id]),
            )

    pending = conn.execute("SELECT COUNT(*) FROM pairs WHERE status = 'pending'").fetchone()[0]
    total_pairs = conn.execute("SELECT COUNT(*) FROM pairs").fetchone()[0]
    print(
        f"Prepared {db_path}:\n"
        f"  total_records={total_rows} received(type=1)={received_rows}\n"
        f"  excluded_mobile={excluded_mobile} excluded_empty={excluded_empty}\n"
        f"  kept_messages={kept_rows} unique_pairs={total_pairs} pending_pairs={pending}"
    )


# ---------------------------------------------------------------------------
# LLM Client & Zero-Escape Bisecting Classifier
# ---------------------------------------------------------------------------


def build_response_schema() -> dict[str, Any]:
    return {
        "type": "json_schema",
        "json_schema": {
            "name": "sms_batch_classification",
            "strict": True,
            "schema": {
                "type": "object",
                "properties": {
                    "results": {
                        "type": "array",
                        "items": {
                            "type": "object",
                            "properties": {
                                "id": {"type": "integer"},
                                "label": {"type": "string", "enum": ["spam", "ham"]},
                                "spam_score": {"type": "integer"},
                                "category": {"type": "string", "enum": CATEGORIES},
                                "must_not_block": {"type": "boolean"},
                                "reason": {"type": "string"},
                            },
                            "required": ["id", "label", "spam_score", "category", "must_not_block", "reason"],
                            "additionalProperties": False,
                        },
                    }
                },
                "required": ["results"],
                "additionalProperties": False,
            },
        },
    }


def call_chat_completions(
    base_url: str,
    api_key: str,
    model: str,
    items: list[dict[str, Any]],
    timeout_s: int = 60,
) -> dict[int, dict[str, Any]]:
    payload = {
        "model": model,
        "temperature": 0,
        "max_tokens": max(512, len(items) * 180),
        "response_format": build_response_schema(),
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": json.dumps(items, ensure_ascii=False)},
        ],
    }
    req = urllib.request.Request(
        f"{base_url.rstrip('/')}/chat/completions",
        data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
        headers={
            "Authorization": f"Bearer {api_key}",
            "Content-Type": "application/json",
        },
    )
    with urllib.request.urlopen(req, timeout=timeout_s) as resp:
        raw = json.loads(resp.read().decode("utf-8"))

    content = raw["choices"][0]["message"]["content"]
    parsed = json.loads(content)
    results = parsed.get("results")
    if not isinstance(results, list):
        raise ValueError("Missing 'results' array")

    expected_ids = {item["id"] for item in items}
    by_id: dict[int, dict[str, Any]] = {}
    for row in results:
        rid = row.get("id")
        if not isinstance(rid, int) or rid not in expected_ids or rid in by_id:
            raise ValueError(f"Invalid or duplicate id {rid!r}")
        label = row.get("label")
        score = row.get("spam_score")
        category = row.get("category")
        must_not_block = row.get("must_not_block")
        reason = (row.get("reason") or "").strip()
        if label not in ("spam", "ham"):
            raise ValueError(f"Invalid label {label!r}")
        if not isinstance(score, int) or not (0 <= score <= 100):
            raise ValueError(f"Invalid spam_score {score!r}")
        if category not in CATEGORIES:
            raise ValueError(f"Invalid category {category!r}")
        if not isinstance(must_not_block, bool):
            raise ValueError(f"Invalid must_not_block {must_not_block!r}")
        if not reason:
            raise ValueError("Empty reason")
        if label == "spam" and must_not_block:
            raise ValueError(f"Contradiction on id={rid}: label=spam with must_not_block=true")
        if label == "spam" and category not in SPAM_CATEGORIES:
            raise ValueError(f"Category mismatch on id={rid}: label=spam with category={category}")
        if label == "ham" and category not in HAM_CATEGORIES:
            raise ValueError(f"Category mismatch on id={rid}: label=ham with category={category}")
        by_id[rid] = {
            "label": label,
            "spam_score": score,
            "category": category,
            "must_not_block": must_not_block,
            "reason": reason,
        }

    if set(by_id.keys()) != expected_ids:
        missing = sorted(expected_ids - set(by_id.keys()))
        raise ValueError(f"Missing IDs in model response: {missing}")
    return by_id


class FatalApiError(RuntimeError):
    """Raised on non-recoverable account errors such as 401/402."""


def classify_with_bisection(
    base_url: str,
    api_key: str,
    model: str,
    batch_rows: list[tuple[str, str, str]],
    max_retries: int,
    stop_event: threading.Event | None = None,
) -> tuple[dict[str, dict[str, Any]], dict[str, str]]:
    """
    Classify [(pair_id, address, body), ...].
    Guarantees every pair_id ends up in either `ok` or `errors` — none are ever dropped.
    """
    ok: dict[str, dict[str, Any]] = {}
    errors: dict[str, str] = {}

    def run_chunk(chunk: list[tuple[str, str, str]]) -> None:
        if stop_event and stop_event.is_set():
            return
        items = [{"id": idx, "sender": addr, "body": body} for idx, (_, addr, body) in enumerate(chunk)]
        last_err = ""
        attempts = max_retries if len(chunk) == 1 else 2
        for attempt in range(attempts):
            if stop_event and stop_event.is_set():
                return
            try:
                res = call_chat_completions(base_url, api_key, model, items)
                for idx, (pair_id, _, _) in enumerate(chunk):
                    ok[pair_id] = res[idx]
                return
            except urllib.error.HTTPError as e:
                body_txt = e.read().decode("utf-8", errors="replace")[:300]
                last_err = f"HTTP {e.code}: {body_txt}"
                if e.code in (401, 402):
                    if stop_event:
                        stop_event.set()
                    raise FatalApiError(last_err) from e
                if e.code in (429, 500, 502, 503, 504):
                    time.sleep(min(15.0, 1.5 * (2**attempt)))
                    continue
                break
            except Exception as e:
                last_err = f"{type(e).__name__}: {e}"
                time.sleep(min(8.0, 0.8 * (2**attempt)))

        if len(chunk) > 1:
            mid = len(chunk) // 2
            run_chunk(chunk[:mid])
            run_chunk(chunk[mid:])
        else:
            errors[chunk[0][0]] = last_err or "unknown error"

    run_chunk(batch_rows)
    return ok, errors


def resolve_api_key(args: argparse.Namespace) -> str:
    if getattr(args, "api_key", None):
        return args.api_key
    for env_name in (args.api_key_env, "OPENAI_API_KEY", "XAI_1X_API_KEY", "AI_API_KEY"):
        if env_name and os.environ.get(env_name):
            return os.environ[env_name]
    raise SystemExit(f"Missing API key. Export {args.api_key_env} (or OPENAI_API_KEY).")


def cmd_classify(args: argparse.Namespace) -> None:
    api_key = resolve_api_key(args)
    conn = open_db(Path(args.db))
    where_clause = "status IN ('pending', 'failed')" if args.retry_failed else "status = 'pending'"
    query = f"SELECT pair_id, address, body FROM pairs WHERE {where_clause} ORDER BY occurrence_count DESC, pair_id"
    if args.limit:
        query += f" LIMIT {int(args.limit)}"
    rows = conn.execute(query).fetchall()
    if not rows:
        print("No pending pairs to classify.")
        return

    chunks = [rows[i : i + args.batch_size] for i in range(0, len(rows), args.batch_size)]
    print(f"Classifying {len(rows)} pairs in {len(chunks)} batches using {args.model} (workers={args.workers})...")

    db_lock = threading.Lock()
    stop_event = threading.Event()
    t0 = time.time()
    done_count = 0
    fail_count = 0
    fatal_error: str | None = None

    def process_chunk(chunk: list[tuple[str, str, str]]) -> tuple[int, int]:
        if stop_event.is_set():
            return 0, 0
        ok, errs = classify_with_bisection(
            args.base_url, api_key, args.model, chunk, args.max_retries, stop_event=stop_event
        )
        now = dt.datetime.now(dt.timezone.utc).isoformat()
        with db_lock:
            with conn:
                for pair_id, res in ok.items():
                    conn.execute(
                        """
                        UPDATE pairs SET
                            status = 'done',
                            pass1_label = ?,
                            pass1_score = ?,
                            pass1_category = ?,
                            pass1_must_not_block = ?,
                            pass1_reason = ?,
                            pass1_model = ?,
                            final_label = COALESCE(audit_label, ?),
                            final_score = COALESCE(audit_score, ?),
                            final_category = COALESCE(audit_category, ?),
                            final_must_not_block = COALESCE(audit_must_not_block, ?),
                            final_reason = COALESCE(audit_reason, ?),
                            error = NULL,
                            updated_at = ?
                        WHERE pair_id = ?
                        """,
                        (
                            res["label"],
                            res["spam_score"],
                            res["category"],
                            int(res["must_not_block"]),
                            res["reason"],
                            args.model,
                            res["label"],
                            res["spam_score"],
                            res["category"],
                            int(res["must_not_block"]),
                            res["reason"],
                            now,
                            pair_id,
                        ),
                    )
                for pair_id, err in errs.items():
                    conn.execute(
                        "UPDATE pairs SET status = 'failed', error = ?, updated_at = ? WHERE pair_id = ?",
                        (err, now, pair_id),
                    )
        return len(ok), len(errs)

    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        futures = [pool.submit(process_chunk, chunk) for chunk in chunks]
        for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
            try:
                ok_n, err_n = fut.result()
            except FatalApiError as e:
                fatal_error = str(e)
                continue
            done_count += ok_n
            fail_count += err_n
            if idx % 10 == 0 or idx == len(futures):
                elapsed = time.time() - t0
                rate = (done_count + fail_count) / max(elapsed, 0.01)
                rem = len(rows) - (done_count + fail_count)
                eta = rem / max(rate, 0.01)
                print(
                    f"  progress: {done_count + fail_count}/{len(rows)} "
                    f"(ok={done_count}, failed={fail_count}, {rate:.1f} pairs/s, eta={eta:.0f}s)"
                )

    pending_left, failed_left = conn.execute(
        "SELECT SUM(status='pending'), SUM(status='failed') FROM pairs"
    ).fetchone()
    print(f"Finished pass-1: done={done_count}, failed={fail_count}, db_pending={pending_left}, db_failed={failed_left}")
    if fatal_error:
        raise SystemExit(f"Aborted early due to API error: {fatal_error}")


# ---------------------------------------------------------------------------
# Subcommand: audit
# ---------------------------------------------------------------------------


def cmd_audit(args: argparse.Namespace) -> None:
    api_key = resolve_api_key(args)
    conn = open_db(Path(args.db))

    disagreed_ids: set[str] = set()
    if args.rule_report:
        with Path(args.rule_report).open("r", encoding="utf-8") as f:
            report = json.load(f)
        disagreed_ids = set(report.get("disagreement_pair_ids", []))

    rows = conn.execute(
        """
        SELECT pair_id, address, body, pass1_score, pass1_label, pass1_category
        FROM pairs
        WHERE status = 'done' AND audit_label IS NULL
        ORDER BY occurrence_count DESC, pair_id
        """
    ).fetchall()

    selected: list[tuple[str, str, str]] = []
    for pair_id, addr, body, score, p_label, p_cat in rows:
        in_borderline = args.min_score <= (score or 0) <= args.max_score
        cat_mismatch = (p_label == "ham" and p_cat in SPAM_CATEGORIES) or (
            p_label == "spam" and p_cat in HAM_CATEGORIES
        )
        if in_borderline or cat_mismatch or pair_id in disagreed_ids:
            selected.append((pair_id, addr, body))

    if args.limit:
        selected = selected[: args.limit]
    if not selected:
        print("No pairs matched audit criteria (borderline or RuleBasedFilter disagreement).")
        return

    chunks = [selected[i : i + args.batch_size] for i in range(0, len(selected), args.batch_size)]
    print(f"Auditing {len(selected)} pairs with {args.model} (workers={args.workers})...")

    db_lock = threading.Lock()
    stop_event = threading.Event()
    done_count = 0
    changed_count = 0
    fatal_error: str | None = None

    def process_chunk(chunk: list[tuple[str, str, str]]) -> tuple[int, int]:
        if stop_event.is_set():
            return 0, 0
        ok, errs = classify_with_bisection(
            args.base_url, api_key, args.model, chunk, args.max_retries, stop_event=stop_event
        )
        now = dt.datetime.now(dt.timezone.utc).isoformat()
        changed = 0
        with db_lock:
            with conn:
                for pair_id, res in ok.items():
                    prev = conn.execute("SELECT pass1_label FROM pairs WHERE pair_id = ?", (pair_id,)).fetchone()[0]
                    if prev != res["label"]:
                        changed += 1
                    conn.execute(
                        """
                        UPDATE pairs SET
                            audit_label = ?,
                            audit_score = ?,
                            audit_category = ?,
                            audit_must_not_block = ?,
                            audit_reason = ?,
                            audit_model = ?,
                            final_label = ?,
                            final_score = ?,
                            final_category = ?,
                            final_must_not_block = ?,
                            final_reason = ?,
                            updated_at = ?
                        WHERE pair_id = ?
                        """,
                        (
                            res["label"],
                            res["spam_score"],
                            res["category"],
                            int(res["must_not_block"]),
                            res["reason"],
                            args.model,
                            res["label"],
                            res["spam_score"],
                            res["category"],
                            int(res["must_not_block"]),
                            res["reason"],
                            now,
                            pair_id,
                        ),
                    )
                for pair_id, err in errs.items():
                    conn.execute("UPDATE pairs SET error = ? WHERE pair_id = ?", (f"audit: {err}", pair_id))
        return len(ok), changed

    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        futures = [pool.submit(process_chunk, chunk) for chunk in chunks]
        for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
            try:
                ok_n, ch_n = fut.result()
            except FatalApiError as e:
                fatal_error = str(e)
                continue
            done_count += ok_n
            changed_count += ch_n
            if idx % 10 == 0 or idx == len(futures):
                print(f"  audit progress: {done_count}/{len(selected)} (label_flips={changed_count})")

    print(f"Audit complete: audited={done_count}, label_flips={changed_count}")
    if fatal_error:
        raise SystemExit(f"Audit aborted early due to API error: {fatal_error}")


# ---------------------------------------------------------------------------
# Subcommand: export-eval & summary
# ---------------------------------------------------------------------------


def cmd_export_eval(args: argparse.Namespace) -> None:
    conn = open_db(Path(args.db))
    total, done, pending, failed = conn.execute(
        "SELECT COUNT(*), SUM(status='done'), SUM(status='pending'), SUM(status='failed') FROM pairs"
    ).fetchone()
    pending = pending or 0
    failed = failed or 0
    if (pending > 0 or failed > 0) and not args.allow_incomplete:
        raise SystemExit(
            f"Refusing incomplete eval export: total={total}, done={done}, pending={pending}, failed={failed}. "
            "Run 'classify --retry-failed' first or pass --allow-incomplete."
        )

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    rows = conn.execute(
        """
        SELECT pair_id, address, body, occurrence_count, final_label, final_score,
               final_category, final_must_not_block, final_reason, audit_label IS NOT NULL
        FROM pairs
        WHERE status = 'done'
        ORDER BY occurrence_count DESC, pair_id
        """
    ).fetchall()

    with out_path.open("w", encoding="utf-8") as f:
        for pair_id, addr, body, count, label, score, cat, mnb, reason, audited in rows:
            f.write(
                json.dumps(
                    {
                        "pair_id": pair_id,
                        "sender": addr,
                        "body": body,
                        "count": count,
                        "label": label,
                        "spam_score": score,
                        "category": cat,
                        "must_not_block": bool(mnb),
                        "reason": reason,
                        "audited": bool(audited),
                    },
                    ensure_ascii=False,
                )
                + "\n"
            )
    total_msgs = sum(r[3] for r in rows)
    print(f"Exported {len(rows)} labeled pairs ({total_msgs} messages) to {out_path}")


def cmd_summary(args: argparse.Namespace) -> None:
    conn = open_db(Path(args.db))
    counts = conn.execute(
        """
        SELECT status, COUNT(*), COALESCE(SUM(occurrence_count), 0)
        FROM pairs GROUP BY status
        """
    ).fetchall()
    print("Status breakdown (pairs / messages):", counts)

    labels = conn.execute(
        """
        SELECT final_label, final_category, COUNT(*), SUM(occurrence_count),
               SUM(CASE WHEN final_must_not_block = 1 THEN 1 ELSE 0 END)
        FROM pairs WHERE status = 'done'
        GROUP BY final_label, final_category
        ORDER BY COUNT(*) DESC
        """
    ).fetchall()
    for lbl, cat, n_pairs, n_msgs, mnb in labels:
        print(f"  {lbl:4s} | {cat:18s} | pairs={n_pairs:5d} | msgs={n_msgs:6d} | must_not_block={mnb}")

    borderline = conn.execute(
        "SELECT COUNT(*) FROM pairs WHERE status='done' AND final_score BETWEEN 35 AND 70"
    ).fetchone()[0]
    audited = conn.execute("SELECT COUNT(*) FROM pairs WHERE audit_label IS NOT NULL").fetchone()[0]
    print(f"Borderline (35..70): {borderline} | Audited: {audited}")


def cmd_prepare_audit_shards(args: argparse.Namespace) -> None:
    conn = open_db(Path(args.db))
    disagreed_ids: set[str] = set()
    if args.rule_report:
        with Path(args.rule_report).open("r", encoding="utf-8") as f:
            disagreed_ids = set(json.load(f).get("disagreement_pair_ids", []))

    rows = conn.execute(
        """
        SELECT pair_id, address, body, occurrence_count, pass1_score, pass1_label, pass1_category
        FROM pairs
        WHERE status = 'done' AND audit_label IS NULL
        ORDER BY occurrence_count DESC, pair_id
        """
    ).fetchall()

    dis_rows: list[tuple[str, str, str, int]] = []
    border_rows: list[tuple[str, str, str, int]] = []
    for pair_id, addr, body, count, score, p_label, p_cat in rows:
        in_borderline = args.min_score <= (score or 0) <= args.max_score
        cat_mismatch = (p_label == "ham" and p_cat in SPAM_CATEGORIES) or (
            p_label == "spam" and p_cat in HAM_CATEGORIES
        )
        if pair_id in disagreed_ids or cat_mismatch:
            dis_rows.append((pair_id, addr, body, count))
        elif in_borderline:
            border_rows.append((pair_id, addr, body, count))

    selected = dis_rows + border_rows
    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    for old in out_dir.glob("shard_*.jsonl"):
        old.unlink()

    shards = [selected[i : i + args.shard_size] for i in range(0, len(selected), args.shard_size)]
    max_bytes = 0
    for idx, chunk in enumerate(shards):
        p = out_dir / f"shard_{idx:03d}.jsonl"
        with p.open("w", encoding="utf-8") as f:
            for pair_id, addr, body, count in chunk:
                f.write(
                    json.dumps({"pair_id": pair_id, "sender": addr, "body": body, "count": count}, ensure_ascii=False)
                    + "\n"
                )
        max_bytes = max(max_bytes, p.stat().st_size)

    print(
        f"Prepared {len(shards)} shards in {out_dir}: "
        f"total={len(selected)} (disagreements={len(dis_rows)}, borderline_only={len(border_rows)}, max_shard_kb={max_bytes/1024:.1f})"
    )


def validate_audit_record(obj: dict[str, Any]) -> dict[str, Any]:
    pair_id = obj.get("pair_id")
    label = obj.get("label")
    score = obj.get("spam_score")
    category = obj.get("category")
    must_not_block = obj.get("must_not_block")
    reason = (obj.get("reason") or "").strip()
    if not isinstance(pair_id, str) or not pair_id:
        raise ValueError(f"Invalid pair_id {pair_id!r}")
    if label not in ("spam", "ham"):
        raise ValueError(f"Invalid label {label!r} for {pair_id}")
    if not isinstance(score, int) or not (0 <= score <= 100):
        raise ValueError(f"Invalid spam_score {score!r} for {pair_id}")
    if category not in CATEGORIES:
        raise ValueError(f"Invalid category {category!r} for {pair_id}")
    if not isinstance(must_not_block, bool):
        raise ValueError(f"Invalid must_not_block {must_not_block!r} for {pair_id}")
    if not reason:
        raise ValueError(f"Empty reason for {pair_id}")
    if label == "spam" and must_not_block:
        raise ValueError(f"Contradiction for {pair_id}: label=spam with must_not_block=true")
    if label == "spam" and category not in SPAM_CATEGORIES:
        raise ValueError(f"Category mismatch for {pair_id}: label=spam with category={category}")
    if label == "ham" and category not in HAM_CATEGORIES:
        raise ValueError(f"Category mismatch for {pair_id}: label=ham with category={category}")
    return {
        "pair_id": pair_id,
        "label": label,
        "spam_score": score,
        "category": category,
        "must_not_block": must_not_block,
        "reason": reason,
    }


def cmd_import_audit_shards(args: argparse.Namespace) -> None:
    conn = open_db(Path(args.db))
    shards_dir = Path(args.shards_dir)
    expected_ids: set[str] = set()
    for inp in sorted(shards_dir.glob("shard_[0-9][0-9][0-9].jsonl")):
        with inp.open("r", encoding="utf-8") as f:
            for line in f:
                if line.strip():
                    expected_ids.add(json.loads(line)["pair_id"])

    imported: dict[str, dict[str, Any]] = {}
    bad_lines = 0
    for outp in sorted(shards_dir.glob("shard_*_out.jsonl")):
        with outp.open("r", encoding="utf-8") as f:
            for lineno, line in enumerate(f, 1):
                if not line.strip():
                    continue
                try:
                    rec = validate_audit_record(json.loads(line))
                    if rec["pair_id"] in expected_ids:
                        imported[rec["pair_id"]] = rec
                except Exception as e:
                    bad_lines += 1
                    print(f"WARN {outp.name}:{lineno}: {e}", file=sys.stderr)

    now = dt.datetime.now(dt.timezone.utc).isoformat()
    flips = 0
    with conn:
        for pair_id, rec in imported.items():
            row = conn.execute("SELECT pass1_label FROM pairs WHERE pair_id = ?", (pair_id,)).fetchone()
            if not row:
                continue
            if row[0] != rec["label"]:
                flips += 1
            conn.execute(
                """
                UPDATE pairs SET
                    audit_label = ?,
                    audit_score = ?,
                    audit_category = ?,
                    audit_must_not_block = ?,
                    audit_reason = ?,
                    audit_model = ?,
                    final_label = ?,
                    final_score = ?,
                    final_category = ?,
                    final_must_not_block = ?,
                    final_reason = ?,
                    updated_at = ?
                WHERE pair_id = ?
                """,
                (
                    rec["label"],
                    rec["spam_score"],
                    rec["category"],
                    int(rec["must_not_block"]),
                    rec["reason"],
                    args.model_tag,
                    rec["label"],
                    rec["spam_score"],
                    rec["category"],
                    int(rec["must_not_block"]),
                    rec["reason"],
                    now,
                    pair_id,
                ),
            )

    missing = expected_ids - set(imported.keys())
    print(f"Imported {len(imported)}/{len(expected_ids)} audit pairs (label_flips={flips}, bad_lines={bad_lines}, missing={len(missing)})")
    if missing and args.write_missing:
        missing_path = shards_dir / "shard_missing.jsonl"
        with missing_path.open("w", encoding="utf-8") as mf:
            for inp in sorted(shards_dir.glob("shard_[0-9][0-9][0-9].jsonl")):
                with inp.open("r", encoding="utf-8") as f:
                    for line in f:
                        if line.strip() and json.loads(line)["pair_id"] in missing:
                            mf.write(line)
        print(f"Wrote {len(missing)} missing pairs to {missing_path}")


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description="SMS Spam LLM Labeling & Eval Pipeline")
    sub = p.add_subparsers(dest="cmd", required=True)

    p_exp = sub.add_parser("export-adb", help="Export content://sms from connected ADB device")
    p_exp.add_argument("--serial", help="ADB device serial (auto-detects single physical device if omitted)")
    p_exp.add_argument("--out", help=f"Output JSON path (default: {DEFAULT_CACHE_DIR}/Messages_<date>.json)")

    p_prep = sub.add_parser("prepare", help="Load exported JSON(s), exclude mobile contacts, seed SQLite")
    p_prep.add_argument("inputs", nargs="+", help="One or more Messages_*.json files")
    p_prep.add_argument("--db", default=str(DEFAULT_DB_PATH))
    p_prep.add_argument("--include-mobile", action="store_true", help="Do not exclude +989xx.../09xx... numbers")

    p_cls = sub.add_parser("classify", help="Run zero-skip LLM classification with bisection")
    p_cls.add_argument("--db", default=str(DEFAULT_DB_PATH))
    p_cls.add_argument("--base-url", default=DEFAULT_BASE_URL)
    p_cls.add_argument("--model", default=DEFAULT_MODEL)
    p_cls.add_argument("--api-key", help="API key (prefer --api-key-env / OPENAI_API_KEY)")
    p_cls.add_argument("--api-key-env", default="OPENAI_API_KEY")
    p_cls.add_argument("--batch-size", type=int, default=12)
    p_cls.add_argument("--workers", type=int, default=10)
    p_cls.add_argument("--max-retries", type=int, default=4)
    p_cls.add_argument("--limit", type=int, help="Optional cap on pairs to classify in this run")
    p_cls.add_argument("--retry-failed", action="store_true", help="Also retry previously failed pairs")

    p_aud = sub.add_parser("audit", help="Second-pass judge on borderline scores & RuleBasedFilter disagreements")
    p_aud.add_argument("--db", default=str(DEFAULT_DB_PATH))
    p_aud.add_argument("--base-url", default=DEFAULT_BASE_URL)
    p_aud.add_argument("--model", default=DEFAULT_AUDIT_MODEL)
    p_aud.add_argument("--api-key", help="API key (prefer --api-key-env / OPENAI_API_KEY)")
    p_aud.add_argument("--api-key-env", default="OPENAI_API_KEY")
    p_aud.add_argument("--rule-report", help="Optional rule_eval_report.json from PersonalSmsEvalTest")
    p_aud.add_argument("--min-score", type=int, default=35)
    p_aud.add_argument("--max-score", type=int, default=70)
    p_aud.add_argument("--batch-size", type=int, default=8)
    p_aud.add_argument("--workers", type=int, default=8)
    p_aud.add_argument("--max-retries", type=int, default=4)
    p_aud.add_argument("--limit", type=int)

    p_out = sub.add_parser("export-eval", help="Export verified personal_eval.jsonl")
    p_out.add_argument("--db", default=str(DEFAULT_DB_PATH))
    p_out.add_argument("--out", default=str(DEFAULT_EVAL_PATH))
    p_out.add_argument("--allow-incomplete", action="store_true")

    p_sum = sub.add_parser("summary", help="Print DB status & category counts")
    p_sum.add_argument("--db", default=str(DEFAULT_DB_PATH))

    p_ps = sub.add_parser("prepare-audit-shards", help="Write audit shards for subagent scoring")
    p_ps.add_argument("--db", default=str(DEFAULT_DB_PATH))
    p_ps.add_argument("--rule-report", default=str(DEFAULT_CACHE_DIR / "rule_eval_report.json"))
    p_ps.add_argument("--out-dir", default=str(DEFAULT_CACHE_DIR / "audit_shards"))
    p_ps.add_argument("--shard-size", type=int, default=150)
    p_ps.add_argument("--min-score", type=int, default=35)
    p_ps.add_argument("--max-score", type=int, default=70)

    p_is = sub.add_parser("import-audit-shards", help="Validate and merge subagent shard_*_out.jsonl into SQLite")
    p_is.add_argument("--db", default=str(DEFAULT_DB_PATH))
    p_is.add_argument("--shards-dir", default=str(DEFAULT_CACHE_DIR / "audit_shards"))
    p_is.add_argument("--model-tag", default="t3-subagents")
    p_is.add_argument("--write-missing", action="store_true")
    return p


def main() -> None:
    args = build_parser().parse_args()
    handlers = {
        "export-adb": cmd_export_adb,
        "prepare": cmd_prepare,
        "classify": cmd_classify,
        "audit": cmd_audit,
        "export-eval": cmd_export_eval,
        "summary": cmd_summary,
        "prepare-audit-shards": cmd_prepare_audit_shards,
        "import-audit-shards": cmd_import_audit_shards,
    }
    handlers[args.cmd](args)


if __name__ == "__main__":
    main()
