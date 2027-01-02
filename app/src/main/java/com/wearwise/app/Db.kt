package com.wearwise.app
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.content.ContentValues

class Db(context:Context):SQLiteOpenHelper(context,"wearwise.db",null,6){
 override fun onConfigure(db:SQLiteDatabase){db.setForeignKeyConstraintsEnabled(true)}
 override fun onCreate(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE profiles(id INTEGER PRIMARY KEY, name TEXT NOT NULL, audience TEXT NOT NULL, size TEXT NOT NULL DEFAULT '', style TEXT NOT NULL DEFAULT '', budget INTEGER NOT NULL DEFAULT 2000, colors TEXT NOT NULL DEFAULT '', brands TEXT NOT NULL DEFAULT '')")
  db.execSQL("CREATE TABLE garments(id INTEGER PRIMARY KEY, profile_id INTEGER NOT NULL REFERENCES profiles(id) ON DELETE CASCADE, name TEXT NOT NULL, category TEXT NOT NULL, color TEXT NOT NULL, pattern TEXT NOT NULL, photo TEXT NOT NULL DEFAULT '', hash TEXT NOT NULL DEFAULT '', created INTEGER NOT NULL)")
  db.execSQL("CREATE UNIQUE INDEX garment_photo_dedupe ON garments(profile_id,hash) WHERE hash <> ''")
  db.execSQL("CREATE TABLE outfits(id INTEGER PRIMARY KEY, profile_id INTEGER NOT NULL REFERENCES profiles(id) ON DELETE CASCADE, name TEXT NOT NULL, anchor_id INTEGER REFERENCES garments(id) ON DELETE SET NULL, description TEXT NOT NULL, created INTEGER NOT NULL)")
  db.execSQL("CREATE TABLE wear_history(id INTEGER PRIMARY KEY, outfit_id INTEGER NOT NULL REFERENCES outfits(id) ON DELETE CASCADE, worn_at INTEGER NOT NULL)")
  db.execSQL("CREATE TABLE shopping(id INTEGER PRIMARY KEY, profile_id INTEGER NOT NULL REFERENCES profiles(id) ON DELETE CASCADE, retailer TEXT NOT NULL, query TEXT NOT NULL, url TEXT NOT NULL, created INTEGER NOT NULL)")
  db.execSQL("INSERT INTO profiles(id,name,audience) VALUES(1,'My wardrobe','Adult')")
  migrateV2(db)
  migrateV3(db)
  migrateV4(db)
  migrateV5(db)
  migrateV6(db)
 }
 override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){
  require(oldVersion in 1..5&&newVersion==6){"Unsupported database migration"}
  if(oldVersion<2)migrateV2(db)
  if(oldVersion<3)migrateV3(db)
  if(oldVersion<4)migrateV4(db)
  if(oldVersion<5)migrateV5(db)
  migrateV6(db)
 }
 private fun migrateV2(db:SQLiteDatabase){
  db.execSQL("ALTER TABLE profiles ADD COLUMN measurements TEXT NOT NULL DEFAULT ''")
  db.execSQL("ALTER TABLE profiles ADD COLUMN skin_tone TEXT NOT NULL DEFAULT ''")
  db.execSQL("ALTER TABLE profiles ADD COLUMN preferences TEXT NOT NULL DEFAULT ''")
  db.execSQL("ALTER TABLE profiles ADD COLUMN climate TEXT NOT NULL DEFAULT ''")
  db.execSQL("ALTER TABLE garments ADD COLUMN season TEXT NOT NULL DEFAULT 'All seasons'")
  db.execSQL("ALTER TABLE garments ADD COLUMN occasion TEXT NOT NULL DEFAULT 'Any occasion'")
  db.execSQL("ALTER TABLE garments ADD COLUMN brand TEXT NOT NULL DEFAULT ''")
  db.execSQL("ALTER TABLE garments ADD COLUMN garment_size TEXT NOT NULL DEFAULT ''")
  db.execSQL("ALTER TABLE garments ADD COLUMN fabric TEXT NOT NULL DEFAULT ''")
  db.execSQL("ALTER TABLE outfits ADD COLUMN occasion TEXT NOT NULL DEFAULT 'Any occasion'")
 }
 private fun migrateV3(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE wishlist(id INTEGER PRIMARY KEY, profile_id INTEGER NOT NULL REFERENCES profiles(id) ON DELETE CASCADE, title TEXT NOT NULL, retailer TEXT NOT NULL, url TEXT NOT NULL, price_paise INTEGER NOT NULL DEFAULT -1, purchased INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL, UNIQUE(profile_id,url))")
 }
 private fun migrateV4(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE product_photos(id INTEGER PRIMARY KEY REFERENCES wishlist(id) ON DELETE CASCADE, fingerprint TEXT NOT NULL, category TEXT NOT NULL, features TEXT NOT NULL, thumbnail TEXT NOT NULL)")
 }
 private fun migrateV5(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE training_examples(id INTEGER PRIMARY KEY, profile_id INTEGER NOT NULL REFERENCES profiles(id) ON DELETE CASCADE, fingerprint TEXT NOT NULL, features TEXT NOT NULL, category TEXT NOT NULL, label TEXT NOT NULL, color TEXT NOT NULL, UNIQUE(profile_id,fingerprint))")
 }
 private fun migrateV6(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE bag(id INTEGER PRIMARY KEY, profile_id INTEGER NOT NULL REFERENCES profiles(id) ON DELETE CASCADE, product TEXT NOT NULL, color TEXT NOT NULL, size TEXT NOT NULL, quantity INTEGER NOT NULL CHECK(quantity BETWEEN 1 AND 10), snapshot TEXT NOT NULL, UNIQUE(profile_id,product,color,size))")
  db.execSQL("CREATE TABLE item_details(id INTEGER PRIMARY KEY REFERENCES wishlist(id) ON DELETE CASCADE, snapshot TEXT NOT NULL)")
 }
 fun insert(table:String,vararg fields:Pair<String,Any?>):Long= writableDatabase.insertOrThrow(table,null,values(*fields))
 fun update(table:String,id:Long,vararg fields:Pair<String,Any?>){writableDatabase.update(table,values(*fields),"id=?",arrayOf(id.toString()))}
 fun delete(table:String,id:Long){writableDatabase.delete(table,"id=?",arrayOf(id.toString()))}
 fun rows(sql:String,vararg args:String):List<Map<String,String>> = readableDatabase.rawQuery(sql,args).use{c->buildList{while(c.moveToNext())add(c.columnNames.indices.associate{c.columnNames[it] to (c.getString(it)?:"")})}}
 // Only structured records are synchronized; local photo paths and hashes never leave the phone.
 fun cloudRecords():List<Pair<String,Map<String,String>>> = readableDatabase.run {
  beginTransaction()
  try {
   val all=mutableListOf<Pair<String,Map<String,String>>>()
   for(t in listOf("profiles","garments","outfits","wear_history","shopping","wishlist")){
    rows("SELECT * FROM $t").forEach{row ->
     val safe=row.filterKeys{it !in setOf("photo","hash","measurements","skin_tone","climate")}
     all.add(t+"_"+row.getValue("id") to safe+("kind" to t))
    }
   }
   setTransactionSuccessful()
   all
  }finally{endTransaction()}
 }
 private fun values(vararg pairs:Pair<String,Any?>)=ContentValues().apply{pairs.forEach{(k,v)->when(v){null->putNull(k);is Int->put(k,v);is Long->put(k,v);else->put(k,v.toString())}}}
}
