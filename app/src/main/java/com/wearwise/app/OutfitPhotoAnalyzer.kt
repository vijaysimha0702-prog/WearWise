package com.wearwise.app

import android.graphics.Bitmap
import android.graphics.PointF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlin.math.*

/** Local, single-person pose-guided outfit suggestions. These are approximate
 * regions, not instance segmentation, and do not establish garment ownership. */
object OutfitPhotoAnalyzer {
 data class Piece(val title:String,val category:String,val bitmap:Bitmap,val detail:String)
 private data class Region(val title:String,val category:String,val bitmap:Bitmap)

 fun analyze(bitmap:Bitmap,callback:(List<Piece>,Boolean)->Unit){
  val regions:MutableList<Region> = mutableListOf()
  fun classify(full:Boolean){
   val source=if(regions.isEmpty())listOf(Region("Possible garment","",bitmap)) else regions
   val labeler=try{ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.35f).build())}
    catch(e:Exception){callback(source.filter{it.category.isNotBlank()}.map{Piece(it.title,it.category,it.bitmap,"Approximate body region; review garment type.")},full);return}
   val result=mutableListOf<Piece>()
   fun next(i:Int){
    if(i>=source.size){labeler.close();callback(result,full);return}
    val region=source[i]
    try{
     labeler.process(InputImage.fromBitmap(region.bitmap,0)).addOnCompleteListener{task->
      val labels=if(task.isSuccessful)task.result.filter{MatchEngine.categoryForLabel(it.text).isNotBlank()&&it.confidence>=0.40f}.sortedByDescending{it.confidence} else emptyList()
      if(region.category.isBlank()){
       // Keep all distinct plausible categories, including conflicting ones.
       labels.distinctBy{MatchEngine.categoryForLabel(it.text)}.take(5).forEach{
        result.add(Piece(it.text,MatchEngine.categoryForLabel(it.text),region.bitmap,"Image label ${(it.confidence*100).roundToInt()}% · confirm the garment."))
       }
      }else{
       val allowed=when{region.title.startsWith("Possible inner")->setOf("Top","Accessories");region.category=="Top"->setOf("Top","Outerwear","Dress","Ethnic wear");else->setOf(region.category)}
       val best=labels.firstOrNull{MatchEngine.categoryForLabel(it.text) in allowed}
       if(best!=null)result.add(Piece(if(region.title.startsWith("Possible inner"))"Possible inner: "+best.text else best.text,MatchEngine.categoryForLabel(best.text),region.bitmap,"Approximate region · label ${(best.confidence*100).roundToInt()}%"))
       else result.add(Piece(region.title,region.category,region.bitmap,"Approximate body region · choose the actual garment type."))
      }
      next(i+1)
     }
    }catch(e:Exception){if(region.category.isNotBlank())result.add(Piece(region.title,region.category,region.bitmap,"Approximate body region; review garment type."));next(i+1)}
   }
   next(0)
  }
  try{
   val detector=PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE).build())
   detector.process(InputImage.fromBitmap(bitmap,0)).addOnCompleteListener{task->
    detector.close()
    if(task.isSuccessful)regions.addAll(findRegions(bitmap,task.result))
    classify(regions.isNotEmpty())
   }
  }catch(e:Exception){classify(false)}
 }
 private fun findRegions(b:Bitmap,pose:Pose):List<Region>{
  fun point(id:Int):PointF?=pose.getPoseLandmark(id)?.takeIf{it.inFrameLikelihood>=0.55f}?.position?.takeIf{it.x in 0f..b.width.toFloat()&&it.y in 0f..b.height.toFloat()}
  val ls=point(PoseLandmark.LEFT_SHOULDER)?:return emptyList();val rs=point(PoseLandmark.RIGHT_SHOULDER)?:return emptyList()
  val lh=point(PoseLandmark.LEFT_HIP)?:return emptyList();val rh=point(PoseLandmark.RIGHT_HIP)?:return emptyList()
  val points=listOf(ls,rs,lh,rh)
  // The torso must be visible and plausibly upright. Avoid fabricated crops for flat lays.
  val shoulderY=(ls.y+rs.y)/2;val hipY=(lh.y+rh.y)/2
  val span=hipY-shoulderY
  if(span<b.height*0.08f)return emptyList()
  val width=max(abs(ls.x-rs.x),abs(lh.x-rh.x))
  if(width<b.width*0.035f)return emptyList()
  val output=mutableListOf<Region>()
  fun add(title:String,category:String,left:Float,top:Float,right:Float,bottom:Float){
   val xy=MatchEngine.clampCrop(b.width,b.height,left,top,right,bottom)?:return
   output.add(Region(title,category,Bitmap.createBitmap(b,xy[0],xy[1],xy[2]-xy[0],xy[3]-xy[1])))
  }
  val minX=points.minOf{it.x};val maxX=points.maxOf{it.x}
  add("Upper garment","Top",minX-width*.12f,shoulderY-span*.04f,maxX+width*.12f,hipY)
  // A contrasting centre may be a shirt or layer, not proof of another garment.
  val centreX=(ls.x+rs.x+lh.x+rh.x)/4
  fun rgbAt(x:Float,y:Float):Int=b.getPixel(x.roundToInt().coerceIn(0,b.width-1),y.roundToInt().coerceIn(0,b.height-1))
  val y=shoulderY+span*.36f
  val center=rgbAt(centreX,y);val side=rgbAt(centreX-width*.30f,y)
  fun difference(a:Int,b:Int)=abs(android.graphics.Color.red(a)-android.graphics.Color.red(b))+abs(android.graphics.Color.green(a)-android.graphics.Color.green(b))+abs(android.graphics.Color.blue(a)-android.graphics.Color.blue(b))
  if(difference(center,side)>150)
   add("Possible inner shirt or layer","Top",centreX-width*.13f,shoulderY+span*.12f,centreX+width*.13f,hipY-span*.08f)
  // Lower crop excludes the footwear; choose only landmarks actually visible.
  val legs=listOf(listOfNotNull(lh,point(PoseLandmark.LEFT_KNEE),point(PoseLandmark.LEFT_ANKLE)),listOfNotNull(rh,point(PoseLandmark.RIGHT_KNEE),point(PoseLandmark.RIGHT_ANKLE)))
  val lower=legs.maxByOrNull{it.maxOf{p->p.y}-hipY}.orEmpty()
  if(lower.size>=2&&lower.maxOf{it.y}>hipY+span*.24f)
   add("Lower garment","Bottom",lower.minOf{it.x}-width*.23f,hipY,lower.maxOf{it.x}+width*.23f,lower.maxOf{it.y})
  // Use one visible foot rather than sampling the background between the shoes.
  val footPairs=listOf(PoseLandmark.LEFT_ANKLE to PoseLandmark.LEFT_FOOT_INDEX,PoseLandmark.RIGHT_ANKLE to PoseLandmark.RIGHT_FOOT_INDEX)
  for((ankleId,footId) in footPairs){
   val ankle=point(ankleId);val foot=point(footId)
   if(ankle!=null&&foot!=null){
    add("Footwear","Footwear",min(ankle.x,foot.x)-width*.12f,min(ankle.y,foot.y)-span*.07f,max(ankle.x,foot.x)+width*.12f,max(ankle.y,foot.y)+span*.10f)
    break
   }
  }
  return output
 }
}
