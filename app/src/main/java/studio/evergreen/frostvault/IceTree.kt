package studio.evergreen.frostvault

import kotlin.math.*
import kotlin.random.Random

// Time belongs to a bud, not to the pinch. All children are scheduled once
// when their root is sampled, so a revisit or a frame-rate change cannot reroll them.
class IceBud(val root:Frond.Knot,val arc:FrostSpray,val key:Float,val tile:Int,
             val level:Int,val parent:IceBud?=null,val joint:Float=0f){
    // Cache just the immutable middle of a branch's life.
    var fullStrip:FloatArray?=null
    val duration=when(level){0->.89f;1->.73f;else->.59f}
    val ripe=root.stamp+duration
    val goneAt=ripe+3f
    val mirror=if(sin(key*3.42f)<0f)1f else -1f
    val width=arc.span*(.359f+.047f*sin(key*1.31f))
    fun visible(t:Float)=t>=root.stamp&&t<goneAt
    fun animated(t:Float)=visible(t)&&(t<ripe||t>=goneAt-.62f)
    fun growth(t:Float)=curve(t-root.stamp,.016f,duration*.706f)
    fun reach(v:Float,t:Float):Float{
        val age=t-root.stamp
        val bloom=curve(age,duration*(.012f+.49f*v),duration*(.19f+.81f*v))
        val fade=1f-curve(t,goneAt-.62f+.33f*v,goneAt-.33f+.33f*v)
        return bloom*fade
    }
}

// All distances are in metres. Daughter sprays start on the curved central
// surface of a mature parent. Each fork bends out of the original hand plane.
class IceTree(private val seed:Int,private val normal:P){
    val buds=ArrayList<IceBud>()
    private val rng=Random(seed*30971+1837)
    var lastDeath=-1f
        private set
    private var next=.012f
    private var index=0
    private fun unit()=rng.nextFloat()
    private fun add(b:IceBud){
        lastDeath=max(lastDeath,b.goneAt);buds.add(b)
    }
    private fun fork(parent:IceBud,side:Float,depth:Int,span:Float){
        val a=parent.arc
        val u=.51f+.35f*unit()
        val q=a.axis(u)+a.arch(u)
        val out=(a.axis(u+.032f)+a.arch(u+.032f)-a.axis(u-.032f)-a.arch(u-.032f)).unit()
        val later=parent.ripe+.032f+.31f*unit()
        val turn=side*(.37f+.85f*unit())
        val radius=span*(.49f+.28f*unit())
        val dir=(normal+a.lateral(u)*(.34f*(unit()-.5f))).unit(F)
        val key=42f*unit()+seed*.37f
        val child=IceBud(Frond.Knot(q,later,parent.root.distance),
            FrostSpray(q,out*(-1f),dir,radius,turn,key),key,rng.nextInt(4),depth,parent,u)
        add(child)
        if(depth==1){
            fork(child,if(unit()<.62f)-side else side,2,radius)
            if(unit()<.53f)fork(child,side,2,radius)
        }else if(depth==2&&radius>.034f&&unit()<.48f){
            fork(child,-side,3,radius)
        }
    }
    fun sample(a:List<Frond.Knot>){
        val p=a.last()
        if(p.distance<next||a.size<2)return
        val prev=a[a.lastIndex-1]
        val u=((next-prev.distance)/max(.0001f,p.distance-prev.distance)).sat()
        val root=Frond.Knot(blend(prev.p,p.p,u),mix(prev.stamp,p.stamp,u),next)
        val tangent=(p.p-a[max(0,a.size-4)].p).unit(X)
        val key=seed*2.691f+index*3.8371f
        val height=(.127f+.022f*sin(key*2.31f)+.012f*cos(2.07f*key))*(if(index==0).74f else 1f)
        val count=if(sin(key)>0f)6 else 5
        val spread=.88f+.21f*sin(key*1.7f)
        val yaw=.194f*cos(key*.835f)
        val left=rng.nextInt(2)
        val right=count-1-rng.nextInt(2)
        for(ray in 0 until count){
            val lane=2f*ray/(count-1f)-1f
            val k=key+ray*2.231f
            val angle=(yaw+spread*lane+.061f*sin(k*6f)).coerceIn(-1.33f,1.33f)
            val opening=.82f+.145f*sin(k*1.13f)+.13f*(1f-abs(lane))
            val start=root.copy(stamp=root.stamp+.085f*abs(lane)+.025f*(1f+sin(k)))
            val arm=FrostSpray(root.p,tangent,normal,height*opening,angle,k)
            val base=IceBud(start,arm,k,(ray+index+seed)%4,0)
            add(base)
            if(ray==left||ray==right){
                val side=if(ray==left)-1f else 1f
                fork(base,side,1,arm.span)
                if(unit()<.46f)fork(base,-side,1,arm.span*.88f)
            }
        }
        index++
        next+=.095f+.016f*sin(key*1.97f)+.014f*cos(key*.42f)
        if(buds.size>360)buds.removeAll{it.goneAt<p.stamp-.12f}
    }
}
