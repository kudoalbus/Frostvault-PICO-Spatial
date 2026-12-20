package studio.evergreen.frostvault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.res.AssetManager
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import kotlin.math.*
import kotlinx.coroutines.*

class RimeTextures(val fern:Bitmap,val glass:Bitmap,val banks:Bitmap,val tips:FloatArray,val flakes:Bitmap,val wind:Bitmap){
    companion object{
        suspend fun load(assets:AssetManager)=withContext(Dispatchers.IO){
            fun read(file:String):Bitmap=assets.open(file).use{stream->
                BitmapFactory.decodeStream(stream,null,BitmapFactory.Options().apply{
                    inScaled=false;inPremultiplied=false
                })?:error(file)
            }
            val tips=java.io.DataInputStream(assets.open("rime-points.bin").buffered()).use{stream->
                FloatArray(4*16*2){stream.readFloat()}
            }
            RimeTextures(read("plumage.png"),read("window-rime.png"),read("whiteout.png"),tips,read("sixfold.png"),read("wind-frost.png"))
        }
    }
}

// Each strip has three control points across its width. The centre is raised
// for depth in stereo. Vertices for the strips are submitted in one batch.
internal class IceSheet(parent:Entity,bitmap:Bitmap,slots:Int,val steps:Int,label:String,
                       val texture:TextureResource=TextureResource.create(bitmap)){
    val material=UnlitMaterial.create(BlendingMode.TRANSPARENT).apply{
        setBaseColorTexture(texture)
        setBaseColor(Color4(1f,1f,1f,1f))
        setDepthWrite(false);setCullingMode(MaterialCullingMode.NONE)
    }
    private val count=3*(steps+1)*slots
    private val data=FloatArray(count*5)
    private var at=0
    private var previous=0
    private val geo:MeshResource
    val entity:ModelEntity
    init{
        val order=ShortArray(slots*steps*12)
        var index=0
        for(i in 0 until slots)for(j in 0 until steps)for(k in 0..1){
            val offset=3*(i*(steps+1)+j)+k
            for(n in intArrayOf(0,1,4,0,4,3))order[index++]=(offset+n).toShort()
        }
        geo=RawMeshDescriptorBuilder().use{b->
            b.streamLayout(RawMeshStreamLayout(bufferSlot=0,stride=20))
                .streamLayout(RawMeshStreamLayout(bufferSlot=1,stride=16))
                .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION,MeshVertexAttributeType.FLOAT3))
                .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0,MeshVertexAttributeType.FLOAT2,recordByteOffset=12))
                .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR,MeshVertexAttributeType.UBYTE4,isNormalized=true,streamLayoutIndex=1))
                .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.NORMAL,MeshVertexAttributeType.FLOAT3,recordByteOffset=4,streamLayoutIndex=1))
                .vertexCount(count).indexCount(order.size).isDynamic(true)
                .boundingBox(BoundingBox(O.v,Vector3(12f,12f,12f)))
            b.addSubMesh(0,order.size,0,label)
            b.build().use{d->RawMesh.create(d).use{raw->
                check(raw.populateVertexBuffer(0){it.asFloatBuffer().put(data);true})
                check(raw.populateVertexBuffer(1){buf->
                    repeat(count){buf.putInt(-1);buf.putFloat(0f);buf.putFloat(0f);buf.putFloat(1f)}
                    true
                })
                check(raw.populateIndicesBuffer{it.asShortBuffer().put(order);true})
                MeshResource.createWithRawMesh(raw,label)
            }}
        }
        entity=ModelEntity(geo,material).also{parent.addChild(it);it.enabled=false}
    }
    fun vertex(p:P,u:Float,v:Float){
        data[at++]=p.x;data[at++]=p.y;data[at++]=p.z
        data[at++]=u;data[at++]=v
    }
    fun remember()=data.copyOfRange(at-15*(steps+1),at)
    fun cached(strip:FloatArray){
        strip.copyInto(data,at)
        at+=strip.size
    }
    fun submit(){
        if(at<previous)data.fill(0f,at,previous)
        previous=at
        entity.visible(at!=0&&geo.updateRawMeshVertexBuffer(0){it.asFloatBuffer().put(data);true})
        at=0
    }
}

