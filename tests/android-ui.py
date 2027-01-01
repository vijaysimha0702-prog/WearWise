"""Smoke the actual installed preview; no login, cloud writes, or real shopping."""
import re, subprocess, time, json, pathlib, xml.etree.ElementTree as ET
meta=json.loads(pathlib.Path("preview/release.json").read_text())
package=meta["packageName"]

def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=35)

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/wearwise.xml")
    return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/wearwise.xml")).iter("node"))

def find(label, scroll=False, exact=True):
    for i in range(12 if scroll else 7):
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
    adb("shell","am","start","-W","-n",package+"/com.wearwise.app.MainActivity")

adb("shell","wm","size","1080x2160")
adb("shell","wm","density","400")
adb("shell","wm","dismiss-keyguard")
launch()
find("WearWise")
click("Add a clothing photo")
enter("Clothing name","Sample%sShirt")
click("Save to wardrobe",scroll=True)
find("Sample Shirt",scroll=True)
click("Match this item",scroll=True)
find("Match Sample Shirt")
click("Save outfit",scroll=True)
find("Sample Shirt outfit",scroll=True)
click("Mark worn today",scroll=True)
find("Worn 1 times",scroll=True)
adb("shell","am","force-stop",package)
launch()
click("Outfits")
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
print("PASS: wardrobe create, outfit matching and persistence, wishlist and purchase tracking")

click("Profile")
find("My account",scroll=True)
find("Check for updates",scroll=True)
if meta["channel"]=="preview":
    click("Check for updates",scroll=True)
    find("Preview update channel")
    click("OK")
print("PASS: account profile and update channel screen")
