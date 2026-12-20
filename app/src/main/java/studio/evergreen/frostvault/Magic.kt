package studio.evergreen.frostvault

import kotlin.math.*

// Geometry and the gesture state machine are pure Kotlin, shared by live input and tests.
data class P(val x: Float, val y: Float, val z: Float) {
    operator fun plus(b:P)=P(x+b.x,y+b.y,z+b.z)
    operator fun minus(b:P)=P(x-b.x,y-b.y,z-b.z)
    operator fun times(s:Float)=P(x*s,y*s,z*s)
    fun dot(b:P)=x*b.x+y*b.y+z*b.z
    fun cross(b:P)=P(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x)
    fun len()=sqrt(dot(this))
    fun unit(fallback:P=X):P {val r=len();return if(r<.00001f)fallback else this*(1f/r)}
    fun flat()=P(x,0f,z)
    fun finite()=x.isFinite()&&y.isFinite()&&z.isFinite()
}
val O=P(0f,0f,0f)
val X=P(1f,0f,0f)
val Y=P(0f,1f,0f)
val F=P(0f,0f,-1f)
fun blend(a:P,b:P,t:Float)=a+(b-a)*t
fun Float.sat()=coerceIn(0f,1f)
fun ease(t:Float)=t.sat().let{it*it*(3f-2f*it)}
fun curve(t:Float,a:Float,b:Float)=ease((t-a)/(b-a))
fun mix(a:Float,b:Float,t:Float)=a+(b-a)*t
fun sampleLine(pts:List<P>,t:Float):P{
    if(pts.isEmpty())return O
    val k=t.sat()*(pts.size-1)
    val j=k.toInt()
    return blend(pts[j],pts[min(pts.lastIndex,j+1)],k-j)
}

class Ink {
    val points=ArrayList<P>(96)
    val speeds=ArrayList<Float>(96)
    var length=0f
    var version=0
    fun clear(){points.clear();speeds.clear();length=0f;version++}
    fun add(p:P,speed:Float) {
        if(!p.finite())return
        if(points.isEmpty()){points.add(p);speeds.add(0f);version++;return}
        val d=p-points.last()
        val n=d.len()
        if(n<.012f||n>.21f)return
        val pieces=max(1,(n/.015f).roundToInt())
        val delta=d*(1f/pieces)
        repeat(pieces){
            if(points.size>=96){
                // Preserve the complete stroke on long sweeps.
                val old=points.toList()
                val speedOld=speeds.toList()
                points.clear();speeds.clear()
                for(j in 0 until 96 step 2){points.add(old[j]);speeds.add(speedOld[j])}
                points.add(old.last());speeds.add(speedOld.last())
            }
            points.add(points.last()+delta)
            speeds.add(speed.sat())
        }
        length+=n;version++
    }
    // Normalize by arc length; remove translation and real-world scale.
    fun imprint(right:P):List<P>{
        if(points.size<3||length<.035f)return sampleGlyph()
        val centroid=points.fold(O,P::plus)*(1f/points.size)
        val depth=right.cross(Y)
        val coords=points.map{val v=it-centroid;P(v.dot(right),v.y,v.dot(depth))}
        val size=max(.04f,coords.maxOf{it.len()})
        val sum=FloatArray(points.size)
        for(i in 1..sum.lastIndex)sum[i]=sum[i-1]+(coords[i]-coords[i-1]).len()
        var k=1
        return List(25){i->
            val distance=sum.last()*i/24f
            while(k<sum.lastIndex&&sum[k]<distance)k++
            blend(coords[k-1],coords[k],(distance-sum[k-1])/max(.0001f,sum[k]-sum[k-1]))*(1f/size)
        }
    }
}
fun sampleGlyph(curl:Boolean=false)=List(25){j->
    val u=j/24f
    if(curl)P(.71f*sin(u*6.2f),u*1.6f-.8f,.24f*cos(u*6.2f))
    else P(1.86f*u-.93f,.45f*sin((u-.05f)*6.28f),.12f*sin(u*11f))
}
data class Palm(val tip:P,val mid:P,val center:P,val aperture:Float,val strength:Float,
                val extended:Boolean,val facingUp:Float,val ray:P?,val heading:P?,
                val normal:P=O,val upright:Float=0f,val thumb:P=mid*2f-tip)
