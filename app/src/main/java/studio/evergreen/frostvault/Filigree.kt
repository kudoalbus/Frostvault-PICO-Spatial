package studio.evergreen.frostvault

import android.util.Log
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import java.nio.ByteBuffer
import kotlin.math.*

const val TAG="Frostvault"
val P.v get()=Vector3(x,y,z)
val Vector3.p get()=P(x,y,z)
val Entity.tf get()=components[TransformComponent::class.java]!!
fun Entity.visible(b:Boolean){if(selfEnabled!=b)enabled=b}
fun Entity.scale(n:Float){tf.setScaleVector(Vector3(n,n,n))}
fun Entity.part(name:String)=checkNotNull(findEntity(name)){"Missing "+name}
fun axis(p:P,a:Float)=Quat(p.v,a)
fun orient(from:P,to:P):Quat{
    val d=from.dot(to).coerceIn(-1f,1f)
    return when{
        d>.999995f->Quat()
        d<-.999995f->axis(if(abs(from.y)>.8f)X else Y,PI.toFloat())
        else->axis(from.cross(to).unit(),acos(d))
    }
}
fun material(c:Color4):UnlitMaterial=UnlitMaterial.create().apply{
    setBaseColor(c);setCullingMode(MaterialCullingMode.NONE)
}

