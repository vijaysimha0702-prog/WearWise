"""Verify the assembled APK identity and produce the public metadata, no credentials."""
import hashlib, json, os, pathlib, re, subprocess
root=pathlib.Path("out"); apk=root/"WearWise.apk"
assert 0 < apk.stat().st_size <= 100_000_000, "APK exceeds existing stable updater size limit"
bt=pathlib.Path(os.environ["ANDROID_HOME"])/"build-tools"/"35.0.0"
badging=subprocess.check_output([str(bt/"aapt"),"dump","badging",str(apk)],text=True)
m=re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'",badging)
assert m, "Missing APK metadata"
package,code,name=m.groups()
sign=subprocess.check_output([str(bt/"apksigner"),"verify","--verbose","--print-certs",str(apk)],text=True)
certs=re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})",sign)
assert len(certs)==1,"Expected exactly one APK signing certificate"
signer=certs[0].lower()
stable=os.environ.get("WW_STABLE")=="true"
assert package==("com.wearwise.mobile" if stable else "com.wearwise.app")
assert int(code)==int(os.environ["WW_VERSION_CODE"]) and name==os.environ["WW_VERSION_NAME"]
if stable:
 assert signer==os.environ["WEARWISE_SIGNER_SHA256"].lower(),"Unexpected permanent signer"
cfg=pathlib.Path("app/google-services.json")
project=json.loads(cfg.read_text())["project_info"]["project_id"] if stable else ""
if stable:assert project==os.environ["WEARWISE_FIREBASE_PROJECT_ID"],"Unexpected Firebase project"
metadata={"channel":"stable" if stable else "preview","packageName":package,"versionCode":int(code),"versionName":name,"sha256":hashlib.sha256(apk.read_bytes()).hexdigest(),"signerSha256":signer,"bytes":apk.stat().st_size,"firebaseProjectId":project}
if stable: metadata["downloadUrl"]=f"https://github.com/vijaysimha0702-prog/WearWise/releases/download/stable-{code}/WearWise.apk"
(root/"release.json").write_text(json.dumps(metadata,indent=2)+"\n")
print("Verified",package,name,code)
