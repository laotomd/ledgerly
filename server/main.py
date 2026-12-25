"""Ledgerly · 后端 (FastAPI + SQLite)

运行：uvicorn main:app --host 127.0.0.1 --port 8000
数据目录：环境变量 EXPENSE_DATA（默认 ./data，Docker 中为 /data）
"""
import hashlib
import json
import hmac
import math
import os
import re
import secrets
import sqlite3
import time
import urllib.error
import urllib.request
import uuid
from contextlib import contextmanager
from pathlib import Path
from typing import Optional

from fastapi import FastAPI, File, Form, HTTPException, Request, Response, UploadFile
from fastapi.responses import FileResponse, JSONResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

BASE = Path(__file__).resolve().parent
DATA = Path(os.environ.get("EXPENSE_DATA", BASE / "data")).resolve()
FILES = DATA / "vouchers"
AVATARS = DATA / "avatars"
STATIC = Path(os.environ.get("EXPENSE_STATIC", BASE / "static")).resolve()
DB_PATH = DATA / "expense.db"
SESSION_DAYS = 14
CATS = ["餐饮", "交通", "住宿", "办公", "通讯", "娱乐", "医疗", "购物", "其他"]
MAX_IMAGE = 8 * 1024 * 1024
MAX_THUMB = 1 * 1024 * 1024
MAX_AVATAR = 512 * 1024

DATA.mkdir(parents=True, exist_ok=True)
FILES.mkdir(parents=True, exist_ok=True)
AVATARS.mkdir(parents=True, exist_ok=True)


# ---------------------------------------------------------------- 数据库
@contextmanager
def db():
    con = sqlite3.connect(DB_PATH, timeout=10)
    con.row_factory = sqlite3.Row
    con.execute("PRAGMA foreign_keys=ON")
    try:
        yield con
        con.commit()
    finally:
        con.close()


def init_db():
    with db() as con:
        con.execute("PRAGMA journal_mode=WAL")
        con.executescript(
            """
            CREATE TABLE IF NOT EXISTS users(
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              username TEXT UNIQUE NOT NULL,
              display_name TEXT NOT NULL,
              pw_hash TEXT NOT NULL,
              is_admin INTEGER NOT NULL DEFAULT 0,
              active INTEGER NOT NULL DEFAULT 1,
              created_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS sessions(
              token_hash TEXT PRIMARY KEY,
              user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
              expires_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS records(
              id TEXT PRIMARY KEY,
              user_id INTEGER NOT NULL REFERENCES users(id),
              date TEXT NOT NULL,
              cat TEXT NOT NULL,
              amount REAL NOT NULL,
              note TEXT NOT NULL DEFAULT '',
              has_image INTEGER NOT NULL DEFAULT 0,
              created_at INTEGER NOT NULL,
              updated_at INTEGER NOT NULL
            );
            CREATE INDEX IF NOT EXISTS idx_records_user_date ON records(user_id, date);
            CREATE INDEX IF NOT EXISTS idx_records_date ON records(date);
            """
        )
        cols = [r[1] for r in con.execute("PRAGMA table_info(users)")]
        if "has_avatar" not in cols:
            con.execute("ALTER TABLE users ADD COLUMN has_avatar INTEGER NOT NULL DEFAULT 0")
        if "email" not in cols:
            con.execute("ALTER TABLE users ADD COLUMN email TEXT")
        con.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email ON users(email) WHERE email IS NOT NULL")
        con.execute(
            """CREATE TABLE IF NOT EXISTS email_codes(
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              email TEXT NOT NULL,
              code_hash TEXT NOT NULL,
              expires_at INTEGER NOT NULL,
              created_at INTEGER NOT NULL,
              used INTEGER NOT NULL DEFAULT 0,
              attempts INTEGER NOT NULL DEFAULT 0
            )"""
        )
        con.execute("CREATE INDEX IF NOT EXISTS idx_email_codes_email ON email_codes(email, created_at)")


init_db()


