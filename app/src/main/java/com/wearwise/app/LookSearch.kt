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
    companion object { private val images=Executors.newFixedThreadPool(3) }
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

    fun compare(url:String,size:String=""){
        if(MatchEngine.productKey(url).isBlank()){message("Use a direct retailer product link");return}
        fun submit(){
            val payload=JSONObject().put("url",url).put("size",size).toString().toByteArray()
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
                }.forEach { card(cards,it,t,rows) }
                if(cards.childCount==0) cards.label("No results for these filters")
            }
            p.action("Apply filters"){render()}
            render()
        }
        p.action("Similar items",next)
        p.addView(cards)
        dialog(if(more) "Similar items" else "Best matches · "+c+" "+t,p)
    }

    private fun dp(n:Int)=(n*a.resources.displayMetrics.density).toInt()
    private fun price(row:JSONObject):String {
        val value=row.optLong("price_paise",-1L)
        return if(value>0) "₹"+java.math.BigDecimal.valueOf(value,2) else "Check price"
    }
    private fun strip(parent:LinearLayout):LinearLayout{
        val line=LinearLayout(a)
        parent.addView(HorizontalScrollView(a).apply { addView(line) })
        return line
    }
    private fun chip(parent:LinearLayout,title:String,active:Boolean,select:()->Unit){
        parent.addView(Button(a).apply {
            text=title; isAllCaps=false; isSelected=active
            setTextColor(if(active) 0xffffffff.toInt() else 0xff173854.toInt())
            background=android.graphics.drawable.GradientDrawable().apply {
                cornerRadius=dp(20).toFloat()
                setColor(if(active) 0xff264d50.toInt() else 0xffe0eee9.toInt())
            }
            setPadding(dp(14),0,dp(14),0)
            minWidth=dp(42); minimumWidth=dp(42)
            layoutParams=LinearLayout.LayoutParams(-2,dp(40)).apply { setMargins(0,dp(5),dp(6),dp(5)) }
            setOnClickListener { select() }
        })
    }
    private fun valid(row:JSONObject):Boolean {
        val key=MatchEngine.productKey(row.optString("url"))
        return key.isNotBlank() && key==row.optString("id")
    }
    private fun savedRows():List<JSONObject>{
        val saved=db.rows("SELECT w.id,w.title,w.url,w.price_paise,w.retailer,p.category,d.snapshot FROM wishlist w LEFT JOIN item_details d ON d.id=w.id LEFT JOIN product_photos p ON p.id=w.id WHERE w.profile_id=? ORDER BY w.created DESC",profile.toString())
        return saved.map { r->
            val name=r.getValue("title")
            val kind=name.lowercase().split(" ").lastOrNull { category(it).isNotBlank() }.orEmpty()
            val snapshot=runCatching{JSONObject(r.getValue("snapshot"))}.getOrNull() ?: JSONObject()
            snapshot.put("name",name).put("url",r["url"]).put("id",MatchEngine.productKey(r["url"]))
                .put("type",snapshot.optString("type").ifBlank{kind}).put("store",r["retailer"]).put("price_paise",r["price_paise"]?.toLongOrNull() ?: -1L)
                .put("category",r["category"]).put("savedId",r["id"]).put("saved",true)
        }.filter { valid(it) }
    }
    fun storefront(parent:LinearLayout,initial:String,photoSearch:()->Unit,wishlist:()->Unit){
        val local=savedRows()
        val filters=linkedMapOf("All" to "", "Tops" to "Top", "Bottoms" to "Bottom",
            "Dresses" to "Dress","Footwear" to "Footwear","Ethnic" to "Ethnic wear",
            "Accessories" to "Accessories","Outerwear" to "Outerwear")
        val examples=mapOf("Top" to "shirt","Bottom" to "trousers","Footwear" to "shoes",
            "Dress" to "dress","Ethnic wear" to "kurta","Accessories" to "watch","Outerwear" to "jacket")
        var selected=if(initial in filters.values) initial else ""
        fun surface(color:Int)=android.graphics.drawable.GradientDrawable().apply {
            setColor(color);cornerRadius=dp(18).toFloat()
        }
        val search=panel().apply {
            background=surface(0xffffffff.toInt())
            setPadding(dp(12),dp(10),dp(12),dp(10))
        }
        parent.addView(search)
        val query=search.field("Search products, e.g. navy shirt").apply {
            imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setTextSize(16f)
        }
        val actions=LinearLayout(a)
        search.addView(actions)
        val categories=strip(parent)
        val output=LinearLayout(a).apply { orientation=1 }
        parent.addView(output)
        val section=LinearLayout(a).apply { gravity=android.view.Gravity.CENTER_VERTICAL }
        parent.addView(section)
        section.addView(TextView(a).apply {
            text="From your wishlist";textSize=18f;setTypeface(null,android.graphics.Typeface.BOLD)
        },LinearLayout.LayoutParams(0,-2,1f))
        chip(section,"View all",false,wishlist)
        val saved=LinearLayout(a).apply { orientation=1 }
        parent.addView(saved)
        fun refresh(){
            output.tag=null
            output.removeAllViews()
            saved.removeAllViews()
            val words=query.text.toString().trim().lowercase().split(Regex("\\s+"))
            val matches=local.filter { row->
                val kind=row.optString("type")
                val searchable=(row.optString("name")+" "+row.optString("store")+" "+kind).lowercase()
                (selected.isEmpty() || category(kind)==selected || row.optString("category")==selected) &&
                    words.all { it in searchable }
            }
            if(matches.isEmpty()){
                saved.background=surface(0xffe0eee9.toInt())
                saved.setPadding(dp(16),dp(16),dp(16),dp(16))
                saved.label(if(local.isEmpty()) "Save a product link or link a garment photo to see it here." else "No saved items match these filters.")
                if(local.isEmpty())chip(saved,"Add product link",true,wishlist)
            }else{
                saved.background=null
                saved.setPadding(0,0,0,dp(8))
                grid(saved,matches)
            }
        }
        fun select(value:String){
            selected=value
            categories.removeAllViews()
            filters.forEach { (title,key)->chip(categories,title,key==selected){select(key)} }
            refresh()
        }
        select(selected)
        query.addTextChangedListener(object:android.text.TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){refresh()}
            override fun afterTextChanged(s:android.text.Editable?){}
        })
        fun searchOnline(){
            val term=query.text.toString().trim()
            val kind=examples[selected].orEmpty()
            if(term.isEmpty() && kind.isEmpty()){query.error="Enter clothing or choose a category";return}
            val phrase=if(kind.isEmpty() || term.contains(kind,true)) term else (term+" "+kind).trim()
            val first=phrase.substringBefore(' ')
            val colour=MatchEngine.COLORS.firstOrNull{ it.equals(first,true) && phrase.contains(' ') }.orEmpty()
            catalog(output,if(colour.isEmpty()) phrase else phrase.substringAfter(' '),colour,"",true)
        }
        query.setOnEditorActionListener { _,id,_->
            if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){searchOnline();true}else false
        }
        chip(actions,"Search stores",true){searchOnline()}
        chip(actions,"By photo",false,photoSearch)
        for(i in 0 until actions.childCount)actions.getChildAt(i).layoutParams=LinearLayout.LayoutParams(0,dp(44),1f).apply { marginEnd=dp(4) }
    }

    private fun grid(parent:LinearLayout,rows:List<JSONObject>){
        var index=0
        fun page(){
            val end=minOf(index+6,rows.size)
            while(index<end){
                val line=LinearLayout(a)
                parent.addView(line)
                repeat(2){
                    val tile=LinearLayout(a).apply {
                        orientation=1
                        setPadding(dp(8),dp(8),dp(8),dp(8))
                        layoutParams=LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(dp(3),dp(4),dp(3),dp(6))}
                    }
                    line.addView(tile)
                    if(index<end){
                        val row=rows[index++]
                        tile.background=android.graphics.drawable.GradientDrawable().apply {
                            setColor(0xffffffff.toInt());cornerRadius=dp(14).toFloat()
                        }
                        tile.setOnClickListener { detail(row,rows) }
                        preview(tile,row,132)
                        tile.addView(TextView(a).apply { text=row.optString("store");textSize=12f;setTextColor(0xff39615f.toInt()) })
                        tile.addView(TextView(a).apply {
                            text=row.optString("name"); textSize=15f;minLines=2;maxLines=2
                            ellipsize=android.text.TextUtils.TruncateAt.END;setTypeface(null,android.graphics.Typeface.BOLD)
                        })
                        tile.label(price(row))
                        if(row.optBoolean("keyword"))tile.label("Keyword result")
                        chip(tile,"View details",true){detail(row,rows)}
                    }
                }
            }
            if(index<rows.size){
                val more=Button(a).apply{text="Show more";isAllCaps=false}
                parent.addView(more)
                more.setOnClickListener{parent.removeView(more);page()}
            }
        }
        page()
    }
    private fun catalog(target:LinearLayout,t:String,c:String,anchor:String,full:Boolean=false){
        fun fetch(){
            val data=JSONObject().put("type",t).put("colour",c).put("anchor",anchor)
            val marker=Any()
            target.tag=marker
            target.removeAllViews()
            target.label("Searching stores…")
            thread {
                val response=runCatching { call("/catalog",data.toString().toByteArray()) }
                a.runOnUiThread {
                    if(alive() && target.isAttachedToWindow && target.tag===marker){
                        target.removeAllViews()
                        runCatching {
                            val obj=response.getOrThrow()
                            val results=obj.getJSONArray("products")
                            val rows=(0 until results.length()).map { results.getJSONObject(it) }.filter { valid(it) }
                            val failed=obj.optJSONArray("unavailable")
                            if(failed!=null && failed.length()>0) target.label("Unavailable · "+failed.join(", "))
                            if(rows.isEmpty()) target.label("No matches for this search")
                            else if(full) grid(target,rows) else carousel(target,rows)
                        }.onFailure { e-> target.label(if(e is IllegalStateException) e.message.orEmpty() else "Store search failed. Check your connection.") }
                    }
                }
            }
        }
        if(token.isNotBlank() && base.isNotBlank()) fetch()
        else connect("Connect store search","Your server sends the garment description and selected product ID to connected catalogues.","Search"){fetch()}
    }
    private fun carousel(parent:LinearLayout,rows:List<JSONObject>){
        val line=strip(parent)
        for(row in rows){
            val tile=LinearLayout(a).apply {
                orientation=1; setPadding(0,dp(6),dp(10),dp(6))
                layoutParams=LinearLayout.LayoutParams(dp(155),-2)
                setOnClickListener { detail(row,rows) }
            }
            line.addView(tile)
            preview(tile,row,156)
            tile.label(row.optString("store")+" · "+price(row))
            tile.addView(TextView(a).apply {
                text=row.optString("name"); maxLines=2; ellipsize=android.text.TextUtils.TruncateAt.END
            })
            chip(tile,"View details",true){ detail(row,rows) }
        }
    }

    private val accent=0xffcd174f.toInt()
    private val ink=0xff202333.toInt()
    private fun box(fill:Int,border:Int=fill,r:Int=14)=android.graphics.drawable.GradientDrawable().apply{
        setColor(fill);setStroke(dp(1),border);cornerRadius=dp(r).toFloat()
    }
    private fun LinearLayout.copyLine(s:String,sp:Int=15,bold:Boolean=false,tint:Int=ink):TextView {
        val v=TextView(a).apply{
            text=s;textSize=sp.toFloat();setTextColor(tint)
            if(bold)setTypeface(null,android.graphics.Typeface.BOLD)
            setPadding(0,dp(5),0,dp(5))
        }
        addView(v)
        return v
    }
    private fun LinearLayout.cta(s:String,filled:Boolean=false,click:()->Unit):Button {
        val horizontal=orientation==LinearLayout.HORIZONTAL
        val button=Button(a).apply {
            text=s;isAllCaps=false;textSize=15f;setTypeface(null,android.graphics.Typeface.BOLD)
            setTextColor(if(filled) -1 else accent)
            background=box(if(filled) accent else -1,accent,11)
            minimumWidth=0;minWidth=0
            setPadding(dp(7),0,dp(7),0)
            setOnClickListener{click()}
        }
        addView(button,LinearLayout.LayoutParams(if(horizontal) 0 else -1,dp(50),if(horizontal) 1f else 0f).apply{setMargins(dp(3),dp(4),dp(3),dp(4))})
        return button
    }
    private fun LinearLayout.band():LinearLayout=LinearLayout(a).also{it.gravity=17;addView(it,-1,-2)}
    private inner class Page(title:String,bagLink:Boolean){
        val window=android.app.Dialog(a,android.R.style.Theme_Material_Light_NoActionBar)
        val root=LinearLayout(a).apply{orientation=1;setBackgroundColor(-1)}
        val top=root.band()
        val scroller=ScrollView(a)
        val body=LinearLayout(a).apply{orientation=1;setPadding(dp(16),0,dp(16),dp(16))}
        val foot=LinearLayout(a).apply{setPadding(dp(10),dp(7),dp(10),dp(7));elevation=dp(9).toFloat();setBackgroundColor(-1)}
        init{
            top.setPadding(dp(12),dp(4),dp(12),dp(4))
            top.copyLine("‹",31,true).apply{contentDescription="Back";gravity=17;minimumWidth=dp(44);setOnClickListener{window.dismiss()}}
            top.copyLine(title,19,true).layoutParams=LinearLayout.LayoutParams(0,-2,1f)
            if(bagLink) top.copyLine("Bag",16,true,accent).apply{gravity=17;minimumWidth=dp(62);minimumHeight=dp(48);setOnClickListener{bag()}}
            root.addView(scroller,LinearLayout.LayoutParams(-1,0,1f))
            scroller.addView(body)
            root.addView(foot,-1,-2)
            window.setContentView(root)
            window.window?.setDecorFitsSystemWindows(false)
            root.setOnApplyWindowInsetsListener{v,w->
                val bars=w.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout() or android.view.WindowInsets.Type.ime())
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);w
            }
        }
        fun show(){window.show();window.window?.setLayout(-1,-1)}
    }
    private fun rupees(value:Long)=java.text.NumberFormat.getCurrencyInstance(java.util.Locale("en","IN")).apply{
        minimumFractionDigits=if(value%100L==0L)0 else 2
    }.format(java.math.BigDecimal.valueOf(value,2))
    private fun available(row:JSONObject,size:String):Int =
        row.optJSONObject("stock")?.optInt(size,-1) ?: -1
    private fun limit(row:JSONObject,size:String)=available(row,size).let{if(it<0)10 else minOf(it,10)}
    private fun addLine(row:JSONObject,size:String){
        if(!valid(row))return
        val key=row.getString("id")
        val color=row.optString("colour")
        val current=db.rows("SELECT id,quantity FROM bag WHERE profile_id=? AND product=? AND color=? AND size=?",profile.toString(),key,color,size).firstOrNull()
        val qty=(current?.get("quantity")?.toInt() ?: 0)+1
        if(qty>limit(row,size)){message("Quantity limit reached");return}
        if(current==null)db.insert("bag","profile_id" to profile,"product" to key,"color" to color,"size" to size,"quantity" to qty,"snapshot" to row.toString())
        else db.update("bag",current.getValue("id").toLong(),"quantity" to qty,"snapshot" to row.toString())
        bag()
    }
    private fun offers(origin:JSONObject,results:List<JSONObject>,size:String,qty:Int){
        val page=Page("Compare prices",false)
        val p=page.body
        val saved=savedRows()
        fun identity(r:JSONObject)=arrayOf(r.optString("brand"),r.optString("style_code"),r.optString("colour"),r.optString("type"))
        val source=identity(origin)
        val matches=(listOf(origin)+results+saved).filter { r->
            valid(r) && (r===origin || (
                MatchEngine.sameVariant(source,identity(r),size,sizes(r)) &&
                (available(r,size)<0 || available(r,size)>=qty) &&
                (qty==1 || available(r,size)>=qty)))
        }.distinctBy { it.getString("id") }.sortedBy { it.optLong("price_paise").takeIf { v->v>0 } ?: Long.MAX_VALUE }
        p.copyLine(origin.getString("name"),20,true)
        p.copyLine(listOf(origin.optString("colour"),if(size.isEmpty())"Confirm size at store" else "Size "+size,"Qty "+qty).filter { it.isNotBlank() }.joinToString(" · "))
        p.copyLine("Check size, delivery and final price at the retailer. Saved prices may have changed.",14)
        val manual=mutableListOf<JSONObject>()
        val prices=LinearLayout(a).apply{orientation=1}
        p.addView(prices)
        fun render(){
            prices.removeAllViews()
            val ranked=(matches+manual).sortedBy{it.optLong("price_paise").takeIf{v->v>0} ?: Long.MAX_VALUE}
            val known=ranked.map{it.optLong("price_paise")}.filter{it>0}
            prices.copyLine(if(ranked.size==1)"Original listing" else "Compared listings",18,true)
            if(known.size>=2){
                val spread=(known.last()-known.first())*qty
                prices.copyLine(if(spread==0L)"Identical listed prices" else "Price difference · "+rupees(spread),16,true,0xff006a51.toInt())
            }
            for(r in ranked){
                val card=panel()
                val value=r.optLong("price_paise")
                val best=known.size>=2 && value==known.first() && value<known.last()
                card.background=if(best)box(0xffedfaf5.toInt(),0xff5eae92.toInt()) else box(-1,0xffdedfe6.toInt())
                prices.addView(card,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(10) })
                val url=r.getString("url")
                val store=MatchEngine.retailerForUrl(url)
                if(best)card.copyLine("Lowest listed price",14,true,0xff006a51.toInt())
                card.copyLine(r.getString("name"),15,true)
                val status=when {
                    r in manual->"Manually selected"
                    r.optBoolean("saved") || results.isEmpty()->"Saved price"
                    else->"Search result"
                }
                card.copyLine(if(value>0)rupees(value*qty)+" · "+status else "Check price at store",16,true)
                card.cta("Buy on "+store,best){openStore(url)}
            }
            if(ranked.size==1)prices.copyLine("No other verified match here. Check connected stores or select a matching saved link.",14)
        }
        render()
        val extra=saved.filter { r->r.optLong("price_paise")>0 && matches.none{it.optString("id")==r.optString("id")} &&
            (size.isBlank() || sizes(r).isEmpty() || sizes(r).contains(size)) && (available(r,size)<0 || available(r,size)>=qty) }
        if(extra.isNotEmpty()){
            p.copyLine("Compare saved links",17,true)
            p.copyLine("Select only the same style, colour and size. You confirm these matches.",14)
            extra.forEach{r->
                p.addView(CheckBox(a).apply{
                    text=r.optString("store")+" · "+r.optString("name")+" · "+price(r)
                    setOnCheckedChangeListener{_,checked->if(checked) manual.add(r) else manual.remove(r);render()}
                })
            }
        }
        p.cta("Check connected stores"){compare(origin.getString("url"),size)}
        p.copyLine("Online checks require a connected server. Results appear under Shop → Results.",13)
        page.foot.cta("View comparison history",true){
            a.startActivity(Intent(a,ComparisonActivity::class.java).putExtra("profile",profile))
        }
        page.show()
    }
    fun bag(){
        val page=Page("Shopping bag",false)
        fun render(){
            val p=page.body
            p.removeAllViews();page.foot.removeAllViews()
            val lines=db.rows("SELECT * FROM bag WHERE profile_id=? ORDER BY id DESC",profile.toString())
            if(lines.isEmpty()){
                p.copyLine("Your bag is empty",22,true)
                page.foot.cta("Continue shopping",true){page.window.dismiss()}
                return
            }
            p.copyLine("Saved prices · confirm at each retailer",14,false,0xff62667a.toInt())
            var subtotal=0L
            var unknown=false
            var count=0
            lines.forEach{line->
                val row=JSONObject(line.getValue("snapshot"))
                val qty=line.getValue("quantity").toInt()
                val size=line.getValue("size")
                val id=line.getValue("id").toLong()
                val amount=row.optLong("price_paise",-1L)
                count+=qty
                if(amount>0)subtotal+=amount*qty else unknown=true
                val card=panel().apply{background=box(-1,0xffdedfe6.toInt())}
                p.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(12)})
                val lineView=card.band()
                val thumb=LinearLayout(a)
                lineView.addView(thumb,LinearLayout.LayoutParams(dp(86),-2))
                preview(thumb,row,108)
                val desc=panel()
                lineView.addView(desc,LinearLayout.LayoutParams(0,-2,1f))
                desc.copyLine(row.getString("name"),16,true)
                desc.copyLine(listOf(row.optString("store"),line.getValue("color"),if(size.isBlank())"Size at store" else "Size "+size).filter{it.isNotBlank()}.joinToString(" · "),13)
                desc.copyLine(if(amount>0)rupees(amount*qty) else "Check price",17,true)
                val controls=card.band()
                fun adjust(change:Int){
                    val next=qty+change
                    if(next in 1..limit(row,size)){db.update("bag",id,"quantity" to next);render()}
                    else message("Quantity limit reached")
                }
                chip(controls,"−",false){adjust(-1)}
                controls.copyLine("  Qty "+qty+"  ",15,true)
                chip(controls,"+",false){adjust(1)}
                chip(controls,"Remove",false){db.delete("bag",id);render()}
                card.cta("Compare prices",true){offers(row,emptyList(),size,qty)}
            }
            val summary=page.foot.copyLine((if(unknown)"Known subtotal" else "Subtotal")+" · "+count+"\n"+rupees(subtotal),15,true)
            summary.layoutParams=LinearLayout.LayoutParams(0,-2,1f)
            page.foot.cta("Keep shopping"){page.window.dismiss()}
        }
        render()
        page.show()
    }

    private fun detail(initial:JSONObject,rows:List<JSONObject>){
        val page=Page("Product details",true)
        val p=page.body
        val variants=rows.filter { row->
            row==initial || (initial.optString("brand").isNotBlank() && initial.optString("style_code").isNotBlank()
                && initial.optString("brand")==row.optString("brand") && initial.optString("style_code")==row.optString("style_code")
                && initial.optString("store")==row.optString("store") && initial.optString("type")==row.optString("type"))
        }
        fun draw(row:JSONObject){
            p.removeAllViews()
            val name=row.getString("name")
            val url=row.getString("url")
            val colour=row.optString("colour")
            val t=row.optString("type")
            val store=row.getString("store")
            page.foot.removeAllViews()
            page.scroller.scrollTo(0,0)
            val gallery=LinearLayout(a).apply{orientation=1}
            p.addView(gallery)
            val photos=mutableListOf(row.optString("image"))
            row.optJSONArray("images")?.let{arr->for(i in 0 until minOf(8,arr.length()))photos.add(arr.optString(i))}
            val views=photos.distinct().filter{it.startsWith("https://")}
            val picker=strip(p)
            fun display(index:Int){
                gallery.removeAllViews();picker.removeAllViews()
                val shot=if(views.isEmpty())row else JSONObject(row.toString()).put("image",views[index])
                preview(gallery,shot,if(views.isEmpty() && row.optBoolean("saved"))180 else 300)
                if(views.size>1) views.indices.forEach{i->chip(picker,"Photo "+(i+1),i==index){display(i)}}
            }
            display(0)
            var selected=""
            val tools=strip(p)
            chip(tools,"Share",false){
                a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="text/plain";putExtra(Intent.EXTRA_TEXT,name+"\n"+url)},"Share product"))
            }

            if(!row.optBoolean("saved"))chip(tools,"♡ Save",false){saveProduct(row)}
            val brand=row.optString("brand")
            p.copyLine(if(brand.isBlank())store else brand+"  ·  "+store,15,true,0xff616478.toInt())
            p.copyLine(name,20,true)
            val amount=row.optLong("price_paise",-1)
            val mrp=row.optLong("mrp_paise",-1)
            val prices=p.band()
            if(mrp>amount && amount>0){
                prices.copyLine("MRP "+rupees(mrp),14,false,0xff6c6d79.toInt()).apply{paintFlags=paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG}
            }
            prices.copyLine(if(amount>0)"  "+rupees(amount)+"  " else "Check price at store",21,true)
            if(mrp>amount && amount>0)prices.copyLine(((mrp-amount)*100/mrp).toString()+"% off",15,true,0xffa45100.toInt())
            val offer=row.optLong("offer_paise",0)
            if(offer in 1L until amount && row.optString("offer_terms").isNotBlank()){
                val deal=panel().apply{background=box(0xffefebff.toInt())}
                p.addView(deal)
                deal.copyLine("Get it for "+rupees(offer),18,true)
                deal.copyLine("Extra "+rupees(amount-offer)+" off · View terms",14,true,0xff006a51.toInt())
                deal.setOnClickListener{AlertDialog.Builder(a).setTitle("Offer conditions").setMessage(row.getString("offer_terms")).setPositiveButton("Close",null).show()}
            }
            if(row.optBoolean("keyword")) p.copyLine("Keyword result · verify the design",13)
            if(row.optBoolean("saved")) p.copyLine("Saved details · confirm current prices and stock",13)
            if(colour.isNotBlank()){
                p.copyLine("Colour   "+colour,17,true)
                val colours=strip(p)
                variants.filter { it.optString("colour").isNotBlank() }.distinctBy { it.optString("colour") }.forEach { option->
                    val active=option.optString("colour")==colour
                    val thumb=LinearLayout(a).apply{
                        orientation=1;setPadding(dp(4),dp(4),dp(4),dp(4))
                        background=box(-1,if(active)accent else 0xffdedfe6.toInt(),12)
                        setOnClickListener{if(!active)draw(option)}
                    }
                    colours.addView(thumb,LinearLayout.LayoutParams(dp(86),-2).apply{marginEnd=dp(9)})
                    if(option.optString("image").isNotBlank())preview(thumb,option,88)
                    thumb.copyLine(option.optString("colour"),13,active).gravity=17
                }
            }
            val choices=sizes(row).distinct().filter{it.isNotBlank()}
            val header=p.band()
            header.copyLine("Select size",18,true).layoutParams=LinearLayout.LayoutParams(0,-2,1f)
            val chart=row.optString("size_chart")
            if(chart.isNotBlank())header.copyLine("Size chart ›",15,true,accent).setOnClickListener{
                AlertDialog.Builder(a).setTitle("Size chart").setMessage(chart).setPositiveButton("Close",null).show()
            }
            val sizeBar=HorizontalScrollView(a)
            val sizesLine=LinearLayout(a)
            sizeBar.addView(sizesLine);p.addView(sizeBar)
            fun options(){
                sizesLine.removeAllViews()
                choices.forEach { s->
                    val left=available(row,s)
                    val cell=LinearLayout(a).apply{orientation=1}
                    sizesLine.addView(cell,LinearLayout.LayoutParams(-2,-2).apply{marginEnd=dp(7)})
                    val btn=cell.cta(s,selected==s){selected=s;options()}
                    btn.minimumWidth=dp(54)
                    btn.isEnabled=left!=0
                    if(left==0)btn.alpha=0.42f
                    if(left in 0..9)cell.copyLine(if(left==0)"Sold out" else "$left left",12,true,0xff9d5100.toInt()).gravity=17
                }
            }
            if(choices.isNotEmpty())options() else {
                p.copyLine("Sizes are unavailable. Confirm your size at the store.",14)
                if(row.optBoolean("saved"))chip(strip(p),"Add my size",false){
                    val editor=panel()
                    val input=editor.field("Preferred size")
                    AlertDialog.Builder(a).setTitle("Your preferred size").setMessage("This choice does not confirm availability.")
                        .setView(editor).setNegativeButton("Cancel",null).setPositiveButton("Apply"){_,_->
                            selected=input.text.toString().trim().take(20)
                            header.getChildAt(0).let{(it as TextView).text=if(selected.isBlank())"Select size" else "My size · "+selected}
                        }.show()
                }
            }
            fun ready():Boolean{
                if(choices.isNotEmpty() && selected.isEmpty()){
                    page.scroller.smoothScrollTo(0,header.top)
                    message("Select an available size first")
                    return false
                }
                return true
            }
            page.foot.cta("Compare prices",true){if(ready())offers(row,rows,selected,1)}
            page.foot.cta("Buy on "+store,false){if(ready())openStore(url)}
            p.cta("Add to Bag",false){if(ready())addLine(row,selected)}
            p.copyLine("Delivery & services",18,true)
            p.copyLine(row.optString("delivery").ifBlank{"Check delivery for your PIN code at "+store+"."},14)
            if(row.optString("returns").isNotBlank())p.copyLine(row.optString("returns"),14)
            p.copyLine("Style it your way",18,true)
            val tabs=strip(p)
            val content=panel()
            p.addView(content)
            fun switchTab(similar:Boolean){
                tabs.removeAllViews();content.removeAllViews();content.tag=null
                chip(tabs,"Complete the look",!similar){switchTab(false)}
                chip(tabs,"Similar items",similar){switchTab(true)}
                if(t.isBlank()){
                    val input=content.field("Garment type")
                    content.action("Search similar items"){
                        if(input.text.isNotBlank())catalog(content,input.text.toString().trim(),"",url)
                    }
                } else if(similar){
                    val peers=rows.filter { it.optString("type")==t && it.optString("id")!=row.optString("id") }
                    if(peers.isNotEmpty())carousel(content,peers)
                    content.action("Find more in stores"){catalog(content,t,colour,url)}
                } else {
                    val owned=db.rows("SELECT * FROM garments WHERE profile_id=?",profile.toString())
                    content.label("Choose a piece to check your wardrobe first")
                    val choices=strip(content)
                    val suggestions=panel()
                    content.addView(suggestions)
                    for(piece in MatchEngine.styleSuggestions(category(t),colour.lowercase().replaceFirstChar { it.uppercase() },"","Casual","")){
                        chip(choices,piece.name,false){
                            suggestions.tag=null;suggestions.removeAllViews()
                            val found=owned.firstOrNull { it["category"]==piece.category && MatchEngine.score(piece.color,it["color"].orEmpty())>=72 }
                            if(found!=null) suggestions.label("In your wardrobe · "+found["name"])
                            else catalog(suggestions,piece.name,piece.color,"")
                        }
                    }
                }
            }
            switchTab(true)
            p.action("I like this · compare prices"){compare(url,selected)}
            if(!row.optBoolean("saved")) saveActions(p,row,t)

        }
        draw(initial)
        page.show()
    }

    private fun openStore(url:String){
        if(MatchEngine.productKey(url).isBlank())return
        val intent=Intent(Intent.ACTION_VIEW,Uri.parse(url))
        intent.putExtras(android.os.Bundle().apply { putBinder("android.support.customtabs.extra.SESSION",null) })
        runCatching { a.startActivity(intent) }.onFailure { message("Cannot open store") }
    }

    private fun preview(p:LinearLayout,row:JSONObject,height:Int){
        val name=row.optString("name")
        val preview=ImageView(a).apply { contentDescription=name }
        preview.setBackgroundColor(0xffedf4fa.toInt())
        p.addView(preview,-1,dp(height))
        if(row.optString("image").isBlank()){
            val encoded=db.rows("SELECT thumbnail FROM product_photos WHERE id=?",row.optString("savedId")).firstOrNull()?.get("thumbnail").orEmpty()
            if(encoded.isBlank()){
                p.removeView(preview)
                p.addView(TextView(a).apply{
                    gravity=android.view.Gravity.CENTER
                    text=row.optString("store")+"\nSaved link"
                    textSize=15f
                    setTextColor(0xff25524e.toInt())
                    setBackgroundColor(0xffe4efeb.toInt())
                },-1,dp(height))
            }
            else runCatching {
                val bytes=android.util.Base64.decode(encoded,2)
                preview.setImageBitmap(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
            }
            return
        }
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
            a.runOnUiThread { if(alive()){if(bmp!=null) preview.setImageBitmap(bmp) else preview.setImageResource(android.R.drawable.ic_menu_gallery)} }
        }

    }

    private fun card(p:LinearLayout,row:JSONObject,t:String,rows:List<JSONObject>){
        row.put("type",t)
        preview(p,row,195)
        p.label(row.getString("name")+" · "+price(row)+" · "+row.getString("store"))
        p.action("View details"){detail(row,rows)}
        p.action("I like this"){compare(row.getString("url"))}
    }
    private fun saveProduct(row:JSONObject){
        val saved=db.rows("SELECT url FROM wishlist WHERE profile_id=?",profile.toString())
        if(saved.any { MatchEngine.productKey(it["url"])==row.getString("id") }){message("Already saved");return}
        val sql=db.writableDatabase
        sql.beginTransaction()
        try{
            val id=db.insert("wishlist","profile_id" to profile,"title" to row.getString("name"),"retailer" to row.getString("store"),"price_paise" to row.getLong("price_paise"),"url" to row.getString("url"),"created" to System.currentTimeMillis())
            db.insert("item_details","id" to id,"snapshot" to row.toString())
            sql.setTransactionSuccessful()
            message("Saved to wishlist")
        }catch(e:android.database.SQLException){message("Could not save product")}
        finally{sql.endTransaction()}
    }

    private fun saveActions(p:LinearLayout,row:JSONObject,t:String){
        val name=row.getString("name")
        val colour=row.optString("colour")
        p.action("I own this"){
            if(db.rows("SELECT id FROM garments WHERE profile_id=? AND name=? AND color=?",profile.toString(),name,colour).isNotEmpty()) message("Already in wardrobe")
            else {
                db.insert("garments","profile_id" to profile,"name" to name,"category" to category(t).ifBlank { t },"color" to colour.lowercase().replaceFirstChar { it.uppercase() },"pattern" to "Unknown","created" to System.currentTimeMillis())
                message("Added to wardrobe")
            }
        }
    }
}
