package studio.evergreen.frostvault

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.*
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.*
import com.pico.spatial.sense.base.SemanticLabelType
import com.pico.spatial.sense.plane.PlaneTrackingManager
import com.pico.spatial.tracking.hand.*
import com.pico.spatial.tracking.hand.HandJoint.Index.*
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlinx.coroutines.*
import kotlin.math.*

const val HAND="com.picovr.permission.HAND_TRACKING"
const val SPACE="com.picovr.permission.SPATIAL_DATA"
fun wall()=SystemClock.elapsedRealtimeNanos()/1e9
tailrec fun Context.host(): Activity?=when(this){
    is Activity->this
    is ContextWrapper->baseContext.host()
    else->null
}

private class Foley(ctx:Context){
    private val pool=SoundPool.Builder().setMaxStreams(7).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val fx=listOf(R.raw.rime,R.raw.whoosh,R.raw.glaze,R.raw.column,R.raw.bloom).map{pool.load(ctx,it,1)}
    private var last=Phase.READY
    private var passing=false
    private var prevInk=0f
    private var lastL=0f
    private var lastR=0f
    private var lastEvent=-1f
    private fun play(i:Int,volume:Float,pan:Float=0f){
        val v=volume.coerceIn(0f,1f)
        pool.play(fx[i],v*(1f-max(0f,pan)),v*(1f+min(0f,pan)),1,0,1f)
    }
    fun render(c:Frost){
        val pan=(c.crystal-c.head).unit().dot(c.right).coerceIn(-.86f,.86f)
        if(passing!=c.door.travel){passing=c.door.travel;play(1,.45f)}
        if(last!=c.phase){
            when(c.phase){
                Phase.DRAW,Phase.AIM->play(0,.23f,pan)
                Phase.FLIGHT->play(1,.38f,pan)
                Phase.FREEZE->play(2,.63f,(c.target-c.head).unit().dot(c.right))
                Phase.SEAL->play(4,.54f)
                else->Unit
            }
            prevInk=0f;lastL=0f;lastR=0f;last=c.phase
        }
        if(c.clock-lastEvent<.14f)return
        if(c.phase==Phase.DRAW&&c.ink.length-prevInk>.125f){
            play(0,.14f,pan);prevInk=c.ink.length;lastEvent=c.clock
        }
        if(c.phase==Phase.RAISE){
            if(abs(c.left-lastL)>.12f){
                play(3,.31f,-.65f);lastL=c.left;lastEvent=c.clock
            }else if(abs(c.rightLift-lastR)>.12f){
                play(3,.33f,.65f);lastR=c.rightLift;lastEvent=c.clock
            }
        }
    }
    fun close()=pool.release()
}

