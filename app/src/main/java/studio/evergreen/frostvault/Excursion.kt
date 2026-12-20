package studio.evergreen.frostvault

import kotlin.math.*

// In the valley, distances grow along -Z. The terrain and the height map share this exact profile.
object Piste {
    const val START=3f
    const val GATE=24f
    const val DURATION=6.8f
    const val DROP=14.30f
    fun level(d:Float):Float {
        val x=(d-1f).coerceIn(0f,22f)
        val ramp=2.6f
        val m=when{
            x<ramp->x*x/(2*ramp)
            x>22-ramp->22-ramp-(22-x)*(22-x)/(2*ramp)
            else->x-ramp/2f
        }
        return -DROP*m/(22-ramp)
    }
    fun brightness(x:Float,d:Float):Float{
        val bank=(abs(x)/3f).sat()
        return .713f-.173f*bank*bank+.043f*sin(.82f*d+2.1f*x+.84f*sin(1.38f*x+d))+
            .03f*cos(x*.74f-1.4f*d)+.027f*sin(5f*x+1.34f*d)+.023f*cos(3*x-2.07f*d)+
            .015f*sin(x*12.5f+d*6.67f)+.012f*sin(d*16f+x*11f)
    }
}
enum class Impression { SOLE, RUNNER, TOUCH }
data class PatchKey(val column:Int,val row:Int){
    val x get()=column*2f-3f
    val d get()=row*2f
    val label get()="Bed_${column}_${row}"
}

// 2 m by 2 m. Only used rectangles allocate memory. Compression and displaced lips survive
// until the user resets the scene. Unchanged blocks need no writes to the GPU.
class SnowPatch(val key:PatchKey) {
    companion object { const val N=96;const val SIDE=N+1 }
    private val field=FloatArray(SIDE*SIDE)
    var version=0
        private set
    var detailed=false
        private set
    var left=N;var right=0;var top=N;var bottom=0
    fun clean(){left=N;right=0;top=N;bottom=0}
    fun height(x:Int,y:Int)=field[y.coerceIn(0,N)*SIDE+x.coerceIn(0,N)]
    fun pressure(x:Float,d:Float,sinA:Float,cosA:Float,kind:Impression,force:Float){
        val foot=kind==Impression.SOLE
        val r=when(kind){Impression.SOLE->.184f;Impression.RUNNER->.112f;Impression.TOUCH->.048f}
        val cx=(x-key.x)*48f;val cy=(d-key.d)*48f
        val lo=max(0,floor(cx-r*48).toInt());val hi=min(N,ceil(cx+r*48).toInt())
        val start=max(0,floor(cy-r*48).toInt());val end=min(N,ceil(cy+r*48).toInt())
        var hit=false
        for(j in start..end)for(i in lo..hi){
            val dx=(i-cx)/48f;val dy=(j-cy)/48f
            val u=dx*cosA-dy*sinA;val v=dx*sinA+dy*cosA
            val f=when(kind){
                Impression.TOUCH->sqrt(u*u+v*v)/.033f
                Impression.RUNNER->sqrt(u*u+.73f*v*v)/.072f
                Impression.SOLE->{
                    val sole=hypot(u/.056f,(v-.047f)/.087f)
                    val heel=hypot(u/.045f,(v+.078f)/.051f)
                    min(min(sole,heel),max(abs(u)/.035f,abs(v)/.068f))
                }
            }
            if(f>1.40f)continue
            val depth=when(kind){
                Impression.TOUCH->.022f
                Impression.RUNNER->.038f
                Impression.SOLE->.041f
            }
            val ribs=if(foot && abs(v)<.11f && f<.92f).006f*max(0f,cos(183f*v+abs(u)*43f)) else 0f
            val h=force*((-depth+ribs)*(1f-curve(f,.49f,1.02f))+.008f*(1f-curve(abs(f-1.13f),0f,.26f)))
            val k=j*SIDE+i;val prev=field[k]
            val q=if(h<0f)min(prev,h) else if(prev<0f)prev else max(prev,h)
            if(q==prev)continue
            field[k]=q;hit=true
        }
        if(!hit)return
        if(kind!=Impression.RUNNER)detailed=true
        left=min(left,max(0,lo-2));right=max(right,min(N,hi+2))
        top=min(top,max(0,start-2));bottom=max(bottom,min(N,end+2));version++
    }
    fun shade(i:Int,j:Int,step:Int):Float{
        val nx=(height(i+1,j)-height(i-1,j))*24f
        val ny=(height(i,j+step)-height(i,j-step))*24f/step
        val h=height(i,j)
        val detail=.012f*sin(i*23.97f+j*75.512f)+.017f*cos(i*37.3f-j*23.5f)
        return (Piste.brightness(key.x+i/48f,key.d+j/48f)+h*8.7f+nx*.30f+ny*.20f+detail).coerceIn(.012f,.988f)
    }
}

