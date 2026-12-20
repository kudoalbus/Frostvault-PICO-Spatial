package studio.evergreen.frostvault

import kotlin.math.*

enum class Passage { OUTSIDE, ENTERING, SNOW, RETURNING }

// This state lives beside the spell phase. A completed arch can still be replaced by another spell.
class Threshold {
    val trip=Excursion()
    private var moved=false
    var exitAt=O
        private set
    val reverse get()=place==Passage.RETURNING
    fun frame(s:Frost):P {
        val front=if(reverse&&moved)exitAt+axis*s.range else s.anchor
        val rear=centre-axis*2.45f
        val pose=blend(front,rear,progress)
        // Move the frame onto the new viewing axis before it passes the user's eyes.
        val right=axis.cross(Y)
        val slide=if(reverse&&moved)right*((exitAt-centre).dot(right)*curve(progress,.65f,1f)) else O
        return pose+slide
    }
    var place=Passage.OUTSIDE
        private set
    var progress=0f
        private set
    var pull=0f
        private set
    private var carry=0f
    val veilSpread get()=when(place){
        Passage.ENTERING->carry
        Passage.OUTSIDE->pull
        else->0f
    }
    val spread get()=if(travel)carry*(1f-curve(progress,0f,.32f)) else pull
    var armed=false
        private set
    var centre=O
        private set
    var axis=F
        private set
    private var t=0f
    private var start=-1f
    private var left=O
    private var right=O
    private var missing=-1f
    private var lockUntil=-1f
    val travel get()=place!=Passage.OUTSIDE
    val inSnow get()=place==Passage.SNOW
    fun disarm(){armed=false;pull=0f;start=-1f;missing=-1f}
    fun clear(){trip.clear();carry=0f;disarm();place=Passage.OUTSIDE;progress=0f;t=0f;lockUntil=-1f}
    fun enter(s:Frost){
        if(s.phase!=Phase.COMPLETE || travel)return
        moved=false;trip.restart();centre=s.head.flat()+Y*s.floor
        axis=(s.anchor-centre).flat().unit(s.facing)
        carry=pull;t=0f;progress=0f;place=Passage.ENTERING;disarm()
    }
    fun back(){
        if(place==Passage.SNOW||place==Passage.ENTERING)place=Passage.RETURNING
    }
    fun tick(s:Frost,delta:Float,a:Palm?,b:Palm?):Boolean{
        if(travel){
            when(place){
                Passage.ENTERING->{
                    t=(t+delta/2.32f).sat()
                    if(t>=1f){place=Passage.SNOW;carry=0f}
                }
                Passage.RETURNING->{
                    if(t>=.9999f){
                        exitAt=s.head.flat()+Y*s.floor
                        moved=(exitAt-centre).flat().len()>.34f
                    }
                    t=(t-delta/.94f).sat()
                    if(t<=0f){
                        if(moved)s.restoreGate(exitAt,axis)
                        trip.restart();place=Passage.OUTSIDE;lockUntil=s.clock+.6f
                    }
                }
                Passage.SNOW->{
                    trip.tick(s,delta,a,b)
                    if(place==Passage.RETURNING){
                        exitAt=s.head.flat()+Y*s.floor
                        moved=(exitAt-centre).flat().len()>.34f
                        // Commit on the same frame as full charge, before either hand can move.
                        t=.939f
                    }
                }
                else->Unit
            }
            progress=ease(t)
            return true
        }
        if(s.phase!=Phase.COMPLETE||s.elapsed<.34f||s.clock<lockUntil){disarm();return false}
        if(a==null||b==null){
            if(missing<0)missing=s.clock
            if(s.clock-missing>.10f||!armed)disarm()
            return armed
        }
        missing=-1f
        val r=s.facing.cross(Y)
        val gap=(b.center-a.center).dot(r)
        val bothLevel=abs(b.center.y-a.center.y)<.24f&&abs((b.center-a.center).dot(s.facing))<.26f
        val inFront=(a.center-s.head).dot(s.facing)>.105f&&(b.center-s.head).dot(s.facing)>.105f
        if(!inFront||!bothLevel||gap<.046f||s.forward.dot(s.facing)<.53f){
            disarm();return false
        }
        if(!armed){
            if(a.extended||b.extended||gap>.356f){disarm();return false}
            if(start<0){start=s.clock;left=a.center;right=b.center}
            if(abs(gap-(right-left).dot(r))>.060f){start=-1f;return true}
            if(s.clock-start>.155f){armed=true;left=a.center;right=b.center}
            return true
        }
        val l=(left-a.center).dot(r)
        val h=(b.center-right).dot(r)
        if(min(l,h)<-.08f||s.clock-start>3.8f){disarm();return false}
        val u=min((l+h)/.307f,min(l,h)/.105f).sat()
        pull=mix(pull,u,1f-exp(-delta*23f))
        if(u>=.99f && gap>.40f)enter(s)
        return true
    }
}