# ---------------------------------------------------------------- 密码 / 会话
def hash_password(pw: str) -> str:
    salt = secrets.token_bytes(16)
    h = hashlib.scrypt(pw.encode(), salt=salt, n=2**14, r=8, p=1, dklen=32)
    return f"scrypt${salt.hex()}${h.hex()}"


def verify_password(pw: str, stored: str) -> bool:
    try:
        _, salt, h = stored.split("$")
        calc = hashlib.scrypt(pw.encode(), salt=bytes.fromhex(salt), n=2**14, r=8, p=1, dklen=32)
        return hmac.compare_digest(calc.hex(), h)
    except Exception:
        return False


def create_user(username: str, display_name: str, password: str, is_admin: bool = False) -> int:
    check_password_strength(password)
    with db() as con:
        cur = con.execute(
            "INSERT INTO users(username,display_name,pw_hash,is_admin,created_at) VALUES(?,?,?,?,?)",
            (username, display_name, hash_password(password), int(is_admin), int(time.time())),
        )
        return cur.lastrowid


def _bootstrap_admin():
    """首次启动：若设置了 ADMIN_USERNAME/ADMIN_PASSWORD 且该账号不存在，创建管理员。"""
    username = os.environ.get("ADMIN_USERNAME", "").strip()
    password = os.environ.get("ADMIN_PASSWORD", "")
    if not username or not password:
        return
    with db() as con:
        exists = con.execute("SELECT id FROM users WHERE username=?", (username,)).fetchone()
    if not exists:
        create_user(username, os.environ.get("ADMIN_NAME", "管理员").strip() or "管理员", password, is_admin=True)
        print(f"admin user created: {username}", flush=True)



def check_password_strength(pw: str):
    if len(pw) < 8:
        raise HTTPException(400, "密码至少 8 位")


_bootstrap_admin()


def _th(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()


def new_session(user_id: int) -> str:
    token = secrets.token_urlsafe(32)
    with db() as con:
        con.execute("DELETE FROM sessions WHERE expires_at < ?", (int(time.time()),))
        con.execute(
            "INSERT INTO sessions(token_hash,user_id,expires_at) VALUES(?,?,?)",
            (_th(token), user_id, int(time.time()) + SESSION_DAYS * 86400),
        )
    return token


def current_user(request: Request, need_admin: bool = False):
    token = request.cookies.get("sid")
    if not token:
        auth = request.headers.get("authorization", "")
        if auth.lower().startswith("bearer "):
            token = auth[7:].strip()
    if not token:
        raise HTTPException(401, "未登录")
    with db() as con:
        row = con.execute(
            """SELECT u.* FROM sessions s JOIN users u ON u.id=s.user_id
               WHERE s.token_hash=? AND s.expires_at>? AND u.active=1""",
            (_th(token), int(time.time())),
        ).fetchone()
    if not row:
        raise HTTPException(401, "登录已过期")
    if need_admin and not row["is_admin"]:
        raise HTTPException(403, "需要管理员权限")
    return row


# 登录限速：同一 IP+账号 10 分钟内最多失败 5 次
_fails: dict = {}


def _rate_key(request: Request, username: str):
    ip = request.headers.get("x-real-ip") or (request.client.host if request.client else "?")
    return f"{ip}|{username.lower()}"


# ---------------------------------------------------------------- 应用
app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)


@app.middleware("http")
async def security(request: Request, call_next):
    # CSRF：写操作必须带自定义头（跨站表单/图片无法带），再配合 SameSite=Lax cookie
    if request.method not in ("GET", "HEAD", "OPTIONS") and request.url.path.startswith("/api/"):
        if request.headers.get("x-csrf") != "1":
            return JSONResponse({"detail": "非法请求"}, status_code=403)
    resp = await call_next(request)
    resp.headers.setdefault("X-Content-Type-Options", "nosniff")
    resp.headers.setdefault("X-Frame-Options", "DENY")
    resp.headers.setdefault("Referrer-Policy", "same-origin")
    if request.url.path.startswith("/api/"):
        resp.headers.setdefault("Cache-Control", "no-store")
    return resp


def is_https(request: Request) -> bool:
    return request.headers.get("x-forwarded-proto") == "https" or request.url.scheme == "https"


