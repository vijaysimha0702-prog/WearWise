package com.wearwise.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.InputType
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/** Explicitly started, single-user photo search session. Credentials stay in memory. */
class LookSearch(private val a:Activity, private val db:Db, private val profile:Long, private val photo:Bitmap?=null) {
    private var base=""
    private var token=""
    private var path=""
    private val images=Executors.newFixedThreadPool(3)
    private val seen=mutableMapOf<String,MutableSet<String>>()
    private fun panel()=LinearLayout(a).apply { orientation=LinearLayout.VERTICAL; setPadding(28,12,28,12) }
    private fun LinearLayout.label(s:String) = addView(TextView(a).apply { text=s; textSize=17f })
    private fun LinearLayout.field(title:String,s:String="")=EditText(a).also {
        it.hint=title; it.contentDescription=title; it.setSingleLine(); it.setText(s); addView(it)
    }
    private fun LinearLayout.action(title:String, run:()->Unit) {
        addView(Button(a).apply { text=title; isAllCaps=false; setOnClickListener { run() } })
    }
    private fun dialog(title:String,p:LinearLayout)=AlertDialog.Builder(a).setTitle(title)
        .setView(ScrollView(a).apply { addView(p) }).setNegativeButton("Close",null).show()
    private fun message(s:String)=Toast.makeText(a,s,Toast.LENGTH_LONG).show()
    private fun alive()=!a.isFinishing && !a.isDestroyed

    fun compare(url:String){
        if(MatchEngine.productKey(url).isBlank()){message("Use a direct retailer product link");return}
        fun submit(){
            val payload=JSONObject().put("url",url).toString().toByteArray()
            thread {
                val result=runCatching {
                    val job=call("/compare",payload)
                    a.runOnUiThread {
                        runCatching { ComparisonJob.schedule(a,base,job,profile) }
                            .onSuccess { message("Comparing prices in the background") }
                            .onFailure { message("Could not schedule comparison") }
                    }
                }
                result.onFailure { e-> a.runOnUiThread { message(if(e is IllegalStateException) e.message.orEmpty() else "Could not start comparison") } }
            }
        }
        if(base.isNotBlank() && token.isNotBlank()) submit()
        else connect("Compare prices","Send the product link to your trusted WearWise server. Check results later in Ask WearWise.","Start comparison"){submit()}
    }

    fun research(url:String,reviews:List<String>,done:(JSONObject)->Unit){
        connect("Product research","Send this link and any pasted reviews to your trusted server. With no pasted reviews, the server requests store data using the product ID.","Ask WearWise"){
            val data=JSONObject().put("url",url).put("reviews",JSONArray(reviews))
            request("Checking reviews and offers",{call("/research",data.toString().toByteArray())},done)
        }
    }

    private fun connect(title:String,notice:String,button:String,ready:()->Unit){
        val prefs=a.getSharedPreferences("look_server",0)
        val p=panel()
        p.label(notice)
        val host=p.field("HTTPS server",prefs.getString("url","").orEmpty())
        val pass=p.field("Private access code").apply {
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSaveEnabled=false
        }
        val setup=dialog(title,p)
        p.action(button){
            base=host.text.toString().trim().trimEnd('/')
            val u=runCatching { URL(base) }.getOrNull()
            token=pass.text.toString().trim()
            if(u==null || u.protocol!="https" || u.host.isBlank() || u.userInfo!=null || u.query!=null || u.ref!=null || token.length<24){
                message("Enter your HTTPS server and access code")
            } else {
                setup.dismiss()
                ready()
            }
        }
    }

    fun start(){
        val photo=photo ?: return
        connect("Photo search","Upload a compressed photo to your trusted WearWise server for detection. Search sends the selected crop and details to its shopping provider. The server keeps the photo in memory for up to 10 minutes.","Upload and detect"){
                request("Detecting garments",{
                    val scale=minOf(1.0,1500.0/maxOf(photo.width,photo.height))
                    val small=Bitmap.createScaledBitmap(photo,maxOf(1,(photo.width*scale).toInt()),maxOf(1,(photo.height*scale).toInt()),true)
                    val out=ByteArrayOutputStream()
                    check(small.compress(Bitmap.CompressFormat.JPEG,85,out))
                    call("/looks",out.toByteArray(),"image/jpeg")
                }) { response ->
                    val id=response.getString("id")
                    require(id.matches(Regex("[A-Za-z0-9_-]+")))
                    path="/looks/"+id
                    a.getSharedPreferences("look_server",0).edit().putString("url",base).apply()
                    review(response.getJSONArray("items"))
                }
        }
    }