class Session(val ctx:Context,val room:Boolean,val scope:CoroutineScope){
    val s=Frost()
    var sculpture:Palais?=null
    var world:Entity?=null
    var dock:Entity?=null
    var ready by mutableStateOf(false)
    var failed by mutableStateOf("")
    var phase by mutableStateOf(Phase.READY)
    var armed by mutableStateOf(false)
    var meter by mutableIntStateOf(0)
    var note by mutableStateOf("")
    var menu by mutableStateOf(false)
    var calibrate by mutableStateOf(false)
    var seed by mutableStateOf(false)
    var circle by mutableStateOf(false)
    var place by mutableStateOf(Passage.OUTSIDE)
    var runState by mutableStateOf(Descent.WALK)
    var stride by mutableIntStateOf(0)
    var prayer by mutableIntStateOf(0)
    fun glide(){if(s.door.inSnow)s.door.trip.beginSlide()}
    var unlocked by mutableStateOf(false)
    var trim by mutableStateOf(O)
    var testHand by mutableIntStateOf(1)
    private var pointerHeld=false
    private fun trimAt(id:Int)=P(prefs.getFloat("tx$id",0f),prefs.getFloat("ty$id",0f),prefs.getFloat("tz$id",0f))
    fun adjust(d:P){
        val p=trim+d*.004f
        trim=if(d==O)O else P(p.x.coerceIn(-.08f,.08f),p.y.coerceIn(-.08f,.08f),p.z.coerceIn(-.08f,.08f))
        prefs.edit().putFloat("tx$testHand",trim.x).putFloat("ty$testHand",trim.y).putFloat("tz$testHand",trim.z).apply()
    }
    fun toggleHand(){testHand=1-testHand;trim=trimAt(testHand)}
    fun press(pressed:Boolean){
        pointerHeld=pressed
        if(!touring)s.suppress(.56f)
    }
    var hasHands by mutableStateOf(granted(HAND))
    var liveCount by mutableIntStateOf(0)
    var tracking by mutableStateOf("等待手部追踪")
    var touring by mutableStateOf(false)
    var single by mutableStateOf(false)
    var small by mutableStateOf(false)
    var low by mutableStateOf(false)
    var near by mutableStateOf(false)
    var muted by mutableStateOf(false)
    var resetProgress by mutableIntStateOf(0)
    var completeReplay by mutableStateOf(false)
    private val prefs=ctx.getSharedPreferences("frostvault",Context.MODE_PRIVATE)
    private var sounds:Foley?=null
    private var provider:HandTrackingProvider?=null
    private var tracker:HMDTrackingProvider?=null
    private var started=false
    private var nextCheck=0f
    private var requested=false
    private var tour:Rehearsal?=null
    private var returning=false
    private var dwell=0f
    private var lastSample=0f
    private var waitingFloor=false
    private var reading=false
    private var calibrating:Job?=null
    private var last=wall()
    private var toastUntil=0f
    private var placed=false
    private var shot=false
    private var firstMini=true
    private val studio get()=LaunchActivity.still!=0
    private fun granted(key:String)=ctx.checkSelfPermission(key)==PackageManager.PERMISSION_GRANTED
    init{
        trim=trimAt(testHand)
        muted=prefs.getBoolean("silent",false)
        low=prefs.getBoolean("low",false)
        small=prefs.getBoolean("small",false)
        if(room&&!studio&&!LaunchActivity.demo)sounds=runCatching{Foley(ctx)}.getOrNull()
    }
    fun init(sc:Palais){
        sculpture=sc;sc.lightMode=low
        if(!room)miniature() else{
            sc.modelScale=if(small).60f else .88f
            if(LaunchActivity.demo)beginTour()
            if(studio){
                sc.modelScale=.86f
                dock?.visible(false)
                Rehearsal(LaunchActivity.still==5).runTo(s,LaunchActivity.still)
                if(LaunchActivity.still in 10..13||LaunchActivity.still in 31..32){
                    val h0=s.head
                    for(i in 1..156){
                        s.head=h0+s.door.axis*(i*.02f)
                        s.tick(1f/60f,null,null)
                    }
                    val n=when(LaunchActivity.still){10->168;31->66;32->354;else->430}
                    repeat(n){s.tick(1f/60f,null,null)}
                    if(LaunchActivity.still==13){
                        val p=s.door.trip
                        repeat(120){ val a=it/120f;p.snow.stamp(-.41f+.82f*a,24.54f+.16f*sin(a*7f),Impression.TOUCH) }
                    }
                }
                Log.i(TAG,"Frozen frame "+LaunchActivity.still+" "+s.phase)
            }
        }
        last=wall()
        ready=true
    }
    fun miniature(){
        val glyph=runCatching{
            val g=prefs.getString("signature",null)?:error("none")
            val list=g.split(',').map{it.toInt()*.01f}
            require(list.size==75)
            list.chunked(3).map{P(it[0],it[1],it[2])}
        }.getOrElse{sampleGlyph()}
        s.display(glyph,false)
        firstMini=false
    }
    private fun saveSignature(){
        val shape=s.glyph.flatMap{listOf(it.x,it.y,it.z)}.joinToString(","){(it*100).roundToInt().toString()}
        prefs.edit().putString("signature",shape).apply()
    }
    fun inform(msg:String){
        note=msg;toastUntil=s.clock+2.55f
    }
    fun grant(key:String){
        val host=ctx.host()?:return inform("请在头显设置中允许权限")
        if(!granted(key))runCatching{host.requestPermissions(arrayOf(key),if(key==HAND)326 else 327)}
            .onFailure{inform("请在系统设置中允许权限")}
    }
    fun align(){
        if(reading)return
        if(!granted(SPACE)){
            waitingFloor=true;grant(SPACE);return
        }
        waitingFloor=false
        calibrating=scope.launch{
            reading=true
            try{
                PlaneTrackingManager.start();delay(550)
                val detected=withTimeoutOrNull(4000){PlaneTrackingManager.loadAllAnchors()}
                val y=detected?.firstOrNull{it.semantics==SemanticLabelType.FLOOR}?.transform?.position?.y
                if(y!=null&&abs(y)<.55f){
                    s.setHeight(y)
                    inform("已对齐地面")
                }else inform("当前使用头显标定地面")
            }catch(e:CancellationException){throw e}
            catch(e:Exception){inform("使用标定地面")}
            finally{runCatching{PlaneTrackingManager.stop()};reading=false}
        }
    }
    fun reacquire(){
        runCatching{provider?.stop()};provider=null
        runCatching{tracker?.stop()};tracker=null
        nextCheck=0f;placed=false;pointerHeld=false;menu=false;calibrate=false
        s.interrupt()
        inform("重新定位中 · 双手指尖都有雪粉")
    }
    private fun check(){
        if(tracker==null){
            runCatching{tracker=HMDTrackingProvider().also{Log.i(TAG,"Head "+it.start())}}
                .onFailure{Log.w(TAG,"Head input",it)}
        }
        if(studio||LaunchActivity.demo)return
        hasHands=granted(HAND)
        if(hasHands && provider==null){
            runCatching{
                val hand=HandTrackingProvider()
                val result=hand.start()
                Log.i(TAG,"Hand "+result+" / "+hand.supportState)
                if(result==com.pico.spatial.tracking.DataProvider.StartResult.SUCCESS)provider=hand
                else {tracking="手部追踪暂不可用，正在重试";runCatching{hand.stop()}}
            }.onFailure{Log.w(TAG,"Hand input",it)}
        }else if(!hasHands && provider!=null){
            runCatching{provider?.stop()};provider=null
        }
        if(!requested&&!hasHands&&s.clock>1.12f&&!touring){
            requested=true;grant(HAND)
        }
        if(waitingFloor&&granted(SPACE))align()
    }
    fun resume(){
        last=wall();started=true
        nextCheck=0f
        if(!room&&!firstMini&&!touring)miniature()
    }
    fun pause(){
        if(!started)return
        started=false
        if(!touring&&!studio)s.interrupt()
        runCatching{provider?.stop()};provider=null
        runCatching{tracker?.stop()};tracker=null
        calibrating?.cancel()
    }
    fun close(){pause();sounds?.close();sounds=null;dock=null;sculpture=null;world=null}
    fun reset(){
        sculpture?.indicate(null,null,false,s.forward);sculpture?.mark(null)
        tour=null;touring=false;menu=false;calibrate=false;note="";s.reset()
        placed=false
    }
    fun beginTour(){
        reset();s.single=false;single=false
        tour=Rehearsal();touring=true;returning=false
    }
    fun assist(){
        when(s.phase){
            Phase.READY,Phase.DRAW->s.example()
            Phase.AIM->s.cast()
            Phase.RAISE->s.auto()
            Phase.COMPLETE->if(s.door.travel)s.door.back() else s.door.enter(s)
            else->Unit
        }
    }
    fun manual(){
        single=!single;s.single=single;s.resetLift();s.suppress(.27f)
        inform(if(single)"一只手向上托起" else "双掌朝上，先稳住双手")
    }
    fun distance(){
        near=!near;s.range=if(near)1.76f else 2.34f
        s.reposition()
        placed=false;s.suppress(.28f)
    }
    fun size(){
        small=!small
        sculpture?.modelScale=if(small).6f else .88f
        prefs.edit().putBoolean("small",small).apply()
    }
    fun density(){
        low=!low;sculpture?.lightMode=low
        prefs.edit().putBoolean("low",low).apply()
    }
    fun sound(){
        muted=!muted;prefs.edit().putBoolean("silent",muted).apply()
    }
    // Trackers both report Stage-space poses. Convert once into the unscaled scene root,
    // never into the arch or into the independently translated valley.
    private var refOrigin=O
    private var refRotation=Quat()
    private fun spacePosition(v:Vector3)=refOrigin+refRotation.rotateVector(v).p
    private fun palm(p:HandPose?,pinch:HandPinch?,aim:HandAim?,left:Boolean):Palm?{
        if(p==null||p.handJoints.size<26)return null
        fun at(i:HandJoint.Index)=spacePosition(p[i].position)
        val wrist=at(WRIST);val index=at(INDEX_TIP);val thumb=at(THUMB_TIP)
        val a=at(INDEX_PROXIMAL);val b=at(LITTLE_PROXIMAL)
        val center=at(PALM)
        if((a-b).len()<.018f || (a-wrist).len()<.02f)return null
        val normal=(a-wrist).cross(b-wrist).unit(Y)*(if(left)-1f else 1f)
        val span=(a-wrist).len()
        val tipDist=(index-wrist).len()
        val bend=(index-at(INDEX_INTERMEDIATE)).unit().dot((at(INDEX_INTERMEDIATE)-a).unit())
        val point=FingerPose.points(span,(index-a).len(),tipDist,bend,
            (at(MIDDLE_TIP)-wrist).len(),(at(RING_TIP)-wrist).len())
        val ray=aim?.takeIf{it.isReady}?.aimPose
        // A system pointer can report a pinch while the actual thumb is well clear.
        val power=if((thumb-index).len()>.042f||point&&(thumb-index).len()>.032f)0f else pinch?.takeIf{it.isReady}?.pinchValue?:0f
        // Use the PICO joint in the Stage frame. The pen stays independent of model scale and aim rays.
        val id=if(left)0 else 1
        val correction=if(testHand==id)trim else trimAt(id)
        val tip=FingerPose.offset(index,correction,s.forward)
        if(!tip.finite()||!center.finite())return null
        return Palm(tip,blend(index,thumb,.5f),center,(thumb-index).len(),power,point,normal.y,
            ray?.position?.let(::spacePosition),ray?.rotation?.let{(refRotation*it).rotateVector(F.v).p},normal,(index-wrist).unit().y,thumb)
    }
    private fun arrangePanel(){
        if(placed||studio||s.clock<.22f)return
        val d=s.forward
        val h=(s.head.y-.50f).coerceIn(.58f,1.37f)
        val pivot=s.head.flat()+d*1.12f+Y*h
        dock?.tf?.setPosition(pivot.v)?.setQuaternion(heading(d)*axis(X,-.36f))
        placed=true
    }
    private fun camera(){
        val h=tracker?.latestData?.hmdPose?:return
        if(!h.position.isFinite()||!h.rotation.isFinite()||h.rotation.length()<.9f)return
        if(studio){
            val i=LaunchActivity.still
            val eye=when(i){
                1,14,17,25,26->P(.0f,1.49f,.41f)
                27,28,29,30->P(.0f,1.49f,.123f)
                18->P(.178f,1.465f,-.115f)
                19->s.anchor-s.facing*4.24f+Y*1.37f
                20->s.anchor-s.facing*1.36f+Y*1.08f
                21->s.anchor-s.facing*2.67f+Y*1.51f
                15->P(.27f,1.73f,1.18f)
                16->P(.12f,1.67f,.08f)
                2->P(.42f,2.15f,-.06f)
                3->P(-.35f,1.66f,1.38f)
                5->P(1.1f,1.51f,1.18f)
                6,7,8,9->P(0f,1.52f,0f)
                10,11,12,31,32->s.head
                13->s.head-Y*.66f
                4,22,23,24->s.anchor-s.facing*4.06f+Y*1.35f
                else->P(.0f,1.62f,2.04f)
            }
            val down=when(i){19,21->.012f;20->.538f;1,14,17,25,26,27,28,29,30,18->.028f;15->.41f;16->.61f;2->.813f;3->.271f;5->.122f;6->.157f;10,31,32->.12f;11->-.30f;12->.49f;13->.987f;7->.022f;8->.02f;9->-.01f;4,22,23,24->.027f;else->.141f}
            val yaw=when(i){1,14,17,25,26,27,28,29,30,18->.059f;15->.126f;16->.067f;2->.27f;3->.017f;5->.404f;6,8->.04f;4,19,20,21,22,23,24->atan2(-s.facing.x,-s.facing.z)+.055f;7->3.145f;9->1.38f;else->.102f}
            val offset=axis(X,down)*axis(Y,-yaw)
            val q=h.rotation*offset
            sculpture?.let{it.eye=eye;it.gaze=offset.conjugate()}
            world?.tf?.setQuaternion(q)?.setPosition(h.position-q.rotateVector(eye.v))
            if(!shot){Log.i(TAG,"Capture camera ready");shot=true}
        }else{
            world?.let{
                refOrigin=it.convertPositionFrom(O.v,null).p
                refRotation=it.convertRotationFrom(Quat(),null)
            }
            s.head=spacePosition(h.position)
            val orientation=refRotation*h.rotation
            sculpture?.let{it.eye=s.head;it.gaze=orientation}
            val dir=orientation.rotateVector(F.v).p.flat()
            if(dir.len()>.14f)s.forward=dir.unit(F)
            arrangePanel()
        }
    }
    fun frame(){
        val sc=sculpture?:return
        val t=wall()
        val delta=(t-last).toFloat()
        if(delta>.2f&&!touring&&!studio)s.interrupt()
        val dt=delta.coerceIn(.001f,.048f)
        last=t
        if(room){
            if(!started)return
            if(s.clock>=nextCheck){check();nextCheck=s.clock+.67f}
            camera()
            if(studio){
                phase=s.phase
                meter=(100f*s.heightRatio).roundToInt()
                if(shot)sc.render(s)
                return
            }
            val tourNow=tour
            if(tourNow!=null){
                if(LaunchActivity.demo&&returning&&s.door.inSnow){
                    val p=s.head+s.forward*.35f-Y*.25f
                    fun join(side:Float):Palm{
                        val h=p+s.right*(side*.025f)
                        return Palm(h+Y*.12f,h,h,.075f,0f,false,0f,null,null,s.right*(-side),.96f)
                    }
                    s.tick(dt,join(-1f),join(1f))
                    if(s.door.reverse)Log.i(TAG,"Return committed while held, charge="+s.door.trip.praying+" progress="+s.door.progress)
                }else tourNow.tick(s,dt)
                if(LaunchActivity.demo && s.door.inSnow && s.elapsed>5.15f && !returning)s.door.trip.beginSlide()
                if(LaunchActivity.demo && s.door.inSnow && s.door.trip.stage==Descent.ARRIVED && s.elapsed>12.7f){
                    if(!returning)Log.i(TAG,"Slide arrived, starting held prayer")
                    returning=true
                }
                val backInRoom=returning && s.door.place==Passage.OUTSIDE
                if(backInRoom || (!LaunchActivity.demo&&s.door.inSnow && s.elapsed>5.15f)){
                    Log.i(TAG,"Snow reached. Replay complete hold="+tourNow.halfHeight+" error="+tourNow.holdError+" points="+s.ink.points.size)
                    completeReplay=true;tour=null;touring=false
                    inform(if(backInRoom)"已返回门外" else "合十返回 · 空间不足请原地滑行")
                }
            }else{
                val hand=if(!menu||calibrate)provider?.latestData else null
                val l=hand?.let{palm(it.left,it.leftPinch,it.leftAim,true)}
                val r=hand?.let{palm(it.right,it.rightPinch,it.rightAim,false)}
                if(s.clock-lastSample>.18f){
                    liveCount=(if(l!=null)1 else 0)+(if(r!=null)1 else 0)
                    tracking=when{
                        provider==null->"等待手部追踪"
                        liveCount==0->"未捕获双手，请把手移到面前"
                        else->listOfNotNull(l?.let{if(it.aperture<.025f)"左手落笔" else "左手已定位"},
                            r?.let{if(it.aperture<.025f)"右手落笔" else "右手已定位"}).joinToString(" · ")
                    }
                    lastSample=s.clock
                }
                if(menu||pointerHeld)s.suppress(.36f)
                s.tick(dt,l,r)
                sc.indicate(l,r,!s.door.travel&&!calibrate&&!menu,s.forward)
                sc.mark(if(calibrate)(if(testHand==0)l else r)?.tip else if(s.door.inSnow)s.door.trip.snowTip else s.preview)
            }
            if(s.phase==Phase.COMPLETE && phase!=Phase.COMPLETE && !LaunchActivity.demo && !touring)saveSignature()
            if(!muted)sounds?.render(s)
        }else{
            s.tick(dt,null,null)
            if(s.phase==Phase.RAISE && phase!=Phase.RAISE)s.auto()
        }
        if(s.clock>toastUntil&&note!="")note=""
        if(s.phase!=phase){phase=s.phase;dwell=0f}
        if(place!=s.door.place){
            place=s.door.place
            if(place==Passage.SNOW||place==Passage.OUTSIDE)placed=false
            if(place==Passage.RETURNING&&s.door.trip.praying>=1f)prayer=100
        }
        if(runState!=s.door.trip.stage){runState=s.door.trip.stage;placed=false;Log.i(TAG,"Run "+runState)}
        unlocked=s.door.armed
        armed=s.poised;seed=s.seedReady;circle=s.readyGlow>.025f
        if(s.clock-dwell>.072f){
            stride=(10f*s.door.trip.metres).toInt()
            prayer=when(place){
                Passage.SNOW->(100f*s.door.trip.praying).toInt().coerceIn(0,99)
                Passage.RETURNING->if(s.door.trip.praying>=1f)100 else 0
                else->0
            }
            meter=(100f*s.heightRatio).roundToInt()
            resetProgress=(10f*s.resetCharge).roundToInt()
            dwell=s.clock
        }
        sc.render(s)
    }
}
