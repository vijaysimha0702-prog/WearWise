import com.wearwise.app.ReleaseInfo;
import java.util.*;
class ReleaseInfoTest{
 public static void main(String[] args){
  String sha="a".repeat(64), signer="b".repeat(64);
  Map<String,Object> valid=new HashMap<>(Map.of("versionCode",501L,"versionName","0.5.1","packageName","com.wearwise.mobile","channel","stable","downloadUrl","https://github.com/vijaysimha0702-prog/WearWise/releases/download/stable-501/WearWise.apk","sha256",sha,"signerSha256",signer,"bytes",10000L));
  assert ReleaseInfo.parse(valid,ReleaseInfo.STABLE_PACKAGE,signer).versionCode==501;
  for(var bad:Map.of("downloadUrl","https://evil.example/a.apk","sha256","invalid","signerSha256","c".repeat(64),"channel","preview","packageName","com.wearwise.app","bytes",-1L).entrySet()){
   Map<String,Object> data=new HashMap<>(valid);data.put(bad.getKey(),bad.getValue());try{ReleaseInfo.parse(data,ReleaseInfo.STABLE_PACKAGE,signer);throw new AssertionError(bad.getKey());}catch(IllegalArgumentException expected){}
  }
  try{ReleaseInfo.parse(valid,"com.wearwise.app",signer);throw new AssertionError("preview allowed");}catch(IllegalArgumentException expected){}
  System.out.println("PASS: stable release URL, package, certificate, SHA-256, channel and size validation");
 }
}
