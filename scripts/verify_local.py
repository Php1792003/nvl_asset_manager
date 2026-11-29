# scripts/verify_local.py
# End-to-end live verification for School Asset Manager (Native or Docker) + log audit.
import http.cookiejar
import os
import re
import sys
import urllib.parse
import urllib.request

APP_PORT = os.environ.get("APP_PORT", "8080")
APP_BASE = os.environ.get("VERIFY_BASE_URL", f"http://localhost:{APP_PORT}").rstrip("/")
AI_PORT = os.environ.get("AI_PORT", "8000")
AI_BASE = f"http://localhost:{AI_PORT}"
ROOT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


class LocalhostCookieJar(http.cookiejar.CookieJar):
    """Allow Secure session cookies over http://localhost (matching modern browsers)."""

    def set_cookie(self, cookie):
        if APP_BASE.startswith("http://localhost") or APP_BASE.startswith("http://127.0.0.1"):
            cookie.secure = False
        super().set_cookie(cookie)


def fetch(opener, url):
    with opener.open(url, timeout=15) as r:
        return r.status, r.geturl(), r.headers.get("Content-Type", ""), r.read()


def login(username, password):
    cj = LocalhostCookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
    status, _, _, raw = fetch(opener, f"{APP_BASE}/login")
    assert status == 200, f"GET /login returned {status}"
    html = raw.decode("utf-8", errors="ignore")
    m = re.search(r'name="_csrf"\s+value="([^"]+)"', html)
    assert m, "Missing CSRF token on /login"
    payload = urllib.parse.urlencode({
        "username": username,
        "password": password,
        "_csrf": m.group(1),
    }).encode("utf-8")
    req = urllib.request.Request(f"{APP_BASE}/login", data=payload, method="POST")
    with opener.open(req, timeout=15) as r:
        final_url = r.geturl()
        body = r.read().decode("utf-8", errors="ignore")
    assert "/dashboard" in final_url, f"Login failed for {username}: redirected to {final_url}"
    return opener, body


def check_logs():
    log_dir = os.path.join(ROOT_DIR, "logs")
    if not os.path.isdir(log_dir):
        print("[WARN] logs/ directory not found.")
        return
    error_pattern = re.compile(r"\b(ERROR|Exception|Traceback|CRITICAL)\b")
    print("\n--- LOG AUDIT ---")
    for fname in ["school-asset-manager.log", "backend.err.log", "ai-service.out.log", "ai-service.err.log"]:
        fpath = os.path.join(log_dir, fname)
        if not os.path.isfile(fpath):
            continue
        with open(fpath, "r", encoding="utf-8", errors="replace") as f:
            lines = f.readlines()
        tail = lines[-200:]
        hits = [line.strip() for line in tail if error_pattern.search(line)]
        print(f"  {fname}: {len(lines)} lines total | {len(hits)} error/exception lines in last 200 lines")
        for h in hits[-5:]:
            print(f"    ! {h[:180]}")


def main():
    anon = urllib.request.build_opener()

    # 1. Health endpoints
    st, _, _, body = fetch(anon, f"{APP_BASE}/actuator/health")
    health_txt = body.decode("utf-8", errors="ignore")
    assert st == 200 and '"UP"' in health_txt, f"Backend health failed: {st} {health_txt}"
    print(f"[OK] Backend health: {APP_BASE}/actuator/health -> {health_txt}")

    st, _, _, body = fetch(anon, f"{AI_BASE}/health")
    ai_txt = body.decode("utf-8", errors="ignore")
    assert st == 200 and '"ok"' in ai_txt, f"AI health failed: {st} {ai_txt}"
    print(f"[OK] AI health:      {AI_BASE}/health -> {ai_txt}")

    # 2. Public assets, login page (no demo accounts box) & register/verify pages
    for path in ["/login", "/register", "/register/verify", "/css/app.css", "/js/app.js", "/images/logo-icon-256.png", "/images/logo-mark.svg"]:
        st, final_url, ct, raw = fetch(anon, f"{APP_BASE}{path}")
        assert st == 200 and len(raw) > 200, f"Public asset {path} failed: {st}"
        if path == "/login":
            login_html = raw.decode("utf-8", errors="ignore")
            assert "demoAccounts" not in login_html, "Demo accounts box should be removed from /login"
            assert "/register" in login_html, "Register link missing from /login"
        if path == "/register":
            reg_html = raw.decode("utf-8", errors="ignore")
            assert 'id="username"' in reg_html and "Phân hiệu 2" in reg_html and "Khoa học tự nhiên" in reg_html, "Register catalogs/username missing"
            assert 'id="registerSubmitBtn"' in reg_html and "disabled" in reg_html, "Submit button must start disabled"
        print(f"[OK] 200 {path} ({len(raw)} bytes, {ct})")

    # 3. Admin routes
    admin, _ = login("admin", "Demo@123")
    print("[OK] Authenticated as admin (Ban giam hieu)")
    admin_routes = [
        "/dashboard",
        "/api/dashboard/charts",
        "/assets",
        "/assets/1",
        "/assets/1/qr.png",
        "/assets/1/health-history",
        "/assets/new",
        "/assets/import",
        "/scan",
        "/loans",
        "/loans/issue",
        "/loans/overdue",
        "/extensions",
        "/damage-reports",
        "/damage-reports/new",
        "/maintenance",
        "/maintenance/new",
        "/inventory",
        "/recommendations",
        "/reports",
        "/reports/summary.pdf",
        "/reports/assets.xlsx",
        "/notifications",
        "/profile",
        "/admin/users",
        "/admin/audit-logs",
    ]
    for path in admin_routes:
        st, final_url, ct, raw = fetch(admin, f"{APP_BASE}{path}")
        assert st == 200 and "/login" not in final_url, f"Admin {path} failed: {st} -> {final_url}"
        if path.endswith(".pdf"):
            assert raw.startswith(b"%PDF-"), f"{path} is not valid PDF"
        print(f"  [OK] 200 {path} ({len(raw)} bytes)")

    # Verify return-report.pdf on first returned loan
    _, _, _, ret_raw = fetch(admin, f"{APP_BASE}/loans?status=RETURNED")
    m_pdf = re.search(r'href="(/loans/\d+/return-report\.pdf)"', ret_raw.decode("utf-8", errors="ignore"))
    if m_pdf:
        st, _, _, pdf_raw = fetch(admin, f"{APP_BASE}{m_pdf.group(1)}")
        assert st == 200 and pdf_raw.startswith(b"%PDF-")
        print(f"  [OK] 200 {m_pdf.group(1)} ({len(pdf_raw)} bytes, PDF verified)")

    # 4. Teacher routes
    teacher, _ = login("teacher", "Demo@123")
    print("[OK] Authenticated as teacher (Giao vien)")
    for path in ["/dashboard", "/my-loans", "/scan", "/assets/1", "/damage-reports", "/notifications", "/profile"]:
        st, final_url, ct, raw = fetch(teacher, f"{APP_BASE}{path}")
        assert st == 200 and "/login" not in final_url, f"Teacher {path} failed: {st} -> {final_url}"
        print(f"  [OK] 200 {path} ({len(raw)} bytes)")

    check_logs()
    print("\n=== ALL NATIVE CHECKS PASSED (35+ REQUESTS VERIFIED) ===")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"\n[FAIL] {exc}", file=sys.stderr)
        sys.exit(1)