object FingerPose {
    fun offset(tip:P,correction:P,forward:P):P{
        val f=forward.flat().unit(F)
        return tip+f.cross(Y)*correction.x+Y*correction.y+f*correction.z
    }
    fun points(span:Float,distal:Float,reach:Float,bend:Float,middle:Float,ring:Float):Boolean {
        val s=(span/.088f).coerceIn(.70f,1.28f)
        return distal>.043f*s && reach>span+.031f*s && bend>.52f &&
            (middle+.011f*s<reach && ring+.016f*s<reach)
    }
}
enum class Phase { READY, DRAW, AIM, FLIGHT, FREEZE, RAISE, SEAL, COMPLETE }
private class Filter {
    var pinch=false
    var visible=false
    var last=-100f
    var indexSince=-1f
    var start=O
    var releasedAt=-1f
    var upSince=-1f
    var lastUp=-1f
    var point=O
    var center=O
    var speed=0f
    var raw:Palm?=null
    val travel=ArrayDeque<Pair<Float,P>>()
    fun lose(){
        visible=false;pinch=false;indexSince=-1f;releasedAt=-1f;upSince=-1f
        travel.clear();raw=null
    }
    fun feed(p:Palm?,clock:Float){
        if(p==null||!p.tip.finite()||!p.center.finite()||!p.mid.finite()){
            visible=false
            if(clock-last>.15f)lose()
            return
        }
        val dt=clock-last
        val fresh=!visible||dt>.15f||(p.center-center).len()>.21f
        if(fresh)lose()
        visible=true;last=clock;raw=p
        pinch=if(pinch)p.aperture<.040f||p.strength>.58f else p.aperture<.024f||p.strength>.86f
        if(pinch)releasedAt=-1f else if(releasedAt<0)releasedAt=clock
        if(p.extended&&!pinch){
            if(indexSince<0){indexSince=clock;start=p.tip}
        }else indexSince=-1f
        if(p.facingUp>.43f&&!pinch&&!p.extended){lastUp=clock;if(upSince<0)upSince=clock}else upSince=-1f
        val at=p.tip
        speed=if(fresh)0f else mix(speed,((at-point).len()/max(.006f,dt)).sat(),.34f)
        point=at
        center=if(fresh)p.center else blend(center,p.center,1f-exp(-dt*44f))
        travel.addLast(Pair(clock,center))
        while(travel.size>1 && clock-travel.first().first>.27f)travel.removeFirst()
    }
    fun pushes(t:Float,forward:P):Boolean {
        if(!visible||pinch||travel.size<3)return false
        // Use a common basis for both samples. Turning the head alone must not look like a push.
        val delta=travel.last().second-travel.first().second
        val ds=delta.dot(forward)
        val dt=t-travel.first().first
        return dt>.057f && ds>.076f && ds/dt>.31f && ds>delta.len()*.54f
    }
}
// A bounded, time-stamped tail. Drawing samples are kept separately for the rose window.
class Vapour {
    data class Knot(val p:P,val t:Float,val distance:Float)
    private val ring=ArrayDeque<Knot>()
    fun clear(){ring.clear()}
    val count get()=ring.size
    val size get()=if(count<2)0f else ring.last().distance-ring.first().distance
    fun at(i:Int)=ring[i]
    fun weight(k:Knot,now:Float):Float{
        val tail=ring.lastOrNull()?:return 0f
        return (1f-curve(now-k.t,.018f,.54f))*(1f-curve(tail.distance-k.distance,.04f,.31f))
    }
    fun prune(now:Float){
        while(ring.isNotEmpty()&&(size>.31f||now-ring.first().t>=.54f||ring.size>82))ring.removeFirst()
    }
    fun put(p:P,t:Float){
        if(!p.finite())return
        val prev=ring.lastOrNull()
        val gap=if(prev==null)0f else (prev.p-p).len()
        if(gap>.19f)clear()
        if(gap>.0017f||ring.isEmpty())ring.addLast(Knot(p,t,(prev?.distance?:0f)+gap))
        prune(t)
    }
}
class Frost {
    val hands=HandCanvas()
    val tail get()=hands.tails[1]
    val ink=Ink()
    val door=Threshold()
    var phase=Phase.READY
        private set
    private var began=0f
    var clock=0f
        private set
    val elapsed get()=clock-began
    var head=P(0f,1.52f,0f)
    var forward=F
    val right get()=forward.cross(Y).unit(X)
    var floor=0f
    var range=2.34f
    var target=P(0f,0f,-2.34f)
    // Only landing replaces the committed installation. The reticle can move independently.
    var anchored=false
        private set
    var anchor=target
        private set
    var floorEpoch=0f
        private set
    val iceTime get()=if(anchored) clock-floorEpoch else -1f
    var seedReady=false
        private set
    var preview:P?=null
        private set
    var casting=F
    var facing=F
    var crystal=O
    var origin=O
    var readyGlow=0f
    var left=0f
    var glassAge=0f
        private set
    var rightLift=0f
    var width=1f
    var glyph=sampleGlyph()
    var roseAngle=0f
        private set
    var single=false
    var poised=false
    var strokesCompleted=0
    var sealFromL=0f
    var sealFromR=0f
    var resetCharge=0f
    val heightRatio get()=(left+rightLift)*.5f
    private var ringSince=-1f
    private var lostAt=-1f
    private var ballOrigin=O
    private var assisted=false
    private var saved:Frond?=null
    private val waitingForRelease=BooleanArray(2)
    private val releaseAt=FloatArray(2){-1f}
    private var resumePhase=Phase.READY
    private var settle=-1f
    private var inputAllowed=.0f
    private val fingers=List(2){Filter()}
    private val baseline=FloatArray(2)
    private var baseGap=0f
    private var baseWidth=1f
    private var pairedSince=-1f
    private var previous=0f
    private var singleId=0
    private var autoLift=-1f
    private var liftLost=-1f
    private var startL=0f
    private var startR=0f
    private fun go(p:Phase){
        phase=p;began=clock;settle=-1f
        fingers.forEach{it.travel.clear()}
        if(p==Phase.RAISE){resetLift();autoLift=-1f}
    }
    fun resetLift(){
        poised=false;pairedSince=-1f;settle=-1f;liftLost=-1f
    }
    fun display(pattern:List<P>,animate:Boolean){
        reset()
        glyph=pattern;roseAngle=pattern[8].y*.44f
        anchored=true;anchor=target;floorEpoch=if(animate)clock else clock-2f
        if(animate)go(Phase.FREEZE) else{
            left=1f;rightLift=1f;go(Phase.COMPLETE)
        }
    }
    fun reset(){
        door.clear();glassAge=0f;hands.clear();go(Phase.READY);ink.clear();saved=null;ringSince=-1f;assisted=false
        left=0f;rightLift=0f;width=1f;readyGlow=0f;resetCharge=0f;autoLift=-1f
        anchored=false;resetLift();target=defaultSpot();glyph=sampleGlyph()
        suppress(.55f)
    }
    fun suppress(seconds:Float){
        door.disarm();inputAllowed=max(inputAllowed,clock+seconds);fingers.forEach{it.lose()}
        resetLift();hands.stop(clock);ringSince=-1f;readyGlow=if(phase==Phase.AIM)1f else 0f;preview=null
        if(phase!=Phase.AIM)seedReady=false
        waitingForRelease.fill(true);releaseAt.fill(-1f)
        if(phase==Phase.DRAW)cancelInk()
    }
    fun interrupt(){door.trip.interrupt();suppress(.32f)}
    fun setHeight(y:Float){
        floor=y;target=target.flat()+Y*y;anchor=anchor.flat()+Y*y
    }
    fun restoreGate(centre:P,dir:P){
        anchor=centre.flat()+Y*floor+dir*range
        target=anchor;facing=dir
    }
    fun reposition(){
        target=defaultSpot()
        if(anchored){anchor=target;facing=forward}
    }
    private fun cancelInk(){
        hands.stop(clock);ink.clear();ringSince=-1f;readyGlow=0f;seedReady=false;assisted=false
        go(resumePhase)
    }
    fun redraw(){
        if(phase==Phase.DRAW||phase==Phase.AIM)cancelInk()
        suppress(.42f)
    }
    private fun defaultSpot()=head.flat()+forward*range+Y*floor
    private fun aim(p:P){
        val delta=p-head
        val lateral=(delta.dot(right)*1.84f).coerceIn(-1.15f,1.15f)
        val rangeOffset=((delta.y+.16f)*.66f).coerceIn(-.5f,.38f)
        val goal=defaultSpot()+right*lateral+forward*rangeOffset
        target=blend(target,goal,.165f)
    }
    private fun gather(p:P,fromPanel:Boolean){
        if(phase!=Phase.DRAW)resumePhase=phase
        hands.stop(clock);assisted=fromPanel;readyGlow=1f;seedReady=true;ringSince=-1f
        autoLift=-1f;resetLift();crystal=p;ballOrigin=p;lostAt=-1f
        target=defaultSpot();go(Phase.AIM);aim(p)
    }
    fun example(curl:Boolean=false){
        if(door.travel||phase !in listOf(Phase.READY,Phase.DRAW,Phase.RAISE,Phase.COMPLETE))return
        if(hands.strokes.isEmpty())glyph=sampleGlyph(curl)
        gather(head+forward*.49f-Y*.14f,true)
    }
    fun cast(){
        if(phase!=Phase.AIM||!seedReady)return
        origin=crystal;casting=(target-head).flat().unit(forward)
        readyGlow=0f;seedReady=false;ringSince=-1f;preview=null;autoLift=-1f
        ink.clear();resetLift();go(Phase.FLIGHT)
    }
    fun auto(){
        if(phase!=Phase.RAISE)return
        resetLift();startL=left;startR=rightLift;autoLift=clock
    }
    private fun lock(){
        autoLift=-1f;resetLift();sealFromL=left;sealFromR=rightLift
        go(Phase.SEAL)
    }
    private fun mixHands(a:Palm?,b:Palm?) {
        val ring=SnowRing.detect(a,b)
        if(ring!=null&&!fingers.any{it.pinch}){
            if(ringSince<0)ringSince=clock
            resetLift();door.disarm()
            crystal=ring;readyGlow=curve(clock-ringSince,0f,.36f)
            if(clock-ringSince>=.35f)gather(ring,false)
            return
        }
        ringSince=-1f;readyGlow=0f
        val f=hands.lastFinished
        if(f!=null&&f!==saved){
            saved=f;ink.clear()
            for(k in f.nodes)ink.add(k.p,.5f)
            glyph=ink.imprint(right)
        }
        if(hands.painting){
            val pen=hands.pen(1)?:hands.pen(0)
            if(phase!=Phase.DRAW){
                autoLift=-1f;resetLift();resumePhase=phase;go(Phase.DRAW)
            }
            crystal=hands.tips[pen!!.hand]?:pen.nodes.last().p
        }else{
            if(phase==Phase.DRAW)go(resumePhase)
            if(phase==Phase.RAISE)lift()
        }
    }
    private fun pushBall(a:Palm?,b:Palm?){
        if(a==null||b==null||fingers.any{it.pinch}){
            if(lostAt<0f)lostAt=clock
            fingers.forEach{it.travel.clear()}
            if(!assisted&&clock-lostAt>1.18f)cancelInk()
            return
        }
        lostAt=-1f
        val centre=blend(a.center,b.center,.5f)
        val ring=SnowRing.detect(a,b)
        val pos=ring?:centre+forward*.062f
        if((pos-ballOrigin).len()>.63f&&!assisted){cancelInk();return}
        crystal=blend(crystal,pos,.34f)
        val pushing=fingers.all{it.pushes(clock,forward)}
        if(!pushing)aim(pos)
        if(elapsed>.108f&&pushing)cast()
    }
    fun tick(dt:Float,l:Palm?,r:Palm?){
        previous=clock;clock+=dt.coerceIn(.001f,.06f)
        // A resting pinch on one hand must not disable the other pen after a UI click.
        hands.expire(clock)
        for(i in 0..1){
            val hand=if(i==0)l else r
            if(waitingForRelease[i]){
                if(hand!=null&&(hand.aperture<.032f||hand.strength>.72f))releaseAt[i]=-1f
                else if(releaseAt[i]<0f)releaseAt[i]=clock
                if(clock>=inputAllowed&&releaseAt[i]>=0f&&clock-releaseAt[i]>.17f)waitingForRelease[i]=false
            }
            fingers[i].feed(if(!waitingForRelease[i]&&clock>=inputAllowed)hand else null,clock)
        }
        val a=fingers[0].takeIf{it.visible}?.raw
        val b=fingers[1].takeIf{it.visible}?.raw
        val brush=phase==Phase.READY||phase==Phase.DRAW||phase==Phase.COMPLETE||phase==Phase.RAISE
        val circle=brush&&!door.travel&&SnowRing.detect(a,b)!=null
        val both=fingers.all{it.visible&&it.pinch}
        val moving=if(circle){door.disarm();false}
            else door.tick(this,clock-previous,
                if(door.travel||!fingers[0].pinch)a else null,
                if(door.travel||!fingers[1].pinch)b else null)
        // Both hands pinching is drawing in the room. A backup return exists only inside.
        if(door.inSnow&&both){
            resetCharge=(resetCharge+(clock-previous)/.80f).sat()
            if(resetCharge>=1f)door.back()
        }else resetCharge=0f
        if(door.travel){
            glassAge=0f
            hands.stop(clock);ringSince=-1f;preview=null;readyGlow=0f
            return
        }
        for(i in 0..1)hands.step(i,if(i==0)a else b,fingers[i].pinch,brush&&!moving&&!circle,clock,forward)
        if(moving){
            if(anchored&&min(left,rightLift)>=.999f)glassAge+=clock-previous
            ringSince=-1f;readyGlow=0f;return
        }
        when(phase){
            Phase.READY,Phase.COMPLETE,Phase.RAISE,Phase.DRAW->mixHands(a,b)
            Phase.AIM->pushBall(a,b)
            Phase.FLIGHT->{
                val u=(elapsed/.78f).sat()
                crystal=blend(origin,target+Y*.045f,u)+Y*(1.44f*u*(1-u))
                if(u>=1f){
                    anchor=target;facing=casting;anchored=true;floorEpoch=clock;roseAngle=glyph[8].y*.44f
                    left=0f;rightLift=0f;width=1f;assisted=false
                    go(Phase.FREEZE)
                }
            }
            Phase.FREEZE->if(elapsed>1.52f)go(Phase.RAISE)
            Phase.SEAL->{
                val t=curve(elapsed,0f,.64f)
                left=mix(sealFromL,1f,t);rightLift=mix(sealFromR,1f,t)
                if(elapsed>1.1f){go(Phase.COMPLETE);strokesCompleted++}
            }
        }
        glassAge=if(anchored&&min(left,rightLift)>=.999f)glassAge+(clock-previous) else 0f
    }
    private fun lift(){
        if(autoLift>=0f){
            left=mix(startL,1f,curve(clock-autoLift,0f,3.32f))
            rightLift=mix(startR,1f,curve(clock-autoLift,.34f,3.66f))
            if(clock-autoLift>=3.66f)lock()
            return
        }
        val a=fingers[0];val b=fingers[1]
        fun gap()=abs((b.center-a.center).dot(right))
        fun usable(h:Filter)=h.visible&&!h.pinch&&h.indexSince<0f&&h.raw!!.facingUp>.24f
        if(!poised){
            val ok=if(single)fingers.any{usable(it)} else usable(a)&&usable(b)&&gap()>.145f
            if(!ok){pairedSince=-1f;return}
            if(pairedSince<0f)pairedSince=clock
            if(clock-pairedSince>.17f){
                poised=true;singleId=if(usable(b))1 else 0
                baseline[0]=a.center.y;baseline[1]=b.center.y
                baseGap=gap();baseWidth=width;startL=left;startR=rightLift
                liftLost=-1f
            }
            return
        }
        if((if(single)!usable(fingers[singleId]) else !usable(a)||!usable(b))||resetCharge>0){
            settle=-1f
            if(liftLost<0f)liftLost=clock
            if(clock-liftLost>.30f)resetLift()
            return
        }
        if(liftLost>=0f){
            if(clock-liftLost>.12f){resetLift();return}
            liftLost=-1f
        }
        val smooth=1f-exp(-22f*(clock-previous))
        fun amount(id:Int)=((fingers[id].center.y-baseline[id])/.267f).coerceIn(-1f,1f)
        fun easeLift(start:Float,goal:Float):Float=if(abs(start-goal)<.0025f)start else mix(start,goal,smooth)
        val l=amount(if(single)singleId else 0)
        val r=amount(if(single)singleId else 1)
        left=easeLift(left,(startL+l).sat())
        rightLift=if(single)mix(rightLift,left,1f-exp(-8f*(clock-previous))) else easeLift(rightLift,(startR+r).sat())
        if(!single)width=easeLift(width,(baseWidth+(gap()-baseGap)*.81f).coerceIn(.78f,1.32f))
        if(min(left,rightLift)>.85f){
            if(settle<0f)settle=clock
            if(clock-settle>.20f)lock()
        }else settle=-1f
    }
}

