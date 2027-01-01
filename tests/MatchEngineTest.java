import com.wearwise.app.MatchEngine;
public class MatchEngineTest {
 public static void main(String[] args){
  assert MatchEngine.score("Olive","Beige")==95;
  assert MatchEngine.score("Green","Black")==86;
  assert MatchEngine.score("Red","Red")==72;
  assert MatchEngine.categories("Top").contains("Bottom");
  assert MatchEngine.suggestedColors("Black").size()>0;
  assert MatchEngine.searchUrl("Amazon","beige trousers").equals("https://www.amazon.in/s?k=beige+trousers");
  assert MatchEngine.searchUrl("Flipkart","a&b").endsWith("a%26b");
  assert MatchEngine.searchUrl("Myntra","white shoes").endsWith("white-shoes");
  try{MatchEngine.searchUrl("Unknown","x");throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("PASS: colour matching, garment categories and safe retailer search URLs");
 }
}