class LoginIn(BaseModel):
    username: str = Field(max_length=128)
    password: str = Field(max_length=200)


@app.post("/api/login")
def login(body: LoginIn, request: Request, response: Response):
    key = _rate_key(request, body.username)
    fails = [t for t in _fails.get(key, []) if t > time.time() - 600]
    if len(fails) >= 5:
        raise HTTPException(429, "尝试次数过多，请 10 分钟后再试")
    with db() as con:
        ident = body.username.strip()
        u = con.execute(
            "SELECT * FROM users WHERE username=? OR (email IS NOT NULL AND lower(email)=lower(?))",
            (ident, ident),
        ).fetchone()
    ok = bool(u) and u["active"] and verify_password(body.password, u["pw_hash"])
    if not ok:
        fails.append(time.time())
        _fails[key] = fails
        raise HTTPException(401, "账号或密码错误")
    _fails.pop(key, None)
    token = new_session(u["id"])
    response.set_cookie(
        "sid", token, max_age=SESSION_DAYS * 86400, httponly=True, samesite="lax",
        secure=is_https(request), path="/",
    )
    return {**user_out(u), "token": token}


@app.post("/api/logout")
def logout(request: Request, response: Response):
    token = request.cookies.get("sid")
    if token:
        with db() as con:
            con.execute("DELETE FROM sessions WHERE token_hash=?", (_th(token),))
    response.delete_cookie("sid", path="/")
    return {"ok": True}


def user_out(u):
    has = bool(u["has_avatar"]) if "has_avatar" in u.keys() else False
    email = u["email"] if "email" in u.keys() else None
    return {"id": u["id"], "username": u["username"], "display_name": u["display_name"],
            "email": email, "role": "admin" if u["is_admin"] else "employee",
            "is_admin": bool(u["is_admin"]), "has_avatar": has,
            "avatar_url": f"/api/avatar/{u['id']}" if has else None}


# ---------------------------------------------------------------- 邮箱注册 / 找回密码
EMAIL_RE = re.compile(r"^[^@\s]+@[^@\s]+\.[^@\s]+$")


def _norm_email(raw: str) -> str:
    email = (raw or "").strip().lower()
    if len(email) > 128 or not EMAIL_RE.match(email):
        raise HTTPException(400, "邮箱格式不正确")
    return email


def _code_hash(email: str, code: str) -> str:
    return hashlib.sha256(f"{email}:{code}".encode()).hexdigest()



def _send_code_email_smtp(email: str, code: str) -> bool:
    """SMTP_HOST 已配置时走 SMTP 发验证码，返回是否已处理。"""
    host = os.environ.get("SMTP_HOST", "").strip()
    if not host:
        return False
    import smtplib
    from email.message import EmailMessage
    port = int(os.environ.get("SMTP_PORT", "465"))
    user = os.environ.get("SMTP_USER", "").strip()
    password = os.environ.get("SMTP_PASSWORD", "")
    sender = os.environ.get("SMTP_FROM", "").strip() or user
    if "<" not in sender:
        sender = f"Ledgerly <{sender}>"
    msg = EmailMessage()
    msg["From"] = sender
    msg["To"] = email
    msg["Subject"] = "Ledgerly 验证码"
    msg.set_content(f"Ledgerly 验证码：{code}，10 分钟内有效，请勿泄露给他人。如非本人操作，请忽略此邮件。")
    try:
        if port == 465:
            with smtplib.SMTP_SSL(host, port, timeout=20) as smtp:
                if user:
                    smtp.login(user, password)
                smtp.send_message(msg)
        else:
            with smtplib.SMTP(host, port, timeout=20) as smtp:
                smtp.starttls()
                if user:
                    smtp.login(user, password)
                smtp.send_message(msg)
    except Exception:
        raise HTTPException(502, "验证码发送失败，请稍后再试")
    return True


