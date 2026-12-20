package studio.evergreen.frostvault

import android.util.Log
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import kotlin.math.*

// A low-frequency bend displaces the curtain in depth. Its UV motion carries
// narrow vertical rays independently. The alpha envelope is baked in valley.glb.
class Aurora(private val root:Entity,private val fallback:Entity,private val layer:Int) {
    private val segments=156
    private val count=(segments+1)*3
    private val stream=FloatArray(count*5)
    private var fabric:ModelEntity?=null
    private var mesh:MeshResource?=null
    private var failed=false
    private val arc=floatArrayOf(4.4f,4.9f,6.27f)[layer]
    private val start=floatArrayOf(-.10f,.32f,3.03f)[layer]
    init{
        try{
            val mat=fallback.components[ModelComponent::class.java]?.materials?.firstOrNull() as? UnlitMaterial
                ?:error("Veil material unavailable")
            mat.setDepthWrite(false)
            mat.setCullingMode(MaterialCullingMode.NONE)
            val indices=ShortArray(segments*12)
            var p=0
            for(i in 0 until segments)for(j in 0..1){
                val k=i*3+j
                for(o in intArrayOf(0,3,4,0,4,1))indices[p++]=(k+o).toShort()
            }
            position(0f)
            val geo=RawMeshDescriptorBuilder().use{b->
                b.streamLayout(RawMeshStreamLayout(bufferSlot=0,stride=20))
                    .streamLayout(RawMeshStreamLayout(bufferSlot=1,stride=16))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION,MeshVertexAttributeType.FLOAT3))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0,MeshVertexAttributeType.FLOAT2,recordByteOffset=12))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR,MeshVertexAttributeType.UBYTE4,isNormalized=true,streamLayoutIndex=1))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.NORMAL,MeshVertexAttributeType.FLOAT3,recordByteOffset=4,streamLayoutIndex=1))
                    .vertexCount(count).indexCount(indices.size).isDynamic(true)
                    .boundingBox(BoundingBox(Vector3(0f,17f,0f),Vector3(57f,55f,57f)))
                b.addSubMesh(0,indices.size,0,"polarCurtain")
                b.build().use{d->RawMesh.create(d).use{raw->
                    check(raw.populateVertexBuffer(0){it.asFloatBuffer().put(stream);true})
                    check(raw.populateVertexBuffer(1){buf->
                        repeat(count){buf.putInt(-1);buf.putFloat(0f);buf.putFloat(0f);buf.putFloat(1f)}
                        true
                    })
                    check(raw.populateIndicesBuffer{it.asShortBuffer().put(indices);true})
                    MeshResource.createWithRawMesh(raw,"aurora"+layer)
                }}
            }
            mesh=geo
            fabric=ModelEntity(geo,mat).also{root.addChild(it)}
            fallback.visible(false)
        }catch(e:Exception){failed=true;Log.w(TAG,"Using authored curtain",e)}
    }
    private fun position(t:Float){
        var at=0
        val time=t*.29f+layer*1.72f
        for(i in 0..segments){
            val u=i.toFloat()/segments
            val k=sin(u*20.2f+time*.61f)+.46f*cos(u*42.3f-time*.72f)+.19f*sin(u*84.3f+time)
            val fold=.54f*sin(13.3f*u+time)+.46f*sin(25f*u-.7f*time)
            val yaw=start+(u-.5f)*arc+.041f*k+.051f*sin(time*.59f)
            val y=7.5f+layer*5.1f+sin(11f*u+layer*2.11f+.39f*sin(time))*5.2f+k*1.43f
            val rayShift=.016f*sin(.63f*time+7.8f*u)+.006f*fold
            for(j in 0..2){
                val v=j*.5f
                val angle=yaw+.07f*v+v*.015f*k
                val radius=45-layer*7+fold*4.7f+k*1.36f+v*1.7f
                stream[at++]=sin(angle)*radius
                stream[at++]=y+v*(29+7*cos(9*u))+.75f*sin(time*.25f)
                stream[at++]=-cos(angle)*radius
                stream[at++]=(u+rayShift).sat()
                stream[at++]=1-v
            }
        }
    }
    fun render(t:Float,enabled:Boolean){
        if(!failed){
            fabric?.visible(enabled)
            if(!enabled)return
            position(t)
            if(mesh?.updateRawMeshVertexBuffer(0){it.asFloatBuffer().put(stream);true}==true)return
            failed=true;fabric?.visible(false)
        }
        fallback.visible(enabled)
        if(enabled)fallback.tf.setQuaternion(axis(Y,.094f*sin(t*.21f+layer)))
    }
}
