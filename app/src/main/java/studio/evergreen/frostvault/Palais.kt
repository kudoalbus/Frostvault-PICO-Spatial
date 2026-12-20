package studio.evergreen.frostvault

import android.graphics.Bitmap
import android.util.Log
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.particle.*
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.math.*
import kotlin.math.*

fun heading(dir:P)=axis(Y,atan2(-dir.x,-dir.z))

private class Flakes(parent:Entity,texture:TextureResource,rate:Float){
    private val source=Entity()
    private val jet=ParticleComponent().apply{
        isLoop=true;isEmitting=false;mainSimulation.maxParticleCount=310
        emitterShape=ParticleEmitterShape(type=ParticleEmitterShapeType.POINT)
        birthRateFull=ParticleFloatVaryingProperty(value=rate,range=rate)
        mainSimulation.apply{
            startColor=ParticleColorVaryingProperty(value=Color4(.60f,.93f,1f,1f))
            startSize=ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM,.0015f,.009f)
            startSpeed=ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM,.033f,.33f)
            lifetime=ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM,.125f,.41f)
            simulationSpace=ParticleSpace.WORLD
            isMotionEnabled=true;acceleration=Vector3(0f,-.22f,0f)
            emitSpreadingAngle=155f
            isColorGradientEnabled=true
            colorGradient=ParticleColorGradient(startColor=Color4(.89f,1f,1f,1f),
                endColor=Color4(.35f,.54f,1f,0f),colorType=ParticleColorType.LINEAR)
            material.apply{
                materialType=ParticleMaterialType.DEFAULT_UNLIT
                blendingMode=ParticleBlendingMode.ADDITIVE
                colorMode=ParticleColorMode.MULTIPLY
                baseColorMap=texture
            }
        }
    }
    private var on=false
    init{source.components.set(jet);parent.addChild(source)}
    fun drive(pos:P,now:Boolean){
        if(now)source.tf.setPosition(pos.v)
        if(on!=now){on=now;jet.isEmitting=now}
    }
}
private fun sparkleTexture():TextureResource{
    val b=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888)
    for(i in 0..31)for(j in 0..31){
        val x=(i-15.5f)/16;val y=(j-15.5f)/16
        val r=hypot(x,y)
        val a=(255f*((1-r).sat().pow(3)+.66f*(1f-min(abs(x),abs(y))*12f).sat()*(1-r).sat())).coerceIn(0f,255f)
        b.setPixel(i,j,(a.toInt() shl 24) or 0xFFFFFF)
    }
    return TextureResource.create(b)
}