def _send_code_email(email: str, code: str):
    if _send_code_email_smtp(email, code):
        return
    api_key = os.environ.get("RESEND_API_KEY", "").strip()
    if not api_key:
        raise HTTPException(503, "邮件服务未配置，请联系管理员")
    sender = os.environ.get("RESEND_FROM", "onboarding@resend.dev").strip() or "onboarding@resend.dev"
    if "<" not in sender:
        sender = f"Ledgerly <{sender}>"
    html = f"""<!DOCTYPE html><html lang="zh-CN"><body style="margin:0;background:#f4f1ea;font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif;color:#262624">
<div style="max-width:440px;margin:0 auto;padding:40px 24px">
<div style="background:#fff;border-radius:24px;padding:36px 32px;text-align:center;box-shadow:0 10px 40px rgba(40,30,10,.08)">
<div style="width:56px;height:56px;margin:0 auto 16px;border-radius:50%;background:#f7e8e0;color:#d97757;font-size:24px;font-weight:700;line-height:56px">L</div>
<h1 style="font-size:20px;margin:0 0 8px">Ledgerly 验证码</h1>
<p style="color:#7b7a73;font-size:14px;margin:0 0 24px">你正在使用邮箱验证，验证码 10 分钟内有效，请勿泄露给他人。</p>
<div style="font-size:36px;font-weight:700;letter-spacing:8px;color:#d97757;background:#fbf3ee;border-radius:16px;padding:16px 0">{code}</div>
<p style="color:#a8a49a;font-size:12px;margin:24px 0 0">如非本人操作，请忽略此邮件。</p>
</div></div></body></html>"""
    payload = json.dumps({
        "from": sender,
        "to": [email],
        "subject": "Ledgerly 验证码",
        "html": html,
        "text": f"Ledgerly 验证码：{code}，10 分钟内有效，请勿泄露给他人。如非本人操作，请忽略此邮件。",
    }).encode()
    req = urllib.request.Request(
        "https://api.resend.com/emails", data=payload, method="POST",
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json",
                 "User-Agent": "Ledgerly/1.0"},
    )
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            resp.read()
    except urllib.error.HTTPError as e:
        try:
            msg = json.loads(e.read().decode()).get("message", "")
        except Exception:
            msg = ""
        print(f"resend send failed status={e.code} msg={re.sub(r'[^@\s]+@[^@\s]+', '<email>', msg)[:200]}", flush=True)
        if "Invalid `to`" in msg:
            raise HTTPException(400, "该邮箱地址无效，无法发送验证码")
        if "only send testing" in msg or "verify a domain" in msg:
            raise HTTPException(502, "验证码发送失败：发件域名尚未验证，目前只能发送到管理员邮箱，请联系管理员")
        raise HTTPException(502, "验证码发送失败，请稍后再试")
    except Exception:
        raise HTTPException(502, "验证码发送失败，请稍后再试")


class SendCodeIn(BaseModel):
    email: str = Field(default="", max_length=128)


@app.post("/api/auth/send-code")
def send_code(body: SendCodeIn):
    email = _norm_email(body.email)
    now = int(time.time())
    with db() as con:
        rows = con.execute(
            "SELECT created_at FROM email_codes WHERE email=? AND created_at>? ORDER BY created_at DESC",
            (email, now - 3600),
        ).fetchall()
        if rows and now - rows[0]["created_at"] < 60:
            raise HTTPException(429, "发送太频繁，请 60 秒后再试")
        if len(rows) >= 5:
            raise HTTPException(429, "发送次数过多，请 1 小时后再试")
        code = f"{secrets.randbelow(1000000):06d}"
        # 先落库计数（防刷），发送失败则作废该码
        cur = con.execute(
            "INSERT INTO email_codes(email,code_hash,expires_at,created_at) VALUES(?,?,?,?)",
            (email, _code_hash(email, code), now + 600, now),
        )
        code_id = cur.lastrowid
    try:
        _send_code_email(email, code)
    except HTTPException:
        with db() as con:
            con.execute("UPDATE email_codes SET used=1 WHERE id=?", (code_id,))
        raise
    with db() as con:
        con.execute("UPDATE email_codes SET used=1 WHERE email=? AND id<>? AND used=0", (email, code_id))
    return {"ok": True}


