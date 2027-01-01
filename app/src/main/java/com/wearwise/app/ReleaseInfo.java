package com.wearwise.app;
import java.util.Map;
public final class ReleaseInfo {
 public final long versionCode,bytes;
 public final String versionName,packageName,url,sha256,signerSha256;
 private ReleaseInfo(long versionCode,String versionName,String packageName,String url,String sha256,String signerSha256,long bytes){this.versionCode=versionCode;this.versionName=versionName;this.packageName=packageName;this.url=url;this.sha256=sha256;this.signerSha256=signerSha256;this.bytes=bytes;}
 public static final String STABLE_PACKAGE="com.wearwise.mobile";
 public static ReleaseInfo parse(Map<String,?> data,String installedPackage,String installedSigner){
  if(!STABLE_PACKAGE.equals(installedPackage)||!installedPackage.equals(data.get("packageName")))throw new IllegalArgumentException("Wrong update channel");
  if(!"stable".equals(data.get("channel")))throw new IllegalArgumentException("Wrong release channel");
  long code=integer(data,"versionCode"),bytes=integer(data,"bytes");
  String name=string(data,"versionName"),url=string(data,"downloadUrl"),hash=string(data,"sha256"),signer=string(data,"signerSha256");
  if(code<1||code>Integer.MAX_VALUE||bytes<1||bytes>100_000_000L||!name.matches("[0-9A-Za-z._-]{1,40}")||!hash.matches("[0-9a-f]{64}")||!signer.matches("[0-9a-f]{64}")||!signer.equals(installedSigner))throw new IllegalArgumentException("Invalid release identity");
  String expected="https://github.com/vijaysimha0702-prog/WearWise/releases/download/stable-"+code+"/WearWise.apk";
  if(!expected.equals(url))throw new IllegalArgumentException("Unexpected APK URL");
  return new ReleaseInfo(code,name,installedPackage,url,hash,signer,bytes);
 }
 private static long integer(Map<String,?> map,String key){Object v=map.get(key);if(!(v instanceof Long)&&!(v instanceof Integer))throw new IllegalArgumentException("Invalid "+key);return ((Number)v).longValue();}
 private static String string(Map<String,?> map,String key){Object v=map.get(key);if(!(v instanceof String))throw new IllegalArgumentException("Invalid "+key);return (String)v;}
}