class SnowMemory {
    val patches=mutableMapOf<PatchKey,SnowPatch>()
    val dirty=linkedSetOf<PatchKey>()
    var epoch=0
    var footprints=0
    var touches=0
    var runnerMetres=0f
    fun clear(){
        patches.clear();dirty.clear();epoch++;footprints=0;touches=0;runnerMetres=0f
    }
    fun stamp(x:Float,d:Float,kind:Impression,angle:Float=0f,pressure:Float=1f){
        if(!x.isFinite()||!d.isFinite())return
        val xs=floor((x+3f-.2f)/2).toInt()..floor((x+3f+.2f)/2).toInt()
        val zs=floor((d-.2f)/2).toInt()..floor((d+.2f)/2).toInt()
        val a=sin(angle);val b=cos(angle)
        for(column in xs)for(row in zs){
            if(column !in 0..2||row !in -2..13)continue
            val key=PatchKey(column,row)
            val p=patches.getOrPut(key){SnowPatch(key)}
            val v=p.version
            p.pressure(x,d,a,b,kind,pressure.sat())
            if(p.version!=v)dirty.add(key)
        }
        if(kind==Impression.SOLE)footprints++
        if(kind==Impression.TOUCH)touches++
    }
    fun line(a:P,b:P,kind:Impression,pressure:Float=1f){
        val ds=(b-a).flat().len()
        if(ds>1.65f)return
        if(kind==Impression.RUNNER)runnerMetres+=ds
        val n=max(1,ceil(ds/if(kind==Impression.RUNNER).036f else .009f).toInt())
        val angle=atan2(b.x-a.x,a.z-b.z)
        for(i in 1..n){
            val p=blend(a,b,i.toFloat()/n)
            stamp(p.x,-p.z,kind,angle,pressure)
        }
    }
}

