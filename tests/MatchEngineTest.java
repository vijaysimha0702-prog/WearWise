import com.wearwise.app.MatchEngine;
public class MatchEngineTest {
 public static void main(String[] args){
  String[] item={"Acme","P-1","Black","trousers"};
  String[] equivalent={"ACME","p-1","black","Trousers"};
  var sizes=java.util.List.of("30","32");
  assert MatchEngine.sameVariant(item,equivalent,"32",sizes);
  assert !MatchEngine.sameVariant(item,equivalent,"34",sizes);
  assert !MatchEngine.sameVariant(item,equivalent,"",sizes);
  assert !MatchEngine.sameVariant(item,equivalent,"32",java.util.List.of());
  for(int i=0;i<4;i++){
   var changed=item.clone();changed[i]="other";
   assert !MatchEngine.sameVariant(item,changed,"32",sizes);
   changed[i]="unknown";
   assert !MatchEngine.sameVariant(changed,changed,"32",sizes);
  }
  var learner=new MatchEngine.GarmentLearner();
  java.util.function.IntFunction<byte[]> patterned=shift->{
   int[] px=new int[1024];
   for(int y=0;y<32;y++)for(int x=0;x<32;x++){
    int xx=shift<0?31-x:x;
    int base=xx<10||y<5?180:30;
    px[y*32+x]=(base+Math.abs(shift))*0x010101;
   }
   return MatchEngine.GarmentLearner.describe(px);
  };
  byte[] held=patterned.apply(-4);
  learner.teach(patterned.apply(0),"Top");
  learner.teach(patterned.apply(0),"Top");
  assert learner.predict(held).isEmpty();
  learner.teach(patterned.apply(10),"Top");
  assert learner.predict(held).equals("Top");
  assert learner.predict(patterned.apply(70)).isEmpty();
  assert learner.predict(new byte[224]).isEmpty();
  assert learner.predict(new byte[20]).isEmpty();
  learner.teach(patterned.apply(5),"Bottom");
  assert learner.predict(held).isEmpty();
  System.out.println("PASS: learning, mirrored holdout, sparse, duplicate, unclear and conflicting examples");

  assert MatchEngine.productKey("https://www.myntra.com/shirts/test/123456/buy?x=y").equals("Myntra/123456");
  assert MatchEngine.productKey("https://www.amazon.in/dp/B123456789?tag=x").equals(MatchEngine.productKey("https://amazon.in/abc/dp/B123456789"));
  assert MatchEngine.productKey("https://www.flipkart.com/shirt/p/itm123?pid=ABC").equals("Flipkart/itm123");
  assert MatchEngine.productKey("https://www.amazon.in/s?k=shoes").isEmpty();
  assert MatchEngine.productKey("https://evil.com/dp/B123456789").isEmpty();
  byte[] px=new byte[192],py=new byte[192];py[0]=(byte)255;
  assert MatchEngine.photoDistance(px,px)==0 && MatchEngine.photoDistance(px,py)==65025;
  assert MatchEngine.score("Olive","Beige")==95;
  assert MatchEngine.score("Green","Black")==86;
  assert MatchEngine.score("Red","Red")==72;
  assert MatchEngine.contextScore("Olive","Beige","Office","Office","Winter","Winter")>MatchEngine.contextScore("Olive","Beige","Office","Party","Winter","Summer");
  assert MatchEngine.shoppingQuery("Women","Beige","Bottom","Office").equals("women beige office trousers");
  assert MatchEngine.refinedShoppingQuery("Men","Any colour","Footwear","Any occasion","Campus","9").equals("men shoes Campus size 9");
  assert MatchEngine.refinedShoppingQuery("Women","Blue","Top","Office","","").equals("women blue office top");
  assert MatchEngine.retailerForUrl("https://www.amazon.in/dp/example").equals("Amazon");
  assert MatchEngine.retailerForUrl("https://amazon.in.evil.test/dp/example").isEmpty();
  assert MatchEngine.retailerForUrl("https://www.amazon.in@evil.test/dp/example").isEmpty();
  assert MatchEngine.parsePricePaise("199.50")==19950;
  assert MatchEngine.parsePricePaise("")==-1;
  try{MatchEngine.parsePricePaise("-10");throw new AssertionError();}catch(IllegalArgumentException expected){}
  assert MatchEngine.categories("Top").contains("Bottom");
  assert MatchEngine.suggestedColors("Black").size()>0;
  assert MatchEngine.searchUrl("Amazon","beige trousers").equals("https://www.amazon.in/s?k=beige+trousers");
  assert MatchEngine.searchUrl("Flipkart","a&b").endsWith("a%26b");
  assert MatchEngine.searchUrl("Myntra","white shoes").endsWith("white-shoes");
  try{MatchEngine.searchUrl("Unknown","x");throw new AssertionError();}catch(IllegalArgumentException expected){}
  assert MatchEngine.categoryForLabel("Jacket").equals("Outerwear");
  assert MatchEngine.categoryForLabel(" Sari ").equals("Ethnic wear");
  assert MatchEngine.categoryForLabel("Shoe").equals("Footwear");
  assert MatchEngine.categoryForLabel("Person").isEmpty();
  assert MatchEngine.categoryForLabel(null).isEmpty();
  assert MatchEngine.outfitHarmony(java.util.List.of("Olive"))==0;
  assert MatchEngine.outfitHarmony(java.util.List.of("Olive","Beige"))==95;
  assert MatchEngine.outfitHarmony(java.util.List.of("Navy","Beige","White"))>=80;
  assert MatchEngine.preferenceBonus("Navy","Roadster","blue, navy","Roadster;Other")==11;
  assert MatchEngine.preferenceBonus("Navy","", "red","")==0;
  assert java.util.Arrays.equals(MatchEngine.clampCrop(100,200,-15,10,120,180),new int[]{0,10,100,180});
  assert MatchEngine.clampCrop(100,100,20,20,23,50)==null;
  assert MatchEngine.clampCrop(100,100,Float.NaN,0,99,99)==null;
  assert MatchEngine.photoShoppingQuery("Men","Navy","Blazer","Office").equals("men navy blazer office");
  var look=MatchEngine.styleSuggestions("Top","Navy","Men","Casual","");
  assert look.size()==3;
  assert look.get(0).title().equals("Beige chinos");
  assert look.get(1).title().equals("White sneakers");
  assert look.get(2).title().equals("Brown leather watch");
  for(String category:java.util.List.of("Top","Bottom","Dress","Ethnic wear","Outerwear","Footwear","Accessories"))
   for(String color:MatchEngine.COLORS){
    var suggestions=MatchEngine.styleSuggestions(category,color,"Women","Office","Cream");
    assert suggestions.size()==3;
    assert suggestions.stream().map(p->p.category).distinct().count()==3;
    assert suggestions.stream().allMatch(p->p.styleId>=0&&p.styleId<12);
   }
  assert MatchEngine.styleSuggestions("Top","Navy","Men","Office","").get(0).title().equals("Black tailored trousers");
  System.out.println("PASS: visual matching outfit catalogue across categories and colours");
  System.out.println("PASS: outfit region crop bounds, photo shopping query");
  System.out.println("PASS: colour matching, garment label mapping, outfit harmony, preference ranking and safe retailer search URLs");
 }
}

