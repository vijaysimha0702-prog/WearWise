import com.wearwise.app.MatchEngine;
public class MatchEngineTest {
 public static void main(String[] args){
  assert MatchEngine.score("Olive","Beige")==95;
  assert MatchEngine.score("Green","Black")==86;
  assert MatchEngine.score("Red","Red")==72;
  assert MatchEngine.contextScore("Olive","Beige","Office","Office","Winter","Winter")>MatchEngine.contextScore("Olive","Beige","Office","Party","Winter","Summer");
  assert MatchEngine.shoppingQuery("Women","Beige","Bottom","Office").equals("women beige office trousers");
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
  System.out.println("PASS: colour matching, garment categories and safe retailer search URLs");
 }
}
