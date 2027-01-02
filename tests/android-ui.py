"""Smoke the installed APK; no login, cloud writes, or real shopping."""
import re, subprocess, time, json, pathlib, sys, xml.etree.ElementTree as ET
meta=json.loads(pathlib.Path("preview/release.json").read_text())
package=meta["packageName"]

def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=35)

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/wearwise.xml")
    return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/wearwise.xml")).iter("node"))

def report_failure(kind, value, tb):
    try:
        print("Foreground:", "\n".join(x.strip() for x in adb("shell", "dumpsys", "activity", "activities").decode(errors="replace").splitlines() if "topResumedActivity" in x or "mResumedActivity" in x))
        print("Process:", adb("shell", "pidof", package).decode(errors="replace"))
    except Exception as exc:
        print("Process diagnostic unavailable:", type(exc).__name__)
    try:
        print("Crash buffer:", adb("logcat", "-b", "crash", "-d", "-t", "150").decode(errors="replace"))
        print("Visible UI labels:", [n.get("text") for n in nodes() if n.get("text")])
    except Exception as exc:
        print("Additional diagnostic unavailable:", type(exc).__name__)
    sys.__excepthook__(kind, value, tb)

sys.excepthook=report_failure

def find(label, scroll=False, exact=True, attempts=None):
    for i in range(attempts or (12 if scroll else 7)):
        time.sleep(0.65)
        for n in nodes():
            s=n.get("text","")
            if (s == label if exact else label.lower() in s.lower()):
                bounds=list(map(int,re.findall(r"\d+",n.get("bounds",""))))
                if len(bounds)==4 and bounds[2]>bounds[0] and bounds[3]>bounds[1]: return bounds
        if scroll: adb("shell","input","swipe","520","1500","520","550","420")
    raise AssertionError("UI control missing: "+label)

def click(label,scroll=False,exact=True):
    x,y,u,v=find(label,scroll,exact)
    adb("shell","input","tap",str((x+u)//2),str((y+v)//2))

def enter(label,value,scroll=False):
    click(label,scroll)
    adb("shell","input","text",value)
    adb("shell","input","keyevent","4")

def launch():
    result=adb("shell","am","start","-W","-n",package+"/com.wearwise.app.MainActivity").decode(errors="replace")
    print("Launch:", result)
    assert "Error:" not in result and "Status: timeout" not in result, "Android activity launch failed"

adb("shell","wm","size","1080x2160")
adb("shell","wm","density","400")
adb("shell","wm","dismiss-keyguard")
launch()
find("WearWise", attempts=20)
click("Add a clothing photo")
enter("Clothing name","Sample%sShirt")
click("Save to wardrobe",scroll=True)
find("Sample Shirt",scroll=True)
click("Match this item",scroll=True)
find("Match Sample Shirt")
find("Outfit overview",scroll=True)
find("Colour harmony:",scroll=True,exact=False)
click("Save outfit",scroll=True)
find("Sample Shirt outfit",scroll=True)
click("Mark worn today",scroll=True)
find("Worn 1 times",scroll=True)
adb("shell","am","force-stop",package)
launch()
click("AI Stylist")
find("Choose a starting piece",scroll=True)
find("Style Sample Shirt",scroll=True)
click("Home")
click("Outfits",scroll=True)
find("Sample Shirt outfit",scroll=True)
find("Worn 1 times",scroll=True)
click("Home")
click("Saved shopping items",scroll=True)
enter("Item description","Sample%sShoes")
enter("HTTPS product link from retailer","https://www.amazon.in/dp/sample")
enter("Price in rupees (optional)","199")
click("Save item",scroll=True)
find("Sample Shoes",scroll=True)
click("Mark purchased",scroll=True)
find("Marked purchased",scroll=True)
adb("shell","am","force-stop",package)
launch();click("Home");click("Saved shopping items",scroll=True)
find("Sample Shoes",scroll=True);find("Marked purchased",scroll=True)
print("PASS: wardrobe create, outfit matching and persistence, AI Stylist navigation, wishlist and purchase tracking")
click("Shop")
find("Shopping searches")
find("Use these filters",scroll=True)
click("Use these filters")
# The filter builds a local query; do not launch a retailer or purchase.
click("Home")

click("Profile")
find("My account",scroll=True)
find("Check for updates",scroll=True)
if meta["channel"]=="preview":
    click("Check for updates",scroll=True)
    find("Preview update channel")
    click("OK")
else:
    find("Stable update channel", scroll=True, exact=False)
    find("Local only · sign in to sync", scroll=True)
print("PASS: account profile and update channel screen")

