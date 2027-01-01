package com.wearwise.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import java.util.UUID

/** Explicit authenticated, per-device cloud record synchronization. Never uploads image bytes. */
class CloudSync(private val activity:Activity,private val db:Db){
 private val prefs=activity.getSharedPreferences("wearwise_cloud",Context.MODE_PRIVATE)
 private val app=FirebaseApp.getApps(activity).firstOrNull{it.name=="[DEFAULT]"}
 private val auth=app?.let{FirebaseAuth.getInstance(it)}
 private val firestore=app?.let{FirebaseFirestore.getInstance(it)}
 private var busy=false
 private fun message(s:String){Toast.makeText(activity,s,Toast.LENGTH_LONG).show()}
 private fun deviceId():String=prefs.getString("device_id",null)?:UUID.randomUUID().toString().also{prefs.edit().putString("device_id",it).apply()}
 fun status():String=when{auth==null->"Cloud not configured";auth.currentUser==null->"Local only · sign in to sync";auth.currentUser?.isEmailVerified!=true->"Verify your email before syncing";else->"Cloud account: "+auth.currentUser?.email}
 fun open(){
  if(busy){message("Cloud operation in progress");return}
  val a=auth
  if(a==null){AlertDialog.Builder(activity).setTitle("Cloud setup required").setMessage("This build has no WearWise Firebase configuration. Your wardrobe is safe on this device.").setPositiveButton("OK",null).show();return}
  val u=a.currentUser
  if(u==null){signIn(a);return}
  val options=if(u.isEmailVerified)arrayOf("Sync wardrobe records","Sign out") else arrayOf("Send verification email","Refresh verification status","Sign out")
  AlertDialog.Builder(activity).setTitle("WearWise Cloud").setMessage(status()+"\nOnly structured records sync. Photos remain on this device.").setPositiveButton("Manage"){_,_->AlertDialog.Builder(activity).setItems(options){_,i->
   when(options[i]){
    "Sync wardrobe records"->confirmSync()
    "Send verification email"->u.sendEmailVerification().addOnCompleteListener{message(if(it.isSuccessful)"Check your inbox" else "Unable to send verification email")}
    "Refresh verification status"->u.reload().addOnCompleteListener{if(it.isSuccessful&&a.currentUser?.isEmailVerified==true){message("Email verified");open()}else message("Email verification not yet confirmed")}
    "Sign out"->{if(!busy){a.signOut();message("Signed out. Local records are retained.")}}
   }
  }.show()}.setNegativeButton("Close",null).show()
 }
 private fun signIn(a:FirebaseAuth){
  val layout=LinearLayout(activity).apply{orientation=1;setPadding(32,12,32,12)}
  val email=EditText(activity).apply{hint="Email";inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS}
  val password=EditText(activity).apply{hint="Password";inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD}
  layout.addView(email);layout.addView(password)
  fun submit(register:Boolean){
   if(busy)return
   val e=email.text.toString().trim();val p=password.text.toString()
   if(e.isBlank()||p.length<6){message("Enter email and at least six password characters");return}
   busy=true
   val task=if(register)a.createUserWithEmailAndPassword(e,p) else a.signInWithEmailAndPassword(e,p)
   task.addOnCompleteListener{busy=false;password.text.clear();if(it.isSuccessful){
    if(register)a.currentUser?.sendEmailVerification()
    message(if(register)"Account created. Verify your email." else "Signed in")
    open()
   }else message("Authentication failed. Check your details and try again.")}
  }
  AlertDialog.Builder(activity).setTitle("Sign in to WearWise").setView(layout).setPositiveButton("Sign in"){_,_->submit(false)}.setNeutralButton("Register"){_,_->submit(true)}.setNegativeButton("Cancel",null).show()
 }
 private fun confirmSync(){
  val uid=auth?.currentUser?.uid?:return
  val owner=prefs.getString("owner_uid",null)
  if(owner!=null&&owner!=uid){message("This local wardrobe is linked to another account. Sign in to that account to sync.");return}
  AlertDialog.Builder(activity).setTitle("Sync private wardrobe records?")
   .setMessage("Uploads profiles, clothing metadata, saved outfits, wear history and shopping searches to your authenticated WearWise account. Photos remain local. Only continue if you own these records and have guardian consent for any child profiles.")
   .setPositiveButton("Sync"){_,_->sync(uid)}.setNegativeButton("Cancel",null).show()
 }
 private fun sync(uid:String){
  val a=auth?:return;val store=firestore?:return
  if(busy||a.currentUser?.uid!=uid||a.currentUser?.isEmailVerified!=true)return
  if(prefs.getString("owner_uid",uid)!=uid)return
  busy=true
  val records=try{db.cloudRecords()}catch(e:Exception){busy=false;message("Unable to read local records");return}
  if(records.size>400){busy=false;message("This preview supports syncing up to 400 metadata records per device.");return}
  // Bind this local installation to the first account that approves syncing, even if the network fails.
  if(!prefs.edit().putString("owner_uid",uid).commit()){busy=false;message("Unable to save cloud account binding");return}
  val device=store.collection("users").document(uid).collection("devices").document(deviceId())
  val collection=device.collection("records")
  collection.get(Source.SERVER).addOnCompleteListener{read->
   if(!read.isSuccessful||a.currentUser?.uid!=uid){busy=false;message("Cloud sync could not read records. Check internet and configuration.");return@addOnCompleteListener}
   val existing=read.result.documents
   val keys=records.map{it.first}.toSet()
   val removed=existing.filter{it.id !in keys}
   if(records.size+removed.size+1>450){busy=false;message("Too many changes for a safe preview sync.");return@addOnCompleteListener}
   val batch=store.batch()
   records.forEach{(key,value)->batch.set(collection.document(key),mapOf("kind" to value.getValue("kind"),"values" to value.filterKeys{it!="kind"},"updatedAt" to FieldValue.serverTimestamp()))}
   removed.forEach{batch.delete(it.reference)}
   batch.set(device,mapOf("schema" to 1,"recordCount" to records.size,"syncedAt" to FieldValue.serverTimestamp()))
   batch.commit().addOnCompleteListener{done->busy=false;message(if(done.isSuccessful)"Cloud sync complete: ${records.size} records" else "Cloud sync failed; local records remain intact.")}
  }
 }
}
