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
 /** Build an editable retailer search phrase, not a claim of live filtering or stock. */
 public static String refinedShoppingQuery(String audience,String color,String category,String occasion,String brand,String size){
  String base=shoppingQuery(audience,color.equals("Any colour")?"":color,category,occasion);
  return java.util.stream.Stream.of(base,brand.trim(),size.trim().isEmpty()?"":"size "+size.trim()).filter(v->!v.isBlank()).collect(java.util.stream.Collectors.joining(" "));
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
 /** Offline style suggestions: not retail products, prices or visual matches. */
 public static final class StylePiece {
  public final String name,color,category;
  public final int styleId;
  StylePiece(String name,String color,String category,int styleId){this.name=name;this.color=color;this.category=category;this.styleId=styleId;}
  public String title(){return color+" "+name;}
 }
 private static final List<StylePiece> STYLE_RULES=List.of(
  new StylePiece("chinos","Beige","Bottom",0),new StylePiece("sneakers","White","Footwear",1),
  new StylePiece("leather watch","Brown","Accessories",2),new StylePiece("button-up shirt","White","Top",3),
  new StylePiece("tailored trousers","Black","Bottom",4),new StylePiece("formal shoes","Black","Footwear",5),
  new StylePiece("leather belt","Black","Accessories",6),new StylePiece("casual T-shirt","Grey","Top",7),
  new StylePiece("jeans","Navy","Bottom",8),new StylePiece("cardigan","Cream","Outerwear",9),
  new StylePiece("ballet flats","Beige","Footwear",10),new StylePiece("handbag","Brown","Accessories",11));
 public static List<StylePiece> styleSuggestions(String category,String color,String audience,String occasion,String preferences){
  if(!COLORS.contains(color))color="Navy";
  final String base=color;
  final boolean formal=Set.of("Office","Wedding").contains(occasion);
  final boolean women="Women".equals(audience);
  List<StylePiece> result=new ArrayList<>();
  for(String target:categories(category)){
   StylePiece best=null;int bestScore=Integer.MIN_VALUE;
   for(StylePiece piece:STYLE_RULES){
    if(!target.equals(piece.category))continue;
    int rank=score(base,piece.color)+(piece.color.equals(base)?-18:0);
    rank+=preferenceBonus(piece.color,"",preferences,"");
    // Prefer an intentional mix of colours across the look.
    for(StylePiece previous:result)if(previous.color.equals(piece.color))rank-=10;
    if(formal&&(piece.styleId==4||piece.styleId==5||piece.styleId==3||piece.styleId==6))rank+=25;
    if(!formal&&(piece.styleId==0||piece.styleId==1||piece.styleId==2))rank+=13;
    if(women&&(piece.styleId==10||piece.styleId==11))rank+=30;
    if(!women&&(piece.styleId==10||piece.styleId==11))rank-=25;
    if("Child".equals(audience)&&(piece.styleId==2||piece.styleId==5||piece.styleId==6))rank-=15;
    if(rank>bestScore){bestScore=rank;best=piece;}
   }
   if(best!=null)result.add(best);
  }
  return result;
 }
 public static long photoDistance(byte[] a,byte[] b){
  if(a.length!=192||b.length!=192)return Long.MAX_VALUE;
  long sum=0;
  for(int i=0;i<a.length;i++){int diff=(a[i]&255)-(b[i]&255);sum+=diff*diff;}
  return sum;
 }
 public static String productKey(String raw){
  String store=retailerForUrl(raw);
  if(store.isEmpty())return "";
  java.net.URI u=java.net.URI.create(raw.trim());
  String path=u.getPath();
  if(path==null||path.length()<2)return "";
  String pattern=switch(store){
   case "Amazon"->"(?i)/(?:dp|gp/product)/([a-z0-9]{10})(?:/|$)";
   case "Myntra"->"/([0-9]+)/buy/?$";
   default->"/p/([a-zA-Z0-9_-]+)(?:/|$)";
  };
  var matcher=java.util.regex.Pattern.compile(pattern).matcher(path);
  return matcher.find()?store+"/"+matcher.group(1).toLowerCase(Locale.ROOT):"";
 }
 private MatchEngine(){}
}

