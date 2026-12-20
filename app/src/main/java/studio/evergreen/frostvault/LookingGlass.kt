package studio.evergreen.frostvault

import android.util.Log
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import kotlin.math.*

// The mouth of the volume follows the ice ribs. Its far end is closed, but the
// opening nearest the room is deliberately left empty. From inside, the same
// opening reveals the mixed Stage behind the user, with correct stereo parallax.
private fun lancetVolume():MeshResource{
    val rim=ArrayList<P>()
    for(i in 0..44){
        val t=i/44f
        val x=apertureRadius(t)
        rim.add(P(x,.015f+t*2.695f,0f))
    }
    for(i in 43 downTo 0)rim.add(rim[i].copy(x=-rim[i].x))
    val n=rim.size
    val v=rim+rim.map{it+F}+P(0f,1.14f,-1f)
    val indices=ShortArray(9*n)
    var at=0
    for(i in 0 until n){
        val j=(i+1)%n
        for(k in intArrayOf(n+i,n+j,2*n, i,j,n+i, n+i,j,n+j))indices[at++]=k.toShort()
    }
    return RawMeshDescriptorBuilder().use { b->
        b.streamLayout(RawMeshStreamLayout(bufferSlot=0,stride=36))
            .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION,MeshVertexAttributeType.FLOAT3))
            .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR,MeshVertexAttributeType.UBYTE4,
                isNormalized=true,recordByteOffset=12))
            .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0,MeshVertexAttributeType.FLOAT2,recordByteOffset=16))
            .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.NORMAL,MeshVertexAttributeType.FLOAT3,recordByteOffset=24))
            .vertexCount(v.size).indexCount(indices.size)
            .boundingBox(BoundingBox(Vector3(0f,1.4f,-.5f),Vector3(1.1f,1.5f,.6f)))
        b.addSubMesh(0,indices.size,0,"doorway")
        b.build().use{desc-> RawMesh.create(desc).use{mesh->
            check(mesh.populateVertexBuffer(0){buf->
                for(p in v){
                    buf.putFloat(p.x);buf.putFloat(p.y);buf.putFloat(p.z);buf.putInt(-1)
                    buf.putFloat(p.x*.5f+.5f);buf.putFloat(p.y/2.7f)
                    buf.putFloat(0f);buf.putFloat(0f);buf.putFloat(1f)
                }
                true
            })
            check(mesh.populateIndicesBuffer{it.asShortBuffer().put(indices);true})
            MeshResource.createWithRawMesh(mesh,"pointedPortal")
        }}
    }
}