class WindowRime(parent:Entity,maps:RimeTextures){
    private val sides=7
    private val fog=IceSheet(parent,maps.banks,sides*2,54,"snowBanks")
    private val rim=IceSheet(parent,maps.glass,1,54,"frozenJamb")
    private val vapour=LightField(parent,184,"spindust",false)
    private var last=-1f
    private var prevPart=-1f
    init{
        fog.material.setOpacity(.918f)
        // This is registered to the fully grown ribs. The glass never carries
        // the edge frost while the aperture is being stretched open.
        for(i in 0..rim.steps){
            val t=i.toFloat()/rim.steps
            val x=apertureRadius(t)+.024f
            for(j in -1..1)rim.vertex(P(j*x,.015f+t*2.695f,.003f),.5f+.5f*j*x,t)
        }
        rim.submit();rim.entity.visible(false)
    }
    private fun banks(part:Float,now:Float){
        for(id in 0..1){
            val sign=if(id==0)-1f else 1f
            for(band in 0 until sides)for(i in 0..fog.steps){
                val v=i.toFloat()/fog.steps
                val radius=apertureRadius(v)+.009f
                val swirl=.36f*sin(15f*v+1.1f*now+sign)+.32f*sin(6f*v-.83f*now)+
                    .21f*sin(33.7f*v+id+now*.42f)+.11f*cos(47.1f*v+.3f*now)
                for(j in 0..2){
                    val s=(band+.5f*j)/sides
                    val x=radius*sign*s
                    val z=.034f*(1-s*s)
                    val u=RimeTiming.bank(s,part,swirl)
                    val vc=v+.019f*sin(9.3f*v+now*.56f+x*4f)*sin(3.14159f*v)
                    fog.vertex(P(x,.015f+2.695f*v,z),.5f*(id+u),vc)
                }
            }
        }
        fog.submit()
    }
    fun draw(c:Frost,gate:P,dir:P,w:Float,h:Float,open:Float,low:Boolean){
        val stage=c.door
        val part=RimeTiming.clearing(stage.veilSpread,stage.progress)
        val t=c.clock
        if(open<=.003f||part>=.9995f){
            if(last>=0f){
                fog.entity.visible(false);rim.entity.visible(false);vapour.hide()
                last=-1f;prevPart=-1f
            }
            return
        }
        val border=RimeTiming.border(open,c.glassAge,stage.veilSpread,stage.progress)
        val q=heading(dir)
        if(border>.001f){
            rim.entity.tf.setQuaternion(q).setPosition((gate-dir*.035f).v)
                .setScaleVector(Vector3(w,h,1f))
            rim.material.setOpacity(border)
            rim.entity.visible(true)
        }else rim.entity.visible(false)
        val origin=gate+dir*.017f+Y*(1.27f*h*(1f-open))
        val sx=w*(.04f+.96f*open)
        val sy=h*(.16f+.84f*open)
        fog.entity.tf.setQuaternion(q).setPosition(origin.v).setScaleVector(Vector3(sx,sy,1f))
        if(last>=0f&&abs(part-prevPart)<.001f&&t-last<(if(low).072f else .043f))return
        last=t;prevPart=part
        banks(part,t)
        if(low){vapour.hide();return}
        if(!vapour.begin(t,dir,.023f))return
        val side=dir.cross(Y)
        for(i in 0 until 184){
            val a=6.283185f*((t*.086f+i*.618034f)%1f)
            val v=.046f+.891f*((i*.43878f)%1f)+.026f*sin(a)
            val edge=apertureRadius(v)
            val sign=if(i%2==0)1f else -1f
            val start=(i*.777917f)%1f
            val x=(start+(1f-start)*part+.054f*sin(a+i))*sign
            val size=(.162f+.13f*(.5f+.5f*cos(a+i*3.1f)))*
                (1f-curve(part,.61f,1f))*curve(open,.024f,.83f)
            val p=origin+side*(x*edge*sx)+Y*((.015f+2.695f*v)*sy)-dir*(.065f+.032f*sin(a))
            vapour.dot(p,size*sx,size*sy*.72f)
        }
        vapour.submit()
    }
}

fun apertureRadius(t:Float):Float{
    val k=((t-.39f)/.61f).sat()
    return .923f+.046f*cos(t*9.42478f)-.877f*k.pow(2.12f)
}