def _verify_code(email: str, code: str):
    code = (code or "").strip()
    if not re.fullmatch(r"\d{6}", code):
        raise HTTPException(400, "验证码错误或已过期")
    now = int(time.time())
    with db() as con:
        row = con.execute(
            "SELECT * FROM email_codes WHERE email=? AND used=0 AND expires_at>? ORDER BY id DESC LIMIT 1",
            (email, now),
        ).fetchone()
        if not row:
            raise HTTPException(400, "验证码错误或已过期，请重新获取")
        if not hmac.compare_digest(row["code_hash"], _code_hash(email, code)):
            attempts = row["attempts"] + 1
            con.execute("UPDATE email_codes SET attempts=?, used=? WHERE id=?",
                        (attempts, 1 if attempts >= 5 else 0, row["id"]))
            con.commit()
            raise HTTPException(400, "验证码错误或已过期")
        con.execute("UPDATE email_codes SET used=1 WHERE id=?", (row["id"],))


class RegisterIn(BaseModel):
    email: str = Field(default="", max_length=128)
    code: str = Field(default="", max_length=16)
    password: str = Field(default="", max_length=200)
    display_name: str = Field(default="", max_length=64)


@app.post("/api/auth/register")
def register(body: RegisterIn, request: Request, response: Response):
    email = _norm_email(body.email)
    display_name = (body.display_name or "").strip()
    if not display_name:
        raise HTTPException(400, "请填写姓名")
    if len(display_name) > 32:
        raise HTTPException(400, "姓名太长")
    check_password_strength(body.password)
    with db() as con:
        if con.execute("SELECT 1 FROM users WHERE email IS NOT NULL AND lower(email)=?", (email,)).fetchone():
            raise HTTPException(409, "该邮箱已注册，请直接登录")
    _verify_code(email, body.code)
    base = re.sub(r"[^A-Za-z0-9_.-]", "_", email.split("@")[0]).strip("._-")[:24] or "user"
    if len(base) < 2:
        base = base + "user"
    with db() as con:
        username, n = base, 1
        while con.execute("SELECT 1 FROM users WHERE username=?", (username,)).fetchone():
            n += 1
            username = f"{base}{n}"
        try:
            cur = con.execute(
                "INSERT INTO users(username,display_name,pw_hash,is_admin,created_at,email) VALUES(?,?,?,?,?,?)",
                (username, display_name, hash_password(body.password), 0, int(time.time()), email),
            )
        except sqlite3.IntegrityError:
            raise HTTPException(409, "该邮箱已注册，请直接登录")
        uid = cur.lastrowid
        u = con.execute("SELECT * FROM users WHERE id=?", (uid,)).fetchone()
    token = new_session(uid)
    response.set_cookie(
        "sid", token, max_age=SESSION_DAYS * 86400, httponly=True, samesite="lax",
        secure=is_https(request), path="/",
    )
    return {**user_out(u), "token": token}


class ResetPwIn(BaseModel):
    email: str = Field(default="", max_length=128)
    code: str = Field(default="", max_length=16)
    new_password: str = Field(default="", max_length=200)


@app.post("/api/auth/reset-password")
def reset_password(body: ResetPwIn):
    email = _norm_email(body.email)
    check_password_strength(body.new_password)
    _verify_code(email, body.code)
    with db() as con:
        u = con.execute("SELECT * FROM users WHERE email IS NOT NULL AND lower(email)=?", (email,)).fetchone()
        if not u:
            raise HTTPException(404, "该邮箱未注册")
        con.execute("UPDATE users SET pw_hash=? WHERE id=?", (hash_password(body.new_password), u["id"]))
        con.execute("DELETE FROM sessions WHERE user_id=?", (u["id"],))
    return {"ok": True}


@app.get("/api/me")
def me(request: Request):
    return user_out(current_user(request))


class ProfileIn(BaseModel):
    display_name: str = Field(max_length=64)


@app.post("/api/profile")
def update_profile(body: ProfileIn, request: Request):
    u = current_user(request)
    name = (body.display_name or "").strip()
    if not name or len(name) > 30:
        raise HTTPException(400, "用户名需为 1-30 个字符")
    with db() as con:
        con.execute("UPDATE users SET display_name=? WHERE id=?", (name, u["id"]))
        row = con.execute("SELECT * FROM users WHERE id=?", (u["id"],)).fetchone()
    return user_out(row)