// Fixed index topology. Every tiny prism has a white glint, a deep face and a turquoise facet.
// The API writes the active vertices at most once per rendered update.
class Filigree(val root:Entity,private val limit:Int,private val label:String){
    private val vertices=FloatArray(limit*24)
    private val faces=arrayOf(
        intArrayOf(0,1,4,4,1,5, 0,4,3,4,7,3),
        intArrayOf(1,2,5,2,6,5),
        intArrayOf(2,3,6,3,7,6))
    private val indices=ShortArray(24*limit)
    private var mesh:MeshResource?=null
    private var model:ModelEntity?=null
    private val fallback=ArrayList<Entity>()
    private var fallbackShape:MeshResource?=null
    private val colors=arrayOf<Material>(
        material(Color4(.57f,1f,1f,1f)),material(Color4(.06f,.52f,1f,1f)),
        material(Color4(.46f,.32f,1f,1f)))
    private var used=0
    private var prev=0
    var enabled=false
        private set
    private var fallbackCount=0
    init{
        try{
            val geometry=RawMeshDescriptorBuilder().use { b->
                b.streamLayout(RawMeshStreamLayout(bufferSlot=0,stride=12))
                    .streamLayout(RawMeshStreamLayout(bufferSlot=1,stride=24))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION,MeshVertexAttributeType.FLOAT3))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR,MeshVertexAttributeType.UBYTE4,
                        isNormalized=true,recordByteOffset=0,streamLayoutIndex=1))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0,MeshVertexAttributeType.FLOAT2,
                        recordByteOffset=4,streamLayoutIndex=1))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.NORMAL,MeshVertexAttributeType.FLOAT3,
                        recordByteOffset=12,streamLayoutIndex=1))
                    .vertexCount(limit*8).indexCount(indices.size).isDynamic(true)
                    .boundingBox(BoundingBox(O.v,Vector3(12f,12f,12f)))
                var offset=0
                faces.forEachIndexed{m,face->
                    b.addSubMesh(offset,limit*face.size,m,"facet"+m)
                    for(i in 0 until limit)for(v in face)indices[offset++]=(i*8+v).toShort()
                }
                b.build().use{d->RawMesh.create(d).use{raw->
                    check(raw.populateVertexBuffer(0){fill(it)})
                    check(raw.populateVertexBuffer(1){buf->
                        for(i in 0 until limit*8){
                            val k=i*24
                            buf.putInt(k,-1);buf.putFloat(k+4,.5f);buf.putFloat(k+8,.5f)
                            buf.putFloat(k+12,0f);buf.putFloat(k+16,0f);buf.putFloat(k+20,1f)
                        }
                        true
                    })
                    check(raw.populateIndicesBuffer{it.asShortBuffer().put(indices);true})
                    MeshResource.createWithRawMesh(raw,label)
                }}
            }
            check(geometry.isDynamic())
            check(geometry.updateRawMeshVertexBuffer(0){fill(it)})
            mesh=geometry
            model=ModelEntity(geometry,colors).also{root.addChild(it);it.enabled=false}
            Log.i(TAG,"Dynamic ribbon enabled: "+label)
        }catch(e:Exception){
            mesh=null;Log.w(TAG,"Using segmented fallback for "+label,e)
        }
    }
    private fun fill(b:ByteBuffer):Boolean{
        if(b.capacity()<vertices.size*4)return false
        b.asFloatBuffer().put(vertices)
        return true
    }
    fun start(){used=0;fallbackCount=0}
    fun hide(){if(enabled){model?.visible(false);fallback.forEach{it.visible(false)};enabled=false}}
    fun commit(){
        if(used==0){hide();return}
        if(used<prev)vertices.fill(0f,used*24,prev*24)
        prev=used
        val dynamic=mesh
        if(dynamic!=null){
            val ok=dynamic.updateRawMeshVertexBuffer(0){fill(it)}
            if(!ok){model?.visible(false);mesh=null;Log.w(TAG,"Dynamic stream unavailable "+label)}
            else model?.visible(true)
        }
        for(i in fallbackCount until fallback.size)fallback[i].visible(false)
        enabled=true
    }
    private fun write(offset:Int,p:P){
        vertices[offset]=p.x;vertices[offset+1]=p.y;vertices[offset+2]=p.z
    }
    fun beam(a:P,b:P,ra:Float,rb:Float,side:P?=null,essential:Boolean=true){
        if(used>=limit)return
        val delta=b-a
        val length=delta.len()
        if(length<.00005f)return
        val d=delta*(1f/length)
        if(mesh==null){
            if(!essential||fallbackCount>=110)return
            if(fallbackCount==fallback.size){
                if(fallbackShape==null)fallbackShape=MeshResource.createCylinder(1f,1f)
                fallback.add(ModelEntity(fallbackShape!!,colors[fallbackCount%2]).also{root.addChild(it)})
            }
            val e=fallback[fallbackCount++]
            e.visible(true)
            val r=(ra+rb)*.5f
            e.tf.setScaleVector(Vector3(r,length,r)).setPosition(blend(a,b,.5f).v).setQuaternion(orient(Y,d))
            used++;return
        }
        val u=side?:d.cross(if(abs(d.z)>.93f)Y else F).unit()
        val v=d.cross(u).unit()
        val i=used++*24
        write(i,a+u*ra);write(i+3,a+v*ra);write(i+6,a-u*ra);write(i+9,a-v*ra)
        write(i+12,b+u*rb);write(i+15,b+v*rb);write(i+18,b-u*rb);write(i+21,b-v*rb)
    }
    fun spangle(p:P,r:Float,u:P=X,v:P=Y){
        for(sign in intArrayOf(-1,1)){
            beam(p,p+u*(r*sign),r*.13f,.00012f,null,false)
            beam(p,p+v*(r*1.44f*sign),r*.13f,.0001f,null,false)
        }
    }
    fun feather(pts:List<P>,speeds:List<Float>,normal:P,scale:Float,front:Float=1f,dense:Boolean=true){
        if(pts.size<2)return
        var transport=(pts[1]-pts[0]).cross(normal).unit(Y)
        val n=pts.lastIndex
        val end=min(n,ceil(front*n).toInt())
        for(i in 1..end){
            val a=pts[i-1];val b=blend(a,pts[i],(front*n-i+1).sat())
            val tangent=(b-a).unit()
            val u=(transport-tangent*tangent.dot(transport)).unit(tangent.cross(normal).unit(Y))
            transport=u
            val speed=speeds.getOrElse(i){.48f}
            val turn=if(i>1)(1f-tangent.dot((a-pts[i-2]).unit())).sat() else 0f
            val taper=.59f+.41f*sin(3.14159f*i/n)
            val width=(.0046f+.0021f*speed)*scale*taper
            beam(a-tangent*width*.22f,b+tangent*width*.22f,width,width*.94f,u)
            val v=tangent.cross(u).unit()
            val fil=width*1.56f
            beam(a+u*fil+v*width,b+u*fil+v*width,.0012f*scale,.001f*scale,u,false)
            val fork=(i%2==0 || !dense || turn>.13f)
            if(!fork)continue
            val rise=if(dense)curve(front*n-i,-.5f,1.8f) else 1f
            val r=scale*(.024f+.031f*(1f-speed)+.039f*turn)*(.8f+.2f*sin(i*31f))*rise*
                (if(dense).92f else 1f)
            for(k in intArrayOf(-1,1)){
                val side=u*k.toFloat()
                val tip=a+(side*.75f+tangent*.71f+v*(sin(i*1.77f)*.26f))*r
                beam(a,tip,width*.51f,.00013f,null,false)
                if(dense){
                    val q=blend(a,tip,.51f)
                    for(j in 1..3){
                        val h=j*.187f+.073f
                        val bud=blend(a,tip,h)
                        val size=r*(1f-h)
                        beam(bud,bud+side*(size*.49f),width*.24f,.00011f,null,false)
                        beam(bud,bud+tangent*(size*.48f),width*.24f,.0001f,null,false)
                    }
                    val blade=tip+(tip-q)*.24f
                    beam(tip,blade,width*.51f,.00013f,null,false)
                    if(i%8==0 || turn>.20f)spangle(blade,width*1.62f,u,tangent)
                    if(i%4==0)spangle(q,width*.83f,u,tangent)
                    val wave=sin(i*.37f+1.7f*k)
                    val pearl=a+u*(width*4f*wave)+v*(width*2.5f)
                    beam(pearl,pearl+tangent*.004f,.00134f,.0001f,null,false)
                }
            }
        }
    }
}
