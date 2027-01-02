"""Smoke the installed APK; no login, cloud writes, or real shopping."""
import re, subprocess, time, json, pathlib, sys, struct, zlib, xml.etree.ElementTree as ET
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
            s=n.get("text","") or n.get("content-desc","")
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
click("Style finder")
find("From your wishlist")
click("Home")
click("Ask WearWise")
click("Price comparisons")
find("No finished comparisons",exact=False)
adb("shell","input","keyevent","4")
find("Price comparisons")
adb("shell","input","keyevent","4")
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
enter("HTTPS product link from retailer","https://www.amazon.in/dp/B123456789")
enter("Price in rupees (optional)","199")
click("Save item",scroll=True)
find("Sample Shoes",scroll=True)
click("Mark purchased",scroll=True)
find("Marked purchased",scroll=True)
click("Home")
click("Shop")
find("Sample Shoes",scroll=True)
click("View details",scroll=True)
find("Product details")
click("Add my size",scroll=True)
enter("Preferred size","32")
click("Apply",exact=False)
find("My size · 32",scroll=True)
click("Compare prices")
find("Original listing")
find("Buy on Amazon")
find("Size 32",exact=False)
adb("shell","input","keyevent","4")
find("Product details")
click("Add to Bag",scroll=True)
find("Shopping bag")
find("Size 32",exact=False)
find("Qty 1",exact=False)
click("+")
find("Qty 2",exact=False)
click("Compare prices")
find("398",exact=False)
adb("shell","input","keyevent","4")
click("Keep shopping")
find("Product details")
click("Complete the look",scroll=True)
find("Choose a piece",exact=False,scroll=True)
adb("shell","am","force-stop",package)
launch();click("Home");click("Saved shopping items",scroll=True)
find("Sample Shoes",scroll=True);find("Marked purchased",scroll=True)
print("PASS: wardrobe create, outfit matching and persistence, AI Stylist navigation, wishlist and purchase tracking")
click("Shop")
find("Search stores")
find("By photo")
click("Bag")
find("Qty 2",exact=False)
click("Remove")
find("Your bag is empty")
click("Continue shopping")
find("By photo")
assert not any(n.get("text")=="Recent searches" for n in nodes())
click("History")
find("Recent searches")
click("Back to Shop")
click("Advanced filters & retailer links",scroll=True)
find("Shopping searches")
find("Build a search",scroll=True)
find("Use these filters",scroll=True)
click("Use these filters")
find("Choose a retailer",scroll=True)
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


# A synthetic local image exercises real on-device inference and the safe
# uncertain-label fallback without using any private or internet-sourced photo.
def synthetic_png(path):
    w,h=480,640
    def rgb(x,y):
        if 100<x<380 and 100<y<300: return bytes((24,54,100))
        if 195<x<285 and 120<y<280: return bytes((245,245,245))
        if (155<x<220 or 255<x<320) and 300<y<530: return bytes((28,50,90))
        if (140<x<225 or 250<x<335) and 530<y<570: return bytes((245,245,245))
        return bytes((180,190,165))
    data=b"".join(b"\x00"+b"".join(rgb(x,y) for x in range(w)) for y in range(h))
    def chunk(k,v):return struct.pack(">I",len(v))+k+v+struct.pack(">I",zlib.crc32(k+v)&0xffffffff)
    pathlib.Path(path).write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",w,h,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(data))+chunk(b"IEND",b""))
synthetic_png("/tmp/wearwise-ci-outfit.png")
adb("shell","mkdir","-p","/sdcard/Download")
adb("push","/tmp/wearwise-ci-outfit.png","/sdcard/Download/wearwise-ci-outfit.png")
adb("shell","am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file:///sdcard/Download/wearwise-ci-outfit.png")
click("Home")
click("Add a clothing photo")
click("Choose photo from gallery")
try:
    click("wearwise-ci-outfit.png",exact=False)
except AssertionError:
    # DocumentsUI normally has a navigation drawer and Downloads root.
    for drawer in ("Show roots","Open navigation drawer","Navigate up"):
        try:
            click(drawer);break
        except AssertionError:continue
    click("Downloads")
    click("wearwise-ci-outfit.png",exact=False)
find("Your outfit",scroll=True)
click("Search stores with photo",scroll=True)
find("Photo search")
adb("shell","input","keyevent","4")
# The bundled models must return a useful card (a real or manual suggestion).
find("Detected clothing",attempts=30)
find("Piece 1",exact=False,attempts=15)
find("Saved product matches",scroll=True)
find("No identical photo in your saved links.",scroll=True)
find("Which garment should I style?",scroll=True)
assert not any(n.get("text")=="Recommended matching outfit" for n in nodes())
click("Bottom",scroll=True)
adb("shell","input","swipe","520","550","520","1500","420")
find("Confirmed for this photo",scroll=True)
click("Show similar saved products",scroll=True)
find("No more unique saved products in this category.",scroll=True)
find("Link this photo to a product",scroll=True)
click("Teach WearWise",scroll=True)
find("Learned on this device",exact=False,scroll=True)
find("Recommended matching outfit",scroll=True)
find("Shop this style",scroll=True)
find("Amazon",scroll=True)
find("Flipkart",scroll=True)
find("Myntra",scroll=True)
find("Search for similar clothing",scroll=True)
click("Visual search with photo",scroll=True)
find("Share garment photo?")
click("Cancel",exact=False)
print("PASS: photo import, on-device analysis, complementary outfit, retailer options and opt-in visual sharing")