# ---------------------------------------------------------------- 头像
@app.post("/api/avatar")
async def upload_avatar(request: Request, avatar: UploadFile = File(...)):
    u = current_user(request)
    data = await avatar.read(MAX_AVATAR + 1)
    _check_image(data, MAX_AVATAR, "头像图片")
    (AVATARS / f"{u['id']}.jpg").write_bytes(data)
    with db() as con:
        con.execute("UPDATE users SET has_avatar=1 WHERE id=?", (u["id"],))
        row = con.execute("SELECT * FROM users WHERE id=?", (u["id"],)).fetchone()
    return user_out(row)


@app.get("/api/avatar/{uid}")
def get_avatar(uid: int, request: Request):
    current_user(request)
    with db() as con:
        row = con.execute("SELECT has_avatar FROM users WHERE id=?", (uid,)).fetchone()
    p = AVATARS / f"{uid}.jpg"
    if not row or not row["has_avatar"] or not p.exists():
        raise HTTPException(404, "无头像")
    return FileResponse(p, media_type="image/jpeg", headers={"Cache-Control": "private, no-cache"})


@app.delete("/api/avatar")
def delete_avatar(request: Request):
    u = current_user(request)
    (AVATARS / f"{u['id']}.jpg").unlink(missing_ok=True)
    with db() as con:
        con.execute("UPDATE users SET has_avatar=0 WHERE id=?", (u["id"],))
        row = con.execute("SELECT * FROM users WHERE id=?", (u["id"],)).fetchone()
    return user_out(row)


class PwIn(BaseModel):
    old: str = Field(max_length=200)
    new: str = Field(max_length=200)


@app.post("/api/password")
def change_password(body: PwIn, request: Request):
    u = current_user(request)
    if not verify_password(body.old, u["pw_hash"]):
        raise HTTPException(400, "原密码错误")
    check_password_strength(body.new)
    with db() as con:
        con.execute("UPDATE users SET pw_hash=? WHERE id=?", (hash_password(body.new), u["id"]))
        # 其它设备上的会话全部失效，保留当前会话
        con.execute("DELETE FROM sessions WHERE user_id=? AND token_hash<>?", (u["id"], _th(request.cookies.get("sid", ""))))
    return {"ok": True}


# ---------------------------------------------------------------- 报销记录
DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")


def clean_fields(date: str, cat: str, amount: float, note: str):
    if not DATE_RE.match(date):
        raise HTTPException(400, "日期格式应为 YYYY-MM-DD")
    if cat not in CATS:
        raise HTTPException(400, "未知类别")
    if not math.isfinite(amount) or amount < 0 or amount > 10_000_000:
        raise HTTPException(400, "金额不合法")
    return date, cat, round(amount, 2), note.strip()[:200]


def rec_out(r):
    return {
        "id": r["id"], "user_id": r["user_id"], "user_name": r["display_name"] if "display_name" in r.keys() else None,
        "date": r["date"], "cat": r["cat"], "amount": r["amount"], "note": r["note"], "has_image": bool(r["has_image"]), "img_count": r["img_count"] if "img_count" in r.keys() else (1 if r["has_image"] else 0),
    }


@app.get("/api/records")
def list_records(request: Request, scope: str = "me"):
    u = current_user(request)
    sql = "SELECT r.*, u.display_name FROM records r JOIN users u ON u.id=r.user_id"
    args: list = []
    if scope == "me":
        sql += " WHERE r.user_id=?"
        args.append(u["id"])
    else:
        if not u["is_admin"]:
            raise HTTPException(403, "需要管理员权限")
        if scope != "all":
            if not scope.isdigit():
                raise HTTPException(400, "scope 参数不合法")
            sql += " WHERE r.user_id=?"
            args.append(int(scope))
    sql += " ORDER BY r.date, r.created_at"
    with db() as con:
        return [rec_out(r) for r in con.execute(sql, args).fetchall()]