// A deterministic performance for the guided tour, headless regression and clean stills.
// Each event travels through the same gesture filters used by the live hands.
class Rehearsal(private val scroll:Boolean=false){
    var age=0f
    var halfHeight=0f
    var holdError=0f
    var stepped=false
    private fun hand(p:P,pointing:Boolean)=Palm(p,p,p-Y*.026f,
        .075f,0f,pointing,.92f,null,null)
    fun tick(s:Frost,dt:Float){
        age+=dt
        val r=s.right
        val u=curve(age,.94f,3.31f)
        val g=sampleLine(sampleGlyph(scroll),u)
        val push=curve(age,4.74f,5.05f)
        val center=s.head+s.forward*.55f-Y*.063f
        val p=center+r*(g.x*.30f)+Y*(g.y*.37f)+s.forward*(g.z*.11f+push*.164f)
        val lift=s.phase>=Phase.RAISE
        if(!lift){
            if(age<3.59f){
                fun pen(i:Int):Palm{
                    val dir=if(i==0)-1f else 1f
                    val q=center+r*(dir*(.035f+(g.x+.95f)*.157f))+Y*(g.y*.31f-.021f*dir)+s.forward*(g.z*.12f)
                    val pin=age in .86f..3.41f
                    return hand(q,false).copy(aperture=if(pin).012f else .077f,facingUp=0f)
                }
                s.tick(dt,pen(0),pen(1))
            }else if(s.phase<=Phase.AIM){
                val q=center+s.forward*(push*.173f)-Y*.074f
                fun orb(dir:Float)=Palm(q+r*(dir*.017f)+Y*.049f,q+r*(dir*.017f),
                    q+r*(dir*.124f)-s.forward*.055f,.098f,0f,false,0f,null,null)
                s.tick(dt,orb(-1f),orb(1f))
            }else s.tick(dt,null,null)
        }else if(s.phase==Phase.COMPLETE){
            val half=.096f+.214f*curve(s.elapsed,1.15f,2.22f)
            val base=s.head+s.facing*.45f-Y*.224f
            val span=s.facing.cross(Y)*half
            s.tick(dt,hand(base-span,false),hand(base+span,false))
        }else{
            val t=s.elapsed
            val l=curve(t,.68f,2.42f)*.141f+curve(t,4.68f,6.4f)*.124f
            val h=curve(t,1.12f,2.38f)*.124f+curve(t,4.96f,6.66f)*.148f
            val half=.156f+.144f*curve(t,1.1f,2.31f)-.07f*curve(t,5.1f,6.35f)
            val base=center-Y*.255f
            s.tick(dt,hand(base-r*half+Y*l,false),hand(base+r*half+Y*h,false))
            if(s.phase==Phase.RAISE && t in 2.64f..4.65f){
                if(!stepped){stepped=true;halfHeight=s.heightRatio}
                holdError=max(holdError,abs(s.heightRatio-halfHeight))
            }
        }
    }
    fun runTo(s:Frost,index:Int){
        if(index in 27..30){
            val frames=when(index){27->59;28->111;29->268;else->413}
            for(i in 0 until frames){
                val u=(i/64f).sat()
                val p=s.head+s.forward*.56f+s.right*(.012f+.42f*(u-.5f))+Y*(.067f*sin(5.6f*u)-.073f)
                val pin=index!=27
                s.tick(1f/90f,null,if(i>64)null else hand(p,!pin).copy(aperture=if(pin).012f else .076f,facingUp=0f))
            }
            return
        }
        repeat(2300){
            if(index in 25..26&&age>3.49f){
                age+=1f/90f;s.tick(1f/90f,null,null)
            }else tick(s,1f/90f)
            val stop=when(index){
                1->s.phase==Phase.AIM && s.elapsed>.25f
                14->s.phase==Phase.DRAW && age>2.97f
                15->s.phase==Phase.FLIGHT && s.elapsed>.49f
                16->s.phase==Phase.FREEZE && s.elapsed>.24f
                22->s.phase==Phase.SEAL&&s.glassAge in .025f.. .06f
                23->s.phase==Phase.SEAL&&s.glassAge in .34f.. .37f
                24->s.phase==Phase.COMPLETE&&s.door.pull>.74f
                25->age>=5.94f
                26->age>=6.47f
                17,18->s.phase==Phase.READY&&age>3.53f
                19->s.phase==Phase.COMPLETE&&s.door.pull>.44f
                20->s.phase==Phase.FREEZE&&s.elapsed>.36f
                21->s.phase==Phase.COMPLETE&&s.elapsed>.87f
                2->s.phase==Phase.FREEZE && s.elapsed>.99f
                3->s.phase==Phase.RAISE && s.elapsed>3f
                4->s.phase==Phase.COMPLETE && s.elapsed>.86f
                6,7,9,10,11,12,13,31,32->s.door.inSnow
                8->s.door.progress>.44f
                else->s.phase==Phase.RAISE && s.elapsed>5.72f
            }
            if(stop)return
        }
    }
}
