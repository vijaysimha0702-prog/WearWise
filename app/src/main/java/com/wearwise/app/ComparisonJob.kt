package com.wearwise.app

import android.app.*
import android.app.job.*
import android.content.*
import android.os.*
import android.net.Uri
import android.widget.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.concurrent.thread
import org.json.JSONObject

class ComparisonJob:JobService(){
    companion object {
        fun schedule(a:Activity,base:String,job:JSONObject,profile:Long){
            val key=job.getString("id")
            require(key.matches(Regex("[A-Za-z0-9_-]+")))
            val extras=PersistableBundle().apply {
                putString("route",base+"/compare/"+key)
                putString("ticket",job.getString("ticket"))
                putLong("profile",profile)
                putLong("until",System.currentTimeMillis()+1750000)
            }
            val info=JobInfo.Builder(key.hashCode() and Int.MAX_VALUE,ComponentName(a,ComparisonJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExtras(extras)
                .setBackoffCriteria(15000L,JobInfo.BACKOFF_POLICY_LINEAR).build()
            check(a.getSystemService(JobScheduler::class.java)!!.schedule(info)==JobScheduler.RESULT_SUCCESS)
            if(Build.VERSION.SDK_INT>=33 && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
                a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"),610)
        }
    }

    private val tasks=mutableMapOf<Int,Thread>()
    override fun onStopJob(params:JobParameters):Boolean{
        tasks.remove(params.jobId)?.interrupt()
        return true
    }
    override fun onStartJob(params:JobParameters):Boolean{
        val id=params.jobId
        val e=params.extras
        val task=thread(start=false){
            var result:String?=null
            try {
                for(i in 0..11){
                    if(System.currentTimeMillis()>e.getLong("until")){
                        result=JSONObject().put("status","failed").toString()
                        break
                    }
                    val c=URL(e.getString("route")!!).openConnection() as HttpsURLConnection
                    val row=try {
                        c.instanceFollowRedirects=false
                        c.connectTimeout=7000; c.readTimeout=8000
                        c.setRequestProperty("Authorization","Bearer "+e.getString("ticket"))
                        if(c.responseCode in listOf(401,410)) JSONObject().put("status","failed")
                        else JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    } finally { c.disconnect() }
                    if(row.getString("status")!="pending"){result=row.toString();break}
                    Thread.sleep(4000)
                }
            } catch(_:InterruptedException){return@thread}
              catch(_:Exception){ /* Reschedule transient connection failures. */ }
            val worker=Thread.currentThread()
            val data=result
            Handler(Looper.getMainLooper()).post {
                if(tasks[id]===worker){
                    tasks.remove(id)
                    if(data!=null) publish(e.getLong("profile"),id,data)
                    jobFinished(params,data==null)
                }
            }
        }
        tasks[id]=task
        task.start()
        return true
    }
    private fun publish(profile:Long,id:Int,data:String){
        val prefs=getSharedPreferences("comparison_"+profile,0)
        val ids=(listOf(id.toString())+prefs.getString("ids","").orEmpty().split(",").filter { it.isNotBlank() }).distinct()
        val edit=prefs.edit().putString("ids",ids.take(10).joinToString(",")).putString(id.toString(),data)
        ids.drop(10).forEach { edit.remove(it) }
        edit.apply()
        val nm=getSystemService(NotificationManager::class.java) ?: return
        if(!nm.areNotificationsEnabled())return
        nm.createNotificationChannel(NotificationChannel("prices","Price comparisons",NotificationManager.IMPORTANCE_DEFAULT))
        val pending=PendingIntent.getActivity(this,id,Intent(this,ComparisonActivity::class.java)
            .putExtra("profile",profile).putExtra("key",id.toString()),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val ready=JSONObject(data).optString("status")=="ready"
        val notice=Notification.Builder(this,"prices").setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle(if(ready) "Price comparison is ready." else "Comparison unavailable")
            .setContentText("Tap to view in WearWise").setAutoCancel(true).setContentIntent(pending).build()
        runCatching { nm.notify(id,notice) }
    }
}

class ComparisonActivity:Activity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val prefs=getSharedPreferences("comparison_"+intent.getLongExtra("profile",-1L),0)
        val key=intent.getStringExtra("key")
        val p=LinearLayout(this).apply { orientation=1; setPadding(36,64,36,50) }
        setContentView(ScrollView(this).apply { addView(p) })
        fun label(s:String,big:Boolean=false){
            p.addView(TextView(this).apply { text=s; textSize=if(big) 22f else 16f; setPadding(0,22,0,12) })
        }
        fun button(s:String,click:()->Unit){
            p.addView(Button(this).apply { text=s; isAllCaps=false; setOnClickListener { click() } })
        }
        button("Back"){finish()}
        label("Price comparisons",true)
        if(key==null){
            val ids=prefs.getString("ids","").orEmpty().split(",").filter { it.isNotBlank() }
            if(ids.isEmpty()) label("No finished comparisons yet. Tap I like this on a product to start.")
            ids.forEach { id->
                val title=JSONObject(prefs.getString(id,"{}")!!).optString("title","Comparison unavailable")
                button(title){startActivity(Intent(this,ComparisonActivity::class.java).putExtras(intent).putExtra("key",id))}
            }
            if(ids.isNotEmpty()) button("Clear comparison history"){prefs.edit().clear().apply();recreate()}
            return
        }
        val data=JSONObject(prefs.getString(key,"{}")!!)
        if(data.optString("status")!="ready"){label("No result available. Try comparing again.");return}
        label(data.getString("title"))
        val original=data.optString("original")
        val price=data.optLong("price_paise",0)
        if(MatchEngine.productKey(original).isNotBlank()){
            button("Buy on "+MatchEngine.retailerForUrl(original)+(if(price>0) " · ₹"+java.math.BigDecimal.valueOf(price,2) else " · check price")){
                runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(original))) }
            }
        }
        label("Prices at search time. Confirm size, stock and final price at the store.")
        for(group in listOf("same","similar")){
            label(if(group=="same") "Same product" else "Similar items · "+data.getString("kind"),true)
            label(if(group=="same") "Matching brand, style and colour · lowest price first" else "Visual alternatives · may differ in style or size")
            val rows=data.getJSONArray(group)
            if(rows.length()==0) label("No matching offers found")
            for(i in 0 until rows.length()){
                val row=rows.getJSONObject(i)
                val url=row.getString("url")
                if(MatchEngine.productKey(url).isBlank())continue
                label(row.getString("name"))
                button("Buy on "+MatchEngine.retailerForUrl(url)+" · ₹"+java.math.BigDecimal.valueOf(row.getLong("price_paise"),2)){
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }
                }
            }
        }
    }
}
