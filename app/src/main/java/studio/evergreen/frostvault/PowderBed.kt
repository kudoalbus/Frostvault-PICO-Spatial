package studio.evergreen.frostvault

import android.util.Log
import android.graphics.Bitmap
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import kotlin.math.*

// Static tiles are in valley.glb. A compressed tile alone switches to a dynamic height field.
// Each edited tile has one position + luminance stream and one immutable normal/color stream.
class PowderBed(private val terrain:Entity) {
    private val shade=UnlitMaterial.create().apply{
        val map=Bitmap.createBitmap(256,8,Bitmap.Config.ARGB_8888)
        for(x in 0..255){
            val t=x/255f
            val a=(28+202*t).toInt();val b=(48+195*t).toInt();val c=(85+170*t).toInt()
            for(y in 0..7)map.setPixel(x,y,(255 shl 24) or (a shl 16) or (b shl 8) or c)
        }
        setBaseColorTexture(TextureResource.create(map))
        setBaseColor(Color4(1f,1f,1f,1f));setCullingMode(MaterialCullingMode.NONE)
    }
    private inner class Section(val key:PatchKey,val step:Int){
        val vertices=FloatArray(97*(96/step+1)*5)
        val geom:MeshResource
        val node:ModelEntity
        val base=terrain.part(key.label)
        var initialized=false
        init{
            val num=vertices.size/5
            val indices=ShortArray(96*(96/step)*6)
            var at=0
            for(j in 0 until (96/step))for(i in 0 until 96){
                val k=j*97+i
                indices[at++]=k.toShort();indices[at++]=(k+1).toShort();indices[at++]=(k+97).toShort()
                indices[at++]=(k+1).toShort();indices[at++]=(k+98).toShort();indices[at++]=(k+97).toShort()
            }
            geom=RawMeshDescriptorBuilder().use{b->
                b.streamLayout(RawMeshStreamLayout(bufferSlot=0,stride=20))
                    .streamLayout(RawMeshStreamLayout(bufferSlot=1,stride=16))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION,MeshVertexAttributeType.FLOAT3))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0,MeshVertexAttributeType.FLOAT2,recordByteOffset=12))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR,MeshVertexAttributeType.UBYTE4,
                        isNormalized=true,recordByteOffset=0,streamLayoutIndex=1))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.NORMAL,MeshVertexAttributeType.FLOAT3,
                        recordByteOffset=4,streamLayoutIndex=1))
                    .vertexCount(num).indexCount(indices.size).isDynamic(true)
                    .boundingBox(BoundingBox(Vector3(key.x+1f,Piste.level(key.d+1f),-key.d-1f),Vector3(1.06f,1.4f,1.06f)))
                b.addSubMesh(0,indices.size,0,"surface")
                b.build().use{desc-> RawMesh.create(desc).use{mesh->
                    check(mesh.populateVertexBuffer(0){it.asFloatBuffer().put(vertices);true})
                    check(mesh.populateVertexBuffer(1){buf->
                        repeat(num){buf.putInt(-1);buf.putFloat(0f);buf.putFloat(1f);buf.putFloat(0f)}
                        true
                    })
                    check(mesh.populateIndicesBuffer{it.asShortBuffer().put(indices);true})
                    MeshResource.createWithRawMesh(mesh,key.label+"_snow"+step)
                }}
            }
            node=ModelEntity(geom,shade).also{terrain.addChild(it);it.visible(false)}
        }
        fun park(){base.visible(true);node.visible(false);initialized=false}
        fun update(p:SnowPatch){
            val y0=if(initialized)p.top/step*step else 0
            val y1=if(initialized)min(96,p.bottom+step) else 96
            val x0=if(initialized)p.left else 0
            val x1=if(initialized)p.right else 96
            for(j in y0..y1 step step){
                val d=key.d+j/48f
                val y=Piste.level(d)
                var k=(j/step*97+x0)*5
                for(i in x0..x1){
                    vertices[k++]=key.x+i/48f
                    vertices[k++]=y+p.height(i,j)
                    vertices[k++]=-d
                    vertices[k++]=p.shade(i,j,step)
                    vertices[k++]=.5f
                }
            }
            check(geom.updateRawMeshVertexBuffer(0){it.asFloatBuffer().put(vertices);true})
            if(!initialized){base.visible(false);node.visible(true);initialized=true}
            p.clean()
        }
    }
    private val sections=mutableMapOf<Pair<PatchKey,Int>,Section>()
    private var epoch=-1
    private var last=-1f
    private val failed=hashSetOf<PatchKey>()
    fun flush(s:SnowMemory,t:Float){
        if(epoch!=s.epoch){
            sections.values.forEach{it.park()};epoch=s.epoch;last=-1f
        }
        if(s.dirty.isEmpty() || t>last&&t-last<.031f)return
        last=t
        val pending=s.dirty.iterator()
        while(pending.hasNext()){
            val key=pending.next();pending.remove()
            val p=s.patches[key]?:continue
            if(key in failed)continue
            val resolution=if(p.detailed)1 else 4
            try{
                val chunk=sections.getOrPut(key to resolution){Section(key,resolution)}
                if(!chunk.initialized)sections[key to (if(p.detailed)4 else 1)]?.park()
                chunk.update(p)
            }catch(e:Exception){
                failed.add(key)
                Log.w(TAG,"Snow tile unavailable "+key.label,e)
            }
        }
    }
}