enum class Descent { WALK, COAST, ARRIVED }
class Excursion {
    val snow=SnowMemory()
    var stage=Descent.WALK
        private set
    var shift=O
        private set
    var metres=0f
        private set
    var praying=0f
        private set
    var snowTip:P?=null
        private set
    var steps=0
        private set
    private var age=0f
    private var counter=0f
    val passageTime get()=if(stage==Descent.COAST)(counter/Piste.DURATION).sat() else 0f
    val windFrost get()=SnowMotion.ice(passageTime)
    private var stepAt=O
    private var foot=0
    private var stance=O
    private var slideFrom=O
    private var skiAt=O
    private var palmHold=0f
    private var grace=0f
    private var handAt=arrayOfNulls<P>(2)
    private var seen=false
    private var physicalAtLaunch=O
    private var walkBase=O
    fun clear(){
        snow.clear();restart()
    }
    fun restart(){
        stage=Descent.WALK;shift=O;metres=0f;age=0f;counter=0f;steps=0;foot=0;stance=O
        stepAt=O;skiAt=O;praying=0f;palmHold=0f;seen=false;grace=0f
        handAt.fill(null);snowTip=null;walkBase=O
    }
    fun interrupt(){handAt.fill(null);snowTip=null;palmHold=0f;praying=0f;grace=0f;seen=false}
    fun beginSlide(){
        if(stage!=Descent.WALK)return
        stage=Descent.COAST;counter=0f;slideFrom=stance;skiAt=stance;physicalAtLaunch=stance+shift.flat()
        snowTip=null;handAt.fill(null)
    }
    fun local(s:Frost,p:P):P{
        val v=p-s.door.centre
        return P(v.dot(s.door.axis.cross(Y)),v.y,-v.dot(s.door.axis))
    }
    private fun together(a:Palm?,b:Palm?,s:Frost,dt:Float):Boolean{
        val near=if(a==null||b==null)false else {
            val d=b.center-a.center
            val palms=a.normal.dot(b.normal)<-.36f && abs(d.unit().dot(a.normal))>.43f
            val paired=(a.tip-b.tip).len()<.119f && a.upright>.46f && b.upright>.46f
            val front=(((a.center+b.center)*.5f)-s.head).dot(s.forward)>.12f
            front && d.len()<.115f && abs(d.y)<.082f && (palms||paired) &&
                a.upright>.08f && b.upright>.08f && !a.extended && !b.extended
        }
        if(near){grace=.105f;palmHold+=dt}
        else{
            grace-=dt
            if(grace<=0f||a!=null&&b!=null)palmHold=0f
        }
        praying=(palmHold/.43f).sat()
        return praying>=1f
    }
    private fun touch(s:Frost,which:Int,p:Palm?){
        if(p==null){handAt[which]=null;return}
        val q=local(s,p.tip)-shift
        val h=q.y-Piste.level(-q.z)
        val last=handAt[which]
        if(h>(if(last==null).036f else .052f)||h<-.085f||abs(q.x)>2.94f||-q.z !in -3.94f..27.94f){
            handAt[which]=null;return
        }
        snowTip=p.tip
        val force=.45f+.55f*curve(.04f-h,0f,.038f)
        val d=last?.let{(q-it).flat().len()}?:1f
        if(last==null||d>.16f)snow.stamp(q.x,-q.z,Impression.TOUCH,pressure=force)
        else if(d>.004f)snow.line(last,q,Impression.TOUCH,force)
        else if(abs(q.y-last.y)>.004f)snow.stamp(q.x,-q.z,Impression.TOUCH,pressure=force)
        else return
        handAt[which]=q
    }
    private fun walk(p:P){
        val delta=(p-stepAt).flat()
        val dist=delta.len()
        if(dist>.68f){stepAt=p;return}
        if(dist<.315f)return
        val dir=delta.unit(F)
        stepAt=p
        val r=dir.cross(Y)
        val side=if(foot%2==0)-1f else 1f
        val shoe=p+r*(.105f*side)-dir*.102f
        snow.stamp(shoe.x,-shoe.z,Impression.SOLE,atan2(dir.x,-dir.z)+side*.074f)
        steps++;foot++
    }
    fun tick(s:Frost,dt:Float,l:Palm?,r:Palm?){
        age+=dt;snowTip=null
        if(together(l,r,s,dt)){s.door.back();return}
        val body=local(s,s.head).flat()
        if(!seen){
            if(age<=.10f)walkBase=body
            stance=body-shift.flat();stepAt=stance;seen=true
        }
        if(stage==Descent.COAST){
            counter+=dt
            val t=(counter/Piste.DURATION).sat()
            val u=ease(t)
            val d=mix(-slideFrom.z,Piste.GATE,u)
            val x=mix(slideFrom.x,0f,u)
            // Preserve six-degree head motion throughout the automatic ride.
            val path=P(x,0f,-d)
            stance=path+(body-physicalAtLaunch)
            shift=physicalAtLaunch-path-Y*Piste.level(-stance.z)
            for(k in intArrayOf(-1,1)){
                val a=skiAt+X*(k*.113f)
                val b=stance+X*(k*.113f)
                if((a-b).len()>.0005f)snow.line(a,b,Impression.RUNNER)
            }
            skiAt=stance
            if(t>=1f){stage=Descent.ARRIVED;stepAt=stance}
        }else{
            val goal=body-shift.flat()
            val delta=(goal-stance).len()
            if(delta>.48f){
                // A tracking jump cannot be a step or a start command.
                walkBase=walkBase+(goal-stance);stepAt=goal
            }
            stance=goal
            if(stage==Descent.WALK){
                metres=(-(body-walkBase).z).coerceIn(0f,3f)
                if(metres>=Piste.START&&abs(body.x)<2.7f&&s.forward.dot(s.door.axis)>.46f&&age>.4f)beginSlide()
            }
            shift=shift.flat()-Y*Piste.level(-stance.z)
            if(stage!=Descent.COAST){
                if(s.head.y-s.floor>.94f)walk(stance) else stepAt=stance
                touch(s,0,l);touch(s,1,r)
            }
        }
    }
}
