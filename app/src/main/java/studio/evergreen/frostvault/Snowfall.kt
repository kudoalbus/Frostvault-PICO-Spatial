package studio.evergreen.frostvault

import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.math.*
import kotlin.math.*
import kotlin.random.Random

// A world-space pool shared between room and valley. The far powder already
// in the two environments is supplemented with sixfold crystals at arm's reach.
class Snowfall(parent:Entity,maps:RimeTextures){
    private val maximum=676
    private val snow=IceSheet(parent,maps.flakes,maximum,1,"sixfoldSnow")
    private val glass=IceSheet(parent,maps.wind,20,30,"slideHoarfrost")
    private val rng=Random(718061)
    private val x=FloatArray(maximum){rng.nextFloat()*2-1f}
    private val y=FloatArray(maximum){rng.nextFloat()*2-1f}
    private val z=FloatArray(maximum){rng.nextFloat()*2-1f}
    private val angle=FloatArray(maximum){rng.nextFloat()*6.283185f}
    private val speed=FloatArray(maximum){.22f+.45f*rng.nextFloat()}
    private val spin=FloatArray(maximum){(rng.nextFloat()-.5f)*2.3f}
    private val scale=FloatArray(maximum){when(it%5){
        0->.017f+.018f*rng.nextFloat()
        1,2->.012f+.019f*rng.nextFloat()
        else->.009f+.021f*rng.nextFloat()
    }}
    private var last=-1f
    private var coating=-1f
    private var nearPass=false
    init{
        snow.material.setOpacity(.97f)
        glass.material.setDepthTest(false)
    }
    // Only the central viewing direction and the density are updated per frame.
    // The opaque-free centre remains clear even at maximum speed.
    private fun visor(eye:P,pose:Quat,strength:Float){
        if(strength<=.002f){
            if(coating>=0f)glass.entity.visible(false)
            coating=-1f;return
        }
        glass.entity.tf.setQuaternion(pose).setPosition(eye.v)
        if(abs(strength-coating)<.014f)return
        coating=strength
        glass.material.setOpacity(.78f*strength)
        for(i in 0 until 20)for(j in 0..glass.steps){
            val y=(j-15)*.144f
            for(k in 0..2){
                val x=(i*2+k-20)*.122f
                val r=1.18f/sqrt(1f+x*x+y*y)
                glass.vertex(P(x*r,y*r,-r),SnowMotion.coord(x,strength,false),SnowMotion.coord(y,strength,true))
            }
        }
        glass.submit()
    }
    fun render(s:Frost,eye:P,pose:Quat,low:Boolean,enabled:Boolean){
        val door=s.door
        val trip=door.trip
        val strength=if(door.inSnow)trip.windFrost else 0f
        visor(eye,pose,strength)
        if(!enabled){snow.entity.visible(false);last=-1f;return}
        // Once inside the portal its depth mask can hide flakes that are in
        // front of the virtual valley. Keep the foreground pass within arm's reach.
        val inside=door.progress>.47f
        if(nearPass!=inside){
            snow.material.setDepthTest(!inside)
            nearPass=inside
            last=-1f
        }
        val t=s.clock
        if(t>=last&&t-last<(if(low).038f else if(strength>0f).010f else .020f))return
        last=t
        val drift=if(door.travel)door.axis.cross(Y)*trip.shift.x+Y*trip.shift.y-door.axis*trip.shift.z else O
        val right=pose.rotateVector(X.v).p
        val up=pose.rotateVector(Y.v).p
        val look=pose.rotateVector(F.v).p
        val run=if(door.inSnow)trip.passageTime else 0f
        val rush=4f*run*(1f-run)
        val count=if(low)319 else maximum
        for(i in 0 until count){
            val radius=when(i%5){
                0->1.46f
                1,2->if(inside)1.87f else 2.66f
                else->if(inside)2.51f else 4.78f
            }
            val a=angle[i]+t*spin[i]
            val xx=SnowMotion.wrap(radius*x[i]+.16f*sin(a*1.72f)+t*.057f+drift.x-eye.x,radius)
            val yy=SnowMotion.wrap(radius*y[i]-t*speed[i]+drift.y-eye.y,radius)
            val zz=SnowMotion.wrap(radius*z[i]+.11f*cos(1.42f*a)+drift.z-eye.z,radius)
            val d2=xx*xx+yy*yy+zz*zz
            if(d2>radius*radius||d2<.1225f)continue
            val d=sqrt(d2)
            if(xx*look.x+yy*look.y+zz*look.z<d*.17f)continue
            val p=eye+P(xx,yy,zz)
            val visible=SnowMotion.footprint(d,radius)*curve(p.y-s.floor,-.04f,.17f)
            val r=min(scale[i]*(if(inside)1.24f else 1f),.041f*d)*visible*(1f-.16f*rush)
            if(r<.0012f)continue
            val ca=cos(a);val sa=sin(a)
            val tilt=.68f*sin(1.27f*a+angle[i])
            val across=(right*ca+up*sa)*r
            val along=((up*ca-right*sa)*cos(tilt)+look*sin(tilt))*r
            val tile=i%8
            val u=(tile%4+.5f)*.25f
            val v=(tile/4+.5f)*.50f
            for(j in -1..1 step 2){
                val row=p+along*j.toFloat()
                snow.vertex(row-across,u-.124f,v+j*.248f)
                snow.vertex(row,u,v+j*.248f)
                snow.vertex(row+across,u+.124f,v+j*.248f)
            }
        }
        snow.submit()
    }
}
