#!/usr/bin/env python3
"""Loopback unit tests for tools/mac_clipboard_receiver.py (/health, /trigger-screenshot, /upload, multi-ADB selection)."""

from __future__ import annotations

import json
import os
import pathlib
import subprocess
import tempfile
import threading
import unittest
import urllib.error
import urllib.parse
import urllib.request
from http.server import ThreadingHTTPServer
from unittest import mock

import mac_clipboard_receiver as receiver

DEFAULT_PICO_LINE = "PA9988ABCD1234         device usb:1-1.2 product:swan model:B3110 device:swan transport_id:4"
EMULATOR_5554_LINE = "emulator-5554          device product:sdk_gphone64_arm64 model:PICO_Emulator device:emu64a transport_id:2"
EMULATOR_5556_LINE = "emulator-5556          device product:sdk_gphone64_arm64 model:PICO_Emulator device:emu64a transport_id:3"
GENERIC_PHONE_LINE = "R5CT12345678           device usb:1-1.3 product:q2q model:SM_G9980 device:q2q transport_id:6"


class FakeAdbRunner:
    def __init__(
        self,
        online: bool = True,
        device_lines: list[str] | None = None,
        app_function_ok: bool = True,
        app_function_json_fail: bool = False,
        sysrq_ok: bool = True,
        sysrq_creates_file: bool = True,
    ):
        self.online = online
        self.device_lines = device_lines
        self.app_function_ok = app_function_ok
        self.app_function_json_fail = app_function_json_fail
        self.sysrq_ok = sysrq_ok
        self.sysrq_creates_file = sysrq_creates_file
        self.calls: list[list[str]] = []
        self._sysrq_triggered = False

    def _effective_lines(self) -> list[str]:
        if self.device_lines is not None:
            return list(self.device_lines)
        return [DEFAULT_PICO_LINE] if self.online else []

    def __call__(self, cmd, capture_output=True, text=True, timeout=8.0):
        cmd_list = list(cmd)
        self.calls.append(cmd_list)
        if cmd_list[1:] == ["devices", "-l"]:
            body = "\n".join(self._effective_lines())
            stdout = f"List of devices attached\n{body}\n"
            return subprocess.CompletedProcess(cmd_list, 0, stdout=stdout, stderr="")

        # Simulate real `adb` failing with "more than one device/emulator" if -s is omitted when >1 online devices exist
        online_serials = [
            ln.split()[0]
            for ln in self._effective_lines()
            if len(ln.split()) >= 2 and ln.split()[1] == "device"
        ]
        if len(cmd_list) >= 3 and cmd_list[1] == "-s":
            target_serial = cmd_list[2]
            if target_serial not in online_serials:
                return subprocess.CompletedProcess(
                    cmd_list, 1, stdout="", stderr=f"adb: device '{target_serial}' not found"
                )
            rest = cmd_list[3:]
        else:
            if len(online_serials) > 1:
                return subprocess.CompletedProcess(
                    cmd_list, 1, stdout="", stderr="adb: more than one device/emulator"
                )
            rest = cmd_list[1:]

        if len(rest) >= 2 and rest[0] == "shell" and rest[1] == receiver.SCREENSHOT_DIRS_SHELL:
            files = ["Screenshot_2026.12.29-13.39.23.jpeg"]
            if self._sysrq_triggered and self.sysrq_creates_file:
                files.append("Screenshot_2026.12.30-13.30.01.jpeg")
            return subprocess.CompletedProcess(cmd_list, 0, stdout="\n".join(files) + "\n", stderr="")

        if "app_function" in rest:
            if self.app_function_json_fail:
                payload = json.dumps(
                    {"androidAppfunctionsReturnValue": [{"success": [False], "code": [1001], "message": ["截屏失败"]}]},
                    ensure_ascii=False,
                )
                return subprocess.CompletedProcess(cmd_list, 0, stdout=payload, stderr="")
            if self.app_function_ok:
                payload = json.dumps(
                    {"androidAppfunctionsReturnValue": [{"success": [True], "code": [0], "message": ["视野截屏成功"]}]},
                    ensure_ascii=False,
                )
                return subprocess.CompletedProcess(cmd_list, 0, stdout=payload, stderr="")
            return subprocess.CompletedProcess(
                cmd_list, 1, stdout="", stderr="Error: unknown function on device PA9988ABCD1234"
            )

        if "KEYCODE_SYSRQ" in rest:
            self._sysrq_triggered = True
            if self.sysrq_ok:
                return subprocess.CompletedProcess(cmd_list, 0, stdout="", stderr="")
            return subprocess.CompletedProcess(cmd_list, 1, stdout="", stderr="input failed")

        return subprocess.CompletedProcess(cmd_list, 1, stdout="", stderr="unexpected command")


