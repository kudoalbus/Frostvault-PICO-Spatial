package studio.evergreen.frostvault

import android.graphics.Bitmap
import android.util.Log
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import java.nio.ByteBuffer
import kotlin.math.*
import kotlin.random.Random

// One dynamic mesh per cloud. The luminous centre is less than a millimetre wide at the fingertip.
// Static UVs and indices stay on the GPU, only the positions are streamed.
internal class LightField(parent:Entity,val limit:Int,label:String,forGlass:Boolean){
    private val hair=label=="filaments"
    private var geo:MeshResource?=null
    private var model:ModelEntity?=null
    private val xyz=FloatArray(limit*12)
    private var used=0
    private var before=0
    private var dx=X
    private var dy=Y
    private var lastStamp=-2f
    private fun upload(b:ByteBuffer):Boolean{
        b.asFloatBuffer().put(xyz)
        return true
    }
    init{
        try{
            val streamer=label=="snowSilk"
            val glint=label=="edgeCrystals"
            val mist=label=="spindust"
            val size=64
            val map=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
            val field=if(mist){
                val rng=Random(7267)
                FloatArray(size*size){rng.nextFloat()}
            }else FloatArray(0)
            fun vapour(x:Int,y:Int):Float{
                var value=0f;var weight=.57f
                for(k in 4 downTo 0){
                    val step=1 shl k
                    val i=x/step;val j=y/step
                    val fx=ease((x%step).toFloat()/step);val fy=ease((y%step).toFloat()/step)
                    fun row(b:Int):Float{
                        val n=((b*size+i+317*k)+field.size)%field.size
                        return mix(field[n],field[(n+1)%field.size],fx)
                    }
                    value+=weight*mix(row(j),row(j+1),fy)
                    weight*=.49f
                }
                return (.044f+.63f*value).sat()
            }
            for(y in 0 until size)for(x in 0 until size){
                val u=(x-31.5f)/32;val v=(y-31.5f)/32
                val r=u*u+v*v
                val filaments=(1.06f*exp(-6.2f*v*v)+.254f*exp(-2.6f*v*v))
                val fog=if(mist)vapour(x,y)*exp(-4.94f*r) else 0f
                val silk=(.83f*exp(-14f*v*v)+.34f*exp(-3.3f*v*v))*(1f-curve(abs(u),.83f,1f))
                val fall=if(streamer)silk else if(hair)filaments else if(mist)fog else if(forGlass).6f*exp(-7f*r)+.17f*exp(-3f*r)
                         else .92f*exp(-12f*r)+.08f*exp(-4.8f*r)
                val h=(fall*255f).toInt().coerceIn(0,255)
                map.setPixel(x,y,(h shl 24) or (if(hair)0xBEE0FF else if(mist)0xC8E3FF else if(streamer)0x89DEFF else if(forGlass)0x4ACCFF else 0xCDF7FF))
            }
            val mat=UnlitMaterial.create(if(mist||streamer||glint)BlendingMode.ADD else BlendingMode.TRANSPARENT).apply{
                setBaseColorTexture(TextureResource.create(map));setBaseColor(Color4(1f,1f,1f,1f))
                if(mist)setOpacity(.71f) else if(hair)setOpacity(.66f)
                setDepthWrite(false);setCullingMode(MaterialCullingMode.NONE)
            }
            val geometry=RawMeshDescriptorBuilder().use{b->
                b.streamLayout(RawMeshStreamLayout(bufferSlot=0,stride=12))
                    .streamLayout(RawMeshStreamLayout(bufferSlot=1,stride=24))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION,MeshVertexAttributeType.FLOAT3))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR,MeshVertexAttributeType.UBYTE4,
                        isNormalized=true,recordByteOffset=0,streamLayoutIndex=1))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0,MeshVertexAttributeType.FLOAT2,
                        recordByteOffset=4,streamLayoutIndex=1))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.NORMAL,MeshVertexAttributeType.FLOAT3,
                        recordByteOffset=12,streamLayoutIndex=1))
                    .vertexCount(4*limit).indexCount(6*limit).isDynamic(true)
                    .boundingBox(BoundingBox(O.v,Vector3(12f,12f,12f)))
                b.addSubMesh(0,limit*6,0,"aura")
                b.build().use{d->RawMesh.create(d).use{raw->
                    check(raw.populateVertexBuffer(0){upload(it)})
                    check(raw.populateVertexBuffer(1){buf->
                        for(i in 0 until limit*4){
                            val k=i*24
                            val corner=if(mist)(i+i/4)%4 else i%4
                            buf.putInt(k,-1);buf.putFloat(k+4,if(corner in 1..2)1f else 0f)
                            buf.putFloat(k+8,if(corner>=2)1f else 0f)
                            buf.putFloat(k+12,0f);buf.putFloat(k+16,0f);buf.putFloat(k+20,1f)
                        }
                        true
                    })
                    check(raw.populateIndicesBuffer{bfr->
                        val buf=bfr.asShortBuffer()
                        val keys=intArrayOf(0,1,2,0,2,3)
                        repeat(limit){i->for(k in keys)buf.put((i*4+k).toShort())}
                        true
                    })
                    MeshResource.createWithRawMesh(raw,label)
                }}
            }
            check(geometry.isDynamic())
            geo=geometry
            model=ModelEntity(geometry,mat).also{parent.addChild(it);it.enabled=false}
            Log.i(TAG,"Light field "+label+" ready")
        }catch(e:Exception){Log.w(TAG,"Light field unavailable "+label,e)}
    }
    fun hide(){model?.visible(false);lastStamp=-2f}
    fun begin(s:Float,forward:P,interval:Float):Boolean{
        if(model==null||s-lastStamp<interval&&s>lastStamp)return false
        lastStamp=s;used=0;dx=forward.cross(Y).unit(X);dy=dx.cross(forward).unit(Y)
        return true
    }
    fun dot(p:P,w:Float,h:Float=w){
        if(used>=limit||w<.00004f)return
        var k=used++*12
        for(j in 0..3){
            val a=if(j in 1..2)w else -w
            val b=if(j<2)-h else h
            xyz[k++]=p.x+dx.x*a+dy.x*b
            xyz[k++]=p.y+dx.y*a+dy.y*b
            xyz[k++]=p.z+dx.z*a+dy.z*b
        }
    }
    fun beam(a:P,b:P,w:Float,end:Float=w){
        if(used>=limit||max(w,end)<.000045f)return
        val d=b-a
        if(d.dot(d)<.00000001f)return
        val side=d.cross(dx.cross(dy)).unit(dx)
        val u=side*w;val v=side*end
        val p=if(hair)a else a-d*.049f;val q=if(hair)b else b+d*.049f
        var k=used++*12
        fun vertex(p:P){xyz[k++]=p.x;xyz[k++]=p.y;xyz[k++]=p.z}
        vertex(p-u);vertex(q-v);vertex(q+v);vertex(p+u)
    }
    fun submit(){
        if(used==0){hide();return}
        if(used<before)xyz.fill(0f,used*12,before*12)
        before=used
        model?.visible(geo?.updateRawMeshVertexBuffer(0){upload(it)}==true)
    }
}