class Palais(val palace:Entity,val air:Entity,val room:Boolean,private val view:LookingGlass?,plume:RimeTextures?){
    private fun locator(c:Color4)=material(c).apply{setDepthTest(false);setDepthWrite(false)}
    private val pins=if(!room)emptyList() else List(2){id->
        val mat=locator(if(id==0)Color4(.15f,1f,.82f,1f) else Color4(.23f,.8f,1f,1f))
        val e=Entity()
        e.addChild(ModelEntity(com.pico.spatial.core.ecs.resource.MeshResource.createSphere(.0049f),mat))
        val radius=.014f
        val glyph=com.pico.spatial.core.ecs.resource.MeshResource.createSphere(.0015f)
        for(i in 0 until 8){
            val a=i*.78539816f
            e.addChild(ModelEntity(glyph,mat).also{it.tf.setPosition(Vector3(cos(a)*radius,sin(a)*radius,0f))})
        }
        e.visible(false);air.addChild(e);e
    }
    fun indicate(l:Palm?,r:Palm?,show:Boolean,forward:P){
        for(i in pins.indices){
            val pose=if(i==0)l else r
            pins[i].visible(show&&pose!=null)
            if(show&&pose!=null){
                pins[i].tf.setPosition(pose.tip.v).setQuaternion(heading(forward))
                pins[i].scale(if(pose.extended&&pose.aperture>.035f)1.54f else .78f)
            }
        }
    }
    private val marker=ModelEntity(com.pico.spatial.core.ecs.resource.MeshResource.createSphere(.006f),locator(Color4(.44f,1f,.85f,1f))).also{air.addChild(it);it.visible(false)}
    fun mark(p:P?){marker.visible(p!=null);if(p!=null)marker.tf.setPosition(p.v)}
    private val wings=List(2){j->List(22){palace.part((if(j==0)"West" else "East")+it)}}
    private val floor=List(9){palace.part("Lake"+it)}
    private val breaker=palace.part("Breaker")
    private val mist=palace.part("Mist")
    private val seal=air.part("Seal")
    private val rose=palace.part("Rose")
    private val dial=palace.part("Diadem")
    private val nimbus=palace.part("CrownHaze")
    private val glints=List(2){palace.part("Chimes"+it)}
    private val bloom=List(2){palace.part("Bloom"+it)}
    private val jewel=air.part("Jewel")
    private val pole=List(2){air.part("Beacon"+it)}
    private val wake=List(2){air.part("Wake"+it)}
    private val drift=List(2){air.part("Drift"+it)}
    private val tips=List(2){palace.part("Tips"+it)}
    private val tipsMist=List(2){palace.part("TipsMist"+it)}
    private val veil=List(2){palace.part("Veil"+it)}
    private val lights=List(2){palace.part("Spindrift"+it)}
    private val tide=List(3){palace.part("Tide"+it)}
    private val powderWave=if(room)Drift(palace) else null
    private val dust=if(room)Powder(air,requireNotNull(plume)) else null
    private val weather=if(room)Snowfall(air,requireNotNull(plume)) else null
    var eye=O
    var gaze=Quat()
    private val jets=if(!room)emptyList() else try{
        val map=sparkleTexture()
        List(3){Flakes(air,map,if(it==0)370f else 96f)}.also{Log.i(TAG,"3 native emitters ready")}
    }catch(e:Exception){Log.w(TAG,"Geometry motes only",e);emptyList()}
    private val lastLayers=Array(2){FloatArray(22){-1f}}
    private val lastFloors=FloatArray(9){-1f}
    private var previousPhase:Phase?=null
    private var pulseGroup=false
    private var oldCrown=false
    private var oldPen=false
    private var oldSky=false
    private var oldTarget: P?=null
    private var oldOrientation:P?=null
    private var oldScale=P(-1f,-1f,-1f)
    private var previousTime=-1f
    var miniX=0f
    var miniY=0f
    var zoom=.16f
    var turn=0f
    var modelScale=.88f
    var lightMode=false
    private var showSky=true
    private val hit=if(room)null else Entity()
    init{
        // The transparent corners of a drifting sprite must not stencil the mist.
        for(e in drift+wake+tipsMist+bloom){
            e.components[ModelComponent::class.java]?.materials?.forEach{
                when(it){
                    is com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial->it.setDepthWrite(false)
                    is com.pico.spatial.core.ecs.resource.UnlitMaterial->it.setDepthWrite(false)
                }
            }
        }
        air.tf.setPosition(O.v).setQuaternion(Quat()).setScaleVector(Vector3(1f,1f,1f))
        hit?.let{
            it.tf.setPosition(Vector3(0f,1.55f,0f))
            it.components.set(CollisionComponent(listOf(com.pico.spatial.core.ecs.resource.ShapeResource.createBox(Vector3(3.5f,3.48f,2.4f))), com.pico.spatial.core.ecs.resource.PhysicsMaterialResource()))
            it.components.set(InteractableComponent());palace.addChild(it)
        }
        (listOf(rose,dial,nimbus,seal,mist,breaker,jewel)+glints+bloom+pole+wake+tips+tipsMist+veil+lights+tide).forEach{it.visible(false)}
    }

