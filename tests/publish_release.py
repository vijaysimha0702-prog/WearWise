"""Publish only the tested stable APK metadata into the dedicated Firebase project."""
import hashlib,json,os,pathlib,re
import firebase_admin
from firebase_admin import credentials,firestore
apk=pathlib.Path("release/WearWise.apk")
meta=json.loads(pathlib.Path("release/release.json").read_text())
project=os.environ["WEARWISE_FIREBASE_PROJECT_ID"]
assert meta["channel"]=="stable" and meta["packageName"]=="com.wearwise.mobile"
assert meta.pop("firebaseProjectId")==project and project.startswith("wearwise")
assert re.fullmatch(r"[a-z0-9-]+",project)
assert meta["signerSha256"]==os.environ["WEARWISE_SIGNER_SHA256"].lower()
assert hashlib.sha256(apk.read_bytes()).hexdigest()==meta["sha256"] and apk.stat().st_size==meta["bytes"]
assert meta["downloadUrl"]==f"https://github.com/vijaysimha0702-prog/WearWise/releases/download/stable-{meta['versionCode']}/WearWise.apk"
account=json.loads(os.environ["WEARWISE_FIREBASE_RELEASE_SERVICE_ACCOUNT"])
assert account["project_id"]==project,"Release service account must belong to WearWise"
firebase_admin.initialize_app(credentials.Certificate(account),{"projectId":project})
db=firestore.client(); ref=db.collection("releases").document("android")
@firestore.transactional
def publish(tx):
 old=ref.get(transaction=tx)
 if old.exists:
  data=old.to_dict()
  assert data["packageName"]==meta["packageName"] and data["signerSha256"]==meta["signerSha256"],"Existing channel identity differs"
  if data["versionCode"]==meta["versionCode"]:
   assert all(data.get(k)==v for k,v in meta.items()),"Same version has different metadata"
   return
  assert data["versionCode"]<meta["versionCode"],"Refusing rollback"
 tx.set(ref,{**meta,"publishedAt":firestore.SERVER_TIMESTAMP})
publish(db.transaction())
print("WearWise stable release record verified and published")