// Soft arc, luminous flecks and a volumetric powder burst. Every particle has a 3-D
// trajectory, radius and phase. No screenshot background is placed in the headset.
class Powder(parent:Entity,map:RimeTextures){
    private val fog=LightField(parent,490,"spindust",false)
    private val silk=LightField(parent,820,"snowSilk",false)
    private val mist=LightField(parent,4080,"frostDust",false)
    private val fern=Hoarfrost(parent,map)
    private val rand=Random(43021)
    private val a=FloatArray(2250){rand.nextFloat()}
    private val b=FloatArray(2250){rand.nextFloat()}
    private val c=FloatArray(2250){rand.nextFloat()}
    private val e=FloatArray(2250){rand.nextFloat()}
    private fun star(p:P,r:Float){
        mist.dot(p,r*1.74f,r*.23f)
        mist.dot(p,r*.23f,r*2.28f)
        mist.dot(p,r*.81f)
    }
    private fun trace(s:Frost,hand:Int,low:Boolean){
        val t=s.clock
        val path=s.hands.tails[hand]
        val tip=s.hands.tips[hand]
        val dir=if(hand==0)1f else -1f
        if(tip!=null){
            val pointing=s.hands.pointing[hand]
            val gain=if(pointing)1.38f else if(s.hands.pen(hand)!=null)1.34f else 1f
            mist.dot(tip,.021f*gain)
            fog.dot(tip,.056f*gain)
            if(pointing)star(tip,.019f+.002f*sin(8f*t))
            for(i in 0 until if(low)38 else if(pointing)148 else 108){
                val life=(t*(1.4f+b[i])+e[i])%1f
                val angle=c[i]*6.2832f+life*dir*3f
                val r=(.004f+life*(.006f+.039f*a[i]))*if(pointing)1.33f else 1f
                val p=tip+s.right*(r*cos(angle))+Y*(r*sin(angle)-life*life*.018f)+s.forward*(r*sin(i*.67f))
                mist.dot(p,(.0019f+.0046f*c[i])*sin(life*3.14159f)*gain)
            }
        }
        if(path.count<2)return
        // Offset a pair of luminous strands around the sample path. The width
        // falls away at the oldest vertex, even when the hand comes to rest.
        for(j in 0..1){
            var prev=O;var radius=0f
            for(m in 0 until path.count){
                val q=path.at(m);val w=path.weight(q,t)
                val a0=dir*(q.distance*29f+t*3.7f)+j*3.14159f
                val r=(.002f+.016f*(1f-w))*(if(j==0)1f else .72f)
                val p=q.p+(s.right*cos(a0)+Y*sin(a0)+s.forward*(.37f*cos(a0*.74f)))*r
                val width=w*(if(j==0).0066f else .0035f)
                if(m>0)silk.beam(prev,p,radius,width)
                prev=p;radius=width
            }
        }
        val n=(path.size*2600).toInt().coerceIn(30,if(low)234 else 584)
        var k=1
        for(i in 0 until n){
            val d=path.at(0).distance+path.size*(i+.5f)/n
            while(k<path.count-1&&path.at(k).distance<d)k++
            val p=path.at(k-1);val q=path.at(k)
            val u=((d-p.distance)/(q.distance-p.distance).coerceAtLeast(.00001f)).sat()
            val w=mix(path.weight(p,t),path.weight(q,t),u)
            if(w<.015f)continue
            val age=t-mix(p.t,q.t,u)
            val center=blend(p.p,q.p,u)
            val theta=(d*19f+t*3.4f)*dir
            val orbit=(1-w)*.026f+.0012f
            val spread=(.002f+.022f*a[i]+.045f*age)*(.5f+1.3f*e[i])
            val phi=theta+c[i]*6.2832f
            val pos=center+Y*(sin(phi)*spread-.17f*age*age)+s.right*(cos(phi)*spread)+s.forward*(b[i]-.5f)*spread
            mist.dot(pos,(.0017f+.0052f*c[i])*w)
            if(i%4==0){
                mist.dot(center,.0074f*w)
                mist.dot(center+s.right*(orbit*cos(theta))+Y*(orbit*sin(theta)),.0049f*w)
            }
            if(i%11==0)fog.dot(pos,.041f*w)
            if(i%82==0)star(pos,.011f*w)
        }
    }
    private fun orb(s:Frost,low:Boolean){
        val flight=s.phase==Phase.FLIGHT
        val t=s.clock
        val scale=if(flight)1f-curve(s.elapsed,.62f,.79f) else s.readyGlow
        if(scale<=.01f)return
        val center=s.crystal
        val spin=t*2.62f
        // A dense, slightly lobed inner sphere behind the freely orbiting flakes.
        for(i in 0 until if(low)132 else 382){
            val lat=1.99f*a[i]-.995f
            val h=sqrt(1f-lat*lat)
            val angle=2.39996f*i+t*(.82f+.4f*b[i])
            val radius=(.043f+.003f*cos(angle*5f+lat*8f))*(.52f+.48f*sqrt(e[i]))*scale
            val p=center+(s.right*(cos(angle)*h)+Y*lat+s.forward*(sin(angle)*h))*radius
            mist.dot(p,(.006f+.0095f*b[i])*(.91f+.09f*sin(spin+angle))*scale)
            if(i%8==0)fog.dot(p,.047f*scale)
        }
        for(i in 0 until if(low)310 else 954){
            val life=(t*(.40f+b[i]*.85f)+e[i])%1f
            val angle=a[i]*6.2832f+spin*(if(i%3==0)-1f else 1f)+life*4.72f
            val v=2*c[i]-1f
            val h=sqrt(max(0f,1f-v*v))
            val radius=(.032f+.041f*b[i]+.049f*life*life)*scale
            val point=center+(s.right*(h*cos(angle))+Y*v+s.forward*(h*sin(angle)))*radius
            val size=(.0029f+.0054f*c[i])*scale*sin(life*3.14159f)
            mist.dot(point,size)
            if(i%9==0)fog.dot(blend(center,point,.78f),(.027f+.059f*e[i])*scale)
            if(i%87==0)star(point,.019f*scale)
        }
        for(j in 0..2)for(i in 0..49){
            val u=i/49f;val angle=spin+j*2.0944f+u*2.6f
            val r=(.079f+.024f*sin(spin*.75f+j))*scale
            mist.dot(center+s.right*(cos(angle)*r)+s.forward*(sin(angle)*r)+Y*(.54f*sin(angle*1.67f+j)*r),.0093f*(1f-u)*scale)
        }
        mist.dot(center,.072f*scale);fog.dot(center,.168f*scale)
        if(flight){
            for(i in 0 until if(low)190 else 475){
                val u=(s.elapsed/.78f-.265f*a[i]).sat()
                val p=blend(s.origin,s.target+Y*.045f,u)+Y*(1.44f*u*(1-u))
                val radius=(.007f+.097f*a[i])*c[i]
                val phi=e[i]*6.28f+spin
                val q=p+s.right*(cos(phi)*radius)+Y*(sin(phi)*radius)+s.forward*(.04f*b[i])
                mist.dot(q,(.004f+.012f*b[i])*(1f-a[i])*scale)
                if(i%7==0)fog.dot(q,.095f*(1f-a[i])+.013f)
            }
        }
    }
    private fun impact(s:Frost,low:Boolean){
        val age=s.iceTime
        if(age !in 0f..1.64f)return
        val origin=s.anchor+Y*.024f
        val wind=s.facing
        val fade=1f-curve(age,.31f,1.62f)
        // No ribbons at impact. Each launch is sampled over a continuous angle,
        // with a different delay and a drifting eddy carried along by the throw.
        val phase=9.47f*s.floorEpoch
        val grains=if(low)538 else 1690
        for(i in 0 until grains){
            val t=age-.167f*e[i]*e[i]
            if(t<=0f)continue
            val angle=a[i]*6.283185f+phase
            val curl=2f*e[(i+287)%grains]-1f
            val stream=.74f+.20f*sin(3.7f*angle+phase)+.13f*cos(angle*7f-1.38f)
            val lift=.32f+2.62f*b[i]*stream
            val v=PowderFlight.offset(t,angle,c[i],lift,curl,wind)
            if(v.y<-.06f)continue
            val q=origin+v
            val size=(.005f+.0187f*a[(i+361)%grains])*fade*curve(v.y,-.06f,.028f)
            mist.dot(q,size,size*(1f+.51f*c[i]))
            if(i%15==0)fog.dot(q,(.047f+.16f*b[i])*fade*curve(v.y,-.05f,.05f))
        }
        // The slowest snow rolls along the floor in broad irregular banks.
        for(i in 0 until if(low)78 else 228){
            val t=age-.185f*c[i]*c[i]
            if(t<=0f)continue
            val a0=6.283185f*e[i]+phase+t*(b[i]-.5f)
            val eddy=sin(a0*3f+.72f*phase+2.7f*t)
            val r=(1f-exp(-t*3.4f))*(.085f+1.14f*a[i]*a[i])*(1f+.16f*eddy)
            val spread=curve(t,0f,.21f)*(1f-curve(t,.52f,1.52f))
            val h=(.053f+.21f*b[i]+.08f*eddy)*spread
            val q=origin+P(r*cos(a0),max(0f,h),r*sin(a0))+wind*(t*.23f)
            val size=(.112f+.37f*c[i])*(.39f+.61f*spread)*fade
            fog.dot(q,size,size*(.44f+.39f*b[i]))
        }
        val flash=1f-curve(age,.054f,.408f)
        mist.dot(origin+Y*.05f,.38f*flash,.31f*flash)
    }
    fun paint(s:Frost,low:Boolean,show:Boolean){
        fern.render(s,low)
        if(s.door.travel){mist.hide();fog.hide();silk.hide();return}
        if(!mist.begin(s.clock,s.forward,0f))return
        fog.begin(s.clock,s.forward,0f)
        silk.begin(s.clock,s.forward,0f)
        if(show)orb(s,low)
        impact(s,low)
        for(i in 0..1)trace(s,i,low)
        mist.submit();fog.submit();silk.submit()
    }
}
// Fine powder along the leading edge of the ground frost and on both growing ribs.
class Drift(parent:Entity){
    private val field=LightField(parent,1100,"powderWave",false)
    private val rnd=Random(2671)
    private val a=FloatArray(1100){rnd.nextFloat()}
    private val b=FloatArray(1100){rnd.nextFloat()}
    private val h=FloatArray(1100){rnd.nextFloat()}
    fun draw(s:Frost,low:Boolean){
        val f=s.iceTime
        if(!s.anchored||s.door.progress>.36f){field.hide();return}
        if(!field.begin(s.clock,F,.022f))return
        val t=s.clock
        for(i in 0 until if(low)250 else 1040){
            val age=(h[i]+t*(.34f+.43f*b[i]))%1f
            val gain=sin(age*3.14159f)
            val swirl=6.28f*a[i]+.28f*age
            if(i%2==0||s.heightRatio<.04f){
                val r=curve(f,.02f,1.29f)*(.55f+1.20f*b[i]+.18f*sin(swirl*7f))
                val y=age*(.083f+.235f*h[i])*(1f+.38f*gain)
                field.dot(P(cos(swirl)*r,.031f+y,sin(swirl)*r),(.007f+.018f*h[i])*gain)
            }else{
                val sign=if(i%4==1)1f else -1f
                val u=((if(sign>0)s.rightLift else s.left)*1.2f-.42f*a[i]).sat()
                val x=.94f+.055f*cos(u*9.425f)-.885f*((u-.39f)/.61f).sat().pow(2.12f)
                field.dot(P(sign*x+cos(swirl)*(.075f+.174f*age),2.77f*u+.15f*gain,
                    .19f*sin(swirl+age*2f)),(.011f+.016f*b[i])*gain)
            }
        }
        field.submit()
    }
}
