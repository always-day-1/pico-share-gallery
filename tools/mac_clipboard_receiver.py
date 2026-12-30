#!/usr/bin/env python3
"""
PICO 空间相册+ v1.2.1 — macOS 剪贴板接收 & 极速原生截屏桥接端（零第三方依赖）

用法（Mac 终端执行）：
  1) USB 直连零配置推荐（同时打通「剪贴板推送」与「PICO OS 原生全视野截屏」）：
       adb reverse tcp:18765 tcp:18765
       python3 tools/mac_clipboard_receiver.py
  2) 或局域网 Wi-Fi 模式：
       python3 tools/mac_clipboard_receiver.py --host 0.0.0.0 --port 18765
     并在头显 App「设置」里填 http://<你的Mac局域网IP>:18765

新增零眼动 Mac 热键触发截屏（可绑定 macOS 快捷指令 / Raycast / Automator）：
  curl -sS -X POST http://127.0.0.1:18765/trigger-screenshot
  或运行配套脚本：./tools/pico_quick_shot.sh

收到图片后：自动落盘 ~/Desktop/PICO-Transfers/ 并写入 macOS 剪贴板（NSPasteboard），
在飞书 / 微信 / WhatsApp / Messenger / Instagram 网页版里直接 Cmd+V 即可粘贴发送！
收到视频/文件后：自动落盘 ~/Desktop/PICO-Transfers/ 并将文件对象写入剪贴板（可直接 Cmd+V 发文件）。
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass
import datetime
import json
import os
import pathlib
import platform
import re
import shlex
import shutil
import subprocess
import sys
import time
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Callable, Optional, Sequence

RECEIVER_VERSION = "1.2.1"
DEFAULT_SAVE_DIR = pathlib.Path.home() / "Desktop" / "PICO-Transfers"
DEFAULT_APP_FUNCTION_ARGS = [
    "cmd",
    "app_function",
    "execute-app-function",
    "--package",
    "com.pico.assistant",
    "--function",
    "com.pico.assistant.base.intent.actions.SystemControlScreenshotImpl#screenshot",
    "--parameters",
    "{}",
]
VALID_SCREENSHOT_MODES = ("auto", "app_function", "sysrq")
SCREENSHOT_DIRS_SHELL = "ls -1 /sdcard/DCIM/Screenshots /sdcard/Pictures/Screenshots 2>/dev/null"


def sanitize_filename(raw_name: str) -> str:
    decoded = urllib.parse.unquote(raw_name or "").strip()
    decoded = os.path.basename(decoded)
    cleaned = re.sub(r"[^\w.\-\u4e00-\u9fff ]+", "_", decoded).strip()
    if not cleaned:
        stamp = datetime.datetime.now().strftime("%Y%m%d_%H%M%S")
        return f"pico_media_{stamp}.bin"
    return cleaned[:120]


def sanitize_log_text(text: str) -> str:
    """Redact potential device serial numbers or sensitive identifiers from logs/responses."""
    if not text:
        return ""
    redacted = re.sub(
        r"\b(?=[A-Za-z0-9_-]*[A-Za-z])(?=[A-Za-z0-9_-]*\d)[A-Za-z0-9_-]{8,24}\b",
        "<redacted>",
        text,
    )
    return redacted.strip()[:240]


def unique_path(directory: pathlib.Path, filename: str) -> pathlib.Path:
    directory.mkdir(parents=True, exist_ok=True)
    candidate = directory / filename
    if not candidate.exists():
        return candidate
    stem = candidate.stem
    suffix = candidate.suffix
    stamp = datetime.datetime.now().strftime("%H%M%S")
    idx = 1
    while True:
        alt = directory / f"{stem}_{stamp}_{idx}{suffix}"
        if not alt.exists():
            return alt
        idx += 1


def copy_to_macos_clipboard(file_path: pathlib.Path, mime_type: str) -> str:
    """Copy image bitmap or file object onto macOS NSPasteboard without external deps."""
    if platform.system() != "Darwin":
        return "skipped (non-macOS host)"

    escaped = str(file_path).replace("\\", "\\\\").replace('"', '\\"')
    lower_mime = (mime_type or "").lower()
    suffix = file_path.suffix.lower()

    if lower_mime.startswith("image/") or suffix in {".jpg", ".jpeg", ".png", ".heic", ".webp", ".gif"}:
        jxa = f"""
