"""Runs the release APK on a connected emulator: adds a server and tries to connect to a closed port.

This passes through the database, navigation and the LDAP layer, the places where R8 could break
something. Usage: smoke.py app.apk
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True, text=True).stdout


def screen():
    try:
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml")).iter("node"))
    except (subprocess.CalledProcessError, ET.ParseError):
        return []  # the screen is still moving


def label(node):
    return node.get("text") or node.get("content-desc") or ""


def fail(message):
    print(f"::error::{message}. On screen: {[label(n) for n in screen() if label(n)]}")
    crash = adb("logcat", "-d", "-b", "crash").strip()
    if crash:
        print("::error::" + crash[-3000:].replace("%", "%25").replace("\n", "%0A"))
    sys.exit(1)


def find(match, what):
    for _ in range(30):
        nodes = [n for n in screen() if match(n)]
        if nodes:
            return nodes
        time.sleep(1)
    fail(f"'{what}' did not appear")


def find_field(name):
    """The input whose own text is followed by the label [name]."""
    for _ in range(30):
        nodes = screen()
        for i, node in enumerate(nodes):
            if node.get("class") == "android.widget.EditText":
                following = [label(n) for n in nodes[i + 1:] if label(n)]
                if name in (label(node), *following[:1]):
                    return node
        time.sleep(1)
    fail(f"Field '{name}' did not appear")


def see(text):
    return find(lambda n: label(n) == text, text)[0]


def tap(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def fill(name, value):
    # The keyboard covers the lower fields.
    if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1)

    tap(find_field(name))
    adb("shell", "input", "text", value)


adb("install", sys.argv[1])
adb("shell", "am", "start", "-W", "-n", "com.adm.lite/.MainActivity")
see("No servers yet")

tap(see("Add Server"))
see("Save")
fields = {"Server Name": "Smoke", "Host": "10.0.2.2", "Base DN": "DC=corp,DC=local", "Login": "admin@corp.local"}
for name, value in fields.items():
    fill(name, value)
    see(value)
tap(see("Save"))

see("Edit Server")  # only the list has it; the closing editor also shows "Smoke"
tap(see("Smoke"))
see("Disconnected")
fill("Password", "secret")
adb("shell", "input", "keyevent", "KEYCODE_ENTER")
see("Network error. Check connectivity and server address")
print("Smoke test passed")
