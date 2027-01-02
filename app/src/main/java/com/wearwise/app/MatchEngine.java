package com.wearwise.app;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
public final class MatchEngine {
 public static final List<String> COLORS=List.of("Black","White","Grey","Beige","Brown","Blue","Navy","Green","Olive","Red","Pink","Purple","Yellow","Orange","Cream");
 private static final Set<String> NEUTRAL=Set.of("Black","White","Grey","Beige","Brown","Navy","Cream");
 private static final Map<String,List<String>> PAIRS=Map.of("Green",List.of("Beige","Cream","White","Brown"),"Olive",List.of("Beige","Cream","Black","White"),"Blue",List.of("White","Grey","Beige","Brown"),"Red",List.of("Black","White","Navy","Cream"),"Pink",List.of("Grey","White","Navy","Cream"),"Purple",List.of("Cream","Grey","White","Black"),"Yellow",List.of("Navy","Grey","White","Brown"),"Orange",List.of("Navy","Cream","Brown","White"));
 public static List<String> suggestedColors(String color){return PAIRS.getOrDefault(color,List.of("White","Beige","Navy","Grey")).stream().filter(c->!c.equals(color)).collect(java.util.stream.Collectors.toList());}
 public static int score(String a,String b){if(a.equals(b))return 72;if(suggestedColors(a).contains(b)||suggestedColors(b).contains(a))return 95;if(NEUTRAL.contains(a)||NEUTRAL.contains(b))return 86;return 55;}
 public static String explanation(String a,String b){if(a.equals(b))return "Monochromatic pairing; vary textures for contrast.";if(score(a,b)>=90)return "A suggested coordinated colour pairing.";if(score(a,b)>=80)return "A neutral shade balances the outfit.";return "A bold colour combination; choose based on your taste.";}
 public static List<String> categories(String source){return switch(source){case "Top"->List.of("Bottom","Footwear","Accessories");case "Bottom"->List.of("Top","Footwear","Accessories");case "Dress","Ethnic wear"->List.of("Footwear","Accessories","Outerwear");case "Footwear"->List.of("Top","Bottom","Accessories");default->List.of("Top","Bottom","Footwear");};}
 public static String searchUrl(String retailer,String query){String q;try{q=URLEncoder.encode(query,"UTF-8");}catch(java.io.UnsupportedEncodingException e){throw new AssertionError(e);}return switch(retailer){case "Amazon"->"https://www.amazon.in/s?k="+q;case "Flipkart"->"https://www.flipkart.com/search?q="+q;case "Myntra"->"https://www.myntra.com/"+q.replace("+","-");default->throw new IllegalArgumentException("Unknown retailer");};}
 public static int contextScore(String base,String color,String occasion,String itemOccasion,String season,String itemSeason){
  int score=score(base,color);
  if(!occasion.equals("Any occasion")&&!itemOccasion.equals("Any occasion"))score+=occasion.equals(itemOccasion)?15:-18;
  if(!season.equals("All seasons")&&!itemSeason.equals("All seasons"))score+=season.equals(itemSeason)?10:-12;
  return score;
 }
 public static String shoppingQuery(String audience,String color,String category,String occasion){
  String group=switch(audience){case "Men"->"men";case "Women"->"women";case "Child"->"kids";case "Teenager"->"teen";default->"";};
  String garment=switch(category){case "Top"->"top";case "Bottom"->"trousers";case "Footwear"->"shoes";case "Accessories"->"accessories";default->category.toLowerCase(Locale.ROOT);};
  String event=occasion.equals("Any occasion")?"":occasion.toLowerCase(Locale.ROOT);
  return java.util.stream.Stream.of(group,color.toLowerCase(Locale.ROOT),event,garment).filter(v->!v.isEmpty()).collect(java.util.stream.Collectors.joining(" "));
 }
 public static String retailerForUrl(String raw){
  try{
   java.net.URI u=new java.net.URI(raw.trim());if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||u.getHost()==null||(u.getPort()!=-1&&u.getPort()!=443))return "";
   String h=u.getHost().toLowerCase(Locale.ROOT);
   if(h.equals("amazon.in")||h.equals("www.amazon.in"))return "Amazon";
   if(h.equals("flipkart.com")||h.equals("www.flipkart.com"))return "Flipkart";
   if(h.equals("myntra.com")||h.equals("www.myntra.com"))return "Myntra";
   return "";
  }catch(Exception e){return "";}
 }
 public static long parsePricePaise(String text){
  if(text.trim().isEmpty())return -1;
  try{if(!text.trim().matches("[0-9]{1,7}(\\.[0-9]{1,2})?"))throw new IllegalArgumentException("Enter a valid price");
   return new java.math.BigDecimal(text.trim()).movePointRight(2).longValueExact();
  }catch(ArithmeticException e){throw new IllegalArgumentException("Enter a valid price");}
 }
 /** Conservative mapping of general-purpose image labels to wardrobe categories.
  * Unrecognized or generic labels deliberately produce no category. */
 public static String categoryForLabel(String label){
  if(label==null)return "";
  return switch(label.trim().toLowerCase(Locale.ROOT)){
   case "shirt","t-shirt","tshirt","blouse","sweater","jersey","top"->"Top";
   case "jeans","shorts","trousers","pants","skirt","tights"->"Bottom";
   case "dress","gown"->"Dress";
   case "sari","saree","kimono","kurta"->"Ethnic wear";
   case "jacket","coat","blazer","cardigan","suit"->"Outerwear";
   case "shoe","shoes","footwear","sandal","boot","sneakers"->"Footwear";
   case "hat","handbag","bag","sunglasses","necklace","bracelet","tie","watch","belt","scarf"->"Accessories";
   default->"";
  };
 }
 /** Overall pairwise colour harmony, not a probability or AI accuracy score. */
 public static int outfitHarmony(List<String> colors){
  if(colors.size()<2)return 0;
  int sum=0,pairs=0;
  for(int i=0;i<colors.size();i++)for(int j=i+1;j<colors.size();j++){
   sum+=score(colors.get(i),colors.get(j));pairs++;
  }
  return Math.round((float)sum/pairs);
 }
 /** A preference bonus for owned pieces, without confusing a size string with fit. */
 public static int preferenceBonus(String color,String brand,String favoriteColors,String favoriteBrands){
  int bonus=0;
  if(!color.isBlank()&&Arrays.stream(favoriteColors.split("[,;/]")).anyMatch(c->c.trim().equalsIgnoreCase(color)))bonus+=6;
  if(!brand.isBlank()&&Arrays.stream(favoriteBrands.split("[,;/]")).anyMatch(b->b.trim().equalsIgnoreCase(brand)))bonus+=5;
  return bonus;
 }
 /** Clamp an approximate crop to valid bitmap bounds; null for a tiny or invalid region. */
 public static int[] clampCrop(int w,int h,float l,float t,float r,float b){
  if(w<1||h<1||!Float.isFinite(l)||!Float.isFinite(t)||!Float.isFinite(r)||!Float.isFinite(b))return null;
  int x=Math.max(0,Math.min(w,(int)Math.floor(l))),y=Math.max(0,Math.min(h,(int)Math.floor(t)));
  int right=Math.max(0,Math.min(w,(int)Math.ceil(r))),bottom=Math.max(0,Math.min(h,(int)Math.ceil(b)));
  if(right-x<8||bottom-y<8)return null;
  return new int[]{x,y,right,bottom};
 }
 public static String photoShoppingQuery(String audience,String color,String garment,String occasion){
  String group=switch(audience){case "Men"->"men";case "Women"->"women";case "Child"->"kids";case "Teenager"->"teen";default->"";};
  return java.util.stream.Stream.of(group,color,garment,occasion.equals("Any occasion")?"":occasion).map(v->v.trim().toLowerCase(Locale.ROOT)).filter(v->!v.isEmpty()).collect(java.util.stream.Collectors.joining(" "));
 }
 private MatchEngine(){}
}

