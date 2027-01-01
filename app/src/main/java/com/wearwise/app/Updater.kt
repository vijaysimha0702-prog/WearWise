package com.wearwise.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.security.MessageDigest

class Updater(private val activity:Activity){
 private var checking=false
 private var pending:Pair<File,ReleaseInfo>?=null
 private val manager=activity.packageManager
 private val current get()=manager.getPackageInfo(activity.packageName,PackageManager.GET_SIGNING_CERTIFICATES)
 fun version()=current.versionName ?: "Unknown"
 fun channel()=if(activity.packageName==ReleaseInfo.STABLE_PACKAGE)"Stable update channel" else "Preview · separate from stable"
 private fun message(s:String)=Toast.makeText(activity,s,Toast.LENGTH_LONG).show()
 private fun sha(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 private fun signer(info:PackageInfo):String?=info.signingInfo?.apkContentsSigners?.singleOrNull()?.toByteArray()?.let{sha(it)}
 fun check(){
  if(checking)return
  if(activity.packageName!=ReleaseInfo.STABLE_PACKAGE){
   AlertDialog.Builder(activity).setTitle("Preview update channel").setMessage("This preview cannot install a permanently signed stable APK as an update. Keep your preview and its data. The stable edition will install separately when available.").setPositiveButton("OK",null).show();return
  }
  val app=FirebaseApp.getApps(activity).firstOrNull{it.name=="[DEFAULT]"}
  val installedSigner=signer(current)
  if(app==null||installedSigner==null){message("Update configuration is not available");return}
  checking=true;message("Checking for updates…")
  FirebaseFirestore.getInstance(app).collection("releases").document("android").get(Source.SERVER).addOnCompleteListener{task->
   checking=false
   if(activity.isFinishing||activity.isDestroyed)return@addOnCompleteListener
   if(!task.isSuccessful){message("Could not check Firebase. Try again when online.");return@addOnCompleteListener}
   val data=task.result.data
   if(data==null){message("No stable release is published yet");return@addOnCompleteListener}
   val info=runCatching{ReleaseInfo.parse(data,activity.packageName,installedSigner)}.getOrElse{message("Update record failed validation");return@addOnCompleteListener}
   if(info.versionCode<=current.longVersionCode){message("You're up to date");return@addOnCompleteListener}
   AlertDialog.Builder(activity).setTitle("WearWise ${info.versionName} available").setMessage("Download the verified update (${(info.bytes+1048575)/1048576} MB). Android will ask before installing. Existing app data is retained.").setNegativeButton("Later",null).setPositiveButton("Download"){_,_->download(info)}.show()
  }
 }
 private fun download(info:ReleaseInfo){
  if(checking)return
  checking=true;message("Downloading verified APK…")
  Thread{
   val dir=File(activity.cacheDir,"updates").apply{mkdirs()}
   val file=File(dir,"WearWise-${info.versionCode}.apk")
   val temporary=File(dir,"WearWise-${info.versionCode}.part")
   val result=runCatching{
    var target=URL(info.url)
    var redirects=0
    while(true){
     require(target.protocol=="https"&&target.userInfo==null&&(target.port==-1||target.port==443)&&target.host in setOf("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com"))
     val c=target.openConnection() as HttpsURLConnection
     try{
      c.instanceFollowRedirects=false;c.connectTimeout=15000;c.readTimeout=25000
      val status=c.responseCode
      if(status in 300..399){require(++redirects<=5);target=URL(target,c.getHeaderField("Location")?:error("Missing redirect"));continue}
      require(status==200)
      val digest=MessageDigest.getInstance("SHA-256");var count=0L
      c.inputStream.use{input->temporary.outputStream().use{out->val buffer=ByteArray(65536);while(true){val n=input.read(buffer);if(n<0)break;count+=n;require(count<=info.bytes);digest.update(buffer,0,n);out.write(buffer,0,n)}}}
      require(count==info.bytes&&digest.digest().joinToString(""){"%02x".format(it)}==info.sha256)
      break
     }finally{c.disconnect()}
    }
    require(temporary.renameTo(file))
    verify(file,info)
   }
   temporary.delete()
   if(result.isFailure)file.delete()
   activity.runOnUiThread{
    checking=false
    if(activity.isFinishing||activity.isDestroyed)return@runOnUiThread
    if(result.isFailure){message("Download or signature verification failed. Nothing installed.");return@runOnUiThread}
    pending=file to info;install()
   }
  }.start()
 }
 private fun verify(file:File,info:ReleaseInfo){
  val archive=manager.getPackageArchiveInfo(file.absolutePath,PackageManager.GET_SIGNING_CERTIFICATES)?:error("Unreadable APK")
  require(archive.packageName==activity.packageName&&archive.longVersionCode==info.versionCode&&archive.longVersionCode>current.longVersionCode&&signer(archive)==signer(current)&&signer(archive)==info.signerSha256)
 }
 private fun install(){
  val (file,info)=pending?:return
  if(runCatching{verify(file,info)}.isFailure){pending=null;file.delete();message("Update is not compatible");return}
  if(!manager.canRequestPackageInstalls()){
   AlertDialog.Builder(activity).setTitle("Allow WearWise to request an update install").setMessage("Android requires your approval to install an app update from WearWise. You can turn this setting off again afterward.").setNegativeButton("Later",null).setPositiveButton("Open settings"){_,_->try{activity.startActivityForResult(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.packageName)),987)}catch(e:Exception){message("Installation permission unavailable")}}.show();return
  }
  try{val uri=FileProvider.getUriForFile(activity,activity.packageName+".updates",file)
   activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
   pending=null
  }catch(e:Exception){message("Android installer unavailable")}
 }
 fun onActivityResult(requestCode:Int){if(requestCode==987&&manager.canRequestPackageInstalls())install()}
}