    private fun wing(i:Int,t:Float){
        // At most one new course per side needs a local vertical reveal; finished courses stay fixed.
        for(j in wings[i].indices){
            val k=(t*22.0f-j).sat()
            if(abs(lastLayers[i][j]-k)<.0002f)continue
            val node=wings[i][j]
            node.visible(k>.0001f)
            if(k>.0001f){
                node.tf.setPosition(Vector3(0f,.16f*j,0f)).setScaleVector(Vector3(1f,max(k,.001f),1f))
            }
            lastLayers[i][j]=k
        }
    }
    private fun ice(t:Float,s:Float){
        val progress=if(t<0f)0f else curve(t,.0f,1.26f)
        for(j in floor.indices){
            val q=(9f*progress-j).sat()
            if(abs(lastFloors[j]-q)<.0002f)continue
            val node=floor[j];node.visible(q>.005f)
            if(q>.005f){
                val r=(j+q)/(j+1)
                node.tf.setScaleVector(Vector3(r,.2f+.8f*q,r)).setPosition(Vector3(0f,.002f*(1f-q),0f))
            }
            lastFloors[j]=q
        }
        val front=t in .01f..1.31f
        if(pulseGroup!=front){breaker.visible(front);pulseGroup=front}
        if(front)breaker.scale(max(.01f,progress)*1.62f)
        for(i in 0..2){
            val k=curve(t,.01f+i*.044f,.96f+i*.18f)
            tide[i].visible(k>.018f)
            if(k>.018f){
                val q=k*(1.39f+.035f*sin(i*13f))
                tide[i].tf.setScaleVector(Vector3(q,k,q))
            }
        }
        // The tabletop has no live Powder field. In the room the same haze is
        // drawn by the moving particle front, without stacking 48 transparent slabs.
        val fog=!room&&t>.07f&&!lightMode
        mist.visible(fog)
        if(fog){
            val v=.52f+.45f*sin(s*1.57f)
            val r=max(.08f,progress)*(1.44f+.14f*v)
            mist.tf.setScaleVector(Vector3(r,min(r,.34f*(1f+v)),r))
                .setQuaternion(axis(Y,.17f*s))
        }
    }