def _check_image(data: bytes, limit: int, what: str):
    if len(data) > limit:
        raise HTTPException(413, f"{what}过大")
    if not data.startswith(b"\xff\xd8\xff"):
        raise HTTPException(400, f"{what}必须是 JPEG")


@app.post("/api/records")
async def add_record(
    request: Request,
    date: str = Form(...), cat: str = Form(...), amount: float = Form(...), note: str = Form(""),
    image: Optional[UploadFile] = File(None), thumb: Optional[UploadFile] = File(None),
    image2: Optional[UploadFile] = File(None), thumb2: Optional[UploadFile] = File(None),
    image3: Optional[UploadFile] = File(None), thumb3: Optional[UploadFile] = File(None),
    image4: Optional[UploadFile] = File(None), thumb4: Optional[UploadFile] = File(None),
):
    u = current_user(request)
    date, cat, amount, note = clean_fields(date, cat, amount, note)
    rid = uuid.uuid4().hex
    has = 0
    for i, (im_f, th_f) in enumerate([(image, thumb), (image2, thumb2), (image3, thumb3), (image4, thumb4)]):
        if im_f is None:
            continue
        img = await im_f.read(MAX_IMAGE + 1)
        _check_image(img, MAX_IMAGE, "凭证图片")
        th = await th_f.read(MAX_THUMB + 1) if th_f is not None else img
        _check_image(th, MAX_THUMB if th_f is not None else MAX_IMAGE, "缩略图")
        suf = "" if i == 0 else f"-{i+1}"
        (FILES / f"{rid}{suf}.jpg").write_bytes(img)
        (FILES / f"{rid}{suf}.thumb.jpg").write_bytes(th)
        has += 1
    now = int(time.time())
    with db() as con:
        con.execute(
            "INSERT INTO records(id,user_id,date,cat,amount,note,has_image,img_count,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?)",
            (rid, u["id"], date, cat, amount, note, 1 if has else 0, has, now, now),
        )
        r = con.execute("SELECT r.*, u.display_name FROM records r JOIN users u ON u.id=r.user_id WHERE r.id=?", (rid,)).fetchone()
    return rec_out(r)


class RecIn(BaseModel):
    date: str
    cat: str
    amount: float
    note: str = ""


def _own_record(con, rid: str, u):
    r = con.execute("SELECT * FROM records WHERE id=?", (rid,)).fetchone()
    if not r:
        raise HTTPException(404, "记录不存在")
    return r


@app.put("/api/records/{rid}")
def update_record(rid: str, body: RecIn, request: Request):
    u = current_user(request)
    date, cat, amount, note = clean_fields(body.date, body.cat, body.amount, body.note)
    with db() as con:
        r = _own_record(con, rid, u)
        if r["user_id"] != u["id"]:
            raise HTTPException(403, "只能修改自己的记录")
        con.execute("UPDATE records SET date=?,cat=?,amount=?,note=?,updated_at=? WHERE id=?",
                    (date, cat, amount, note, int(time.time()), rid))
    return {"ok": True}


@app.delete("/api/records/{rid}")
def delete_record(rid: str, request: Request):
    u = current_user(request)
    with db() as con:
        r = _own_record(con, rid, u)
        if r["user_id"] != u["id"]:
            raise HTTPException(403, "只能删除自己的记录")
        con.execute("DELETE FROM records WHERE id=?", (rid,))
    for i in range(1, 5):
        suf = "" if i == 1 else f"-{i}"
        for suffix in (".jpg", ".thumb.jpg"):
            (FILES / f"{rid}{suf}{suffix}").unlink(missing_ok=True)
    return {"ok": True}


def _send_image(rid: str, request: Request, suffix: str, n: int = 1):
    u = current_user(request)
    if not re.fullmatch(r"[0-9a-f]{32}", rid):
        raise HTTPException(404)
    with db() as con:
        r = _own_record(con, rid, u)
    if r["user_id"] != u["id"] and not u["is_admin"]:
        raise HTTPException(403, "无权查看")
    suf = "" if n <= 1 else f"-{n}"
    p = FILES / f"{rid}{suf}{suffix}"
    if not r["has_image"] or not p.exists():
        raise HTTPException(404, "无图片")
    return FileResponse(p, media_type="image/jpeg", headers={"Cache-Control": "private, max-age=86400"})


