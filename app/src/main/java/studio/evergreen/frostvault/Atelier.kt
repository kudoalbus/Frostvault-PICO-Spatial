package studio.evergreen.frostvault

import android.util.Log
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.*
import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode
import com.pico.spatial.ui.platform.containers.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.*

private val snow=Color(0xFFF0F9FF)
private val glacier=Color(0xFF91EEF9)
private val cloud=Color(0xFFBECFEA)
private val ink=Color(0xFF0A1D36)
private var inHall by mutableStateOf(false)

@Composable private fun SnowSeal(){
    Canvas(Modifier.size(76.dp)){
        val p=center
        val radius=size.width*.475f
        repeat(8){
            val angle=it*PI.toFloat()*.25f
            val v=Offset(cos(angle),sin(angle))*radius
            val u=Offset(-sin(angle),cos(angle))*radius
            drawLine(glacier,p+v*.21f,p+v,3.4f)
            for(sign in listOf(-1f,1f)){
                drawLine(snow,p+v*.47f,p+v*.71f+u*(sign*.21f),2.6f)
                drawLine(cloud,p+v*.175f,p+v*.32f+u*(sign*.135f),2.1f)
            }
        }
        drawCircle(snow,radius*.093f,p)
        drawCircle(glacier,radius*.74f,p,style=androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
    }
}
private val LocalDeck=staticCompositionLocalOf<Session?>{null}
@Composable private fun Key(label:String,primary:Boolean=false,click:()->Unit){
    val control=LocalDeck.current
    val src=remember{MutableInteractionSource()}
    val pressed by src.collectIsPressedAsState()
    DisposableEffect(pressed){
        if(pressed)control?.press(true)
        onDispose{if(pressed)control?.press(false)}
    }
    val rim=RoundedCornerShape(24.dp)
    val paint=if(primary)Brush.horizontalGradient(listOf(glacier,Color(0xFFB5D1FF)))
              else Brush.horizontalGradient(listOf(Color(0xFF1A3758),Color(0xFF203555)))
    Box(Modifier.height(68.dp).clip(rim).background(paint)
        .border(1.dp,Color(0x466ADDFF),rim).clickable(interactionSource=src,indication=LocalIndication.current){control?.press(false);click()}
        .padding(horizontal=18.dp),contentAlignment=Alignment.Center){
        Text(label,color=if(primary)ink else snow,fontSize=25.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
    }
}
private fun Session.headingText()=when {
    failed.isNotEmpty()->"场景暂时不可用"
    !ready->"凝结冰晶…"
    !room->"霜穹"
    calibrate->if(testHand==0)"左手指尖校准" else "右手指尖校准"
    menu->"空间与特效"
    seed->"雪团已凝结，双手一起向前推"
    circle->"保持圆形，雪粒正在汇聚"
    else->when(phase){
        Phase.READY->"捏合画冰蕨，双手围圆聚雪"
        Phase.DRAW->"松开留霜，双手可同时画"
        Phase.AIM->"双手前推，冰封落点"
        Phase.FLIGHT->"雪团正在落下"
        Phase.FREEZE->"冰霜正在蔓延"
        Phase.RAISE->if(armed)"缓慢托起，停手即可暂停" else if(single)"单掌朝上，稳住片刻" else "双掌托起冰拱，或捏合再画"
        Phase.SEAL->"冰拱正在合拢"
        Phase.COMPLETE->when(place){
            Passage.OUTSIDE->if(unlocked)"两手向两侧拉开，进入雪境" else "双手在胸前靠近，稍停一下"
            Passage.ENTERING->"原地站稳，穿过冰拱"
            Passage.SNOW->"抬头看极光，合十返回"
            Passage.RETURNING->"回到房间"
        }
    }
}
private fun Session.caption()=when{
    failed!=""->failed
    calibrate->"移动光点贴合食指尖   ·   每次 4 mm   ·   "+listOf(trim.x,trim.y,trim.z).joinToString(" / "){(it*1000).roundToInt().toString()}
    note!=""->note
    !room->"F R O S T V A U L T     /     捏住移动 · 双手缩放"
    menu->"地面默认使用头显标定高度"
    touring->"自动演示   ·   随时可停止"
    !hasHands->"请允许手部追踪，或点「演示」观看"
    phase==Phase.READY->"两手食指相对，拇指相对   ·   "+tracking
    phase==Phase.COMPLETE->if(place==Passage.OUTSIDE)"张开双手   ·   相距约一掌   ·   无需捏合" else "双手合十返回门外"
    phase==Phase.RAISE&&!armed&&!single->"围圆聚雪   /   双掌筑门   /   新雪团落地后替换旧冰面"
    else->(when(phase){
        Phase.READY,Phase.DRAW->"01    绘霜"
        Phase.AIM,Phase.FLIGHT,Phase.FREEZE->"02    冰封"
        else->"03    筑穹    "+meter+"%"
    })+"     /     "+tracking
}
@Composable private fun Deck(c:Session,switch:()->Unit){
    val rim=RoundedCornerShape(44.dp)
    val sc=c.sculpture
    var folded by remember{mutableStateOf(false)}
    if(c.room&&!c.menu&&c.place!=Passage.OUTSIDE){
        Box(Modifier.width(984.dp).height(200.dp),contentAlignment=Alignment.BottomStart){
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                Key(if(c.touring)"停止演示" else if(c.place==Passage.RETURNING&&c.prayer==100)"合十 100% · 返回门外" else if(c.place==Passage.RETURNING)"正在返回门外" else if(c.prayer>0)"合十 "+c.prayer+"%" else "合十返回"){if(c.touring)c.reset() else c.s.door.back()}
                if(c.place==Passage.SNOW&&!c.touring&&c.runState==Descent.WALK){
                    Key("原地滑行",true){c.glide()}
                    Text("空旷处前行  "+(c.stride/10f)+" / 3 m",color=snow,fontSize=22.sp,modifier=Modifier.background(ink,RoundedCornerShape(20.dp)).padding(13.dp))
                }
            }
        }
        return
    }
    if(c.room && folded){
        Box(Modifier.width(984.dp).height(200.dp),contentAlignment=Alignment.BottomStart){
            Key(if(c.phase==Phase.RAISE)"霜穹  "+c.meter+"%" else "展开霜穹"){
                folded=false
                c.s.suppress(.26f)
            }
        }
        return
    }
    Column(Modifier.width(if(c.room)984.dp else 914.dp).clip(rim)
        .background(Brush.horizontalGradient(listOf(Color(0xF2091C38),Color(0xF2152344),Color(0xF01D2A53))))
        .border(1.3.dp,Color(0x8878D9FA),rim)
        .padding(horizontal=29.dp,vertical=20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            SnowSeal()
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)){
                Text(c.headingText(),fontSize=if(c.room)31.sp else 39.sp,color=snow,fontWeight=FontWeight.SemiBold,maxLines=1)
                Text(c.caption(),fontSize=22.sp,color=cloud,maxLines=1)
            }
            if(c.room){
                if(!c.menu){
                    Key("收起"){folded=true;c.s.suppress(.28f)}
                    Spacer(Modifier.width(12.dp))
                }
                Key(if(c.menu)"返回" else "设置"){
                    if(c.calibrate)c.calibrate=false else c.menu=!c.menu;c.s.suppress(.5f)
                }
            }else Key("归位"){sc?.apply{turn=0f;miniX=0f;miniY=0f;zoom=.165f}}
        }
        if(c.room&&!c.menu&&c.phase==Phase.RAISE){
            Canvas(Modifier.fillMaxWidth().height(4.dp)){
                drawRect(Color(0xFF293E5C))
                drawRect(glacier,size=androidx.compose.ui.geometry.Size(size.width*c.meter/100f,size.height))
            }
        }
        if(c.calibrate){
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Key("左"){c.adjust(X*(-1f))};Key("右"){c.adjust(X)}
                Key("上"){c.adjust(Y)};Key("下"){c.adjust(Y*(-1f))}
                Key("近"){c.adjust(F*(-1f))};Key("远"){c.adjust(F)}
                Key("归零"){c.adjust(O)}
                Key("换手",true){c.toggleHand()}
            }
        }else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
            if(!c.room){
                Key("唤醒霜穹",true,switch)
                Key("重演生长"){c.s.display(c.s.glyph,true)}
                Key("转向"){sc?.let{it.turn+=.60f}}
                Key(if(c.low)"精细画质" else "轻量画质"){c.density()}
            }else if(c.menu){
                Key(if(c.small)"大场景" else "小场景",true){c.size()}
                Key(if(c.near)"放远" else "放近"){c.distance()}
                Key("地面对齐"){c.align()}
                Key("校准指尖"){c.calibrate=true}
                Key(if(c.low)"精细" else "轻量"){c.density()}
                Key(if(c.muted)"开启音效" else "静音"){c.sound()}
                if(!c.hasHands)Key("授权"){c.grant(HAND)}
            }else{
                if(c.touring)Key("停止演示",true){c.reset()}
                else{
                    val main=when(c.phase){
                        Phase.READY,Phase.DRAW->"召唤雪团"
                        Phase.AIM->"释放"
                        Phase.RAISE->"自动筑门"
                        Phase.FLIGHT,Phase.FREEZE,Phase.SEAL->"重绘"
                        Phase.COMPLETE->if(c.place==Passage.OUTSIDE)"穿过冰门" else "返回门外"
                    }
                    Key(main,true){
                        if(c.phase in listOf(Phase.FLIGHT,Phase.FREEZE,Phase.SEAL))c.reset()
                        else c.assist()
                    }
                    if(c.phase==Phase.AIM)Key("散雪"){c.s.redraw()}
                    else if(c.phase==Phase.RAISE)Key("召唤雪团"){c.s.example()}
                    else Key("演示"){c.beginTour()}
                    if(!c.hasHands)Key("手势授权"){c.grant(HAND)}
                    else if(c.phase==Phase.READY)Key("重新定位"){c.reacquire()}
                    else Key(if(c.single)"改用双手" else "改单手"){c.manual()}
                    if(c.phase!=Phase.FLIGHT&&c.phase!=Phase.FREEZE&&c.phase!=Phase.SEAL)Key("重来"){c.reset()}
                }
                Key("回到桌面",click=switch)
            }
        }
    }
}

