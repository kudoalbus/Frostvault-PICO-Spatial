package studio.evergreen.frostvault

import kotlin.math.*

// All sprays at one station share a root. Their direction changes smoothly
// from the stroke's reverse tangent to a fan, with no central rachis mesh.
class FrostSpray(private val origin:P,direction:P,normal:P,
                 val span:Float,opening:Float,key:Float) {
    private val back=direction.unit(X)*-1f
    private val side=normal.cross(back).unit(Y)
    private val up=back.cross(side).unit(F)
    private val tilt=.148f*sin(key*4.31f)
    private val sweep=.18f*sin(key*1.21f)-.095f*opening
    private val a=origin+(back*.31f+side*(.043f*opening)+up*(tilt*.32f))*span
    private val b=origin+(back*(.55f-.21f*abs(opening))+side*(.58f*opening+sweep)+up*tilt)*span
    private val end=origin+(back*cos(opening)*.96f+side*sin(opening)+up*(tilt*.37f))*span
    fun axis(t:Float):P{
        val z=1f-t
        return origin*(z*z*z)+a*(3f*z*z*t)+b*(3f*z*t*t)+end*(t*t*t)
    }
    fun lateral(t:Float):P{
        val z=1f-t
        val d=(a-origin)*(z*z)+(b-a)*(2f*t*z)+(end-b)*(t*t)
        return (up.cross(d).unit(side)+up*(tilt*1.5f*sin(t*4.25f))).unit(side)
    }
    fun arch(t:Float)=up*(.033f*span*sin(t*3.14159f))
}

object RimeTiming {
    // The frame finishes opening before edge deposits can appear.
    fun border(open:Float,age:Float,spread:Float,passage:Float):Float{
        if(open<.9999f)return 0f
        return curve(age,.075f,.85f)*(1f-curve(spread,.56f,1f))*(1f-curve(passage,0f,.15f))
    }
    fun clearing(spread:Float,passage:Float)=
        1f-(1f-curve(spread,0f,.985f))*(1f-curve(passage,0f,.215f))
    // The moving front samples the clear, feathered end of each bank first
    // near x=0. The remaining vapour hugs the jambs as the hands separate.
    fun bank(x:Float,part:Float,wave:Float)=
        (.367f+.588f*abs(x)-1.02f*part+.083f*wave*4f*part*(1f-part)).coerceIn(.004f,.995f)
}

// Drag, an off-axis gust from the throw and variable fall speeds carry the
// powder away from the centre. Individual grains have no connecting lines.
object PowderFlight {
    fun offset(t:Float,angle:Float,speed:Float,height:Float,curl:Float,wind:P):P{
        val r=(1f-exp(-t*(2.6f+speed*1.78f)))*(.14f+1.29f*speed)
        val a=angle+curl*(.52f*t+.17f*sin(8.3f*t+angle))
        val y=height*t-(2.67f+.71f*speed)*t*t
        return P(r*cos(a),y,r*sin(a))+wind*(t*(.43f+.14f*curl))
    }
}
