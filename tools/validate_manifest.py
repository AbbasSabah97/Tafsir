#!/usr/bin/env python3
"""Validate Android manifest XML and required prayer reminder declarations."""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

path = Path(__file__).resolve().parents[1] / "app/src/main/AndroidManifest.xml"
try:
    root = ET.parse(path).getroot()
except ET.ParseError as exc:
    print(f"AndroidManifest.xml is not valid XML: {exc}", file=sys.stderr)
    raise SystemExit(1)

ns = "{http://schemas.android.com/apk/res/android}"
permissions = {node.get(ns + "name") for node in root.findall("uses-permission")}
required_permissions = {
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.SCHEDULE_EXACT_ALARM",
}
missing = required_permissions - permissions
if missing:
    raise SystemExit("Missing manifest permissions: " + ", ".join(sorted(missing)))

app = root.find("application")
if app is None:
    raise SystemExit("Missing application element")
receivers = {
    node.get(ns + "name"): node
    for node in app.findall("receiver")
}
for name in (".prayer.PrayerReminderReceiver", ".prayer.PrayerRescheduleReceiver"):
    if name not in receivers:
        raise SystemExit(f"Missing receiver declaration: {name}")

actions = {
    action.get(ns + "name")
    for action in receivers[".prayer.PrayerRescheduleReceiver"].findall("./intent-filter/action")
}
required_actions = {
    "android.intent.action.BOOT_COMPLETED",
    "android.intent.action.TIME_SET",
    "android.intent.action.TIMEZONE_CHANGED",
    "android.intent.action.MY_PACKAGE_REPLACED",
    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
}
if required_actions - actions:
    raise SystemExit("Missing reschedule actions: " + ", ".join(sorted(required_actions - actions)))

print("ANDROID MANIFEST VALIDATION PASSED")