@Composable fun Atelier(room:Boolean){
    val ctx=LocalContext.current
    val nav=LocalSpatialNavigator.current
    val scope=rememberCoroutineScope()
    val owner=LocalLifecycleOwner.current
    val c=remember(room){Session(ctx,room,scope)}
    var running by remember{mutableStateOf(true)}
    var closing by remember{mutableStateOf(false)}
    val parked=!room&&inHall
    val switch:()->Unit={
        scope.launch{
            try{
                if(room){
                    if(closing)return@launch
                    closing=true
                    withFrameNanos{};withFrameNanos{}
                    delay(190);nav.closeStage()
                }else if(!inHall&&c.ready){
                    val photo=LaunchActivity.still!=0
                    val mode=if(photo)StageStyle.Full else StageStyle.Mixed
                    val showHands=if(photo)UpperLimbRenderMode.Hidden else UpperLimbRenderMode.Visible
                    val result=nav.openStage(HALL,mode,upperLimbRenderMode=showHands)
                    Log.i(TAG,"Open stage: "+result)
                    if(result!=OpenStageResult.Allowed)c.inform("暂时无法进入房间")
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){closing=false;Log.e(TAG,"Stage",e);c.inform("请重试")}
        }
        Unit
    }
    DisposableEffect(c,owner){
        if(room)inHall=true
        val observer=LifecycleEventObserver{_,event->
            when(event){
                Lifecycle.Event.ON_START->running=true
                Lifecycle.Event.ON_STOP->running=false
                else->Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose{
            owner.lifecycle.removeObserver(observer);c.close()
            if(room)inHall=false
            Log.i(TAG,"Released room="+room)
        }
    }
    LaunchedEffect(c,c.ready,running,closing,parked){
        if(!c.ready)return@LaunchedEffect
        if(!room){c.world?.visible(!parked);c.dock?.visible(!parked)}
        if(!running||closing||parked)return@LaunchedEffect
        c.resume()
        var stamp=0L
        var period=wall()
        var count=0
        try{
            while(isActive){
                val t=withFrameNanos{it}
                if(!room && t-stamp<30_000_000L)continue
                stamp=t
                c.frame()
                count++
                if(count%200==0){
                    val now=wall()
                    Log.i(TAG,"room="+room+" updates/s="+(200/(now-period)).toInt()+" phase="+c.phase+" %="+c.meter)
                    period=now
                }
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){c.failed="动画暂停，请重新进入";Log.e(TAG,"Render",e)}
        finally{c.pause()}
    }
    LaunchedEffect(c,c.ready){
        if(!c.ready)return@LaunchedEffect
        if(!room&&(LaunchActivity.demo||LaunchActivity.still!=0)){delay(470);switch()}
        else if(room&&LaunchActivity.demo){
            val result=withTimeoutOrNull(52000){snapshotFlow{c.completeReplay}.first{it}}
            Log.i(TAG,"Regression passed="+result)
            delay(720);LaunchActivity.demo=false;switch()
        }
    }
    if(closing)return
    SpatialView(modifier=if(room)Modifier else Modifier.pointerInput(c){
        detectSpatialTransformGesture(ctx,TargetEntity.any()){gesture->
            val f=c.sculpture?:return@detectSpatialTransformGesture
            val a=gesture.dragAmount
            f.turn+=gesture.rotation.degree*gesture.rotation.axis.y*.0174533f
            if(gesture.scaleValue in .5f..1.9f)f.zoom=(f.zoom*gesture.scaleValue).coerceIn(.083f,.185f)
            val meters=.83f/max(1,size.width)
            f.miniX=(f.miniX+a.x*meters).coerceIn(-.061f,.061f)
            f.miniY=(f.miniY-a.y*meters).coerceIn(-.018f,min(.21f,.695f-f.zoom*3.52f))
        }
    },attachments={AttachmentPanel(id="deck"){CompositionLocalProvider(LocalDeck provides c){Deck(c,switch)}}},
      initial={content,panels->
        try{
            val panel=panels.entity("deck")
            c.dock=panel
            panel?.let{
                it.tf.setPosition(if(room)Vector3(0f,1.03f,-1.12f) else Vector3(0f,-.359f,.21f))
                if(room)it.tf.setEulerAngles(EulerAngles(-20f,0f,0f))
                content.addEntity(it)
            }
            val base=Entity()
            content.addEntity(base);c.world=base
            val palace=Entity.loadSuspend("asset://palais.glb")
            val air=Entity.loadSuspend("asset://aether.glb")
            base.addChild(palace);base.addChild(air)
            if(room&&LaunchActivity.still!=0){
                val light=Entity()
                light.components.set(DirectionalLightComponent(Color4(.80f,.94f,1f,1f),900f))
                light.tf.setEulerAngles(EulerAngles(-33f,18f,0f));base.addChild(light)
            }
            val textures=if(room)RimeTextures.load(ctx.assets) else null
            val glass=if(room)LookingGlass(base,Entity.loadSuspend("asset://valley.glb"),
                Entity.loadSuspend("asset://chateau.glb"),textures!!) else null
            val sc=Palais(palace,air,room,glass,textures)
            c.init(sc);sc.render(c.s)
            Log.i(TAG,"Ready room="+room+" controls="+(panel!=null))
        }catch(e:CancellationException){throw e}
        catch(e:Throwable){
            c.failed=e.message?.take(30)?:"场景加载失败"
            Log.e(TAG,"Scene loading",e)
        }
    })
}