class LookingGlass(parent:Entity,val winter:Entity,val stronghold:Entity,map:RimeTextures){
    private val realm=Entity()
    private val lens=Entity()
    private val frost=WindowRime(parent,map)
    private val mask=PortalComponent(targetEntity=realm,doubleSide=true,allowClipping=false,allowEntityCrossing=false)
    private val lights=stronghold.part("Lights")
    private val aurora by lazy{List(3){Aurora(winter,winter.part("Ribbon"+it),it)}}
    private val snow=List(3){winter.part("Flurry"+it)}
    private val cover=PowderBed(winter)
    private var on=false
    private var lastTime=-10f
    private val sky=winter.part("Twilight")
    private val distant=stronghold.part("Bastion")
    private val snowheart=stronghold.part("Snowheart")
    // Distant light scattered in the fog, behind the tallest spire. The actual
    // geometry occludes the light so the silhouette follows the viewer's head.
    private val skyGlow=UnlitMaterial.create(BlendingMode.TRANSPARENT).apply{
        setBaseColor(Color4(.35f,.58f,.88f,1f))
        setDepthWrite(false)
    }
    private val skyBehindKeep=ModelEntity(MeshResource.createBox(Vector3(76f,66f,.018f)),skyGlow).also{
        winter.addChild(it)
        it.tf.setPosition(Vector3(0f,1f,-45f))
        it.enabled=false
    }
    private val facets=ArrayList<Pair<PhysicallyBasedMaterial,Color4>>()
    private val trim=ArrayList<Pair<UnlitMaterial,Color4>>()
    private val masonry=ArrayList<Pair<PhysicallyBasedMaterial,Color4>>()
    private var relief=-1f
    private var fade=-1f
    private var fixed=false
    private var oldShift=O
    private var last:Passage?=null
    init{
        realm.components.set(PortalWorldComponent())
        parent.addChild(realm)
        realm.addChild(winter);realm.addChild(stronghold)
        lens.components.set(ModelComponent(lancetVolume(),PortalMaterial()))
        parent.addChild(lens)
        snow.forEach{e->(e.components[ModelComponent::class.java]?.materials?.firstOrNull() as? UnlitMaterial)?.setDepthWrite(false)}
        lens.components.set(mask)
        lens.visible(false)
        val surfaces=distant.components[ModelComponent::class.java]?.materials
        if(surfaces!=null)for(m in surfaces)if(m is PhysicallyBasedMaterial){
            runCatching{facets.add(m to m.getEmissiveColor());masonry.add(m to m.getBaseColor())}
        }else if(m is UnlitMaterial)runCatching{trim.add(m to m.getBaseColor())}
        Log.i(TAG,"Portal ready, ice materials="+facets.size+" sky="+sky.components[ModelComponent::class.java]?.materials?.firstOrNull()?.javaClass?.simpleName)
    }
    fun render(c:Frost,gate:P,normal:P,width:Float,height:Float,low:Boolean){
        val a=c.door
        val open=if(c.anchored)curve(min(c.left,c.rightLift),.878f,.999f) else 0f
        if(last!=a.place){
            Log.i(TAG,"Door "+a.place+" progress="+a.progress)
            last=a.place
        }
        if(on!=(open>.003f)){on=open>.003f;lens.visible(on);fixed=false}
        frost.draw(c,gate,normal,width,height,open,low)
        if(!on)return
        val u=a.progress
        val t=c.clock
        val f=curve(u,.025f,.99f)
        // Suppress fine cornices and luminous window frames behind the closed
        // glass. The 3-D castle itself supplies the skyline and stereo parallax.
        val reveal=curve(RimeTiming.clearing(a.veilSpread,u),.025f,.49f)
        if(abs(reveal-relief)>.016f||reveal!=relief&&(reveal==0f||reveal==1f)){
            relief=reveal
            skyBehindKeep.visible(reveal<.999f)
            skyGlow.setOpacity(.78f*(1f-reveal))
            fun tone(col:Color4,dim:Float):Color4{
                val k=mix(dim,1f,reveal)
                return Color4(col.red*k,col.green*k,col.blue*k,col.alpha)
            }
            for((mat,col) in trim)mat.setBaseColor(tone(col,.216f))
            for((mat,col) in masonry)mat.setBaseColor(tone(col,.16f))
            fade=-1f
        }
        val static=a.inSnow
        val trip=a.trip
        cover.flush(trip.snow,t)
        if(!static||!fixed||trip.shift!=oldShift){
            oldShift=trip.shift
            val q=heading(normal)
            val origin=if(a.travel)a.centre else c.anchor-normal*c.range
            val s=if(a.travel)a.axis else c.facing
            val apertureX=width*(.04f+.96f*open)
            val apertureY=height*(.16f+.84f*open)
            val offset=Y*(1.27f*(height-apertureY))
            lens.tf.setQuaternion(q).setPosition((gate+normal*.036f+offset).v)
                .setScaleVector(Vector3(apertureX,apertureY,.015f+u*12.5f))
            // The headset pose remains under system control. The near and far scenery
            // slide by different amounts, preserving depth as the arch passes the viewer.
            val shift=if(a.travel)trip.shift else O
            val approaching=if(a.reverse)1f else f
            realm.tf.setPosition((origin+s*(1.74f*(1f-approaching))+q.rotateVector(shift.v).p).v).setQuaternion(heading(s))
            stronghold.tf.setPosition(Vector3(0f,-Piste.DROP,-27.6f))
            stronghold.scale(1f)
            if(abs(f-fade)>.018f||fade!=f&&(f==1f||f==0f)){
                fade=f
                for((mat,col) in facets){
                    val k=.107f+.893f*reveal
                    mat.setEmissiveColor(Color4(col.red*(.11f+.89f*f)*k,col.green*(.2f+.8f*f)*k,col.blue*(.43f+.57f*f)*k,col.alpha))
                }
                snowheart.visible(f>.12f)
            }
            fixed=static
        }
        if(t-lastTime in 0f.. .025f)return
        lastTime=t
        sky.tf.setQuaternion(axis(Y,.066f*sin(t*.193f)))
        lights.visible(f>.25f&&!low)
        lights.tf.setPosition(Vector3(0f,.017f*sin(t*2.4f),.009f))
        for(j in 0..2){
            val amp=sin(t*.29f+j*1.42f)
            aurora[j].render(t,!low||j==0)
            val h=(t*(.54f+.11f*j)+j*4f)%12f
            snow[j].tf.setPosition(Vector3(.42f*sin(t*.52f+j)-trip.shift.x,6f-h-trip.shift.y,.18f*amp-trip.shift.z))
            snow[j].visible(!low||j<2)
        }

    }
}