// Root spacing is measured along the original 3-D path. A cluster of several
// different curved sprays replaces the old rigid line with alternating leaves.
class Hoarfrost(parent:Entity,maps:RimeTextures){
    private val limit=536
    private val fibres=IceSheet(parent,maps.fern,limit,12,"frostFans")
    private val lace=IceSheet(parent,maps.fern,88,14,"fineFrost",fibres.texture)
    private val glints=LightField(parent,2400,"edgeCrystals",false)
    private val tips=maps.tips
    private val seeds=FloatArray(limit*10)
    private val sizes=FloatArray(limit*10)
    private val motes=Array(limit*10){O}
    private var anchors=0
    private var last=-1
    private var hot=false
    private var lastStamp=-1f
    private var lastDetail=false
    init{fibres.material.setOpacity(.86f);lace.material.setOpacity(.36f)}
    // A few translucent, wandering threads follow the actual samples across
    // gaps between sprays. No solid ridge is drawn along the gesture.
    private fun filaments(f:Frond,t:Float,slots:Int,spacing:Float):Int{
        val a=f.nodes
        var j=1
        var n=0
        val section=.081f*spacing
        while(n<slots&&n*section<f.length){
            val start=n*section
            val which=(n+f.seed)%4
            for(k in 0..lace.steps){
                val v=k.toFloat()/lace.steps
                val d=min(f.length,start+v*section)
                while(j<a.lastIndex&&a[j].distance<d)j++
                val p=a[j-1];val q=a[j]
                val u=((d-p.distance)/max(.0001f,q.distance-p.distance)).sat()
                val dir=(a[min(a.lastIndex,j+1)].p-a[max(0,j-2)].p).unit(X)
                val side=f.normal.cross(dir).unit(Y)
                val life=mix(f.reach(p,.24f,t),f.reach(q,.24f,t),u)
                val center=blend(p.p,q.p,u)+side*(.004f*sin(d*107f+f.seed))
                val taper=curve(d,0f,.009f)*curve(f.length-d,0f,.018f)
                val wide=side*(life*taper*(.019f+.005f*sin(d*82f)))
                val uv=(which+.5f)*.25f
                val y=.823f-.685f*v
                lace.vertex(center-wide,uv-.124f,y)
                lace.vertex(center+f.normal*(.003f*life*taper),uv,y)
                lace.vertex(center+wide,uv+.124f,y)
            }
            n++
        }
        return n
    }
    private fun spray(bud:IceBud,t:Float,low:Boolean){
        val arc=bud.arc
        val head=bud.growth(t)
        val key=bud.key
        val id=bud.tile
        val span=arc.span
        val atlas=(id+.5f)*.25f
        val mirror=bud.mirror
        val width=bud.width
        val stable=t>=bud.ripe&&t<bud.goneAt-.62f
        val saved=bud.fullStrip
        if(stable&&saved!=null)fibres.cached(saved) else for(j in 0..fibres.steps){
            val v=head*j/fibres.steps
            val u=arc.axis(v)
            val birth=bud.reach(v,t)
            val size=birth*(1f-curve(v,head-.117f,head+.012f)*(1f-curve(head,.89f,1f)))
            val lateral=arc.lateral(v)*(width*size)
            val center=u+arc.arch(v)*size
            val y=.001f+.998f*v
            fibres.vertex(u-lateral,atlas-.1249f*mirror,y)
            fibres.vertex(center,atlas,y)
            fibres.vertex(u+lateral,atlas+.1249f*mirror,y)
        }
        if(stable&&saved==null)bud.fullStrip=fibres.remember()
        // The emission positions are measured from the actual tiny terminal
        // crystals in the atlas. Each glint keeps a fixed place on the bent sheet.
        for(k in 0 until if(low)3 else if(bud.level==0)9 else 4){
            val b=2*(id*16+(k*7+id)%16)
            val v=tips[b+1]
            if(v>head-.004f)continue
            val birth=bud.reach(v,t)
            if(birth<.3f)continue
            val x=(2f*tips[b]-1f)*mirror
            val pos=arc.axis(v)+arc.arch(v)*((1f-abs(x))*birth)+arc.lateral(v)*(x*width*birth)
            motes[anchors]=pos
            seeds[anchors]=key*17.15f+9.657f*k
            sizes[anchors]=birth*curve(head-v,0f,.10f)*(.58f+.46f*span/.125f)
            anchors++
        }
    }
    private fun sparkle(c:Frost,low:Boolean){
        if(anchors==0){glints.hide();return}
        val t=c.clock
        if(!glints.begin(t,c.forward,if(low).045f else .021f))return
        for(i in 0 until anchors){
            val p=motes[i]
            val phase=seeds[i]
            val z=.5f+.5f*sin(phase+t*(2.57f+1.34f*sin(phase*.877f)))
            val twinkle=z*z*z*z
            val peak=twinkle*twinkle*twinkle
            val r=(.00128f+.00183f*twinkle+.00267f*peak)*sizes[i]
            glints.dot(p,r)
            if(peak>.59f&&cos(phase*1.39f)>.48f){
                glints.dot(p,2.29f*r,.215f*r)
                glints.dot(p,.218f*r,2.86f*r)
                glints.dot(p,1.24f*r)
            }
        }
        glints.submit()
    }
    fun render(c:Frost,low:Boolean){
        val book=c.hands;val t=c.clock
        if(book.strokes.isEmpty()||c.door.travel){
            glints.hide();fibres.entity.visible(false);lace.entity.visible(false);last=-1
            return
        }
        val motion=book.strokes.any{it.moving(t)}
        val update=last!=book.revision||hot||motion||lastDetail!=low
        if(!update||last>=0&&t-lastStamp<(if(low).035f else .021f)){
            sparkle(c,low);return
        }
        lastStamp=t;last=book.revision;lastDetail=low;hot=motion
        var used=0;var threadCount=0
        anchors=0
        var metres=0f
        for(f in book.strokes)metres+=f.length
        val spacing=max(1f,ceil(metres/3.76f))
        for(f in book.strokes.asReversed()){
            val a=f.nodes
            if(a.size<2)continue
            threadCount+=filaments(f,t,88-threadCount,spacing)
        }
        // Draw earlier generations first so the tips cannot crowd out their roots.
        // Age is independent of this budget. A culled branch never restarts.
        val budget=if(low)255 else limit
        for(generation in 0..(if(low)2 else 3)){
            for(f in book.strokes.asReversed()){
                val buds=f.tree.buds
                for(i in buds.lastIndex downTo 0){
                    val bud=buds[i]
                    if(bud.level!=generation||!bud.visible(t))continue
                    if(used>=budget)break
                    spray(bud,t,low);used++
                }
                if(used>=budget)break
            }
        }
        lace.submit();fibres.submit();sparkle(c,low)
    }
}
