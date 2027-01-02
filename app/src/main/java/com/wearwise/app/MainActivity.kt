package com.wearwise.app

import android.app.*
import android.os.Bundle
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.View
import android.widget.*
import java.io.File
import java.security.MessageDigest
import kotlin.math.*

class MainActivity:Activity(){
 private lateinit var db:Db
 private lateinit var cloud:CloudSync
 private lateinit var updater:Updater
 private lateinit var body:LinearLayout
 private val green=Color.rgb(38,77,80); private val ink=Color.rgb(33,44,47);private val bg=Color.rgb(248,245,239)
 private var profile=1L
 private var screen="Home"
 private var shopCategory="Top"
 private var shopAudience=""
 private var shopQuery=""
 private val muted=Color.rgb(95,104,103)
 private val soft=Color.rgb(229,237,230)
 private val sand=Color.rgb(237,222,203)
 private var photo:Bitmap?=null
 private var editing:Map<String,String>?=null
 private val pendingPhotos=java.util.ArrayDeque<Uri>()
 private val categories=listOf("Top","Bottom","Dress","Ethnic wear","Outerwear","Footwear","Accessories")
 private val seasons=listOf("All seasons","Summer","Monsoon","Winter")
 private val occasions=listOf("Any occasion","Casual","Office","Wedding","Party","Traditional","Sportswear")
 private val retailers=listOf("Amazon","Flipkart","Myntra")
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);db=Db(this);cloud=CloudSync(this,db);updater=Updater(this);profile=getPreferences(0).getLong("profile",1);if(db.rows("SELECT id FROM profiles WHERE id=?",profile.toString()).isEmpty())profile=1;show("Home")}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
 private fun shape(color:Int,radius:Int=16)=GradientDrawable().apply{setColor(color);cornerRadius=dp(radius).toFloat()}
 private fun text(parent:LinearLayout,s:String,size:Int=16,bold:Boolean=false):TextView=TextView(this).apply{text=s;textSize=size.toFloat();setTextColor(ink);if(bold)setTypeface(null,Typeface.BOLD);setPadding(0,dp(4),0,dp(4));parent.addView(this)}
 private fun btn(parent:LinearLayout,s:String,action:()->Unit){parent.addView(Button(this).apply{text=s;isAllCaps=false;setTextColor(Color.WHITE);background=shape(green,12);setOnClickListener{action()};layoutParams=LinearLayout.LayoutParams(-1,dp(52)).apply{topMargin=dp(6);bottomMargin=dp(5)}})}
 private fun panel():LinearLayout=LinearLayout(this).apply{orientation=1;background=shape(Color.WHITE);setPadding(dp(14),dp(12),dp(14),dp(12));body.addView(this,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(12)})}
 private fun field(p:LinearLayout,hint:String,value:String=""):EditText=EditText(this).apply{this.hint=hint;setText(value);setSingleLine();p.addView(this)}
 private fun pick(p:LinearLayout,options:List<String>,value:String=""):Spinner=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,options);setSelection(options.indexOf(value).coerceAtLeast(0));p.addView(this,LinearLayout.LayoutParams(-1,dp(52)))}
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
 private fun currentProfile()=db.rows("SELECT * FROM profiles WHERE id=?",profile.toString()).first()
 private fun items()=db.rows("SELECT * FROM garments WHERE profile_id=? ORDER BY created DESC",profile.toString())
 private fun show(name:String){
  screen=name
  val root=LinearLayout(this).apply{orientation=1;setBackgroundColor(bg);setPadding(dp(18),dp(12),dp(18),dp(10))}
  if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener{v,w->val b=w.getInsets(android.view.WindowInsets.Type.systemBars());v.setPadding(dp(18)+b.left,dp(12)+b.top,dp(18)+b.right,dp(10)+b.bottom);w}
  val header=LinearLayout(this).apply{orientation=1};root.addView(header);text(header,"WearWise",30,true);text(header,currentProfile()["name"].orEmpty()+" · Private wardrobe",14)
  val scroll=ScrollView(this);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f));body=LinearLayout(this).apply{orientation=1;setPadding(0,dp(8),0,dp(8))};scroll.addView(body)
  when(name){"Home"->home();"Wardrobe"->wardrobe();"Add"->add();"Outfits"->outfits();"Profile"->profiles();"Shopping"->shopping();"History"->searchHistory();"Filters"->advancedShopping();"Wishlist"->wishlist();"Stylist"->stylist()}
  val nav=LinearLayout(this).apply{orientation=0};root.addView(nav);for(n in listOf("Home","Wardrobe","Stylist","Shopping","Profile"))nav.addView(TextView(this).apply{
   text=when(n){"Stylist"->"AI Stylist";"Shopping"->"Shop";else->n};gravity=17;textSize=12f
   val active=n==name||(n=="Stylist"&&(name=="Match"||name=="Outfits"))||(n=="Shopping"&&name in listOf("Wishlist","History","Filters"))
   setTextColor(if(active)Color.WHITE else ink);setTypeface(null,if(active)Typeface.BOLD else Typeface.NORMAL)
   if(active)background=shape(green,14)
   setOnClickListener{pendingPhotos.clear();photo=null;editing=null;show(n)}
  },LinearLayout.LayoutParams(0,dp(52),1f).apply{marginStart=dp(2);marginEnd=dp(2)})
  setContentView(root)
 }
 private fun horizontal(p:LinearLayout)=LinearLayout(this).apply{orientation=0;p.addView(this,LinearLayout.LayoutParams(-1,-2))}
 private fun choiceTile(row:LinearLayout,title:String,subtitle:String,tint:Int,action:()->Unit){
  val tile=LinearLayout(this).apply{orientation=1;background=shape(tint,16);setPadding(dp(12),dp(14),dp(12),dp(14));minimumHeight=dp(76);isClickable=true;isFocusable=true;setOnClickListener{action()}}
  row.addView(tile,LinearLayout.LayoutParams(0,-2,1f).apply{marginStart=dp(3);marginEnd=dp(3);bottomMargin=dp(6)})
  text(tile,title,18,true);if(subtitle.isNotBlank())text(tile,subtitle,13).setTextColor(muted)
 }
 private fun browseCategory(category:String,audience:String=""){shopCategory=category;shopAudience=audience;shopQuery=category;show("Shopping")}
 private fun askWearWise(){
  val p=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(10),dp(18),dp(12))}
  text(p,"Compare prices or check reviews",19,true)
  text(p,"Paste a full Amazon India, Myntra or Flipkart product link. Online features need your configured server.",14)
  val link=field(p,"Product link")
  fun valid():String?{
   val raw=link.text.toString().trim()
   if(MatchEngine.productKey(raw).isBlank()){link.error="Paste a full product page URL";return null}
   return raw
  }
  btn(p,"I like this"){valid()?.let{LookSearch(this,db,profile).compare(it)}}
  btn(p,"Price comparisons"){startActivity(Intent(this,ComparisonActivity::class.java).putExtra("profile",profile))}
  text(p,"Check two prices offline",18,true)
  text(p,"Enter prices for the same size and colour, including delivery.",14)
  val first=field(p,"First price in ₹")
  val second=field(p,"Second price in ₹")
  val delta=text(p,"",15,true)
  btn(p,"Compare entered prices"){
   val values=listOf(first,second).map { runCatching{ MatchEngine.parsePricePaise(it.text.toString()) }.getOrDefault(-1L) }
   delta.text=when{
    values.any { it<=0 }->"Enter two positive prices"
    values[0]==values[1]->"Both prices are equal"
    else->(if(values[0]<values[1]) "First" else "Second")+" offer saves "+money(kotlin.math.abs(values[0]-values[1]))
   }
  }
  text(p,"Review highlights",18,true)
  text(p,"Paste one review per line or leave blank to request store reviews. Remove personal information.",14)
  val reviews=field(p,"Reviews (optional)").apply{setSingleLine(false);minLines=2;maxLines=5}
  btn(p,"Check reviews"){
   val url=valid() ?: return@btn
   val lines=reviews.text.toString().lines().filter { it.isNotBlank() }.take(40).map { it.take(500) }
   LookSearch(this,db,profile).research(url,lines){data->
    val h=data.optJSONObject("highlights")
    val msg=buildString{
     append("Reviews from "+data.getString("origin")+" · "+data.getInt("count")+"\n")
     if(h==null)append("No AI highlights available. Check review access and the server model.")
     else for(k in listOf("positives","concerns")){
      append(if(k=="positives") "\nWhat people liked\n" else "\nConcerns\n")
      val rows=h.getJSONArray(k)
      if(rows.length()==0)append("No clear examples\n")
      for(i in 0 until rows.length())append("• "+rows.getString(i)+"\n")
     }
    }
    AlertDialog.Builder(this).setTitle("AI-selected excerpts").setMessage(msg).setPositiveButton("Close",null).show()
   }
  }
  AlertDialog.Builder(this).setTitle("Ask WearWise").setView(ScrollView(this).apply{addView(p)}).setNegativeButton("Close",null).show()
 }
 private fun home(){
  val hero=panel();hero.background=shape(green,22)
  text(hero,"Your style, your way",27,true).setTextColor(Color.WHITE)
  text(hero,"Build looks from your wardrobe or discover something new.",15).setTextColor(Color.rgb(225,238,230))
  btn(hero,"Add a clothing photo"){editing=null;photo=null;pendingPhotos.clear();show("Add")};(hero.getChildAt(hero.childCount-1) as Button).apply{background=shape(sand,12);setTextColor(ink)}
  btn(body,"Style finder"){show("Shopping")}
  btn(body,"Ask WearWise"){askWearWise()}
  val r=horizontal(body)
  choiceTile(r,"Your wardrobe","${items().size} clothing items",soft){show("Wardrobe")}
  choiceTile(r,"AI Stylist","Find matching outfits",sand){show("Stylist")}
  btn(body,"Outfits"){show("Outfits")}
  text(body,"Shop by category",22,true)
  listOf(listOf("Top","Bottom"),listOf("Ethnic wear","Footwear"),listOf("Dress","Accessories")).forEach{pair->
   val row=horizontal(body)
   pair.forEachIndexed{i,c->choiceTile(row,when(c){"Top"->"Tops & shirts";"Bottom"->"Trousers & denim";else->c},"",if(i==0)sand else soft){browseCategory(c)}}
  }
  val q=panel();text(q,"Shop the look",20,true);text(q,"Find pieces on Amazon, Flipkart and Myntra.",14)
  btn(q,"Browse products"){show("Shopping")};btn(q,"Saved shopping items"){show("Wishlist")}
  text(body,"Photos stay on this device unless you choose to share or upload them.",13).setTextColor(muted)
 }
 private fun stylist(){
  text(body,"AI Stylist",26,true);text(body,"Upload a complete outfit photo to find similar pieces, or style clothes you already own.",15)
  val summary=panel();text(summary,"Your wardrobe",20,true)
  val garments=items();text(summary,"${garments.size} pieces · ${garments.map{it["category"]}.distinct().size} categories")
  btn(summary,"Add a clothing photo"){editing=null;photo=null;pendingPhotos.clear();show("Add")}
  btn(summary,"Outfits"){show("Outfits")}
  text(body,"Choose a starting piece",20,true)
  if(garments.isEmpty())text(body,"Add a garment first to create a look.")
  garments.forEach{g->val p=panel();image(p,g["photo"]);text(p,g["name"].orEmpty(),19,true);text(p,"${g["color"]} · ${g["category"]}",14);btn(p,"Style ${g["name"]}"){match(g)}}
 }
 private fun wardrobe(){
  text(body,"My wardrobe",24,true);btn(body,"Add clothing"){editing=null;photo=null;pendingPhotos.clear();show("Add")}
  val list=items();if(list.isEmpty())text(body,"Add a garment to get your first matching recommendation.")
  val search=field(body,"Search name, colour or category")
  val category=pick(body,listOf("All")+categories)
  val seasonFilter=pick(body,listOf("All")+seasons)
  val container=LinearLayout(this).apply{orientation=1};body.addView(container)
  fun draw(){container.removeAllViews();val query=search.text.toString().trim();list.filter{(category.selectedItem.toString()=="All"||it["category"]==category.selectedItem.toString())&&(seasonFilter.selectedItem.toString()=="All"||it["season"]==seasonFilter.selectedItem.toString()||it["season"]=="All seasons")&&it.filterKeys{key->key !in setOf("photo","hash","id","profile_id","created")}.values.any{v->v.contains(query,true)}}.forEach{g->
   val p=LinearLayout(this).apply{orientation=1;background=shape(Color.WHITE);setPadding(dp(12),dp(10),dp(12),dp(10));container.addView(this,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})}
   image(p,g["photo"]);text(p,g["name"].orEmpty(),20,true);text(p,"${g["category"]} · ${g["color"]} · ${g["pattern"]}");text(p,listOf(g["brand"],g["garment_size"],g["season"],g["occasion"]).filter{!it.isNullOrBlank()}.joinToString(" · "),13);btn(p,"Match this item"){match(g)};btn(p,"Edit item"){editing=g;photo=null;show("Add")};btn(p,"Delete item"){AlertDialog.Builder(this).setTitle("Delete clothing item?").setNegativeButton("Cancel",null).setPositiveButton("Delete"){_,_->db.delete("garments",g["id"]!!.toLong());g["photo"]?.takeIf{it.isNotBlank()}?.let{File(it).delete()};show("Wardrobe")}.show()}
  }}
  search.addTextChangedListener(object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){draw()};override fun afterTextChanged(s:android.text.Editable?){} })
  category.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{override fun onItemSelected(p:android.widget.AdapterView<*>?,v:View?,pos:Int,id:Long){draw()};override fun onNothingSelected(p:android.widget.AdapterView<*>?){}}
  seasonFilter.onItemSelectedListener=category.onItemSelectedListener
  draw()
 }
 private fun image(p:LinearLayout,path:String?){if(!path.isNullOrBlank())BitmapFactory.decodeFile(path)?.let{p.addView(ImageView(this).apply{setImageBitmap(it);scaleType=ImageView.ScaleType.FIT_CENTER},LinearLayout.LayoutParams(-1,dp(156)))}}
 private fun add(){
  val g=editing; val p=panel();text(p,if(photo!=null)"Style this photo" else if(g==null)"Add clothing" else "Edit clothing",24,true)
  var selectedPhoto=photo
  val photoView=photo?.let{bmp->ImageView(this).apply{setImageBitmap(bmp);scaleType=ImageView.ScaleType.FIT_CENTER;p.addView(this,LinearLayout.LayoutParams(-1,dp(120)))}} 
  if(photoView==null)image(p,g?.get("photo"))
  btn(p,"Choose photo from gallery"){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE)},101)}
  if(g==null)btn(p,"Choose multiple photos"){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)},103)}
  if(pendingPhotos.isNotEmpty())text(p,"Review each photo before saving · ${pendingPhotos.size} remaining",13)
  btn(p,"Take clothing photo"){try{startActivityForResult(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),102)}catch(e:Exception){toast("Camera unavailable")}}
  val form=LinearLayout(this).apply{orientation=1;visibility=if(photo==null)View.VISIBLE else View.GONE}
  p.addView(form)
  val label=field(form,"Clothing name",g?.get("name").orEmpty());text(form,"Category");val cat=pick(form,categories,g?.get("category").orEmpty());text(form,"Colour");val color=pick(form,MatchEngine.COLORS,photo?.let{detectColor(it)}?:g?.get("color").orEmpty());text(form,"Pattern");val pattern=pick(form,listOf("Solid","Striped","Checked","Floral","Printed","Other","Unknown"),g?.get("pattern")?:"Unknown")
  text(form,"Season");val season=pick(form,seasons,g?.get("season")?:"All seasons");text(form,"Occasion");val occasion=pick(form,occasions,g?.get("occasion")?:"Any occasion");val brand=field(form,"Brand (optional)",g?.get("brand").orEmpty());val garmentSize=field(form,"Size (optional)",g?.get("garment_size").orEmpty());val fabric=field(form,"Fabric (optional)",g?.get("fabric").orEmpty())
  text(form,"Colour is estimated from the centre of the photo. Review colour, category and material before saving.",13)
  photo?.let{captured->
   val recognition=LinearLayout(this).apply{orientation=1;setPadding(0,dp(6),0,dp(8))}
   p.addView(recognition,2)
   text(recognition,"Your outfit",23,true)
   val status=text(recognition,"Analyzing the photo on your device…",14)
   btn(recognition,"Search stores with photo"){LookSearch(this,db,profile,captured).start()}
   val result=LinearLayout(this).apply{orientation=1};recognition.addView(result)
   var busy=false
   var available=emptyList<OutfitPhotoAnalyzer.Piece>()
   val reviewed=mutableMapOf<Int,Triple<String,String,String>>()
   var active=0
   var garment=""
   var category="Top"
   var shade=detectColor(captured)
   var event="Casual"
   fun imageCard(parent:LinearLayout,bmp:Bitmap,height:Int){
    parent.addView(ImageView(this).apply{setImageBitmap(bmp);scaleType=ImageView.ScaleType.FIT_CENTER;background=shape(bg,10)},LinearLayout.LayoutParams(-1,dp(height)))
   }
   fun retailerButtons(parent:LinearLayout,query:String){
    val row=LinearLayout(this);parent.addView(row)
    retailers.forEach{r->row.addView(Button(this).apply{text=r;isAllCaps=false;textSize=12f;setTextColor(Color.WHITE);background=shape(green,10);setOnClickListener{openShop(r,query)}},LinearLayout.LayoutParams(0,dp(44),1f).apply{marginEnd=dp(3)})}
   }
   var learnedHint=""
   var learnedKey=""
   fun descriptor(bitmap:Bitmap):ByteArray{
    val pixels=IntArray(1024)
    Bitmap.createScaledBitmap(bitmap,32,32,true).getPixels(pixels,0,32,0,0,32,32)
    return MatchEngine.GarmentLearner.describe(pixels)
   }
   fun selectPiece(i:Int){
    active=i;val piece=available[i];garment=piece.title;category=piece.category;shade=detectColor(piece.bitmap)
    learnedKey=photoKey(piece.bitmap)
    learnedHint=""
    val exact=db.rows("SELECT label,category,color FROM training_examples WHERE profile_id=? AND fingerprint=?",profile.toString(),learnedKey).firstOrNull()
    if(exact!=null){
     garment=exact.getValue("label");category=exact.getValue("category");shade=exact.getValue("color")
     learnedHint="Remembered from your correction on this crop"
    }else{
     val learner=MatchEngine.GarmentLearner()
     db.rows("SELECT category,features FROM training_examples WHERE profile_id=? ORDER BY id DESC LIMIT 300",profile.toString()).forEach{example->
      runCatching{learner.teach(android.util.Base64.decode(example.getValue("features"),2),example.getValue("category"))}
     }
     val guess=learner.predict(descriptor(piece.bitmap))
     if(guess in categories){
      if(guess!=category)garment=guess
      category=guess
      learnedHint="Suggested from similar examples you taught WearWise"
     }
    }
    reviewed[i]?.let{garment=it.first;category=it.second;shade=it.third}
   }
   fun draw(){
    result.removeAllViews()
    if(available.isEmpty())return
    val source=available[active]
    text(result,"Detected clothing",18,true)
    val strip=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false};result.addView(strip)
    val tiles=LinearLayout(this);strip.addView(tiles)
    available.forEachIndexed{i,piece->
     val tile=LinearLayout(this).apply{orientation=1;background=shape(if(i==active)Color.rgb(224,238,234) else bg,10);setPadding(dp(7),dp(7),dp(7),dp(5))}
     tiles.addView(tile,LinearLayout.LayoutParams(dp(108),-2).apply{marginEnd=dp(6)})
     imageCard(tile,piece.bitmap,76)
     text(tile,"Piece ${i+1} · "+if(i==active)garment else reviewed[i]?.first?:piece.title,12,true)
     tile.setOnClickListener{selectPiece(i);draw()}
    }
    text(result,"$shade $garment",19,true)
    text(result,if(active in reviewed)"Confirmed for this photo" else source.detail,12)
    if(active !in reviewed && learnedHint.isNotEmpty()){
     text(result,learnedHint,14)
     btn(result,"Use this suggestion"){
      reviewed[active]=Triple(garment,category,shade);draw()
     }
    }
    btn(result,"Select area in original photo"){
     selectArea(captured){crop->
      val manual=OutfitPhotoAnalyzer.Piece("Selected area","",crop,"Choose the type of clothing inside your selection.")
      available=available+manual
      selectPiece(available.lastIndex)
      draw()
     }
    }
    val matches=LinearLayout(this).apply{orientation=1};result.addView(matches)
    productResults(matches,source.bitmap,category,active in reviewed,"$shade $garment")
    if(active !in reviewed){
     text(result,"Which garment should I style?",17,true)
     categories.chunked(2).forEach{pair->
      val line=horizontal(result)
      pair.forEach{kind->choiceTile(line,kind,"",if(category==kind)sand else soft){
       val title=if(kind==source.category&&source.detail.contains("label",true)&&source.detail.contains("%"))source.title else kind
       reviewed[active]=Triple(title,kind,shade)
       selectPiece(active);draw()
      }}
     }
    }
    btn(result,"Correct detected clothing"){
     val editor=LinearLayout(this).apply{orientation=1;setPadding(dp(18),0,dp(18),0)}
     val name=field(editor,"Garment name",if(category.isBlank())"" else garment);text(editor,"Category");val group=pick(editor,listOf("Choose category")+categories,category)
     text(editor,"Colour");val colorChoice=pick(editor,MatchEngine.COLORS,shade)
     AlertDialog.Builder(this).setTitle("Review the garment").setView(editor).setNegativeButton("Cancel",null).setPositiveButton("Apply"){_,_->
      val kind=group.selectedItem.toString()
      if(kind !in categories)toast("Choose a category first") else{
       val entered=name.text.toString().trim()
       garment=if(entered.isBlank()||(kind!=category&&entered==garment))kind else entered
       category=kind;shade=colorChoice.selectedItem.toString()
       reviewed[active]=Triple(garment,category,shade);draw()
      }
     }.show()
    }
    if(active !in reviewed)return
    val teaching=text(result,"Teach this profile with the selected crop. Visual features and labels stay on this phone.",13)
    btn(result,"Teach WearWise"){
     val vector=android.util.Base64.encodeToString(descriptor(source.bitmap),2)
     try{
      db.writableDatabase.execSQL("INSERT OR REPLACE INTO training_examples(profile_id,fingerprint,features,category,label,color) VALUES(?,?,?,?,?,?)",
       arrayOf<Any>(profile,learnedKey,vector,category,garment,shade))
      teaching.text="Learned on this device · $shade $garment. Teach another photo of the same category for similar suggestions."
     }catch(e:android.database.SQLException){toast("Could not save this example")}
    }
    result.removeView(teaching);result.addView(teaching)
    text(result,"Recommended matching outfit",22,true)
    text(result,"Choose an occasion",12)
    val choice=pick(result,occasions,event)
    val look=LinearLayout(this).apply{orientation=1};result.addView(look)
    fun renderLook(){
     look.removeAllViews()
     val info=currentProfile()
     val suggestions=MatchEngine.styleSuggestions(category,shade,info["audience"].orEmpty(),event,info["colors"].orEmpty())
     val tiles=LinearLayout(this);look.addView(tiles)
     val selected=TextView(this).apply{setTextColor(ink);textSize=16f;setPadding(0,dp(8),0,dp(4))}
     val links=LinearLayout(this).apply{orientation=1}
     fun shopFor(title:String,color:String,name:String){
      selected.text="Find $title"
      links.removeAllViews()
      retailerButtons(links,MatchEngine.photoShoppingQuery(info["audience"].orEmpty(),color,name,event))
     }
     suggestions.forEach{suggestion->
      val owned=items().filter{it["category"]==suggestion.category&&it["color"]==suggestion.color}.firstOrNull()
      val bitmap=owned?.get("photo")?.takeIf{it.isNotBlank()}?.let{BitmapFactory.decodeFile(it)}
      val tile=LinearLayout(this).apply{orientation=1;background=shape(bg,12);setPadding(dp(7),dp(7),dp(7),dp(7))}
      tiles.addView(tile,LinearLayout.LayoutParams(0,-2,1f).apply{marginEnd=dp(5)})
      if(bitmap!=null)imageCard(tile,bitmap,84) else {
       // No fabricated catalog photos. A colour swatch shows the recommendation only.
       val colorHex=when(suggestion.color){"White"->0xf7f7f7;"Black"->0x202226;"Beige"->0xc9b693;"Brown"->0x805233;"Navy"->0x243653;"Grey"->0x808080;"Cream"->0xf0e6d2;else->0xc2c8c8}
       val swatch=View(this).apply{background=shape(Color.rgb((colorHex shr 16) and 255,(colorHex shr 8) and 255,colorHex and 255),9);contentDescription=suggestion.color+" colour swatch"}
       tile.addView(swatch,LinearLayout.LayoutParams(-1,dp(84)))
      }
      text(tile,owned?.get("name")?:suggestion.title(),14,true)
      text(tile,if(owned!=null)"Owned" else "Shop this style",12)
      tile.setOnClickListener{shopFor(owned?.get("name")?:suggestion.title(),suggestion.color,owned?.get("name")?:suggestion.name)}
     }
     look.addView(selected);look.addView(links)
     suggestions.firstOrNull()?.let{shopFor(it.title(),it.color,it.name)}
     text(look,"Style suggestions, not verified product listings. Check photos, prices and availability in the retailer.",12)
    }
    choice.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){event=choice.selectedItem.toString();renderLook()};override fun onNothingSelected(parent:AdapterView<*>?){}}
    renderLook()
    text(result,"Search for similar clothing",18,true)
    retailerButtons(result,MatchEngine.photoShoppingQuery(currentProfile()["audience"].orEmpty(),shade,garment,"Any occasion"))
    btn(result,"Visual search with photo"){shareVisualSearch(source.bitmap)}
    text(result,"Share the selected crop only if you choose a visual-search app. Its results may be similar rather than identical.",12)
    btn(result,"Use this piece in wardrobe"){
     selectedPhoto=source.bitmap;photoView?.setImageBitmap(source.bitmap)
     cat.setSelection(categories.indexOf(category).coerceAtLeast(0));color.setSelection(MatchEngine.COLORS.indexOf(shade).coerceAtLeast(0))
     label.setText(garment);form.visibility=View.VISIBLE
     form.post{(body.parent as? ScrollView)?.smoothScrollTo(0,p.top+form.top)}
    }
   }
   fun runAnalysis(){
    if(busy)return
    busy=true;result.removeAllViews();status.text="Analyzing the photo on your device…"
    OutfitPhotoAnalyzer.analyze(captured){pieces,full->
     busy=false
     if(photo!==captured||screen!="Add"||!recognition.isAttachedToWindow)return@analyze
     reviewed.clear()
     available=pieces.ifEmpty{listOf(OutfitPhotoAnalyzer.Piece("Unidentified garment","",captured,"No reliable label · correct the garment before searching."))}
     selectPiece(0)
     status.text=if(pieces.isEmpty())"Review the suggested garment before continuing." else if(full)"${pieces.size} approximate regions found · select a garment to style." else "${pieces.size} possible categories · confirm the garment."
     draw()
    }
   }
   btn(recognition,"Analyze again"){runAnalysis()}
   btn(recognition,"Enter wardrobe details manually"){form.visibility=View.VISIBLE;form.post{(body.parent as? ScrollView)?.smoothScrollTo(0,p.top+form.top)}}
   recognition.post{if(recognition.isAttachedToWindow)runAnalysis()}
  }
  if(pendingPhotos.isNotEmpty())btn(p,"Skip this photo"){photo=null;nextPhoto()}
  btn(form,"Save to wardrobe"){
   if(label.text.toString().isBlank()){toast("Enter a clothing name");return@btn}
   var path=g?.get("photo").orEmpty();var hash=g?.get("hash").orEmpty();var newFile:File?=null
   try{
    selectedPhoto?.let{bmp-> val out=java.io.ByteArrayOutputStream();bmp.compress(Bitmap.CompressFormat.JPEG,90,out);val bytes=out.toByteArray();hash=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)};val duplicate=db.rows("SELECT id FROM garments WHERE profile_id=? AND hash=?",profile.toString(),hash).any{it["id"]!=g?.get("id")};if(duplicate){toast("This photo is already in your wardrobe");return@btn};newFile=File.createTempFile("garment-",".jpg",filesDir);newFile!!.writeBytes(bytes);path=newFile!!.absolutePath}
    val values=arrayOf("name" to label.text.toString().trim(),"category" to cat.selectedItem.toString(),"color" to color.selectedItem.toString(),"pattern" to pattern.selectedItem.toString(),"photo" to path,"hash" to hash,"season" to season.selectedItem.toString(),"occasion" to occasion.selectedItem.toString(),"brand" to brand.text.toString().trim(),"garment_size" to garmentSize.text.toString().trim(),"fabric" to fabric.text.toString().trim())
    if(g==null)db.insert("garments",*values,"profile_id" to profile,"created" to System.currentTimeMillis()) else db.update("garments",g["id"]!!.toLong(),*values)
    if(newFile!=null)g?.get("photo")?.takeIf{it.isNotBlank()}?.let{File(it).delete()};editing=null;photo=null;if(pendingPhotos.isNotEmpty())nextPhoto() else show("Wardrobe")
   }catch(e:Exception){newFile?.delete();toast("Unable to save clothing")}
  }
 }
 private fun photoKey(b:Bitmap):String{
  val digest=MessageDigest.getInstance("SHA-256")
  digest.update(java.nio.ByteBuffer.allocate(8).putInt(b.width).putInt(b.height).array())
  val pixels=IntArray(b.width)
  val buffer=java.nio.ByteBuffer.allocate(b.width*4)
  for(y in 0 until b.height){
   b.getPixels(pixels,0,b.width,0,y,b.width,1)
   buffer.clear();buffer.asIntBuffer().put(pixels);digest.update(buffer.array())
  }
  return android.util.Base64.encodeToString(digest.digest(),2)
 }
 private fun features(b:Bitmap):ByteArray{
  val scaled=Bitmap.createScaledBitmap(b,8,8,true)
  return ByteArray(192){i->val rgb=scaled.getPixel(i/3%8,i/24);(rgb shr (16-i%3*8)).toByte()}
 }
 private fun productResults(parent:LinearLayout,b:Bitmap,kind:String,confirmed:Boolean,title:String){
  val key=photoKey(b)
  val rows=db.rows("SELECT w.id,w.title,w.url,w.retailer,w.price_paise,p.fingerprint,p.category,p.features FROM wishlist w JOIN product_photos p ON p.id=w.id WHERE w.profile_id=? ORDER BY w.created DESC",profile.toString()).filter{MatchEngine.productKey(it.getValue("url")).isNotEmpty()}
  val same=rows.filter{it["fingerprint"]==key}.distinctBy{MatchEngine.productKey(it.getValue("url"))}
  text(parent,"Saved product matches",19,true)
  fun product(row:Map<String,String>){
   val card=LinearLayout(this).apply{orientation=1;background=shape(soft,14);setPadding(dp(12),dp(10),dp(12),dp(10))}
   parent.addView(card)
   val encoded=db.rows("SELECT thumbnail FROM product_photos WHERE id=?",row.getValue("id")).firstOrNull()?.get("thumbnail")
   if(encoded!=null){
    val bytes=android.util.Base64.decode(encoded,2)
    BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.let{bmp->card.addView(ImageView(this).apply{setImageBitmap(bmp);scaleType=ImageView.ScaleType.FIT_CENTER},LinearLayout.LayoutParams(-1,dp(142)))}
   }
   text(card,row.getValue("title"),17,true)
   val price=row.getValue("price_paise").toLong()
   text(card,row.getValue("retailer")+(if(price>=0)" · Saved price "+money(price) else ""),14)
   val url=row.getValue("url")
   text(card,url,12).apply{setTextIsSelectable(true)}
   btn(card,"Open product"){try{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}catch(e:Exception){toast("Could not open this link")}}
  }
  if(same.isEmpty())text(parent,"No identical photo in your saved links.",14)
  else{text(parent,"Same photo · check the seller and variant",14);same.forEach{product(it)}}
  if(!confirmed)return
  val sample=features(b)
  val seen=same.map{MatchEngine.productKey(it.getValue("url"))}.toMutableSet()
  val photos=mutableSetOf(key)
  val others=rows.filter{it["category"]==kind&&it["fingerprint"]!=key}
   .sortedBy{MatchEngine.photoDistance(sample,android.util.Base64.decode(it.getValue("features"),2))}
   .distinctBy{MatchEngine.productKey(it.getValue("url"))}
   .filter{seen.add(MatchEngine.productKey(it.getValue("url")))&&photos.add(it.getValue("fingerprint"))}
  val extra=LinearLayout(this).apply{orientation=1};parent.addView(extra)
  var index=0
  val closest=others.firstOrNull()
  if(same.isEmpty() && closest!=null && MatchEngine.photoDistance(sample,android.util.Base64.decode(closest.getValue("features"),2))<=192L*20*20){
   text(parent,"Closest saved photo · verify the product",15,true)
   product(closest);index++
  }
  btn(parent,"Show similar saved products"){
   extra.removeAllViews()
   if(index>=others.size)text(extra,"No more unique saved products in this category.",14)
   else{text(extra,"Similar by category and colour layout",13);product(others[index++])}
  }
  btn(parent,"Link this photo to a product"){
   val form=LinearLayout(this).apply{orientation=1;setPadding(dp(18),0,dp(18),0)}
   val name=field(form,"Product name",title)
   val link=field(form,"Full product URL")
   val dialog=AlertDialog.Builder(this).setTitle("Save product photo").setMessage("Paste a Myntra, Amazon India or Flipkart product page. The photo stays on this phone. The link follows your wishlist sync settings.").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create()
   dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
    val url=link.text.toString().trim()
    if(MatchEngine.productKey(url).isBlank()||name.text.isBlank())link.error="Enter a name and a full product page link"
    else try{
     val size=min(1.0,320.0/max(b.width,b.height))
     val thumb=Bitmap.createScaledBitmap(b,max(1,(size*b.width).roundToInt()),max(1,(size*b.height).roundToInt()),true)
     val out=java.io.ByteArrayOutputStream();check(thumb.compress(Bitmap.CompressFormat.JPEG,88,out))
     val sql=db.writableDatabase
     sql.beginTransaction()
     try{
      val existing=db.rows("SELECT id,url FROM wishlist WHERE profile_id=?",profile.toString()).firstOrNull{MatchEngine.productKey(it.getValue("url"))==MatchEngine.productKey(url)}
      val id=existing?.getValue("id")?.toLong()?:db.insert("wishlist","profile_id" to profile,"title" to name.text.toString().trim(),"retailer" to MatchEngine.retailerForUrl(url),"url" to url,"created" to System.currentTimeMillis())
      db.insert("product_photos","id" to id,"category" to kind,"fingerprint" to key,"features" to android.util.Base64.encodeToString(sample,2),"thumbnail" to android.util.Base64.encodeToString(out.toByteArray(),2))
      sql.setTransactionSuccessful()
     }finally{sql.endTransaction()}
     dialog.dismiss();parent.removeAllViews();productResults(parent,b,kind,true,title)
    }catch(e:Exception){link.error="Could not save. Check whether this product already has a photo."}
   }}
   dialog.show()
  }
 }
 private fun selectArea(original:Bitmap,done:(Bitmap)->Unit){
  val bounds=RectF()
  val box=RectF()
  var x0=0f
  var y0=0f
  val view=object:View(this@MainActivity){
   val brush=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
   override fun onDraw(canvas:Canvas){
    val scale=min(width.toFloat()/original.width,height.toFloat()/original.height)
    val dx=(width-original.width*scale)/2
    val dy=(height-original.height*scale)/2
    bounds.set(dx,dy,width-dx,height-dy)
    canvas.drawBitmap(original,null,bounds,brush)
    if(!box.isEmpty){
     canvas.save()
     canvas.clipOutRect(box)
     canvas.drawColor(0x77000000)
     canvas.restore()
     canvas.drawRect(box,Paint().apply{color=Color.WHITE;style=Paint.Style.STROKE;strokeWidth=dp(2).toFloat()})
    }
   }
   override fun onTouchEvent(e:android.view.MotionEvent):Boolean{
    val x=e.x.coerceIn(bounds.left,bounds.right)
    val y=e.y.coerceIn(bounds.top,bounds.bottom)
    when(e.actionMasked){
     android.view.MotionEvent.ACTION_DOWN->{x0=x;y0=y;box.setEmpty()}
     android.view.MotionEvent.ACTION_MOVE,android.view.MotionEvent.ACTION_UP->box.set(min(x0,x),min(y0,y),max(x0,x),max(y0,y))
     android.view.MotionEvent.ACTION_CANCEL->box.setEmpty()
    }
    invalidate()
    return true
   }
  }
  view.contentDescription="Drag across the garment to select it"
  val wrap=LinearLayout(this)
  wrap.addView(view,LinearLayout.LayoutParams(-1,(resources.displayMetrics.heightPixels*.50f).toInt()))
  val dialog=AlertDialog.Builder(this).setTitle("Drag a box around one item").setView(wrap).setNegativeButton("Cancel",null).setPositiveButton("Use selection",null).create()
  dialog.setOnShowListener{
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
    val sx=original.width/bounds.width()
    val sy=original.height/bounds.height()
    val rect=MatchEngine.clampCrop(original.width,original.height,(box.left-bounds.left)*sx,(box.top-bounds.top)*sy,(box.right-bounds.left)*sx,(box.bottom-bounds.top)*sy)
    if(rect==null)toast("Drag a larger box around the clothing")
    else{dialog.dismiss();done(Bitmap.createBitmap(original,rect[0],rect[1],rect[2]-rect[0],rect[3]-rect[1]))}
   }
  }
  dialog.show()
 }
 private fun loadPhoto(uri:Uri):Bitmap?{
  return ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver,uri)){decoder,info,_->
   decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
   val w=info.size.width;val h=info.size.height
   val scale=min(1.0,1200.0/max(w,h).coerceAtLeast(1))
   decoder.setTargetSize((w*scale).roundToInt().coerceAtLeast(1),(h*scale).roundToInt().coerceAtLeast(1))
  }
 }
 private fun nextPhoto(){
  while(pendingPhotos.isNotEmpty()){
   photo=runCatching{loadPhoto(pendingPhotos.removeFirst())}.getOrNull()
   if(photo!=null){show("Add");return}
   toast("Skipped an unreadable image")
  }
  show("Wardrobe")
 }
 @Deprecated("Legacy activity result")
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
  super.onActivityResult(requestCode,resultCode,data);if(requestCode==987){updater.onActivityResult(requestCode);return};if(resultCode!=RESULT_OK)return
  try{
   when(requestCode){
    101->{pendingPhotos.clear();photo=data?.data?.let{loadPhoto(it)}}
    102->{pendingPhotos.clear();@Suppress("DEPRECATION") val bmp=data?.extras?.get("data") as? Bitmap;photo=bmp}
    103->{pendingPhotos.clear();data?.clipData?.let{c->for(i in 0 until minOf(c.itemCount,50))pendingPhotos.add(c.getItemAt(i).uri)}?:data?.data?.let{pendingPhotos.add(it)};editing=null;nextPhoto();return}
    else->return
   }
   if(photo==null)toast("Could not read photo") else show("Add")
  }catch(e:Exception){toast("Unable to load photo")}
 }
 private fun detectColor(b:Bitmap):String{
  val sample=Bitmap.createScaledBitmap(b,48,48,true);val palette=mapOf("Black" to 0x191919,"White" to 0xf6f6f6,"Grey" to 0x808080,"Beige" to 0xcbb99a,"Brown" to 0x77482b,"Blue" to 0x2c68bd,"Navy" to 0x243653,"Green" to 0x30965b,"Olive" to 0x77783e,"Red" to 0xbb3036,"Pink" to 0xe895b1,"Purple" to 0x8151a1,"Yellow" to 0xe8ce39,"Orange" to 0xe58331,"Cream" to 0xf3e5c5);val counts=mutableMapOf<String,Int>()
  for(y in 10..37)for(x in 10..37){val c=sample.getPixel(x,y);val match=palette.minByOrNull{(_,p)->(Color.red(c)-((p shr 16) and 255)).toDouble().pow(2)+(Color.green(c)-((p shr 8) and 255)).toDouble().pow(2)+(Color.blue(c)-(p and 255)).toDouble().pow(2)}!!.key;counts[match]=(counts[match]?:0)+1}
  return counts.maxByOrNull{it.value}?.key?:"Grey"
 }
 private fun match(g:Map<String,String>){
  body.removeAllViews();screen="Match";text(body,"Match ${g["name"]}",25,true);text(body,"Choose complementary clothes you own, or search for missing pieces.",13)
  val anchor=panel();image(anchor,g["photo"]);text(anchor,g["name"].orEmpty(),20,true);text(anchor,"${g["color"]} · ${g["category"]}",14)
  text(body,"Occasion");val occasion=pick(body,occasions,g["occasion"]?:"Any occasion")
  text(body,"Season");val season=pick(body,seasons,g["season"]?:"All seasons")
  val results=LinearLayout(this).apply{orientation=1}
  val base=g["color"]!!;val owned=items().filter{it["id"]!=g["id"]};val chosen=linkedMapOf<String,String>()
  val chosenColors=linkedMapOf<String,String>();val needsShopping=linkedMapOf<String,Boolean>()
  val profileInfo=currentProfile()
  val recap=panel();text(recap,"Outfit overview",20,true);val recapText=text(recap,"",15);body.addView(results)
  fun updateRecap(){
   val colors=listOf(base)+chosenColors.values
   val count=needsShopping.values.count{it}
   recapText.text="Colour harmony: ${MatchEngine.outfitHarmony(colors)}/100 (rule-based) · $count piece(s) to shop\nBudget preference: ₹${profileInfo["budget"]} · Check prices on the retailer."
  }
  fun draw(){
   results.removeAllViews();chosen.clear();chosenColors.clear();needsShopping.clear()
   for(cat in MatchEngine.categories(g["category"]!!)){
    val p=LinearLayout(this).apply{orientation=1;background=shape(Color.WHITE);setPadding(dp(14),dp(12),dp(14),dp(12));results.addView(this,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(12)})}
    text(p,cat,21,true)
    val relevant=owned.filter{it["category"]==cat}.sortedByDescending{MatchEngine.contextScore(base,it["color"]!!,occasion.selectedItem.toString(),it["occasion"].orEmpty(),season.selectedItem.toString(),it["season"].orEmpty())+MatchEngine.preferenceBonus(it["color"].orEmpty(),it["brand"].orEmpty(),profileInfo["colors"].orEmpty(),profileInfo["brands"].orEmpty())}
    val colors=MatchEngine.suggestedColors(base).sortedByDescending{c->MatchEngine.outfitHarmony(listOf(base)+chosenColors.values+c)-(if(c in chosenColors.values)12 else 0)}
    val labels=relevant.map{it["name"]+" · "+it["color"]+" (owned)"}+colors.map{"Shop for $it"}
    val choice=pick(p,labels)
    val details=LinearLayout(this).apply{orientation=1};p.addView(details)
    fun update(index:Int){details.removeAllViews();if(index<relevant.size){
     val item=relevant[index];image(details,item["photo"]);text(details,MatchEngine.explanation(base,item["color"]!!),14)
     text(details,"${item["season"]} · ${item["occasion"]}",13)
     chosen[cat]=item["name"]+" · "+item["color"];chosenColors[cat]=item["color"].orEmpty();needsShopping[cat]=false
    }else{
     val color=colors[index-relevant.size];chosen[cat]="$color (shopping)";chosenColors[cat]=color;needsShopping[cat]=true
     val q=MatchEngine.shoppingQuery(currentProfile()["audience"].orEmpty(),color,cat,occasion.selectedItem.toString())
     text(details,q,14);retailers.forEach{r->btn(details,"Search $r"){openShop(r,q)}}
    }
     updateRecap()
    }
    choice.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{override fun onItemSelected(parent:AdapterView<*>?,view:View?,pos:Int,id:Long){if(p.parent===results)update(pos)};override fun onNothingSelected(parent:AdapterView<*>?){}}
    update(0)
   }
   updateRecap()
  }
  val listener=object:AdapterView.OnItemSelectedListener{override fun onItemSelected(parent:AdapterView<*>?,view:View?,pos:Int,id:Long){draw()};override fun onNothingSelected(parent:AdapterView<*>?){}}
  occasion.onItemSelectedListener=listener;season.onItemSelectedListener=listener;draw()
  btn(body,"Save outfit"){db.insert("outfits","profile_id" to profile,"name" to (g["name"]+" outfit"),"anchor_id" to g["id"]!!.toLong(),"description" to chosen.entries.joinToString("\n"){it.key+": "+it.value},"occasion" to occasion.selectedItem.toString(),"created" to System.currentTimeMillis());toast("Outfit saved in database");show("Outfits")}
  btn(body,"Back to wardrobe"){show("Wardrobe")}
 }
 private fun shareVisualSearch(bitmap:Bitmap){
  AlertDialog.Builder(this).setTitle("Share garment photo?").setMessage("Choose a visual-search app, if installed. The selected photo crop will be shared only with the app you choose. WearWise does not upload it automatically.").setNegativeButton("Cancel",null).setPositiveButton("Choose app"){_,_->
   try{
    val dir=File(cacheDir,"visual-search").apply{mkdirs()}
    dir.listFiles()?.filter{System.currentTimeMillis()-it.lastModified()>86400000L}?.forEach{it.delete()}
    val file=File.createTempFile("garment-",".jpg",dir)
    file.outputStream().use{check(bitmap.compress(Bitmap.CompressFormat.JPEG,92,it))}
    val uri=androidx.core.content.FileProvider.getUriForFile(this,packageName+".updates",file)
    val send=Intent(Intent.ACTION_SEND).apply{type="image/jpeg";putExtra(Intent.EXTRA_STREAM,uri);clipData=android.content.ClipData.newRawUri("Garment photo",uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}
    startActivity(Intent.createChooser(send,"Choose a visual-search app"))
   }catch(e:Exception){toast("Could not share the photo. Open Google Lens and select your image manually.")}
  }.show()
 }
 private fun openShop(retailer:String,query:String){val url=MatchEngine.searchUrl(retailer,query);try{db.insert("shopping","profile_id" to profile,"retailer" to retailer,"query" to query,"url" to url,"created" to System.currentTimeMillis());startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}catch(e:Exception){toast("Shopping app or browser unavailable")}}
 private fun shopping(){
  val title=horizontal(body)
  val heading=text(title,"Shop",26,true)
  heading.layoutParams=LinearLayout.LayoutParams(0,-2,1f)
  text(title,"Bag",15,true).apply{
   setTextColor(green);gravity=17;minimumHeight=dp(46);minimumWidth=dp(60)
   setOnClickListener{LookSearch(this@MainActivity,db,profile).bag()}
  }
  text(title,"History",15,true).apply{
   setTextColor(green);gravity=17;minimumHeight=dp(46);minimumWidth=dp(82)
   setOnClickListener{show("History")}
  }
  val finder=LookSearch(this,db,profile)
  val initial=shopQuery
  shopQuery=""
  finder.storefront(body,initial,{
   editing=null;photo=null;pendingPhotos.clear();show("Add")
  },{show("Wishlist")})
  val row=horizontal(body)
  choiceTile(row,"Compare","Prices & reviews",soft){askWearWise()}
  choiceTile(row,"Results","Comparisons",sand){startActivity(Intent(this,ComparisonActivity::class.java).putExtra("profile",profile))}
  val more=panel()
  text(more,"More ways to shop",18,true)
  btn(more,"Advanced filters & retailer links"){show("Filters")}
 }
 private fun advancedShopping(){
  text(body,"Shopping searches",24,true)
  val top=panel();val q=field(top,"Search matching clothes",shopQuery)
  text(top,"Browse for",15,true)
  val row=horizontal(top)
  listOf("Men","Women","Child").forEach{group->choiceTile(row,if(group=="Child")"Kids" else group,"",if(shopAudience==group)sand else soft){shopAudience=group;shopQuery=q.text.toString();show("Filters")}}
  text(top,"Build a search",18,true)
  text(top,"Category");val category=pick(top,categories,shopCategory)
  text(top,"Colour");val shade=pick(top,listOf("Any colour")+MatchEngine.COLORS,"Any colour")
  text(top,"Occasion");val occasion=pick(top,occasions)
  val brand=field(top,"Brand (optional)")
  val size=field(top,"Size (optional)",currentProfile()["size"].orEmpty())
  btn(top,"Use these filters"){
   shopCategory=category.selectedItem.toString()
   q.setText(MatchEngine.refinedShoppingQuery(shopAudience.ifBlank{currentProfile()["audience"].orEmpty()},shade.selectedItem.toString(),shopCategory,occasion.selectedItem.toString(),brand.text.toString(),size.text.toString()))
   shopQuery=q.text.toString()
  }
  text(top,"Budget preference: ₹"+currentProfile()["budget"]+" · Search terms only; verify prices and sizes on each store.",13).setTextColor(muted)
  val stores=panel();text(stores,"Choose a retailer",20,true)
  retailers.forEach{r->btn(stores,"Search $r"){val query=q.text.toString().trim();if(query.isNotBlank()){shopQuery=query;openShop(r,query)}else toast("Enter clothing search or use the filters")}}
  btn(stores,"Open saved shopping items"){show("Wishlist")}
 }
 private fun searchHistory(){
  btn(body,"Back to Shop"){show("Shopping")}
  text(body,"Recent searches",18,true)
  val recent=db.rows("SELECT * FROM shopping WHERE profile_id=? ORDER BY created DESC LIMIT 20",profile.toString())
  if(recent.isEmpty())text(body,"Searches will appear here after you visit a retailer.",14).setTextColor(muted)
  recent.distinctBy{it["retailer"] to it["query"]}.forEach{val card=panel();text(card,it["retailer"]+" · "+it["query"],15,true);btn(card,"Search again"){openShop(it["retailer"]!!,it["query"]!!)}}
 }
 private fun wishlist(){
  text(body,"Saved shopping items",24,true);val p=panel();text(p,"Save a retailer product link",19,true)
  val title=field(p,"Item description");val link=field(p,"HTTPS product link from retailer");val price=field(p,"Price in rupees (optional)").apply{inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL}
  text(p,"Enter a price seen on the retailer. It is not automatically updated.",13)
  btn(p,"Save item"){
   val url=link.text.toString().trim();val retailer=MatchEngine.retailerForUrl(url)
   if(retailer.isBlank()||title.text.isBlank()){toast("Enter a name and full Amazon, Flipkart or Myntra HTTPS link");return@btn}
   val paise=try{MatchEngine.parsePricePaise(price.text.toString())}catch(e:Exception){toast("Enter a valid price");return@btn}
   try{db.insert("wishlist","profile_id" to profile,"title" to title.text.toString().trim(),"retailer" to retailer,"url" to url,"price_paise" to paise,"created" to System.currentTimeMillis());show("Wishlist")}catch(e:Exception){toast("Item may already be saved")}
  }
  val rows=db.rows("SELECT * FROM wishlist WHERE profile_id=? ORDER BY created DESC",profile.toString())
  val unbought=rows.filter{it["purchased"]=="0"}
  val total=unbought.sumOf{it["price_paise"]!!.toLong().coerceAtLeast(0)}
  val budget=currentProfile()["budget"]!!.toLong()*100
  val stat=panel();text(stat,"Shopping budget",20,true);text(stat,"Known saved prices: "+money(total)+" · Budget: "+money(budget));text(stat,if(total>budget)"Above your budget" else "Remaining based on known prices: "+money(budget-total),14);if(unbought.any{it["price_paise"]=="-1"})text(stat,"Some items have no entered price.",13)
  val filters=panel();text(filters,"Find saved items",18,true)
  val search=field(filters,"Search saved items")
  val store=pick(filters,listOf("All retailers")+retailers)
  val status=pick(filters,listOf("All items","Still to buy","Purchased"))
  val sort=pick(filters,listOf("Recently saved","Price: low to high","Price: high to low"))
  val results=LinearLayout(this).apply{orientation=1};body.addView(results)
  fun drawSaved(){
   results.removeAllViews()
   val filtered=rows.filter{row->
    (store.selectedItem.toString()=="All retailers"||store.selectedItem.toString()==row["retailer"])&&
    (status.selectedItem.toString()=="All items"||(status.selectedItem.toString()=="Purchased")== (row["purchased"]=="1"))&&
    (row["title"].orEmpty()+" "+row["retailer"].orEmpty()).contains(search.text.toString().trim(),true)
   }
   val sorted=when(sort.selectedItem.toString()){
    "Price: low to high"->filtered.sortedBy{it["price_paise"]?.toLongOrNull()?.takeIf{v->v>=0}?:Long.MAX_VALUE}
    "Price: high to low"->filtered.sortedByDescending{it["price_paise"]?.toLongOrNull()?:-1L}
    else->filtered
   }
   text(results,"${sorted.size} saved items",15,true)
   if(sorted.isEmpty())text(results,"No saved items match these filters.",14).setTextColor(muted)
   for(row in sorted){
    val card=LinearLayout(this).apply{orientation=1;background=shape(Color.WHITE,16);setPadding(dp(14),dp(12),dp(14),dp(12))}
    results.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})
    text(card,row["retailer"].orEmpty(),13,true).setTextColor(green)
    text(card,row["title"].orEmpty(),20,true)
    text(card,if(row["price_paise"]=="-1")"Price not entered" else money(row["price_paise"]!!.toLong())+" · saved price",18,true)
    text(card,if(row["purchased"]=="1")"Marked purchased" else "Not marked purchased",13)
    if(MatchEngine.productKey(row.getValue("url")).isNotBlank())btn(card,"I like this"){LookSearch(this,db,profile).compare(row.getValue("url"))}
    btn(card,"Open retailer"){val url=row["url"].orEmpty();if(MatchEngine.retailerForUrl(url).isNotBlank())try{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}catch(e:Exception){toast("Browser unavailable")}}
    btn(card,"Edit saved price"){
     val input=EditText(this).apply{hint="Price in rupees (optional)";inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;if(row["price_paise"]!="-1")setText(java.math.BigDecimal.valueOf(row["price_paise"]!!.toLong(),2).toPlainString())}
     val dialog=AlertDialog.Builder(this).setTitle("Update saved price").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create()
     dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{try{val value=MatchEngine.parsePricePaise(input.text.toString());db.update("wishlist",row["id"]!!.toLong(),"price_paise" to value);dialog.dismiss();show("Wishlist")}catch(e:Exception){input.error="Enter a valid price"}}};dialog.show()
    }
    btn(card,if(row["purchased"]=="1")"Mark not purchased" else "Mark purchased"){db.update("wishlist",row["id"]!!.toLong(),"purchased" to if(row["purchased"]=="1")0 else 1);show("Wishlist")}
    btn(card,"Remove saved item"){AlertDialog.Builder(this).setTitle("Remove saved item?").setNegativeButton("Cancel",null).setPositiveButton("Remove"){_,_->db.delete("wishlist",row["id"]!!.toLong());show("Wishlist")}.show()}
   }
  }
  val listener=object:AdapterView.OnItemSelectedListener{override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){drawSaved()};override fun onNothingSelected(parent:AdapterView<*>?){}}
  listOf(store,status,sort).forEach{it.onItemSelectedListener=listener}
  search.addTextChangedListener(object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){drawSaved()};override fun afterTextChanged(s:android.text.Editable?){} })
  drawSaved()
 }
 private fun money(paise:Long)=java.text.NumberFormat.getCurrencyInstance(java.util.Locale("en","IN")).format(java.math.BigDecimal.valueOf(paise,2))
 private fun outfits(){text(body,"Saved outfits",24,true);val rows=db.rows("SELECT * FROM outfits WHERE profile_id=? ORDER BY created DESC",profile.toString());if(rows.isEmpty())text(body,"Match clothing and save your first outfit.");rows.forEach{o->val p=panel();text(p,o["name"].orEmpty(),20,true);text(p,o["description"].orEmpty());val count=db.rows("SELECT COUNT(*) AS n FROM wear_history WHERE outfit_id=?",o["id"]!!).first()["n"];text(p,"Worn $count times",13);btn(p,"Mark worn today"){db.insert("wear_history","outfit_id" to o["id"]!!.toLong(),"worn_at" to System.currentTimeMillis());show("Outfits")};btn(p,"Delete saved outfit"){db.delete("outfits",o["id"]!!.toLong());show("Outfits")}}}
 private fun profiles(){
  text(body,"My account",24,true);val release=panel();text(release,"App version",20,true);text(release,"WearWise "+updater.version()+" · "+updater.channel(),14);btn(release,"Check for updates"){updater.check()};text(body,"Family profiles",22,true);val cloudPanel=panel();text(cloudPanel,"Cloud database",20,true);text(cloudPanel,cloud.status(),14);btn(cloudPanel,"Manage cloud sync"){cloud.open()};db.rows("SELECT * FROM profiles ORDER BY id").forEach{p->btn(body,p["name"]+" · "+p["audience"]){profile=p["id"]!!.toLong();getPreferences(0).edit().putLong("profile",profile).apply();show("Profile")}}
  val p=panel();val f=currentProfile();text(p,"Edit selected profile",20,true);val name=field(p,"Name",f["name"].orEmpty());val audience=pick(p,listOf("Adult","Men","Women","Teenager","Child"),f["audience"].orEmpty());val size=field(p,"Clothing sizes",f["size"].orEmpty());val style=field(p,"Preferred style",f["style"].orEmpty());val budget=field(p,"Budget in rupees",f["budget"].orEmpty()).apply{inputType=android.text.InputType.TYPE_CLASS_NUMBER};val colors=field(p,"Favourite colours",f["colors"].orEmpty());val brands=field(p,"Favourite brands",f["brands"].orEmpty());val measurements=field(p,"Measurements (optional)",f["measurements"].orEmpty());val tone=field(p,"Skin tone (optional)",f["skin_tone"].orEmpty());val preferences=field(p,"Clothing preferences",f["preferences"].orEmpty());val climate=field(p,"Climate preferences",f["climate"].orEmpty());text(p,"Measurements, skin tone and climate are stored on this device only.",13);btn(p,"Save profile"){val amount=budget.text.toString().toIntOrNull();if(name.text.isBlank()||amount==null||amount<0){toast("Check name and budget");return@btn};db.update("profiles",profile,"name" to name.text.toString().trim(),"audience" to audience.selectedItem.toString(),"size" to size.text.toString(),"style" to style.text.toString(),"budget" to amount,"colors" to colors.text.toString(),"brands" to brands.text.toString(),"measurements" to measurements.text.toString(),"skin_tone" to tone.text.toString(),"preferences" to preferences.text.toString(),"climate" to climate.text.toString());show("Profile")}
  btn(body,"Add family profile"){val input=EditText(this).apply{hint="Profile name"};AlertDialog.Builder(this).setTitle("New local profile").setMessage("Manage children's profiles as a parent or guardian. Photos stay on the device. Cloud sync is optional and requires guardian consent.").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Create"){_,_->if(input.text.isNotBlank()){profile=db.insert("profiles","name" to input.text.toString().trim(),"audience" to "Adult");getPreferences(0).edit().putLong("profile",profile).apply();show("Profile")}}.show()}
  val local=panel()
  text(local,"Garment learning",19,true)
  val counts=db.rows("SELECT category,COUNT(*) AS n FROM training_examples WHERE profile_id=? GROUP BY category",profile.toString())
  text(local,"Confirm a garment and tap Teach WearWise. Similar suggestions use up to 300 recent samples in this profile.",14)
  counts.forEach{row->text(local,row.getValue("category")+" · "+row.getValue("n"),14)}
  if(counts.isNotEmpty())btn(local,"Clear learned examples"){
   AlertDialog.Builder(this).setTitle("Clear this profile’s training examples?").setMessage("Your wardrobe, photos and wishlist will stay unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Clear"){_,_->
    db.writableDatabase.delete("training_examples","profile_id=?",arrayOf(profile.toString()))
    show("Profile")
   }.show()
  }
  if(profile!=1L)btn(body,"Delete this family profile"){AlertDialog.Builder(this).setTitle("Delete this profile and its data?").setNegativeButton("Cancel",null).setPositiveButton("Delete"){_,_->val photos=items().mapNotNull{it["photo"]};db.delete("profiles",profile);photos.filter{it.isNotBlank()}.forEach{File(it).delete()};profile=1;getPreferences(0).edit().putLong("profile",1).apply();show("Profile")}.show()}
 }
 @Deprecated("Legacy back") override fun onBackPressed(){when(screen){"Home"->super.onBackPressed();"History","Filters"->show("Shopping");else->show("Home")}}
 override fun onDestroy(){db.close();super.onDestroy()}
}

