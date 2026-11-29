"""Package a verified local prototype without target APKs, caches, device data or keys."""
import hashlib
import json
import shutil
import xml.etree.ElementTree as ET
import zipfile
from datetime import datetime, timedelta, timezone
from pathlib import Path

root = Path(__file__).resolve().parents[1]
assert "versionName '0.1.0-prototype'" in (root / "app/build.gradle").read_text(), "Historical 0.1 packager: use package_v02.py for 0.2"
version = "0.1.0-prototype"
delivery = root / "dist" / version
evidence = delivery / "verification"
evidence.mkdir(parents=True, exist_ok=True)
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest()

tests = ET.parse(root / "app/build/test-results/testDebugUnitTest/TEST-tw.orstudio.clevermap.RouteMatcherTest.xml").getroot()
assert tests.attrib["tests"] == "12" and tests.attrib["failures"] == "0" and tests.attrib["errors"] == "0"
lint = root / "app/build/reports/lint-results-debug.txt"
assert "No issues found." in lint.read_text(encoding="utf-8")
host = root / "work/analysis/host-verification.txt"
assert "PASS 101 production reflection/native DEX assertions" in host.read_text(encoding="utf-8-sig")
apk_check = root / "work/analysis/apk-verification.txt"
assert "PASS 96 APK packaging assertions" in apk_check.read_text(encoding="utf-8-sig")
build = root / "work/build-prototype-delivery.log"
assert "BUILD SUCCESSFUL" in build.read_text(encoding="utf-8-sig")

apk = delivery / f"CleverMap-{version}-debug.apk"
shutil.copyfile(root / "app/build/outputs/apk/debug/app-debug.apk", apk)
device_path = root / "work/device/settings-ui.json"
device = json.loads(device_path.read_text(encoding="utf-8")) if device_path.exists() else None
if device:
    assert device["result"] == "passed" and device["apkSha256"] == sha(apk)
    assert device["installedApkSha256"] == sha(apk)
    assert device.get("visualInspection", {}).get("titleContrastReadable") is True
    shutil.copyfile(device_path, evidence / "settings-ui.json")
    shutil.copyfile(root / "work/device-settings-smoke.log", evidence / "device-settings-smoke.log")
for source in [host, apk_check, lint, build,
               root / "work/analysis/apk-signature.txt", root / "work/analysis/apk-manifest.txt",
               root / "app/build/test-results/testDebugUnitTest/TEST-tw.orstudio.clevermap.RouteMatcherTest.xml"]:
    shutil.copyfile(source, evidence / source.name)

record = {
    "version": version,
    "timeAsiaTaipei": datetime.now(timezone(timedelta(hours=8))).isoformat(),
    "package": "tw.orstudio.clevermap",
    "apkSha256": sha(apk), "apkBytes": apk.stat().st_size,
    "frameworkApi": 102, "mapsVersion": "26.44.06.1006895251", "mapsVersionCode": 1068856906,
    "tests": {key: int(tests.attrib[key]) for key in ("tests", "failures", "errors")},
    "lint": {"errors": 0, "warnings": 0},
    "hostDexAssertions": 101, "apkAssertions": 96,
    "cameraCount": 1893,
    "data": json.loads((root / "app/src/main/assets/camera-source.json").read_text(encoding="utf-8")),
    "deviceInstalled": bool(device), "frameworkInjectionVerified": bool(device),
    "phoneUiVerified": bool(device), "phoneUiScope": "settings only",
    "deviceEvidence": device, "androidAutoPhoneUiVerified": False,
    "voiceImplemented": False, "headUnitMapImplemented": False,
    "todoist": {"project": "6hGgFXg25p8QJmxr", "section": "6hx2x86chpwrxj5J",
                "parent": "6hx2x9Q3VcrCc6Rr", "analysis": "6hx2xFRxCQPXq23J",
                "implementation": "6hx2xFc6hJ59gvMJ", "verification": "6hx2xFXFjmPmrqXJ",
                "manual": "6hx2xFQRvW3cHpxr", "deviceUi": "6hx36vwrWHv5vQpr"},
    "threadId": "01a1bb1b-0d24-7290-a13b-6aa93700262e",
}
report_dir = root / "docs/verification"
report_dir.mkdir(parents=True, exist_ok=True)
(report_dir / "prototype-0.1.0.json").write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
phone_status = ("已獲使用者明確授權並安裝到 Nothing Phone (2a) A142 / Android 16 / API36；框架 LSPosed 2.2.1 (7912)，API 102。"
    "實際 Maps 26.44.06.1006895251/code1068856906。13 個 UI 檢查點通過：中文入口位於貢獻右側且沒有重複、原生分類與三個開關、全關後完全重開 Maps 仍保存、原值全開還原、原生返回與系統返回後重開、1893 筆公告資料及等待導航狀態。"
    "讀回已安裝 APK 與交付 SHA-256 一致；目前程序框架日誌載入成功、沒有 CleverMap W/E。"
    "另已目視核對目前橫向／深色設定頁的文字與開關；移除不屬於此原生設定頁的 allowNightMode 旗標後，標題對比正常。"
    "這是代理的設定 UI 驗證，使用者人工驗收仍獨立保持未完成。最小證據見 settings-ui.json、device-settings-smoke.log。"
    if device else "尚未安裝或執行實機設定 UI 驗證。")