    private fun drawing(c:Frost){
        val draw=c.phase==Phase.AIM||c.phase==Phase.FLIGHT
        val flight=c.phase==Phase.FLIGHT
        val t=c.elapsed
        val penGlow=draw || c.readyGlow>.012f
        dust?.paint(c,lightMode,penGlow)
        if(oldPen!=penGlow){
            jewel.visible(penGlow)
            oldPen=penGlow
        }
        if(penGlow){
            val motion=.25f
            val sz=when(c.phase){
                Phase.DRAW->.30f+motion*.10f
                Phase.FLIGHT->.78f+.24f*sin(t*3f)
                Phase.AIM->.56f+.06f*sin(c.clock*3f)
                else->c.readyGlow*.92f
            }
            val p=c.crystal
            val q=heading(c.forward)
            jewel.tf.setPosition(p.v).setQuaternion(q*axis(F,c.clock*1.38f)*axis(Y,sin(c.clock*1.3f)*.41f))
            jewel.scale(sz)
        }
        jets.getOrNull(0)?.drive(c.crystal,penGlow&&!lightMode)
    }
    fun render(c:Frost){
        val p=c.phase
        val s=c.clock
        val dt=(s-previousTime).coerceIn(0f,.06f);previousTime=s
        val freezeTime=c.iceTime
        val door=c.door
        val u=door.progress
        val dir=if(door.travel)door.axis else c.facing
        val here=if(door.travel)door.frame(c) else c.anchor
        val pose=if(room)here else P(miniX,-.25f+miniY,-.011f)
        val rotation=if(room)heading(dir) else axis(Y,turn+.19f*sin(.55f*s))
        val rise=curve(u,0f,.43f)*(1f-curve(u,.60f,1f))
        val size=if(room)mix(modelScale,1.09f,u)+.67f*rise+.053f*door.spread else zoom
        val width=size*mix(c.width,1f,u)*(1f+.43f*door.spread+.38f*rise)
        val scale=P(width,size,size)
        view?.render(c,pose,dir,width,size,lightMode)
        if(oldScale!=scale){palace.tf.setScaleVector(scale.v);oldScale=scale}
        if(oldTarget!=pose){palace.tf.setPosition(pose.v);oldTarget=pose}
        if(oldOrientation!=dir || !room){palace.tf.setQuaternion(rotation);oldOrientation=dir}
        if(p!=previousPhase){
            Log.i(TAG,"phase="+p+" room="+room+" n="+c.ink.points.size)

            previousPhase=p
        }
        val showSeal=room&&(p==Phase.AIM||c.seedReady)
        seal.visible(showSeal)
        if(showSeal){seal.tf.setPosition(c.target.v);seal.scale((.99f+.14f*sin(6.6f*s))*size)}
        wing(0,c.left);wing(1,c.rightLift)
        ice(if(u>.37f)-1f else if(u>.055f)(1.26f*(1f-curve(u,.055f,.37f))) else freezeTime,s)
        weather?.render(c,eye,gaze,lightMode,showSky)
        powderWave?.draw(c,lightMode)
        drawing(c)
        val crown=curve(min(c.left,c.rightLift),.71f,.985f)
        if((crown>0f)!=oldCrown){
            oldCrown=crown>0f
            (listOf(rose,dial,nimbus)+glints+bloom).forEach{it.visible(oldCrown)}
        }
        if(oldCrown){
            val z=Vector3(0f,2.70f,.10f)
            val pulse=if(p==Phase.SEAL)sin(c.elapsed*3f)*.22f else 0f
            rose.tf.setPosition(z).setQuaternion(axis(F,c.roseAngle+s*.13f));rose.scale(crown*(1f+pulse))
            dial.tf.setPosition(z).setQuaternion(axis(F,-s*.22f));dial.scale(crown)
            nimbus.tf.setPosition(z);nimbus.scale(crown*(1f+pulse+.07f*sin(s*3.2f)))
            for(i in 0..1){
                val f=.5f+.5f*sin(s*2.4f+i*3.14159f)
                glints[i].visible(f>.2f&&min(c.left,c.rightLift)>.993f)
                bloom[i].visible(!lightMode&&f>.15f&&min(c.left,c.rightLift)>.993f)
                bloom[i].tf.setPosition(Vector3(0f,(f-.5f)*.072f,0f))
            }
        }
        for(j in 0..1){
            val h=if(j==0)c.left else c.rightLift
            val aurora=curve(min(c.left,c.rightLift),.63f,.98f)
            val curtain=!room&&aurora>.006f&&(!lightMode||j==0)
            veil[j].visible(curtain);lights[j].visible(curtain)
            if(curtain){
                val angle=.17f*sin(.45f*s+j*1.67f)
                val cushion=.126f*sin(.83f*s+1.38f*j)
                val base=Vector3(0f,cushion,0f)
                val q=axis(Y,angle)
                val stretch=Vector3(1f,aurora*(.98f+.10f*sin(.57f*s+j)),1f)
                veil[j].tf.setPosition(base).setQuaternion(q).setScaleVector(stretch)
                lights[j].tf.setPosition(Vector3(0f,cushion+.067f*sin(s),.069f)).setQuaternion(q).setScaleVector(stretch)
            }
            val tipsUp=curve(h,.001f,.06f)*(1f-curve(h,.54f,.71f))
            val showTips=tipsUp>.012f
            tips[j].visible(showTips);tipsMist[j].visible(showTips&&!lightMode)
            if(showTips){
                val y=h*3.52f
                tips[j].tf.setPosition(Vector3(0f,y-.006f,0f)).setScaleVector(Vector3(1f,tipsUp,1f))
                tipsMist[j].tf.setPosition(Vector3(0f,y,0f)).setScaleVector(Vector3(1f,tipsUp,1f))
            }
            val opening=door.spread>.04f||u in .02f.. .47f
            val active=h>.004f&&h<.999f||opening
            pole[j].visible(active);wake[j].visible(active)
            val tip=if(active){
                val y=if(opening).73f+door.spread*.92f+u*1.95f else h*3.52f
                val k=(y/2.77f).sat()
                val x=.94f+.055f*cos(k*9.42478f)-.885f*((k-.39f)/.61f).sat().pow(2.12f)
                val a=P(if(j==0)-x else x,0f,-.18f+.18f*sin(k*3.14159f))
                val v=P(a.x*width,y*size,a.z*size)
                pose+rotation.rotateVector(v.v).p
            }else O
            if(active){
                pole[j].tf.setPosition(tip.v);pole[j].scale(size*(1.12f+.15f*sin(11f*s)))
                wake[j].tf.setPosition(tip.v).setQuaternion(axis(Y,s*1.27f))
                wake[j].scale(size)
            }
            jets.getOrNull(j+1)?.drive(tip,active&&!lightMode&&dt>0)
            val sky=u<.52f&&showSky&&(!lightMode||j==0)
            drift[j].visible(sky)
            if(sky){
                val h1=3.8f-((s*.148f+3.8f*j+1.4f)%7.6f)
                val base=if(room)O else P(0f,-.175f,.293f)
                drift[j].tf.setPosition((base+P(.10f*sin(.5f*s),h1,0f)*(if(room)1f else .121f)).v)
                    .setQuaternion(axis(Y,sin(s*.146f)*.109f))
                if(!room)drift[j].scale(.121f)
            }
        }
    }
}
