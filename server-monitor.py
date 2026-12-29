#!/usr/bin/env python3
"""Single-file server monitor: usage, health, quota, cost as a REST API."""
import json
import os
import socket
import subprocess
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse

# ─── Config (edit here) ─────────────────────────────────────────────────────
HOST = "0.0.0.0"
PORT = 9100
API_KEY = os.getenv("API_KEY", "")        # "" = no auth

# Cost model
CURRENCY = "USD"
HOURLY_RATE_USD = 0.05                    # compute rate per hour
STORAGE_PER_GB_MONTH_USD = 0.10           # storage rate per GB-month

# Health thresholds
SERVICES = ["nginx", "ssh", "docker"]     # systemd units to check
LOAD_WARN_PER_CPU = 1.0
MEM_WARN_PCT = 85
DISK_WARN_PCT = 85

# Quota thresholds
DISK_QUOTA_WARN_PCT = 80
INODE_QUOTA_WARN_PCT = 80

# ─── Collectors ──────────────────────────────────────────────────────────────
def _read(path):
    try:
        with open(path) as f:
            return f.read()
    except OSError:
        return ""

def cpu_stats():
    parts = _read("/proc/stat").splitlines()[0].split()
    vals = [int(x) for x in parts[1:9]]
    total = sum(vals) or 1
    idle = vals[3] + vals[4]
    pct = round(100 * (total - idle) / total, 2)
    load = os.getloadavg() if hasattr(os, "getloadavg") else (0, 0, 0)
    return {
        "percent": pct,
        "count": os.cpu_count() or 1,
        "load_avg_1": round(load[0], 2),
        "load_avg_5": round(load[1], 2),
        "load_avg_15": round(load[2], 2),
    }

def _meminfo():
    info = {}
    for line in _read("/proc/meminfo").splitlines():
        if ":" in line:
            k, v = line.split(":", 1)
            info[k.strip()] = int(v.strip().split()[0]) * 1024
    return info

def mem_stats():
    info = _meminfo()
    total = info.get("MemTotal", 0)
    avail = info.get("MemAvailable", info.get("MemFree", 0))
    used = total - avail
    swap_total = info.get("SwapTotal", 0)
    swap_free = info.get("SwapFree", 0)
    swap_used = swap_total - swap_free
    return (
        {"total": total, "available": avail, "used": used,
         "percent": round(100 * used / total, 2) if total else 0.0},
        {"total": swap_total, "available": swap_free, "used": swap_used,
         "percent": round(100 * swap_used / swap_total, 2) if swap_total else 0.0},
    )

def disk_stats():
    out, seen = [], set()
    for line in _read("/proc/mounts").splitlines():
        parts = line.split()
        if len(parts) < 3:
            continue
        dev, mnt, fstype = parts[0], parts[1], parts[2]
        if not mnt.startswith("/") or mnt in seen:
            continue
        if fstype in ("tmpfs", "devtmpfs", "proc", "sysfs", "cgroup", "cgroup2", "overlay"):
            continue
        try:
            st = os.statvfs(mnt)
        except OSError:
            continue
        seen.add(mnt)
        total = st.f_blocks * st.f_frsize
        free = st.f_bfree * st.f_frsize
        avail = st.f_bavail * st.f_frsize
        used = total - free
        ino_total, ino_free = st.f_files, st.f_ffree
        ino_used = ino_total - ino_free
        out.append({
            "device": dev, "mountpoint": mnt, "fstype": fstype,
            "total": total, "used": used, "free": avail,
            "percent": round(100 * used / total, 2) if total else 0.0,
            "inodes_total": ino_total, "inodes_used": ino_used,
            "inodes_percent": round(100 * ino_used / ino_total, 2) if ino_total else 0.0,
        })
    return out

def net_stats():
    sent = recv = psent = precv = 0
    for line in _read("/proc/net/dev").splitlines():
        if ":" not in line:
            continue
        name, data = line.split(":", 1)
        if name.strip() == "lo":
            continue
        cols = data.split()
        if len(cols) < 10:
            continue
        recv += int(cols[0]); precv += int(cols[1])
        sent += int(cols[8]); psent += int(cols[9])
    return {"bytes_sent": sent, "bytes_recv": recv,
            "packets_sent": psent, "packets_recv": precv}

def uptime():
    parts = _read("/proc/uptime").split()
    return round(float(parts[0]), 2) if parts else 0.0

def collect_usage():
    mem, swap = mem_stats()
    return {
        "timestamp": datetime.now(timezone.utc).isoformat(),
        "hostname": socket.gethostname(),
        "uptime_seconds": uptime(),
        "cpu": cpu_stats(),
        "memory": mem,
        "swap": swap,
        "disks": disk_stats(),
        "network": net_stats(),
    }

def check_service(name):
    try:
        r = subprocess.run(["systemctl", "is-active", name],
                           capture_output=True, text=True, timeout=3)
        status = r.stdout.strip() or "unknown"
        return {"name": name, "active": r.returncode == 0 and status == "active", "status": status}
    except (FileNotFoundError, subprocess.TimeoutExpired):
        return {"name": name, "active": False, "status": "unavailable"}

def detailed_health():
    warnings = []
    checks = [check_service(s) for s in SERVICES]
    for c in checks:
        if not c["active"]:
            warnings.append(f"service '{c['name']}' is {c['status']}")
    u = collect_usage()
    cpus = u["cpu"]["count"] or 1
    if u["cpu"]["load_avg_1"] > cpus * LOAD_WARN_PER_CPU:
        warnings.append(f"load_avg_1={u['cpu']['load_avg_1']} > {cpus} CPUs")
    if u["memory"]["percent"] > MEM_WARN_PCT:
        warnings.append(f"memory {u['memory']['percent']}% > {MEM_WARN_PCT}%")
    for d in u["disks"]:
        if d["percent"] > DISK_WARN_PCT:
            warnings.append(f"disk {d['mountpoint']} at {d['percent']}%")
    status = "healthy" if not warnings else ("degraded" if len(warnings) <= 2 else "unhealthy")
    return {"status": status, "timestamp": datetime.now(timezone.utc).isoformat(),
            "checks": checks, "warnings": warnings}