report = f"""# CleverMap 0.1.0 原型驗證

時間：{record['timeAsiaTaipei']}。

交付 APK：`CleverMap-{version}-debug.apk`，{record['apkBytes']} bytes；SHA-256：`{record['apkSha256']}`。

## 已驗證

- 本機離線 Android 建置成功，使用官方 API 102.0.0 compileOnly 依賴。
- 12 項 JVM 路線比對測試通過，失敗／錯誤皆 0；包括線段中間點、平行道路閾值、反向、未知方向、雙向、折返、排序、端點與重複頂點。
- lint 0 錯誤、0 警告。
- 101 項 production 反射／原始 Maps DEX 契約斷言通過。
- 96 項 APK 封裝斷言通過：API102 metadata、Maps-only scope、未打包框架 API、無 legacy entry、無 Activity／launcher／service／receiver／provider／要求權限。
- APK v2 debug 簽章驗證通過；這是測試簽章，未作正式發布。
- 1893 筆警政署公告資料與正規化快照雜湊一致；只移除一列中文欄位說明，未將其算入點位。
- 源碼封裝不含目標 Maps APK、反編譯結果、快取、裝置私有資料或金鑰。

## 手機設定實測

{phone_status}

## 尚未驗證與未實作

本次沒有啟動導航，也沒有接入 Android Auto。真實路線擷取、導航步驟相機資訊列、改道／取消導航、Android Auto 手機明細、主題切換及旋轉重建仍待實機驗證。設定 UI 成功不能替代這些測試。

語音播報與 Android Auto 車機地圖圖層尚未實作。點位為單一公告資料集快照，並非全台所有公告完整核對；30公尺幾何與方向初篩不能確認相同道路、車道或高架層。資訊列顯示相對路線起點距離，未宣稱即時車前距離。

目前只核對 Maps 26.44.06.1006895251/code1068856906，不宣稱其他版本、裝置或車機已相容。

首輪建置的 lint 本機路徑格式錯誤已修正；另靜態驗證抓到 R8 移除原生子類別建構子的問題，已改用 API102 newInstanceSpecial，重新建置與驗證成功。原始失敗紀錄留在 work/，沒有以跳過檢查處理。

實機另外修正繁體中文資源為 Hant 語系，並從 Maps 元件的組態選擇模組文字。以套件名稱建立模組 Context 被 Android 套件可見性阻擋的嘗試已撤回，保留以框架 ApplicationInfo 載入資源的可用方式；未要求修改系統或宿主套件可見性。

## 待驗收

[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr) 保持未完成，僅使用者勾選。[工程父任務](https://app.todoist.com/app/task/6hx2x9Q3VcrCc6Rr) 與[手機設定自動驗證](https://app.todoist.com/app/task/6hx36vwrWHv5vQpr) 沿用原 IDs；實機導航與 Auto 不列入已通過項目。
"""
(report_dir / "prototype-0.1.0.md").write_text(report, encoding="utf-8")
shutil.copyfile(report_dir / "prototype-0.1.0.json", evidence / "prototype-0.1.0.json")
shutil.copyfile(report_dir / "prototype-0.1.0.md", evidence / "prototype-0.1.0.md")

source_files = [root / name for name in [".gitignore", "AGENTS.md", "README.md", "settings.gradle",
    "build.gradle", "gradle.properties", "gradlew", "gradlew.bat", "build.ps1", "app/build.gradle"]]
for directory in ["app/src", "gradle", "tools", "docs"]:
    source_files.extend(path for path in (root / directory).rglob("*") if path.is_file() and "__pycache__" not in path.parts)
source_files = sorted(set(source_files))
archive = delivery / f"CleverMap-{version}-source.zip"
with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as output:
    for path in source_files:
        output.write(path, path.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as output:
    assert len(output.namelist()) == len(source_files)
    for path in source_files:
        assert output.read(path.relative_to(root).as_posix()) == path.read_bytes()

(delivery / "SHA256SUMS.txt").write_text(
    "\n".join(f"{sha(path)}  {path.name}" for path in [apk, archive]) + "\n", encoding="utf-8")
tracking = {"workId": "clevermap-phone-prototype-v1", "stage": "settings-ui-tested-manual-navigation-auto-pending" if device else "built-awaiting-device-authorization",
            "record": record, "sourceFilesVerified": len(source_files), "sourceZipSha256": sha(archive)}
(root / "work/tracking.json").write_text(json.dumps(tracking, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(json.dumps({"apk": str(apk), "source": str(archive), "sha256": sha(apk),
                  "sourceFilesVerified": len(source_files)}, ensure_ascii=False))
