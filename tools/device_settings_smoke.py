"""Explicitly invoked live-device settings test. Does not start navigation or open accounts.

Usage: python tools/device_settings_smoke.py ADB_PATH SERIAL
Writes only minimal, module-related evidence to work/device/.
"""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timezone, timedelta

adb, serial = sys.argv[1:3]
root = Path(__file__).resolve().parents[1]
out = root / "work/device"
out.mkdir(parents=True, exist_ok=True)
package = "com.google.android.apps.maps"
titles = ["啟用測速資訊", "在路線明細顯示", "依公告方向初篩"]
steps = []


def run(*args):
    return subprocess.run([adb, "-s", serial, *args], check=True, capture_output=True).stdout


def snapshot():
    run("shell", "uiautomator", "dump", "/sdcard/clevermap-ui.xml")
    return ET.fromstring(run("shell", "cat", "/sdcard/clevermap-ui.xml"))


def tap(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    run("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def record(name, **values):
    steps.append({"check": name, **values})
    (out / "settings-ui-progress.json").write_text(json.dumps(steps, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(steps[-1], ensure_ascii=False), flush=True)


def bottom():
    for _ in range(4):
        tree = snapshot()
        view = tree.find(f'.//node[@resource-id="{package}:id/bottom_nav"]')
        labels = [] if view is None else [n.get("text") for n in view.iter("node")
                                          if n.get("class") == "android.widget.TextView" and n.get("text")]
        if labels == ["探索", "個人中心", "貢獻", "測速照相"]:
            record("bottom-entry-order-and-no-duplicates", labels=labels)
            return view.find('.//node[@text="測速照相"]')
        time.sleep(0.5)
    raise AssertionError(f"Unexpected bottom labels: {labels}")


def controls(tree):
    found = {}
    for title in titles:
        for node in tree.iter("node"):
            children = list(node.iter("node"))
            widgets = [n for n in children if n.get("resource-id") == f"{package}:id/switchWidget"]
            labels = [n for n in children if n.get("resource-id") == "android:id/title" and n.get("text") == title]
            if len(widgets) == 1 and len(labels) == 1:
                found[title] = widgets[0]
                break
        assert title in found, f"Missing native control: {title}"
    assert tree.find(f'.//node[@resource-id="{package}:id/title"][@text="測速照相"]') is not None
    return found


def check_states(expected, name):
    tree = snapshot()
    states = {key: value.get("checked") == "true" for key, value in controls(tree).items()}
    assert list(states.values()) == expected, states
    record(name, controls=states, package=package)
    return tree


def set_states(expected):
    for title, desired in zip(titles, expected):
        widget = controls(snapshot())[title]
        if (widget.get("checked") == "true") != desired:
            tap(widget)


def restart():
    run("shell", "am", "force-stop", package)
    run("shell", "am", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER",
        "-n", f"{package}/com.google.android.maps.MapsActivity")


restart()
tap(bottom())
baseline_tree = snapshot()
baseline = [node.get("checked") == "true" for node in controls(baseline_tree).values()]
record("native-settings-opened", baseline=baseline)
try:
    set_states([False, False, False])
    check_states([False, False, False], "all-toggles-off")
    run("shell", "input", "keyevent", "4")
    bottom()
    restart()
    tap(bottom())
    check_states([False, False, False], "all-toggles-persist-after-process-restart")
finally:
    # Restore original values through the same host-native controls, including on assertion failure.
    set_states(baseline)

check_states(baseline, "original-values-restored")
tree = snapshot()
up = tree.find('.//node[@content-desc="往上瀏覽"]')
assert up is not None, "Missing host-native up action"
tap(up)
tap(bottom())
check_states(baseline, "native-up-and-reopen")
run("shell", "input", "keyevent", "4")
tap(bottom())
check_states(baseline, "system-back-and-reopen")
# Keep this screenshot local in work/: Maps may retain map context beside settings in landscape.
# Packaging exports the sanitized JSON/log only, never the screenshot or raw UI hierarchy.
(out / "settings-native.png").write_bytes(run("exec-out", "screencap", "-p"))
run("shell", "input", "swipe", "700", "950", "700", "320", "400")
tree = snapshot()
texts = [n.get("text", "") for n in tree.iter("node")]
data = [t for t in texts if "1893" in t]
idle = [t for t in texts if "等待開始導航" in t]
assert data and idle, "Missing real camera-count/idle status on native information rows"
record("native-information-rows", count=data, navigation=idle)
run("shell", "input", "swipe", "700", "320", "700", "950", "400")
check_states(baseline, "restored-settings-final-state")

apk = root / "app/build/outputs/apk/debug/app-debug.apk"
local_sha = hashlib.sha256(apk.read_bytes()).hexdigest()
installed_path = run("shell", "pm", "path", "tw.orstudio.clevermap").decode().strip().removeprefix("package:")
installed_sha = hashlib.sha256(run("exec-out", "cat", installed_path)).hexdigest()
assert installed_sha == local_sha, "Installed APK differs from tested delivery"
pid = run("shell", "pidof", package).decode().strip().split()[0]
logs = run("logcat", "-d", "-v", "brief", "-s", "LSPosedFramework:I", "*:S").decode(errors="replace")
module_logs = [line for line in logs.splitlines() if f"({pid})" in line and "[tw.orstudio.clevermap," in line]
assert any("API 102 native contracts installed" in line for line in module_logs), module_logs
assert any("Native settings context initialized" in line for line in module_logs), module_logs
assert not any("W/" in line or "E/" in line for line in module_logs), module_logs
evidence = {
    "timeAsiaTaipei": datetime.now(timezone(timedelta(hours=8))).isoformat(),
    "apkSha256": local_sha, "installedApkSha256": installed_sha,
    "model": "Nothing Phone (2a) A142", "android": "16 / API 36", "framework": "LSPosed 2.2.1 (7912), API 102",
    "mapsVersion": "26.44.06.1006895251", "mapsVersionCode": 1068856906,
    "authorization": "User explicitly allowed installation and phone settings UI testing on 2026-11-08",
    "result": "passed", "steps": steps, "moduleLogs": module_logs,
    "deviceInstalled": True, "frameworkInjectionVerified": True, "phoneUiVerified": True,
    "navigationStarted": False, "androidAutoPhoneUiVerified": False,
    "unverified": ["navigation route rows", "Android Auto", "theme changes", "rotation/recreation", "user acceptance"],
}
(out / "settings-ui.json").write_text(json.dumps(evidence, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
run("shell", "rm", "/sdcard/clevermap-ui.xml")
print(json.dumps({"result": "passed", "checks": len(steps), "apkSha256": local_sha}, ensure_ascii=False), flush=True)