def collect_quota():
    items = []
    for d in disk_stats():
        pct = d["percent"]
        items.append({
            "name": f"disk:{d['mountpoint']}",
            "current": d["used"], "limit": d["total"], "percent": pct,
            "status": "critical" if pct >= 95 else "warn" if pct >= DISK_QUOTA_WARN_PCT else "ok",
        })
        if d["inodes_total"]:
            ipct = d["inodes_percent"]
            items.append({
                "name": f"inodes:{d['mountpoint']}",
                "current": d["inodes_used"], "limit": d["inodes_total"], "percent": ipct,
                "status": "critical" if ipct >= 95 else "warn" if ipct >= INODE_QUOTA_WARN_PCT else "ok",
            })
    try:
        import resource
        soft, _ = resource.getrlimit(resource.RLIMIT_NOFILE)
        items.append({"name": "ulimit:nofile", "current": None, "limit": soft, "percent": None, "status": "ok"})
    except Exception:
        pass
    return {"timestamp": datetime.now(timezone.utc).isoformat(), "items": items}

def collect_cost():
    now = datetime.now(timezone.utc)
    start = now.replace(day=1, hour=0, minute=0, second=0, microsecond=0)
    hours = (now - start).total_seconds() / 3600
    compute = HOURLY_RATE_USD * hours
    total_gb = sum(d["total"] for d in disk_stats()) / (1024 ** 3)
    storage = total_gb * STORAGE_PER_GB_MONTH_USD * (hours / (30 * 24))
    return {
        "timestamp": now.isoformat(), "currency": CURRENCY,
        "period_start": start.isoformat(), "period_end": now.isoformat(),
        "compute": {"hourly_rate_usd": HOURLY_RATE_USD,
                    "hours_this_month": round(hours, 2),
                    "cost_usd": round(compute, 2)},
        "storage": {"total_gb": round(total_gb, 2),
                    "rate_per_gb_month_usd": STORAGE_PER_GB_MONTH_USD,
                    "cost_usd": round(storage, 2)},
        "total_usd": round(compute + storage, 2),
    }

def prometheus_text():
    u = collect_usage()
    h = detailed_health()
    lines = [
        "# HELP server_cpu_percent CPU usage percent",
        "# TYPE server_cpu_percent gauge",
        f"server_cpu_percent {u['cpu']['percent']}",
        "# HELP server_memory_percent Memory usage percent",
        "# TYPE server_memory_percent gauge",
        f"server_memory_percent {u['memory']['percent']}",
        "# HELP server_uptime_seconds Uptime in seconds",
        "# TYPE server_uptime_seconds gauge",
        f"server_uptime_seconds {u['uptime_seconds']}",
        "# HELP server_load1 1-min load average",
        "# TYPE server_load1 gauge",
        f"server_load1 {u['cpu']['load_avg_1']}",
        "# HELP server_health_status Health 1=healthy 0=unhealthy",
        "# TYPE server_health_status gauge",
        f"server_health_status {1 if h['status'] == 'healthy' else 0}",
    ]
    for d in u["disks"]:
        mnt = d["mountpoint"].replace("/", "_").replace("-", "_") or "_root"
        lines.append(f'server_disk_percent{{mount="{mnt}"}} {d["percent"]}')
    return "\n".join(lines) + "\n"

# ─── HTTP server ─────────────────────────────────────────────────────────────
class Handler(BaseHTTPRequestHandler):
    def _auth_ok(self):
        if not API_KEY or self.headers.get("X-API-Key") == API_KEY:
            return True
        self._send(401, {"error": "unauthorized"})
        return False

    def _send(self, code, body, ct="application/json"):
        data = json.dumps(body, indent=2).encode() if isinstance(body, (dict, list)) \
               else (body.encode() if isinstance(body, str) else body)
        self.send_response(code)
        self.send_header("Content-Type", ct)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if not self._auth_ok():
            return
        path = urlparse(self.path).path.rstrip("/") or "/"
        try:
            if path == "/":
                self._send(200, {"service": "server-monitor", "version": "1.0",
                    "endpoints": ["/health", "/health/checks", "/usage", "/cost",
                                  "/quota", "/metrics", "/metrics/prometheus"]})
            elif path == "/health":
                self._send(200, {"status": "healthy",
                    "timestamp": datetime.now(timezone.utc).isoformat(),
                    "hostname": socket.gethostname()})
            elif path == "/health/checks":
                self._send(200, detailed_health())
            elif path == "/usage":
                self._send(200, collect_usage())
            elif path == "/cost":
                self._send(200, collect_cost())
            elif path == "/quota":
                self._send(200, collect_quota())
            elif path == "/metrics":
                self._send(200, {"usage": collect_usage(), "health": detailed_health(),
                                 "quota": collect_quota(), "cost": collect_cost()})
            elif path == "/metrics/prometheus":
                self._send(200, prometheus_text(), ct="text/plain; version=0.0.4")
            else:
                self._send(404, {"error": "not found", "path": path})
        except Exception as e:
            self._send(500, {"error": str(e)})

    def log_message(self, fmt, *args):
        print(f"{self.address_string()} [{self.log_date_time_string()}] {fmt % args}")

if __name__ == "__main__":
    print(f"server-monitor listening on http://{HOST}:{PORT}")
    print(f"API key: {'enabled' if API_KEY else 'disabled (open)'}")
    ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()