    private fun call(route:String,data:ByteArray?,mime:String="application/json"):JSONObject {
        val c=URL(base+route).openConnection() as HttpsURLConnection
        try {
            c.instanceFollowRedirects=false
            c.connectTimeout=12000; c.readTimeout=100000
            c.setRequestProperty("Authorization","Bearer "+token)
            c.requestMethod=if(data==null) "DELETE" else "POST"
            if(data!=null){
                c.doOutput=true
                c.setRequestProperty("Content-Type",mime)
                c.outputStream.use { it.write(data) }
            }
            if(c.responseCode !in 200..299){
                val detail=runCatching { JSONObject(c.errorStream.bufferedReader().use { it.readText() }).optString("detail") }.getOrNull()
                throw IllegalStateException(detail?.take(140) ?: "Server error "+c.responseCode)
            }
            return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }

    private fun request(title:String, work:()->JSONObject, done:(JSONObject)->Unit){
        val wait=AlertDialog.Builder(a).setTitle(title).setView(ProgressBar(a)).setNegativeButton("Cancel",null).show()
        thread {
            val result=runCatching(work)
            a.runOnUiThread {
                if(alive() && wait.isShowing){
                    wait.dismiss()
                    try { done(result.getOrThrow()) }
                    catch(e:Exception){ message(if(e is IllegalStateException) e.message.orEmpty() else "Could not complete search. Check your server and connection.") }
                }
            }
        }
    }

    private fun review(items:JSONArray){
        val photo=photo ?: return
        val p=panel()
        p.label("Check the type and colour before searching.")
        for(i in 0 until items.length()){
            val item=items.getJSONObject(i)
            val box=item.getJSONArray("box")
            val w=photo.width; val h=photo.height
            val r=MatchEngine.clampCrop(w,h,box.getDouble(0).toFloat()*w,box.getDouble(1).toFloat()*h,
                box.getDouble(2).toFloat()*w,box.getDouble(3).toFloat()*h) ?: continue
            p.addView(ImageView(a).apply {
                setImageBitmap(Bitmap.createBitmap(photo,r[0],r[1],r[2]-r[0],r[3]-r[1]))
                adjustViewBounds=true; maxHeight=420
            })
            val audience=item.getString("audience")
            p.label(item.getString("pattern")+" · "+audience)
            val kind=p.field("Type",item.getString("type"))
            val shade=p.field("Colour",item.getString("colour"))
            fun confirm(complete:Boolean){
                val t=kind.text.toString().trim()
                val c=shade.text.toString().trim()
                if(t.isBlank() || c.isBlank()) message("Enter type and colour")
                else if(complete) style(i,t,c,audience) else search(i,t,c)
            }
            p.action("Find this item"){confirm(false)}
            p.action("Complete the look"){confirm(true)}
        }
        dialog("Review clothing",p).setOnDismissListener {
            images.shutdownNow()
            thread { runCatching { call(path,null) } }
        }
    }

    private fun category(t:String):String {
        val simple=t.lowercase().substringAfterLast(' ')
        return if(simple=="chinos") "Bottom" else MatchEngine.categoryForLabel(simple)
    }
    private fun style(i:Int,t:String,c:String,audience:String){
        val cat=category(t)
        if(cat.isBlank()){message("Choose a clothing type such as shirt, trousers or shoes");return}
        val p=panel()
        val owned=db.rows("SELECT * FROM garments WHERE profile_id=?",profile.toString())
        val group=when(audience){"menswear"->"Men"; "womenswear"->"Women"; else->""}
        val shade=c.lowercase().replaceFirstChar { it.uppercase() }
        for(piece in MatchEngine.styleSuggestions(cat,shade,group,"Casual","")){
            val best=owned.filter { it["category"]==piece.category && MatchEngine.score(shade,it["color"].orEmpty())>=72 }
                .maxByOrNull { if(it["color"].equals(piece.color,true)) 100 else MatchEngine.score(shade,it["color"].orEmpty()) }
            if(best!=null) p.label("In your wardrobe · "+best["color"]+" "+best["name"])
            else p.action("Search for "+piece.title()){search(i,piece.name,piece.color,true)}
        }
        dialog("Complete the look",p)
    }
    private fun search(i:Int,t:String,c:String,extra:Boolean=false,more:Boolean=false){
        val used=seen.getOrPut(listOf(i,t.lowercase(),c.lowercase(),extra).toString()){mutableSetOf()}
        val query=JSONObject().put("index",i).put("type",t).put("colour",c)
            .put("complement",extra).put("similar",more).put("exclude",JSONArray(if(more) used.takeLastIds() else emptyList<String>()))
        request("Searching stores",{call(path+"/search",query.toString().toByteArray())}) { response ->
            val rows=response.getJSONArray("products")
            val products=(0 until rows.length()).map { rows.getJSONObject(it) }.filter {
                val key=MatchEngine.productKey(it.getString("url"))
                key.isNotEmpty() && key==it.getString("id") && (!more || key !in used)
            }.distinctBy { it.getString("id") }
            products.forEach { used.add(it.getString("id")) }
            results(products,t,c,more){search(i,t,c,extra,true)}
        }
    }
    private fun Set<String>.takeLastIds()=toList().takeLast(500)
    private fun sizes(row:JSONObject):List<String>{
        val data=row.optJSONArray("sizes") ?: return emptyList()
        return (0 until data.length()).map { data.getString(it) }
    }
    private fun results(rows:List<JSONObject>,t:String,c:String,more:Boolean,next:()->Unit){
        val p=panel()
        val cards=panel()
        if(rows.isEmpty()) p.label("No matching products found.")
        else {
            fun filter(title:String,options:List<String>)=Spinner(a).also {
                it.adapter=ArrayAdapter(a,android.R.layout.simple_spinner_dropdown_item,listOf(title)+options.distinct())
                it.contentDescription=title; p.addView(it)
            }
            val store=filter("All stores",rows.map { it.getString("store") })
            val colour=filter("All colours",rows.map { it.getString("colour") })
            val options=rows.flatMap { sizes(it) }
            val size=if(options.isEmpty()) null else filter("All sizes",options)
            val price=p.field("Maximum price in ₹").apply { inputType=InputType.TYPE_CLASS_NUMBER }
            fun render(){
                cards.removeAllViews()
                val limit=price.text.toString().toDoubleOrNull() ?: Double.MAX_VALUE
                rows.filter {
                    (store.selectedItemPosition<=0 || store.selectedItem==it.getString("store")) &&
                    (colour.selectedItemPosition<=0 || colour.selectedItem==it.getString("colour")) &&
                    (size==null || size.selectedItemPosition<=0 || size.selectedItem.toString() in sizes(it)) &&
                    it.getLong("price_paise")/100.0<=limit
                }.forEach { card(cards,it,t) }
                if(cards.childCount==0) cards.label("No results for these filters")
            }
            p.action("Apply filters"){render()}
            render()
        }
        p.action("Similar items",next)
        p.addView(cards)
        dialog(if(more) "Similar items" else "Best matches · "+c+" "+t,p)
    }

    private fun card(p:LinearLayout,row:JSONObject,t:String){
        val url=row.getString("url")
        val name=row.getString("name")
        val store=row.getString("store")
        val price=row.getLong("price_paise")
        val colour=row.getString("colour")
        val preview=ImageView(a).apply { contentDescription=name }
        p.addView(preview,-1,440)
        images.execute {
            val bmp=runCatching {
                val con=URL(row.getString("image")).openConnection() as HttpsURLConnection
                try {
                    con.instanceFollowRedirects=false; con.connectTimeout=6000; con.readTimeout=8000
                    require(con.responseCode==200)
                    val out=ByteArrayOutputStream()
                    con.inputStream.use { stream ->
                        val buf=ByteArray(8192)
                        while(true){
                            val n=stream.read(buf)
                            if(n<0) break
                            require(out.size()+n<=4000000)
                            out.write(buf,0,n)
                        }
                    }
                    val data=out.toByteArray()
                    val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                    BitmapFactory.decodeByteArray(data,0,data.size,opts)
                    opts.inJustDecodeBounds=false
                    while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>640) opts.inSampleSize*=2
                    BitmapFactory.decodeByteArray(data,0,data.size,opts)
                } finally { con.disconnect() }
            }.getOrNull()
            a.runOnUiThread { if(alive()) preview.setImageBitmap(bmp) }
        }
        p.label(name+" · "+colour+"\n₹"+price/100.0+" · "+store)
        if(sizes(row).isNotEmpty()) p.label("Sizes · "+sizes(row).joinToString())
        p.action("Buy on "+store+" · check size and stock"){
            runCatching { a.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }.onFailure { message("Cannot open store") }
        }
        p.action("I like this"){compare(url)}
        p.action("Save to wishlist"){
            val saved=db.rows("SELECT url FROM wishlist WHERE profile_id=?",profile.toString())
            if(saved.any { MatchEngine.productKey(it["url"])==row.getString("id") }) message("Already saved")
            else {
                db.insert("wishlist","profile_id" to profile,"title" to name,"retailer" to store,"price_paise" to price,"url" to url,"created" to System.currentTimeMillis())
                message("Saved to wishlist")
            }
        }
        p.action("I own this"){
            if(db.rows("SELECT id FROM garments WHERE profile_id=? AND name=? AND color=?",profile.toString(),name,colour).isNotEmpty()) message("Already in wardrobe")
            else {
                db.insert("garments","profile_id" to profile,"name" to name,"category" to category(t).ifBlank { t },"color" to colour.lowercase().replaceFirstChar { it.uppercase() },"pattern" to "Unknown","created" to System.currentTimeMillis())
                message("Added to wardrobe")
            }
        }
    }
}
