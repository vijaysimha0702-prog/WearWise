import sqlite3, pathlib, re, tempfile
source=(pathlib.Path(__file__).parents[1]/'app/src/main/java/com/wearwise/app/Db.kt').read_text()
statements=re.findall(r'db\.execSQL\("([^"]+)"\)',source)
assert len(statements)==20, statements
with tempfile.TemporaryDirectory() as directory:
 path=pathlib.Path(directory)/'test.db'
 db=sqlite3.connect(path);db.execute('PRAGMA foreign_keys=ON')
 for statement in statements[:7]:db.execute(statement)
 db.execute("INSERT INTO garments(id,profile_id,name,category,color,pattern,created) VALUES(99,1,'Legacy item','Top','Green','Solid',1)")
 for statement in statements[7:18]:db.execute(statement)
 assert db.execute("SELECT name,season,occasion FROM garments WHERE id=99").fetchone()==("Legacy item","All seasons","Any occasion")
 db.execute("DELETE FROM garments WHERE id=99")
 db.execute("INSERT INTO profiles(id,name,audience) VALUES(2,'Family','Child')")
 db.execute("INSERT INTO garments(id,profile_id,name,category,color,pattern,hash,created) VALUES(1,1,'Shirt','Top','Olive','Solid','photo1',1)")
 db.execute("INSERT INTO garments(id,profile_id,name,category,color,pattern,hash,created) VALUES(2,2,'Shirt','Top','Blue','Solid','photo1',1)")
 db.execute("INSERT INTO garments(id,profile_id,name,category,color,pattern,created) VALUES(3,1,'Chinos','Bottom','Beige','Solid',1)")
 db.execute("INSERT INTO garments(id,profile_id,name,category,color,pattern,created) VALUES(4,1,'Shoes','Footwear','White','Solid',1)")
 try:
  db.execute("INSERT INTO garments(profile_id,name,category,color,pattern,hash,created) VALUES(1,'Duplicate','Top','Olive','Solid','photo1',1)")
  raise AssertionError('Duplicate was allowed')
 except sqlite3.IntegrityError:pass
 db.execute("INSERT INTO outfits(id,profile_id,name,anchor_id,description,created) VALUES(1,1,'Look',1,'Beige trousers',1)")
 db.execute("INSERT INTO wear_history(outfit_id,worn_at) VALUES(1,1)")
 db.execute("INSERT INTO wishlist(profile_id,title,retailer,url,price_paise,created) VALUES(1,'Shoes','Amazon','https://www.amazon.in/dp/example',12345,1)")
 db.execute("INSERT INTO shopping(profile_id,retailer,query,url,created) VALUES(1,'Amazon','beige trousers','https://www.amazon.in/s?k=beige+trousers',1)")
 db.execute(statements[18])
 db.execute("INSERT INTO product_photos VALUES(1,'sample','Footwear','rgb','image')")
 assert db.execute("SELECT count(*) FROM wishlist w JOIN product_photos p ON p.id=w.id WHERE profile_id=2").fetchone()[0]==0
 db.execute(statements[19])
 db.execute("INSERT INTO training_examples VALUES(1,1,'a','vec','Top','Shirt','Navy')")
 db.execute("INSERT INTO training_examples VALUES(2,2,'a','vec','Bottom','Jeans','Blue')")
 db.execute("UPDATE training_examples SET label='Tee' WHERE profile_id=1 AND fingerprint='a'")
 db.commit();db.close()
 db=sqlite3.connect(path);db.execute('PRAGMA foreign_keys=ON')
 assert db.execute("SELECT COUNT(*) FROM garments WHERE profile_id=1").fetchone()[0]==3
 assert db.execute("SELECT COUNT(*) FROM garments WHERE profile_id=2").fetchone()[0]==1
 assert db.execute("SELECT COUNT(*) FROM wear_history").fetchone()[0]==1
 assert db.execute("SELECT COUNT(*) FROM shopping").fetchone()[0]==1
 assert db.execute("SELECT price_paise FROM wishlist").fetchone()[0]==12345
 db.execute("UPDATE garments SET color='Green' WHERE id=1")
 assert db.execute("SELECT color FROM garments WHERE id=1").fetchone()[0]=='Green'
 db.execute("DELETE FROM garments WHERE id=1")
 assert db.execute("SELECT anchor_id FROM outfits WHERE id=1").fetchone()[0] is None
 db.execute("DELETE FROM profiles WHERE id=1")
 assert db.execute("SELECT profile_id, label FROM training_examples").fetchall()==[(2,'Jeans')]
 for table in ['outfits','wear_history','shopping','wishlist','product_photos']:
  assert db.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]==0
 assert db.execute("SELECT COUNT(*) FROM garments").fetchone()[0]==1
 db.close()
print('PASS: SQLite persistence, family separation, photo deduplication, editing, history and cascading deletion')