class MacClipboardReceiverTest(unittest.TestCase):
    def _start_server(self, bridge: receiver.AdbScreenshotBridge, tmpdir: pathlib.Path):
        server = ThreadingHTTPServer(
            ("127.0.0.1", 0),
            receiver.make_handler(tmpdir, enable_clipboard=False, adb_bridge=bridge),
        )
        port = server.server_address[1]
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        return server, f"http://127.0.0.1:{port}"

    def _http_json(self, url: str, method: str = "GET", payload: dict | None = None):
        data = json.dumps(payload).encode("utf-8") if payload is not None else None
        headers = {"Content-Type": "application/json"} if data is not None else {}
        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=3) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8"))

    def test_health_and_trigger_real_pico_app_function_primary(self):
        fake = FakeAdbRunner(online=True, app_function_ok=True)
        bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        with tempfile.TemporaryDirectory() as td:
            server, base = self._start_server(bridge, pathlib.Path(td))
            try:
                status, health = self._http_json(f"{base}/health")
                self.assertEqual(status, 200)
                self.assertTrue(health["ok"])
                self.assertEqual(health["version"], "1.2.1")
                self.assertTrue(health["adb_ready"])
                self.assertTrue(health["adb_screenshot_supported"])
                self.assertEqual(health["adb_device_count"], 1)
                self.assertEqual(health["adb_physical_device_count"], 1)
                self.assertEqual(health["adb_target_kind"], "usb_device")
                self.assertNotIn("PA9988ABCD1234", json.dumps(health))

                t_status, trig = self._http_json(f"{base}/trigger-screenshot", method="POST", payload={"mode": "auto"})
                self.assertEqual(t_status, 200)
                self.assertTrue(trig["ok"])
                self.assertEqual(trig["method"], "app_function")
                self.assertEqual(trig["adb_target_kind"], "usb_device")
                self.assertFalse(trig["fallback_used"])
                af_calls = [c for c in fake.calls if "execute-app-function" in c]
                self.assertEqual(len(af_calls), 1)
                self.assertEqual(af_calls[0][:4], ["adb", "-s", "PA9988ABCD1234", "shell"])
                self.assertIn("com.pico.assistant", af_calls[0])
                self.assertIn(
                    "com.pico.assistant.base.intent.actions.SystemControlScreenshotImpl#screenshot",
                    af_calls[0],
                )
            finally:
                server.shutdown()
                server.server_close()

    def test_coexisting_usb_pico_and_emulator_locks_physical_device_with_explicit_dash_s(self):
        fake = FakeAdbRunner(
            device_lines=[EMULATOR_5554_LINE, GENERIC_PHONE_LINE, DEFAULT_PICO_LINE],
            app_function_ok=True,
        )
        bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        with tempfile.TemporaryDirectory() as td:
            server, base = self._start_server(bridge, pathlib.Path(td))
            try:
                status, health = self._http_json(f"{base}/health")
                self.assertEqual(status, 200)
                self.assertTrue(health["adb_ready"])
                self.assertEqual(health["adb_target_kind"], "usb_device")
                self.assertEqual(health["adb_physical_device_count"], 2)
                self.assertEqual(health["adb_device_count"], 3)
                health_dump = json.dumps(health)
                self.assertNotIn("PA9988ABCD1234", health_dump)
                self.assertNotIn("R5CT12345678", health_dump)
                self.assertNotIn("emulator-5554", health_dump)

                t_status, trig = self._http_json(f"{base}/trigger-screenshot", method="POST", payload={"mode": "auto"})
                self.assertEqual(t_status, 200)
                self.assertTrue(trig["ok"])
                self.assertEqual(trig["method"], "app_function")
                self.assertEqual(trig["adb_target_kind"], "usb_device")

                shell_calls = [c for c in fake.calls if "shell" in c]
                self.assertTrue(len(shell_calls) >= 1)
                for call in shell_calls:
                    self.assertEqual(call[:4], ["adb", "-s", "PA9988ABCD1234", "shell"])
            finally:
                server.shutdown()
                server.server_close()

    def test_coexisting_usb_and_emulator_sysrq_fallback_passes_dash_s_for_every_command(self):
        fake = FakeAdbRunner(
            device_lines=[EMULATOR_5554_LINE, DEFAULT_PICO_LINE],
            app_function_ok=False,
            sysrq_ok=True,
            sysrq_creates_file=True,
        )
        bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        with tempfile.TemporaryDirectory() as td:
            server, base = self._start_server(bridge, pathlib.Path(td))
            try:
                t_status, trig = self._http_json(f"{base}/trigger-screenshot", method="POST", payload={"mode": "auto"})
                self.assertEqual(t_status, 200)
                self.assertTrue(trig["ok"])
                self.assertEqual(trig["method"], "sysrq")
                self.assertTrue(trig["fallback_used"])
                shell_calls = [c for c in fake.calls if "shell" in c]
                # app_function + before-snapshot + KEYCODE_SYSRQ + after-snapshot
                self.assertEqual(len(shell_calls), 4)
                for call in shell_calls:
                    self.assertEqual(call[:4], ["adb", "-s", "PA9988ABCD1234", "shell"])
            finally:
                server.shutdown()
                server.server_close()

    def test_explicit_serial_override_and_env_var_selection(self):
        fake = FakeAdbRunner(
            device_lines=[EMULATOR_5554_LINE, DEFAULT_PICO_LINE],
            app_function_ok=True,
        )
        # 1. Explicit preferred_serial (e.g. --serial emulator-5554) overrides physical device
        bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="emulator-5554",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        status = bridge.probe_status()
        self.assertTrue(status["adb_ready"])
        self.assertEqual(status["adb_target_kind"], "emulator")
        self.assertEqual(status["adb_physical_device_count"], 1)

        code, trig = bridge.trigger_screenshot(mode="auto")
        self.assertEqual(code, 200)
        self.assertTrue(trig["ok"])
        af_calls = [c for c in fake.calls if "execute-app-function" in c]
        self.assertEqual(af_calls[-1][:4], ["adb", "-s", "emulator-5554", "shell"])

        # 2. PICO_ADB_SERIAL env var honored when preferred_serial is None
        with mock.patch.dict(os.environ, {"PICO_ADB_SERIAL": "PA9988ABCD1234"}):
            env_bridge = receiver.AdbScreenshotBridge(
                adb_bin="adb",
                enabled=True,
                default_mode="auto",
                preferred_serial=None,
                runner=fake,
                which_fn=lambda _: "/usr/bin/adb",
                sysrq_verify_wait_s=0.0,
            )
            env_code, _ = env_bridge.trigger_screenshot(mode="auto")
            self.assertEqual(env_code, 200)
            af_calls2 = [c for c in fake.calls if "execute-app-function" in c]
            self.assertEqual(af_calls2[-1][:4], ["adb", "-s", "PA9988ABCD1234", "shell"])

        # 3. Missing explicit serial returns 503 instead of accidentally targeting another device
        missing_bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="OFFLINE_SERIAL_999",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        m_status = missing_bridge.probe_status()
        self.assertFalse(m_status["adb_ready"])
        self.assertEqual(m_status["adb_target_kind"], "none")
        m_code, m_trig = missing_bridge.trigger_screenshot(mode="auto")
        self.assertEqual(m_code, 503)
        self.assertEqual(m_trig["error"], "adb_not_ready")

    def test_single_emulator_fallback_when_no_physical_device_and_rejects_ambiguous_multi_emulator(self):
        # Case A: No physical device, exactly 1 emulator -> safe fallback with -s emulator-5554
        fake_single_emu = FakeAdbRunner(device_lines=[EMULATOR_5554_LINE], app_function_ok=True)
        bridge_single = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="",
            runner=fake_single_emu,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        st = bridge_single.probe_status()
        self.assertTrue(st["adb_ready"])
        self.assertEqual(st["adb_target_kind"], "emulator")
        self.assertEqual(st["adb_physical_device_count"], 0)
        self.assertEqual(st["adb_device_count"], 1)

        code, trig = bridge_single.trigger_screenshot(mode="auto")
        self.assertEqual(code, 200)
        self.assertTrue(trig["ok"])
        self.assertEqual(trig["adb_target_kind"], "emulator")
        shell_calls = [c for c in fake_single_emu.calls if "shell" in c]
        self.assertEqual(shell_calls[0][:4], ["adb", "-s", "emulator-5554", "shell"])

        # Case B: No physical device, 2 emulators -> refuse ambiguous fallback (503, no bare adb shell)
        fake_two_emu = FakeAdbRunner(device_lines=[EMULATOR_5554_LINE, EMULATOR_5556_LINE], app_function_ok=True)
        bridge_two = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="",
            runner=fake_two_emu,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        st2 = bridge_two.probe_status()
        self.assertFalse(st2["adb_ready"])
        self.assertEqual(st2["adb_target_kind"], "none")
        self.assertEqual(st2["adb_physical_device_count"], 0)
        self.assertEqual(st2["adb_device_count"], 2)

        code2, trig2 = bridge_two.trigger_screenshot(mode="auto")
        self.assertEqual(code2, 503)
        self.assertEqual(trig2["error"], "adb_not_ready")
        self.assertEqual([c for c in fake_two_emu.calls if "shell" in c], [])

    def test_app_function_json_failure_and_noop_sysrq_returns_500_without_accessibility_copy(self):
        fake = FakeAdbRunner(
            online=True,
            app_function_ok=False,
            app_function_json_fail=True,
            sysrq_ok=True,
            sysrq_creates_file=False,
        )
        bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        with tempfile.TemporaryDirectory() as td:
            server, base = self._start_server(bridge, pathlib.Path(td))
            try:
                status, trig = self._http_json(f"{base}/trigger-screenshot", method="POST", payload={"mode": "auto"})
                self.assertEqual(status, 500)
                self.assertFalse(trig["ok"])
                self.assertEqual(trig["error"], "screenshot_trigger_failed")
                self.assertNotIn("无障碍", json.dumps(trig, ensure_ascii=False))
            finally:
                server.shutdown()
                server.server_close()

    def test_trigger_auto_falls_back_to_verified_sysrq_and_redacts_serial(self):
        fake = FakeAdbRunner(online=True, app_function_ok=False, sysrq_ok=True, sysrq_creates_file=True)
        bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        with tempfile.TemporaryDirectory() as td:
            server, base = self._start_server(bridge, pathlib.Path(td))
            try:
                status, trig = self._http_json(f"{base}/trigger-screenshot", method="POST", payload={"mode": "auto"})
                self.assertEqual(status, 200)
                self.assertTrue(trig["ok"])
                self.assertEqual(trig["method"], "sysrq")
                self.assertTrue(trig["fallback_used"])
                self.assertNotIn("PA9988ABCD1234", json.dumps(trig))
            finally:
                server.shutdown()
                server.server_close()

    def test_trigger_returns_503_when_no_adb_device_online_without_accessibility_copy(self):
        fake = FakeAdbRunner(online=False)
        bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            default_mode="auto",
            preferred_serial="",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        with tempfile.TemporaryDirectory() as td:
            server, base = self._start_server(bridge, pathlib.Path(td))
            try:
                status, health = self._http_json(f"{base}/health")
                self.assertEqual(status, 200)
                self.assertFalse(health["adb_ready"])
                self.assertEqual(health["adb_target_kind"], "none")
                self.assertEqual(health["adb_physical_device_count"], 0)

                t_status, trig = self._http_json(f"{base}/trigger-screenshot", method="POST", payload={})
                self.assertEqual(t_status, 503)
                self.assertFalse(trig["ok"])
                self.assertEqual(trig["error"], "adb_not_ready")
                self.assertNotIn("无障碍", json.dumps(trig, ensure_ascii=False))
            finally:
                server.shutdown()
                server.server_close()

    def test_upload_endpoint_saves_file_cleanly(self):
        fake = FakeAdbRunner(online=True)
        bridge = receiver.AdbScreenshotBridge(
            adb_bin="adb",
            enabled=True,
            preferred_serial="",
            runner=fake,
            which_fn=lambda _: "/usr/bin/adb",
            sysrq_verify_wait_s=0.0,
        )
        with tempfile.TemporaryDirectory() as td:
            out_dir = pathlib.Path(td)
            server, base = self._start_server(bridge, out_dir)
            try:
                body = b"\xff\xd8\xff\xe0FAKE_JPEG_PAYLOAD"
                req = urllib.request.Request(
                    f"{base}/upload",
                    data=body,
                    headers={
                        "Content-Type": "image/jpeg",
                        "X-Filename": urllib.parse.quote("Screenshot_QuickShot_Test.jpg"),
                        "X-Mime-Type": "image/jpeg",
                        "X-Copy-Clipboard": "false",
                    },
                    method="POST",
                )
                with urllib.request.urlopen(req, timeout=3) as resp:
                    self.assertEqual(resp.status, 200)
                    res = json.loads(resp.read().decode("utf-8"))
                    self.assertTrue(res["ok"])
                    self.assertEqual(res["bytes"], len(body))
                    saved = pathlib.Path(res["path"])
                    self.assertTrue(saved.exists())
                    self.assertEqual(saved.read_bytes(), body)
            finally:
                server.shutdown()
                server.server_close()


if __name__ == "__main__":
    unittest.main()