@app.get("/api/records/{rid}/image")
def get_image(rid: str, request: Request, n: int = 1):
    return _send_image(rid, request, ".jpg", n)


@app.get("/api/records/{rid}/thumb")
def get_thumb(rid: str, request: Request, n: int = 1):
    return _send_image(rid, request, ".thumb.jpg", n)


# ---------------------------------------------------------------- 管理员：员工管理
@app.get("/api/users")
def list_users(request: Request):
    current_user(request, need_admin=True)
    with db() as con:
        rows = con.execute(
            """SELECT u.*, (SELECT COUNT(*) FROM records r WHERE r.user_id=u.id) AS n
               FROM users u ORDER BY u.active DESC, u.id"""
        ).fetchall()
    return [{**user_out(r), "active": bool(r["active"]), "count": r["n"]} for r in rows]


class NewUser(BaseModel):
    username: str = Field(min_length=2, max_length=32, pattern=r"^[A-Za-z0-9_.@-]+$")
    display_name: str = Field(min_length=1, max_length=32)
    password: str = Field(max_length=200)
    is_admin: bool = False


@app.post("/api/users")
def add_user(body: NewUser, request: Request):
    current_user(request, need_admin=True)
    try:
        uid = create_user(body.username, body.display_name.strip(), body.password, body.is_admin)
    except sqlite3.IntegrityError:
        raise HTTPException(409, "账号已存在")
    return {"id": uid}


class PatchUser(BaseModel):
    display_name: Optional[str] = Field(None, min_length=1, max_length=32)
    password: Optional[str] = Field(None, max_length=200)
    active: Optional[bool] = None
    is_admin: Optional[bool] = None


@app.patch("/api/users/{uid}")
def patch_user(uid: int, body: PatchUser, request: Request):
    admin = current_user(request, need_admin=True)
    if uid == admin["id"] and (body.active is False or body.is_admin is False):
        raise HTTPException(400, "不能停用或降级自己")
    with db() as con:
        if not con.execute("SELECT 1 FROM users WHERE id=?", (uid,)).fetchone():
            raise HTTPException(404, "用户不存在")
        if body.display_name is not None:
            con.execute("UPDATE users SET display_name=? WHERE id=?", (body.display_name.strip(), uid))
        if body.password:
            check_password_strength(body.password)
            con.execute("UPDATE users SET pw_hash=? WHERE id=?", (hash_password(body.password), uid))
            con.execute("DELETE FROM sessions WHERE user_id=?", (uid,))
        if body.active is not None:
            con.execute("UPDATE users SET active=? WHERE id=?", (int(body.active), uid))
            if not body.active:
                con.execute("DELETE FROM sessions WHERE user_id=?", (uid,))
        if body.is_admin is not None:
            con.execute("UPDATE users SET is_admin=? WHERE id=?", (int(body.is_admin), uid))
    return {"ok": True}


@app.get("/api/health")
def health():
    return {"ok": True}


# ---------------------------------------------------------------- 应用更新
APP_VERSION_FILE = Path(os.environ.get("EXPENSE_APP_VERSION", DATA / "app-version.json"))
APP_APK_FILE = Path(os.environ.get("EXPENSE_APP_APK", DATA / "Ledgerly.apk"))


@app.get("/api/app-version")
def app_version():
    try:
        return JSONResponse(json.loads(APP_VERSION_FILE.read_text(encoding="utf-8")))
    except Exception:
        raise HTTPException(404, "暂无版本信息")


@app.api_route("/app/Ledgerly.apk", methods=["GET", "HEAD"])
def app_apk():
    if not APP_APK_FILE.exists():
        raise HTTPException(404, "安装包不存在")
    return FileResponse(APP_APK_FILE, media_type="application/vnd.android.package-archive",
                        filename="Ledgerly.apk")


# ---------------------------------------------------------------- 静态页面
if STATIC.exists():
    app.mount("/", StaticFiles(directory=STATIC, html=True), name="static")
