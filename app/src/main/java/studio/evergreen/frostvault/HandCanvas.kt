package studio.evergreen.frostvault

import kotlin.math.*

// Each hand has a transient sparkle trail and a separate pinch-only brush.
class Frond(val hand:Int,val normal:P,val seed:Int){
    data class Knot(val p:P,val stamp:Float,val distance:Float)
    val nodes=ArrayList<Knot>()
    val tree=IceTree(seed,normal)
    var released=-1f
    val length get()=nodes.lastOrNull()?.distance?:0f
    fun append(p:P,time:Float){
        val last=nodes.lastOrNull()
        if(last==null){nodes.add(Knot(p,time,0f));return}
        val ds=(p-last.p).len()
        if(ds<.005f||ds>.18f)return
        if(nodes.size>=190){
            for(i in nodes.lastIndex-1 downTo 1 step 2)nodes.removeAt(i)
        }
        val n=max(1,ceil(ds/.012f).toInt())
        for(i in 1..n){
            val step=i.toFloat()/n
            nodes.add(Knot(blend(last.p,p,step),mix(last.stamp,time,step),last.distance+ds*step))
            tree.sample(nodes)
        }
    }
    fun end(t:Float){if(released<0)released=t}
    fun gone(now:Float)=released>=0f&&now>=max(tree.lastDeath,(nodes.lastOrNull()?.stamp?:released)+3.89f)
    fun reach(k:Knot,twig:Float,now:Float):Float{
        val age=now-k.stamp
        return curve(age,.02f+.32f*twig,.16f+.73f*twig)*(1f-curve(age,3.27f,3.89f))
    }
    fun moving(now:Float)=tree.buds.any{it.animated(now)}||
        nodes.any{now-it.stamp<.9f||now-it.stamp in 3.26f..3.90f}
}

class HandCanvas {
    val strokes=ArrayList<Frond>()
    val tails=Array(2){Vapour()}
    val tips=arrayOfNulls<P>(2)
    val pointing=BooleanArray(2)
    private val held=arrayOfNulls<Frond>(2)
    private val since=FloatArray(2){-1f}
    private val starts=Array(2){O}
    private var serial=0
    var revision=0
        private set
    var lastFinished:Frond?=null
        private set
    val painting get()=held[0]!=null||held[1]!=null
    fun pen(i:Int)=held[i]
    fun clear(){
        strokes.clear();held.fill(null);since.fill(-1f);lastFinished=null
        tails.forEach{it.clear()};tips.fill(null);pointing.fill(false);revision++
    }
    fun expire(now:Float){
        if(strokes.removeAll{it.gone(now)})revision++
        tails.forEach{it.prune(now)}
    }
    fun release(i:Int,time:Float){
        val f=held[i]
        if(f!=null){
            f.end(time)
            if(f.length<.026f)strokes.remove(f) else lastFinished=f
            revision++
        }
        held[i]=null;since[i]=-1f
    }
    fun stop(time:Float){
        for(i in 0..1){release(i,time);tips[i]=null;pointing[i]=false;tails[i].clear()}
    }
    fun step(i:Int,p:Palm?,pinch:Boolean,draw:Boolean,t:Float,dir:P){
        tips[i]=p?.tip
        pointing[i]=p?.extended==true&&!pinch
        if(p!=null)tails[i].put(p.tip,t)
        if(!draw||p==null||!pinch){release(i,t);return}
        if(since[i]<0f){since[i]=t;starts[i]=p.tip}
        val f=held[i]
        if(f!=null){
            if((f.nodes.last().p-p.tip).len()>.18f){release(i,t);return}
            val length=f.length;f.append(p.tip,t)
            if(f.length!=length)revision++
            return
        }
        val dist=(p.tip-starts[i]).len()
        if(dist>.175f){since[i]=t;starts[i]=p.tip;return}
        if(t-since[i]<.052f||dist<.016f)return
        val pen=Frond(i,dir,++serial)
        pen.append(starts[i],since[i]);pen.append(p.tip,t)
        held[i]=pen;strokes.add(pen);revision++
    }
}

// A ring needs two different contacts across the hands. Two ordinary pinches
// have short thumb-index distances and cannot be interpreted as a snowball.
object SnowRing {
    fun detect(a:Palm?,b:Palm?):P?{
        if(a==null||b==null)return null
        if(a.aperture !in .045f.. .192f||b.aperture !in .045f.. .192f)return null
        val span=(a.center-b.center).len()
        if(span !in .088f.. .39f)return null
        val gap=(a.tip-b.tip).len();val base=(a.thumb-b.thumb).len()
        if(gap>.092f||base>.108f||gap+base>.157f)return null
        val high=blend(a.tip,b.tip,.5f);val low=blend(a.thumb,b.thumb,.5f)
        if((high-low).len()<.049f)return null
        if((a.tip-a.thumb).unit().dot((b.tip-b.thumb).unit())<.24f)return null
        return blend(high,low,.5f)
    }
}