ObjC.import("AppKit");
const pb = $.NSPasteboard.generalPasteboard;
pb.clearContents;
const url = $.NSURL.fileURLWithPath("{escaped}");
const img = $.NSImage.alloc.initWithContentsOfURL(url);
if (img) {{
  pb.writeObjects($.NSArray.arrayWithObjects(img, url, null));
}} else {{
  pb.writeObjects($.NSArray.arrayWithObject(url));
}}
"""
        proc = subprocess.run(["osascript", "-l", "JavaScript", "-e", jxa], capture_output=True, text=True)
        if proc.returncode == 0:
            return "copied image+file to NSPasteboard"
        apple_class = "«class PNGf»" if suffix == ".png" else "JPEG picture"
        fallback = f'set the clipboard to (read (POSIX file "{escaped}") as {apple_class})'
        proc2 = subprocess.run(["osascript", "-e", fallback], capture_output=True, text=True)
        if proc2.returncode == 0:
            return "copied image via AppleScript"
        return f"clipboard fallback warning: {sanitize_log_text(proc2.stderr)}"

    jxa_file = f"""
ObjC.import("AppKit");
const pb = $.NSPasteboard.generalPasteboard;
pb.clearContents;
const url = $.NSURL.fileURLWithPath("{escaped}");
pb.writeObjects($.NSArray.arrayWithObject(url));
"""
    proc = subprocess.run(["osascript", "-l", "JavaScript", "-e", jxa_file], capture_output=True, text=True)
    if proc.returncode == 0:
        return "copied file URL to NSPasteboard"
    return f"file clipboard warning: {sanitize_log_text(proc.stderr)}"


def notify_macos(title: str, subtitle: str) -> None:
    if platform.system() != "Darwin":
        return
    t = title.replace('"', '\\"')
    s = subtitle.replace('"', '\\"')
    subprocess.run(
        ["osascript", "-e", f'display notification "{s}" with title "{t}"'],
        capture_output=True,
        text=True,
    )


def _extract_first_value(val):
    if isinstance(val, list):
        return val[0] if val else None
    return val


def parse_app_function_result(stdout: str, stderr: str) -> tuple[Optional[bool], str]:
    """
    Parse Android / PICO OS `cmd app_function execute-app-function` JSON output.
    Returns (True, msg) on explicit success, (False, msg) on explicit failure,
    or (None, "") if stdout is not structured AppFunction JSON.
    """
    text = (stdout or "").strip()
    if not text.startswith("{"):
        return None, ""
    try:
        parsed = json.loads(text)
    except Exception:
        return None, ""
    if not isinstance(parsed, dict):
        return None, ""

    ret = parsed.get("androidAppfunctionsReturnValue")
    item = None
    if isinstance(ret, list) and ret and isinstance(ret[0], dict):
        item = ret[0]
    elif isinstance(ret, dict):
        item = ret
    elif "success" in parsed or "code" in parsed:
        item = parsed

    if not isinstance(item, dict):
        return None, ""

    success_val = _extract_first_value(item.get("success"))
    code_val = _extract_first_value(item.get("code"))
    msg_val = _extract_first_value(item.get("message"))
    msg = sanitize_log_text(str(msg_val)) if msg_val is not None else ""

    if isinstance(success_val, bool):
        if success_val:
            return True, msg or "ok"
        return False, msg or f"app_function failed (code={code_val})"

    if isinstance(code_val, int):
        if code_val == 0:
            return True, msg or "ok"
        return False, msg or f"app_function failed (code={code_val})"

    return None, ""


@dataclass(frozen=True)
class AdbDeviceInfo:
    serial: str
    state: str
    is_emulator: bool
    is_usb: bool
    is_pico: bool
    raw_meta: str


PICO_DEVICE_MARKERS = ("pico", "b3110", "swan", "phoenix", "bytedance")


def parse_adb_devices_long(stdout: str) -> list[AdbDeviceInfo]:
    """Parse `adb devices -l` output into structured device descriptors."""
    devices: list[AdbDeviceInfo] = []
    for raw_line in (stdout or "").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("List of devices") or line.startswith("*"):
            continue
        parts = line.split()
        if len(parts) < 2:
            continue
        serial, state = parts[0], parts[1]
        meta_tokens = parts[2:]
        raw_meta = " ".join(meta_tokens)
        meta_lower = raw_meta.lower()
        is_emulator = serial.startswith("emulator-")
        is_usb = any(tok.startswith("usb:") for tok in meta_tokens)
        is_pico = (not is_emulator) and any(marker in meta_lower for marker in PICO_DEVICE_MARKERS)
        devices.append(
            AdbDeviceInfo(
                serial=serial,
                state=state,
                is_emulator=is_emulator,
                is_usb=is_usb,
                is_pico=is_pico,
                raw_meta=raw_meta,
            )
        )
    return devices


def select_target_device(
    devices: Sequence[AdbDeviceInfo],
    preferred_serial: str = "",
) -> tuple[Optional[AdbDeviceInfo], str, int, int]:
    """
    Select a single deterministic ADB target device.

    Priority:
      1. Explicit `preferred_serial` (--serial / PICO_ADB_SERIAL) if currently online.
      2. Online physical device (non `emulator-*`), preferring PICO / B3110 / swan and `usb:` transport.
      3. Single online `emulator-*` ONLY when zero physical devices are connected and exactly 1 emulator exists.
      4. Otherwise None (`adb_target_kind = "none"`), avoiding `more than one device/emulator` ambiguity.
    """
    online = [d for d in devices if d.state == "device"]
    physical = [d for d in online if not d.is_emulator]
    emulators = [d for d in online if d.is_emulator]

    pref = (preferred_serial or "").strip()
    if pref:
        for dev in online:
            if dev.serial == pref:
                kind = "emulator" if dev.is_emulator else "usb_device"
                return dev, kind, len(online), len(physical)
        return None, "none", len(online), len(physical)

    if physical:
        best = max(
            enumerate(physical),
            key=lambda kv: (
                1 if kv[1].is_pico else 0,
                1 if kv[1].is_usb else 0,
                1 if kv[1].serial.upper().startswith("PA") else 0,
                -kv[0],
            ),
        )[1]
        return best, "usb_device", len(online), len(physical)

    if len(emulators) == 1:
        return emulators[0], "emulator", len(online), 0

    return None, "none", len(online), len(physical)


class AdbScreenshotBridge:
    """
    Zero-hardcoded-serial ADB screenshot trigger for PICO OS 6.4.0+.

    Automatically locks onto a physical USB PICO device when multiple ADB devices (e.g., USB
    headset + PICO emulator `emulator-5554`) coexist, and passes `-s <serial>` to every `adb`
    invocation. Supports explicit override via `--serial` or `PICO_ADB_SERIAL`.

    Supports:
      - `app_function`: real PICO OS `cmd app_function execute-app-function` invoking
        `com.pico.assistant`'s `SystemControlScreenshotImpl#screenshot` (auto-saves 2560x1440
        full-FOV JPEG to `/sdcard/DCIM/Screenshots/` and indexes in MediaStore).
      - `sysrq`: `input keyevent KEYCODE_SYSRQ` with post-trigger file verification so no-op
        devices never return false-positive HTTP 200.
      - `auto`: prefers `app_function` and only falls back to verified `sysrq` if needed.
    """

    def __init__(
        self,
        adb_bin: str = "adb",
        enabled: bool = True,
        default_mode: str = "auto",
        preferred_serial: Optional[str] = None,
        app_function_args: Optional[Sequence[str]] = None,
        runner: Optional[Callable[..., subprocess.CompletedProcess]] = None,
        which_fn: Optional[Callable[[str], Optional[str]]] = None,
        sysrq_verify_wait_s: float = 1.2,
    ) -> None:
        self.adb_bin = adb_bin or "adb"
        self.enabled = enabled
        self.default_mode = default_mode if default_mode in VALID_SCREENSHOT_MODES else "auto"
        raw_serial = os.environ.get("PICO_ADB_SERIAL", "") if preferred_serial is None else preferred_serial
        self.preferred_serial = (raw_serial or "").strip()
        self.app_function_args = list(app_function_args or DEFAULT_APP_FUNCTION_ARGS)
        self._runner = runner or subprocess.run
        self._which = which_fn or shutil.which
        self._sysrq_verify_wait_s = max(0.0, float(sysrq_verify_wait_s))

    def _adb_exists(self) -> bool:
        if os.path.isabs(self.adb_bin):
            return os.path.isfile(self.adb_bin) and os.access(self.adb_bin, os.X_OK)
        return self._which(self.adb_bin) is not None

    def _empty_status(self) -> dict:
        return {
            "adb_ready": False,
            "adb_screenshot_supported": False,
            "adb_device_count": 0,
            "adb_physical_device_count": 0,
            "adb_target_kind": "none",
            "screenshot_mode": self.default_mode,
        }

    def _resolve_target(self) -> tuple[Optional[str], dict]:
        if not self.enabled or not self._adb_exists():
            return None, self._empty_status()
        try:
            proc = self._runner(
                [self.adb_bin, "devices", "-l"],
                capture_output=True,
                text=True,
                timeout=2.5,
            )
        except Exception:
            return None, self._empty_status()

        if proc.returncode != 0:
            return None, self._empty_status()

        devices = parse_adb_devices_long(proc.stdout or "")
        target, target_kind, total_online, physical_count = select_target_device(
            devices,
            preferred_serial=self.preferred_serial,
        )
        ready = target is not None
        status = {
            "adb_ready": ready,
            "adb_screenshot_supported": ready,
            "adb_device_count": total_online,
            "adb_physical_device_count": physical_count,
            "adb_target_kind": target_kind,
            "screenshot_mode": self.default_mode,
        }
        return (target.serial if target else None), status

    def probe_status(self) -> dict:
        _, status = self._resolve_target()
        return status

    def _snapshot_screenshot_files(self, serial: str) -> Optional[set[str]]:
        try:
            proc = self._runner(
                [self.adb_bin, "-s", serial, "shell", SCREENSHOT_DIRS_SHELL],
                capture_output=True,
                text=True,
                timeout=2.5,
            )
        except Exception:
            return None
        if proc.returncode != 0:
            return None
        names = set()
        for line in (proc.stdout or "").splitlines():
            s = line.strip()
            if not s or s.endswith(":") or s.startswith("ls:"):
                continue
            names.add(s)
        return names

    def _run_adb_shell(
        self,
        shell_args: Sequence[str],
        serial: str,
        timeout_s: float = 8.0,
    ) -> tuple[bool, str]:
        cmd = [self.adb_bin, "-s", serial, "shell", *shell_args]
        try:
            proc = self._runner(cmd, capture_output=True, text=True, timeout=timeout_s)
        except Exception as exc:
            return False, sanitize_log_text(str(exc))

        stdout = proc.stdout or ""
        stderr = proc.stderr or ""
        combined = f"{stdout}\n{stderr}".strip()
        lower = combined.lower()

        parsed_ok, parsed_msg = parse_app_function_result(stdout, stderr)
        if parsed_ok is True:
            return True, parsed_msg or "ok"
        if parsed_ok is False:
            return False, parsed_msg or sanitize_log_text(combined)

        error_markers = (
            "unknown command",
            "can't find service",
            "service not found",
            "not found",
            "exception",
            "permission denial",
            "error:",
            "usage:",
            "invalid",
            "failed",
            "more than one device",
        )
        if proc.returncode != 0:
            return False, sanitize_log_text(combined or f"exit={proc.returncode}")
        if any(marker in lower for marker in error_markers):
            return False, sanitize_log_text(combined)
        return True, sanitize_log_text(combined) or "ok"

    def _run_verified_sysrq(self, serial: str) -> tuple[bool, str]:
        before = self._snapshot_screenshot_files(serial)
        ok, detail = self._run_adb_shell(["input", "keyevent", "KEYCODE_SYSRQ"], serial=serial, timeout_s=3.5)
        if not ok:
            return False, detail
        if before is None:
            return True, detail
        if self._sysrq_verify_wait_s > 0:
            time.sleep(self._sysrq_verify_wait_s)
        after = self._snapshot_screenshot_files(serial)
        if after is not None and len(after - before) == 0:
            return False, "KEYCODE_SYSRQ 未产生新截图文件（当前 PICO OS 不响应 SYSRQ 截屏）"
        return True, "verified"

    def trigger_screenshot(self, mode: Optional[str] = None) -> tuple[int, dict]:
        chosen_mode = mode if mode in VALID_SCREENSHOT_MODES else self.default_mode
        target_serial, status = self._resolve_target()
        if not status["adb_ready"] or not target_serial:
            return (
                503,
                {
                    "ok": False,
                    "error": "adb_not_ready",
                    "message": "未检测到唯一可用的在线 PICO ADB 设备，请检查 USB 连接或通过 --serial 指定设备，也可直接按头显系统快捷键截屏",
                    "adb_ready": False,
                    "adb_device_count": status["adb_device_count"],
                    "adb_physical_device_count": status["adb_physical_device_count"],
                    "adb_target_kind": status["adb_target_kind"],
                },
            )

        start = time.monotonic()
        if chosen_mode == "app_function":
            ok, detail = self._run_adb_shell(self.app_function_args, serial=target_serial, timeout_s=8.0)
            latency_ms = int((time.monotonic() - start) * 1000)
            if ok:
                return (
                    200,
                    {
                        "ok": True,
                        "engine": "mac_adb",
                        "method": "app_function",
                        "adb_target_kind": status["adb_target_kind"],
                        "fallback_used": False,
                        "latency_ms": latency_ms,
                        "detail": detail,
                        "message": "已通过 PICO 原生接口完成视野截屏并自动保存",
                    },
                )
            return (
                500,
                {
                    "ok": False,
                    "engine": "mac_adb",
                    "method": "app_function",
                    "adb_target_kind": status["adb_target_kind"],
                    "error": "screenshot_trigger_failed",
                    "detail": detail,
                    "latency_ms": latency_ms,
                    "message": "PICO 原生截屏接口调用失败",
                },
            )

        if chosen_mode == "sysrq":
            ok, detail = self._run_verified_sysrq(serial=target_serial)
            latency_ms = int((time.monotonic() - start) * 1000)
            if ok:
                return (
                    200,
                    {
                        "ok": True,
                        "engine": "mac_adb",
                        "method": "sysrq",
                        "adb_target_kind": status["adb_target_kind"],
                        "fallback_used": False,
                        "latency_ms": latency_ms,
                        "message": "已通过 Mac ADB (KEYCODE_SYSRQ) 完成截屏",
                    },
                )
            return (
                500,
                {
                    "ok": False,
                    "engine": "mac_adb",
                    "method": "sysrq",
                    "adb_target_kind": status["adb_target_kind"],
                    "error": "screenshot_trigger_failed",
                    "detail": detail,
                    "latency_ms": latency_ms,
                    "message": "KEYCODE_SYSRQ 截屏未生效",
                },
            )

        # Default "auto": prefer verified PICO OS AppFunction, then verified sysrq fallback
        ok_af, detail_af = self._run_adb_shell(self.app_function_args, serial=target_serial, timeout_s=8.0)
        if ok_af:
            latency_ms = int((time.monotonic() - start) * 1000)
            return (
                200,
                {
                    "ok": True,
                    "engine": "mac_adb",
                    "method": "app_function",
                    "adb_target_kind": status["adb_target_kind"],
                    "fallback_used": False,
                    "latency_ms": latency_ms,
                    "detail": detail_af,
                    "message": "已通过 PICO 原生接口完成视野截屏并自动保存",
                },
            )

        ok_sysrq, detail_sysrq = self._run_verified_sysrq(serial=target_serial)
        latency_ms = int((time.monotonic() - start) * 1000)
        if ok_sysrq:
            return (
                200,
                {
                    "ok": True,
                    "engine": "mac_adb",
                    "method": "sysrq",
                    "adb_target_kind": status["adb_target_kind"],
                    "fallback_used": True,
                    "latency_ms": latency_ms,
                    "message": "已通过 Mac ADB (KEYCODE_SYSRQ 回退) 完成截屏",
                },
            )

        return (
            500,
            {
                "ok": False,
                "engine": "mac_adb",
                "method": "auto",
                "adb_target_kind": status["adb_target_kind"],
                "error": "screenshot_trigger_failed",
                "detail": f"app_function={detail_af}; sysrq={detail_sysrq}"[:240],
                "latency_ms": latency_ms,
                "message": "Mac ADB 原生截屏调用失败，请检查 USB 连接或改用头显系统快捷键截屏",
            },
        )


def make_handler(
    save_dir: pathlib.Path,
    enable_clipboard: bool,
    adb_bridge: Optional[AdbScreenshotBridge] = None,
):
    bridge = adb_bridge or AdbScreenshotBridge()

    class ReceiverHandler(BaseHTTPRequestHandler):
        def log_message(self, fmt: str, *args) -> None:
            ts = datetime.datetime.now().strftime("%H:%M:%S")
            msg = sanitize_log_text(fmt % args)
            sys.stdout.write(f"[{ts}] {self.address_string()} - {msg}\n")
            sys.stdout.flush()

        def _send_json(self, status: int, payload: dict) -> None:
            data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def _read_body_bytes(self) -> bytes:
            content_len_header = self.headers.get("Content-Length")
            if content_len_header is not None:
                length = max(0, int(content_len_header))
                return self.rfile.read(length) if length > 0 else b""
            return b""

        def do_GET(self) -> None:
            path = urllib.parse.urlsplit(self.path).path
            if path == "/health":
                adb_status = bridge.probe_status()
                self._send_json(
                    200,
                    {
                        "ok": True,
                        "service": "pico-share-gallery-mac-receiver",
                        "version": RECEIVER_VERSION,
                        "save_dir": str(save_dir),
                        "platform": platform.system(),
                        "adb_ready": adb_status["adb_ready"],
                        "adb_screenshot_supported": adb_status["adb_screenshot_supported"],
                        "adb_device_count": adb_status["adb_device_count"],
                        "adb_physical_device_count": adb_status["adb_physical_device_count"],
                        "adb_target_kind": adb_status["adb_target_kind"],
                        "screenshot_mode": adb_status["screenshot_mode"],
                    },
                )
            else:
                self._send_json(404, {"ok": False, "error": "not found"})

        def do_POST(self) -> None:
            path = urllib.parse.urlsplit(self.path).path
            if path == "/trigger-screenshot":
                self._handle_trigger_screenshot()
                return
            if path == "/upload":
                self._handle_upload()
                return
            self._send_json(404, {"ok": False, "error": "use POST /upload or POST /trigger-screenshot"})

        def _handle_trigger_screenshot(self) -> None:
            req_mode: Optional[str] = None
            raw_body = self._read_body_bytes()
            if raw_body:
                try:
                    parsed = json.loads(raw_body.decode("utf-8"))
                    if isinstance(parsed, dict) and isinstance(parsed.get("mode"), str):
                        req_mode = parsed["mode"].strip().lower()
                except Exception:
                    pass

            status_code, payload = bridge.trigger_screenshot(mode=req_mode)
            if payload.get("ok"):
                print(
                    f"  ✓ Triggered PICO screenshot via {payload.get('method')} "
                    f"({payload.get('latency_ms', 0)} ms)",
                    flush=True,
                )
            else:
                print(
                    f"  ! Screenshot trigger failed: {payload.get('error')} "
                    f"({sanitize_log_text(str(payload.get('detail', '')))})",
                    flush=True,
                )
            self._send_json(status_code, payload)

        def _handle_upload(self) -> None:
            raw_name = self.headers.get("X-Filename", "")
            mime_type = self.headers.get("X-Mime-Type") or self.headers.get("Content-Type", "application/octet-stream")
            copy_flag = self.headers.get("X-Copy-Clipboard", "true").lower() != "false"
            filename = sanitize_filename(raw_name)
            dest = unique_path(save_dir, filename)

            content_len_header = self.headers.get("Content-Length")
            written = 0
            with dest.open("wb") as fp:
                if content_len_header is not None:
                    remaining = int(content_len_header)
                    while remaining > 0:
                        chunk = self.rfile.read(min(65536, remaining))
                        if not chunk:
                            break
                        fp.write(chunk)
                        written += len(chunk)
                        remaining -= len(chunk)
                elif self.headers.get("Transfer-Encoding", "").lower() == "chunked":
                    while True:
                        size_line = self.rfile.readline().strip()
                        if not size_line:
                            break
                        chunk_size = int(size_line.split(b";")[0], 16)
                        if chunk_size == 0:
                            self.rfile.readline()
                            break
                        chunk = self.rfile.read(chunk_size)
                        fp.write(chunk)
                        written += len(chunk)
                        self.rfile.readline()
                else:
                    body = self.rfile.read()
                    fp.write(body)
                    written = len(body)

            clipboard_status = "disabled"
            if enable_clipboard and copy_flag:
                clipboard_status = copy_to_macos_clipboard(dest, mime_type)

            notify_macos("PICO 空间相册+", f"已收到 {dest.name}，直接 Cmd+V 粘贴")
            print(f"  ✓ Saved {dest.name} ({written:,} bytes) | clipboard: {clipboard_status}", flush=True)

            self._send_json(
                200,
                {
                    "ok": True,
                    "path": str(dest),
                    "bytes": written,
                    "clipboard": clipboard_status,
                },
            )

    return ReceiverHandler


def main() -> None:
    parser = argparse.ArgumentParser(description="PICO 空间相册+ v1.2.1 macOS 剪贴板接收与极速截屏桥接端")
    parser.add_argument("--host", default="0.0.0.0", help="绑定地址（默认 0.0.0.0）")
    parser.add_argument("--port", type=int, default=18765, help="监听端口（默认 18765）")
    parser.add_argument("--save-dir", default=str(DEFAULT_SAVE_DIR), help="保存目录")
    parser.add_argument("--no-clipboard", action="store_true", help="仅落盘，不写剪贴板")
    parser.add_argument("--no-adb", action="store_true", help="禁用 ADB 截屏触发端点")
    parser.add_argument("--adb-bin", default=os.environ.get("PICO_ADB_BIN", "adb"), help="adb 可执行文件路径")
    parser.add_argument(
        "--serial",
        default=os.environ.get("PICO_ADB_SERIAL", ""),
        help="可选显式指定目标 ADB 设备序列号（默认自动优先锁定 USB 物理 PICO 真机；亦可设 PICO_ADB_SERIAL）",
    )
    parser.add_argument(
        "--screenshot-mode",
        choices=VALID_SCREENSHOT_MODES,
        default=os.environ.get("PICO_SCREENSHOT_MODE", "auto"),
        help="截屏触发模式：auto（默认，优先 PICO OS 原生 app_function）/ app_function / sysrq",
    )
    parser.add_argument(
        "--app-function-cmd",
        default=os.environ.get("PICO_APP_FUNCTION_SCREENSHOT_CMD", ""),
        help="可选自定义 adb shell 后的 app_function 参数字符串",
    )
    args = parser.parse_args()

    save_dir = pathlib.Path(args.save_dir).expanduser()
    save_dir.mkdir(parents=True, exist_ok=True)

    app_func_args = shlex.split(args.app_function_cmd) if args.app_function_cmd.strip() else DEFAULT_APP_FUNCTION_ARGS
    bridge = AdbScreenshotBridge(
        adb_bin=args.adb_bin,
        enabled=not args.no_adb,
        default_mode=args.screenshot_mode,
        preferred_serial=args.serial,
        app_function_args=app_func_args,
    )
    adb_status = bridge.probe_status()

    server = ThreadingHTTPServer(
        (args.host, args.port),
        make_handler(save_dir, not args.no_clipboard, adb_bridge=bridge),
    )
    adb_desc = (
        f"就绪 (目标: {adb_status['adb_target_kind']} | 物理设备 {adb_status['adb_physical_device_count']} / 总在线 {adb_status['adb_device_count']})"
        if adb_status["adb_ready"]
        else "未检测到唯一可用在线设备（随时插入 USB 真机自动锁定）"
    )
    print(
        f"PICO 空间相册+ Mac 接收 & 截屏桥接端 v{RECEIVER_VERSION} 已启动: http://{args.host}:{args.port}\n"
        f"  保存目录: {save_dir}\n"
        f"  ADB 状态: {adb_desc} | 模式: {args.screenshot_mode}\n"
        f"  USB 通道推荐: adb reverse tcp:{args.port} tcp:{args.port}\n"
        f"  零眼动热键截屏: curl -sS -X POST http://127.0.0.1:{args.port}/trigger-screenshot\n"
        f"  按 Ctrl+C 停止。",
        flush=True,
    )
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n已停止接收端。")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
