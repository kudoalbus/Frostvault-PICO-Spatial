package studio.evergreen.frostvault

import kotlin.math.*

object SnowMotion {
    // Wrap at the edge of a volume around the head, where the flakes
    // have already faded out. The other particles keep their world positions.
    fun wrap(x:Float,r:Float)=x-2f*r*floor((x+r)/(2f*r))
    fun footprint(distance:Float,radius:Float) =
        curve(distance,.35f,.64f)*(1f-curve(distance,radius*.73f,radius*.997f))
    fun ice(progress:Float)=curve(progress,.014f,.41f)*(1f-curve(progress,.76f,.996f))
    fun coord(x:Float,power:Float,vertical:Boolean):Float{
        val k=if(vertical)1.22f+.64f*power else .91f+.39f*power
        return .5f+.497f*tanh(k*x)
    }
}
