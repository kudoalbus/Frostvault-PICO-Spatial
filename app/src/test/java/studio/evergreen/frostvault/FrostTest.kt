package studio.evergreen.frostvault
import org.junit.Assert.*
import org.junit.Test

class FrostTest {
    private fun held(x:Float,y:Float=1f,open:Boolean=true)=P(x,y,-.55f).let{
        Palm(it,it,it,if(open).074f else .01f,0f,false,.66f,null,null)
    }
    private fun stage():Frost{
        val s=Frost();s.example();s.cast();repeat(250){s.tick(.01f,null,null)}
        assertEquals(Phase.RAISE,s.phase);return s
    }
    @Test fun showRunsAtDifferentFrameRates(){
        for(hz in listOf(30f,72f,90f,120f)){
            val s=Frost();val tour=Rehearsal();val seen=mutableSetOf<Phase>()
            repeat((hz*16f).toInt()){tour.tick(s,1f/hz);seen.add(s.phase)}
            assertEquals(Phase.values().toSet(),seen)
            assertTrue(tour.halfHeight in .4f.. .6f);assertTrue(tour.holdError<.006f)
            assertEquals(1f,s.left,.001f)
        }
    }
    @Test fun distinctSignatures(){
        val a=Frost();val b=Frost()
        Rehearsal().runTo(a,1);Rehearsal(true).runTo(b,1)
        assertEquals(Phase.AIM,a.phase);assertEquals(Phase.AIM,b.phase)
        assertEquals(25,a.glyph.size);assertTrue((a.glyph.first()-b.glyph.first()).len()>.54f)
    }
    @Test fun leftAndRightIndependent(){
        val s=stage()
        repeat(33){s.tick(.01f,held(-.2f),held(.2f))}
        repeat(66){val t=it/66f;s.tick(.01f,held(-.2f-t*.1f,1f+.17f*t),held(.2f))}
        assertTrue(s.left>.53f);assertTrue(s.rightLift<.02f);assertTrue(s.width>1.05f)
        repeat(45){s.tick(.01f,held(-.3f,1.17f-.12f*it/45),held(.2f))}
        assertTrue(s.left<.30f)
    }
    @Test fun lossAndRecapture(){
        val s=stage()
        repeat(40){s.tick(.01f,held(-.2f),held(.2f))}
        repeat(68){s.tick(.01f,held(-.2f,1f+.13f*it/68),held(.2f,1f+.13f*it/68))}
        val h=s.heightRatio
        repeat(52){s.tick(.01f,null,null)}
        assertFalse(s.poised)
        repeat(70){s.tick(.01f,held(-.2f,1.5f),held(.2f,1.5f))}
        assertEquals(h,s.heightRatio,.005f)
    }
    @Test fun assistedLift(){
        val s=stage();s.single=true
        repeat(45){s.tick(.01f,null,held(.22f))}
        repeat(95){s.tick(.01f,null,held(.22f,1f+.29f*it/95))}
        repeat(240){s.tick(.01f,null,held(.22f,1.29f))}
        assertEquals(Phase.COMPLETE,s.phase)
    }
    @Test fun twoPinchesCannotResetTheGate(){
        val s=stage()
        repeat(36){s.tick(.01f,held(-.22f,open=false),held(.22f,open=false))}
        s.tick(.01f,null,null);assertEquals(Phase.RAISE,s.phase)
        repeat(79){s.tick(.01f,held(-.22f,open=false),held(.22f,open=false))}
        assertEquals(Phase.RAISE,s.phase)
    }
    @Test fun longStrokesBounded(){
        val ink=Ink()
        repeat(600){ink.add(P(it*.014f,0f,0f),.8f)}
        assertTrue(ink.points.size<=96);assertEquals(ink.points.size,ink.speeds.size)
        assertTrue(ink.imprint(X).all{it.finite()})
    }
    @Test fun noGhostThrow(){
        val s=Frost();s.example()
        repeat(50){s.tick(.01f,null,null)}
        val p=held(.21f);s.tick(.01f,null,p)
        repeat(20){s.tick(.01f,null,null)}
        repeat(15){s.tick(.01f,null,p.copy(center=p.center+F*.35f))}
        assertEquals(Phase.AIM,s.phase)
    }
    @Test fun turningHeadDoesNotLaunch(){
        val s=Frost();s.example()
        repeat(65){
            s.forward=P(kotlin.math.sin(it*.022f),0f,-kotlin.math.cos(it*.022f))
            s.tick(.01f,null,held(.81f))
        }
        assertEquals(Phase.AIM,s.phase)
    }
    @Test fun openIndexOnlyDrawsVapour(){
        val s=Frost()
        repeat(95){s.tick(.01f,held(-.32f+.006f*it).copy(extended=true),held(.22f+.002f*it))}
        assertEquals(Phase.READY,s.phase)
        assertTrue(s.hands.strokes.isEmpty())
        assertTrue(s.hands.tails.all{it.count>8})
        repeat(60){s.tick(.01f,null,null)}
        assertTrue(s.hands.tails.all{it.count==0})
    }

    @Test fun resetClickAndHeldPinchNeverPaint(){
        val s=stage();s.reset()
        repeat(170){s.tick(.01f,null,held(.1f+it*.001f,open=false))}
        repeat(60){s.tick(.01f,null,held(.25f))}
        assertEquals(Phase.READY,s.phase);assertTrue(s.ink.points.isEmpty())
        repeat(60){s.tick(.01f,null,held(.25f,open=false))}
        assertEquals(Phase.READY,s.phase)
    }
    @Test fun tapIndexAndShortStrokeMakeNoExample(){
        val s=Frost()
        repeat(60){s.tick(.01f,null,held(.03f).copy(extended=true))}
        assertEquals(Phase.READY,s.phase)
        repeat(10){s.tick(.01f,null,held(.03f+.004f*it).copy(extended=true))}
        repeat(30){s.tick(.01f,null,held(.07f))}
        assertEquals(Phase.READY,s.phase);assertTrue(s.ink.points.isEmpty())
    }
    private fun pair(s:Frost,left:Float=0f,right:Float=0f,cx:Float=0f){
        fun hand(sign:Float,push:Float):Palm{
            val m=s.head+s.forward*(.44f+push)+s.right*(cx+.013f*sign)-Y*.17f
            return Palm(m+Y*.048f,m,m+s.right*(sign*.114f),.096f,0f,false,0f,null,null)
        }
        s.tick(.01f,hand(-1f,left),hand(1f,right))
    }
    @Test fun tipFollowsExactJointAndIgnoresPinchMidpoint(){
        val s=Frost()
        repeat(80){
            val h=held(-.19f+it*.004f,open=false).copy(mid=P(3f,2f,1f))
            s.tick(.01f,null,h)
            if(it>17)assertEquals(h.tip,s.crystal)
        }
        repeat(22){s.tick(.01f,null,held(.15f))}
        assertEquals(Phase.READY,s.phase)
        assertEquals(1,s.hands.strokes.size)
    }
    @Test fun newStrokeKeepsOldIceUntilImpact(){
        val s=stage();val old=s.anchor
        s.forward=P(.6f,0f,-.8f)
        repeat(76){s.tick(.01f,null,held(.004f*it,open=false))}
        assertEquals(Phase.DRAW,s.phase)
        repeat(65){pair(s)}
        assertEquals(Phase.AIM,s.phase);assertNotEquals(old,s.target)
        assertEquals(old,s.anchor);assertTrue(s.anchored)
        s.cast();assertTrue(s.ink.points.isEmpty())
        repeat(72){s.tick(.01f,null,null)}
        assertEquals(old,s.anchor)
        repeat(12){s.tick(.01f,null,null)}
        assertEquals(s.target,s.anchor);assertNotEquals(old,s.anchor)
        assertTrue(s.iceTime in 0f.. .1f);assertEquals(0f,s.heightRatio,.001f)
        assertTrue(s.hands.strokes.isNotEmpty())
    }
    @Test fun onePalmCannotChargeOrLaunch(){
        val s=Frost()
        repeat(140){s.tick(.01f,null,held(.22f))}
        assertFalse(s.seedReady)
        repeat(85){pair(s)}
        assertTrue(s.seedReady)
        repeat(25){pair(s,it*.007f)}
        assertEquals(Phase.AIM,s.phase)
    }
    @Test fun twoHandsCanThrowAfterFormingCircle(){
        val s=Frost();repeat(70){pair(s)}
        repeat(22){pair(s,it*.007f,it*.007f)}
        assertEquals(Phase.FLIGHT,s.phase)
        repeat(85){s.tick(.01f,null,null)}
        assertEquals(Phase.FREEZE,s.phase)
    }
    @Test fun automaticCompletionDoesNotLatchInput(){
        val s=stage();s.auto()
        repeat(540){s.tick(.01f,null,null)}
        repeat(55){s.tick(.01f,null,held(.003f*it,open=false))}
        assertEquals(Phase.DRAW,s.phase)
        repeat(13){s.tick(.01f,null,null)}
        assertEquals(Phase.COMPLETE,s.phase);assertEquals(1f,s.heightRatio,.002f)
        s.example();s.redraw();assertEquals(Phase.COMPLETE,s.phase)
    }
    @Test fun newTargetFollowsRingWhilePreviousIceStaysPut(){
        val s=stage();val old=s.anchor
        repeat(80){pair(s,cx=-.29f)}
        assertTrue(s.seedReady);assertTrue(s.target.x<-.41f)
        assertEquals(old,s.anchor)
        repeat(95){pair(s,cx=-.29f+.58f*it/94)}
        assertTrue(s.target.x>.42f);assertEquals(old,s.anchor)
    }
    @Test fun handCanvasSupportsSimultaneousIndependentRelease(){
        val s=Frost()
        repeat(185){i->s.tick(.01f,held(-.16f-i*.0018f,open=false),held(.16f+i*.0018f,open=false))}
        assertEquals(2,s.hands.strokes.size);assertTrue(s.hands.painting)
        assertTrue(s.hands.strokes.all{it.length>.22f})
        repeat(22){s.tick(.01f,held(-.50f),held(.493f+.003f*it,open=false))}
        assertNull(s.hands.pen(0));assertNotNull(s.hands.pen(1))
        s.tick(.01f,null,null)
        assertEquals(Phase.READY,s.phase)
        assertTrue(s.hands.strokes.first().released<s.hands.strokes.last().released)
        assertTrue(s.hands.strokes.all{it.tree.buds.any{b->b.level>0}})
        val last=s.hands.strokes.maxOf{it.tree.lastDeath}
        while(s.clock<last-.04f)s.tick(.01f,null,null)
        assertTrue(s.hands.strokes.isNotEmpty())
        repeat(8){s.tick(.01f,null,null)}
        assertTrue(s.hands.strokes.isEmpty())
    }

    private fun arch():Frost=stage().also{s->
        s.auto();repeat(550){s.tick(.01f,null,null)}
        assertEquals(Phase.COMPLETE,s.phase)
    }
    @Test fun gateRequiresCloseHandsThenOutwardPull(){
        val s=arch()
        repeat(50){s.tick(.01f,held(-.32f),held(.32f))}
        assertFalse(s.door.armed);assertFalse(s.door.travel)
        repeat(33){s.tick(.01f,held(-.09f),held(.09f))}
        assertTrue(s.door.armed)
        repeat(41){s.tick(.01f,held(-.09f-.002f*it),held(.09f+.002f*it))}
        assertTrue(s.door.pull>.25f);assertFalse(s.door.travel)
        repeat(35){s.tick(.01f,held(-.17f-.004f*it),held(.17f+.004f*it))}
        assertEquals(Passage.ENTERING,s.door.place)
        repeat(242){s.tick(.01f,null,null)}
        assertTrue(s.door.inSnow);assertEquals(1f,s.door.progress,0f)
    }
    @Test fun oneHandCannotDragTheRoom(){
        val s=arch()
        repeat(30){s.tick(.01f,held(-.08f),held(.08f))}
        repeat(65){s.tick(.01f,held(-.08f),held(.08f+.007f*it))}
        assertFalse(s.door.travel)
        repeat(23){s.tick(.01f,null,null)}
        assertFalse(s.door.armed)
        repeat(45){s.tick(.01f,held(-.41f),held(.41f))}
        assertFalse(s.door.travel)
    }
    @Test fun doorPinnedBehindViewerOnEntry(){
        val s=arch();val p=s.anchor
        s.door.enter(s)
        repeat(280){s.tick(.01f,null,null)}
        val q=s.door.centre;val dir=s.door.axis
        s.forward=X;s.head+=X*.21f
        repeat(48){s.tick(.01f,null,held(.2f).copy(extended=true))}
        assertTrue(s.door.inSnow)
        assertEquals(dir,s.door.axis);assertEquals(q,s.door.centre)
        repeat(88){s.tick(.01f,held(-.2f,open=false),held(.2f,open=false))}
        assertEquals(Passage.RETURNING,s.door.place)
        repeat(222){s.tick(.01f,null,null)}
        assertFalse(s.door.travel);assertEquals(Phase.COMPLETE,s.phase)
        assertEquals(p,s.anchor);assertTrue(s.anchored)
    }
    @Test fun replayTravelsToSnowAt30To120Hz(){
        for(hz in listOf(30,72,90,120)){
            val s=Frost();val show=Rehearsal()
            repeat(hz*22){show.tick(s,1f/hz)}
            assertTrue(s.door.inSnow)
            s.reset();assertEquals(Passage.OUTSIDE,s.door.place)
            assertFalse(s.anchored);assertEquals(Phase.READY,s.phase)
        }
    }
    @Test fun tappingWithOneFingerNeverOpensGate(){
        val s=arch()
        repeat(32){s.tick(.01f,held(-.09f),held(.09f))}
        s.suppress(.56f)
        assertFalse(s.door.armed)
        repeat(123){s.tick(.01f,held(-.11f,open=false),held(.11f,open=false))}
        assertEquals(Phase.COMPLETE,s.phase)
        assertFalse(s.door.travel)
    }

    @Test fun handoffPreservesTheOpeningWidth(){
        val s=arch()
        repeat(25){s.tick(.01f,held(-.1f),held(.1f))}
        var last=0f
        repeat(60){
            if(!s.door.travel){
                last=s.door.spread
                s.tick(.01f,held(-.1f-it*.004f),held(.1f+it*.004f))
            }
        }
        assertTrue(s.door.travel)
        assertTrue(last>.68f)
        assertEquals(last,s.door.spread,.06f)
        repeat(250){s.tick(.01f,null,null)}
        assertEquals(0f,s.door.spread,0f)
    }

    private fun winter():Frost{
        val s=arch();s.door.enter(s)
        repeat(245){s.tick(.01f,null,null)}
        assertTrue(s.door.inSnow)
        return s
    }
    @Test fun walkThenGlideAndBrake(){
        val s=winter();val p=s.door.trip
        val start=s.head
        for(i in 1..149){s.head=start+F*(i*.02f);s.tick(.01f,null,null)}
        assertEquals(Descent.WALK,p.stage)
        assertTrue(p.snow.footprints in 7..11)
        s.head=start+F*3.01f;s.tick(.01f,null,null)
        assertEquals(Descent.COAST,p.stage)
        var last=0f
        repeat(710){s.tick(.01f,null,null);assertTrue(p.shift.z>=last);last=p.shift.z}
        assertEquals(Descent.ARRIVED,p.stage)
        assertEquals(24f,3.01f+p.shift.z,.01f)
        assertEquals(14.30f,p.shift.y,.01f)
        assertTrue(p.snow.runnerMetres in 41f..43f)
        val tile=p.snow.patches[PatchKey(1,6)]!!
        assertTrue(tile.height(43,56)<-.02f)
        assertTrue(tile.height(53,56)<-.02f)
        val count=p.snow.footprints
        p.snow.dirty.clear()
        repeat(250){s.tick(.01f,null,null)}
        assertEquals(count,p.snow.footprints);assertTrue(p.snow.dirty.isEmpty())
    }
    @Test fun sideStepAndRecenterDoNotStart(){
        val s=winter();val home=s.head
        repeat(500){i->s.head=home+X*kotlin.math.sin(i*.039f);s.tick(.01f,null,null)}
        s.head=home+F*3.4f
        repeat(25){s.tick(.01f,null,null)}
        assertEquals(Descent.WALK,s.door.trip.stage)
    }
    @Test fun prayerBringsGateToNewPosition(){
        val s=winter();val home=s.head
        for(i in 1..150){s.head=home+F*(i*.02f);s.tick(.01f,null,null)}
        val p=home+F*3.45f-Y*.32f
        fun pair(n:Int,g:Float){
            repeat(n){
                s.tick(.01f,held(-g).copy(center=p-X*g,normal=X,upright=.88f),
                    held(g).copy(center=p+X*g,normal=X*(-1f),upright=.88f))
            }
        }
        pair(15,.041f);pair(55,.15f);assertTrue(s.door.inSnow)
        pair(51,.041f);assertEquals(Passage.RETURNING,s.door.place)
        repeat(240){s.tick(.01f,null,null)}
        assertEquals(Passage.OUTSIDE,s.door.place)
        assertEquals(s.range,(s.anchor-s.head).dot(F),.04f)
    }
    @Test fun fingerLeavesPressureOnlyAtGround(){
        val s=winter();val mem=s.door.trip.snow
        repeat(20){s.tick(.01f,null,held(.12f,.23f))}
        assertEquals(0,mem.touches)
        repeat(90){s.tick(.01f,null,held(-.45f+it*.01f,.008f))}
        assertTrue(mem.touches>40);assertEquals(0,mem.footprints)
        val patch=mem.patches[PatchKey(1,0)]!!
        for(i in 29..66)assertTrue(patch.height(i,26)<0f)
        val old=patch.version;mem.dirty.clear()
        repeat(50){s.tick(.01f,null,held(.16f,.09f))}
        assertEquals(old,patch.version)
        assertTrue(mem.dirty.isEmpty())
        s.reset();assertTrue(mem.patches.isEmpty())
    }
    @Test fun stampsJoinAcrossTileSeams(){
        val s=SnowMemory()
        s.stamp(1f,2f,Impression.TOUCH)
        assertEquals(4,s.dirty.size)
        val l=s.patches[PatchKey(1,0)]!!;val r=s.patches[PatchKey(2,1)]!!
        assertEquals(l.height(96,96),r.height(0,0),.0001f)
        assertTrue(l.height(96,96)<-.016f)
    }
    @Test fun fingertipMarkerIsMetricAndCameraRelative(){
        val v=P(.22f,1.04f,-.37f)
        assertEquals(v,FingerPose.offset(v,O,X))
        assertEquals(.004f,(FingerPose.offset(v,X*.004f,F)-v).len(),.00001f)
        assertTrue(FingerPose.points(.071f,.051f,.131f,.93f,.10f,.091f))
        assertFalse(FingerPose.points(.083f,.068f,.152f,.91f,.158f,.144f))
    }
    @Test fun tipTailFadesWhileStationary(){
        val t=Vapour()
        repeat(90){t.put(X*(it*.013f),it*.005f)}
        assertTrue(t.count in 8..36)
        assertTrue(t.size<=.31f)
        val newest=t.at(t.count-1)
        assertEquals(1f,t.weight(newest,.45f),.03f)
        assertTrue(t.weight(newest,.75f) in .15f.. .66f)
        t.prune(1.01f);assertEquals(0,t.count)
    }
    @Test fun stationaryAlternativeAndReturn(){
        val s=winter();s.door.trip.beginSlide()
        repeat(710){s.tick(.01f,null,null)}
        assertEquals(Descent.ARRIVED,s.door.trip.stage)
        assertEquals(Piste.GATE,s.door.trip.shift.z,.001f)
        s.door.back();repeat(231){s.tick(.01f,null,null)}
        assertEquals(Passage.OUTSIDE,s.door.place)
        assertEquals(Phase.COMPLETE,s.phase)
    }

    @Test fun restingHandCannotBlockOtherIndexAfterPress(){
        val s=Frost();s.reset()
        repeat(150){
            s.tick(.01f,held(-.2f,open=false),held(.0027f*it,open=it<70))
        }
        assertEquals(Phase.DRAW,s.phase);assertTrue(s.tail.count>1)
        assertEquals(.0027f*149,s.crystal.x,.0001f)
        assertTrue(s.hands.pen(1)!!.length>.15f)
        repeat(60){s.tick(.01f,null,held(.41f))}
        assertEquals(Phase.READY,s.phase);assertEquals(0f,s.tail.size,0f)
        repeat(56){s.tick(.01f,null,null)};assertEquals(0,s.tail.count)
    }
    @Test fun overlookAboveKeepAndDropIsSmooth(){
        assertTrue(1.56f-Piste.level(24f)>12.5f)
        assertEquals(0f,Piste.level(0f),0f)
        assertTrue(Piste.level(2.5f)<-.2f)
        repeat(280){
            val dy=Piste.level(it*.1f)-Piste.level((it+1)*.1f)
            assertTrue(dy in 0f.. .077f)
        }
    }
    @Test fun fullPrayerCommitsBeforeHandsSeparate(){
        val s=winter()
        var committed=false
        repeat(162){
            s.tick(.01f,held(-.04f).copy(normal=X,upright=.90f),held(.04f).copy(normal=X*(-1f),upright=.90f))
            if(!committed&&s.door.trip.praying>=1f){
                assertEquals(Passage.RETURNING,s.door.place)
                assertTrue(s.door.progress<1f);committed=true
            }
        }
        assertTrue(committed);assertEquals(Passage.OUTSIDE,s.door.place)
    }
    @Test fun shortPinchNeverCommits(){
        val s=Frost()
        repeat(82){s.tick(.01f,null,held(.15f,open=false))}
        repeat(12){s.tick(.01f,null,null)}
        assertTrue(s.hands.strokes.isEmpty())
    }
    @Test fun stopsIfHandsOccludeDuringPrayer(){
        val s=winter()
        repeat(27){s.tick(.01f,held(-.04f).copy(normal=X,upright=.73f),held(.04f).copy(normal=X*(-1f),upright=.76f))}
        repeat(19){s.tick(.01f,null,null)}
        assertTrue(s.door.inSnow)
        assertEquals(0f,s.door.trip.praying,.001f)
    }
    @Test fun handPoseAndOrbSurvivePanelTap(){
        val s=Frost()
        repeat(66){pair(s)}
        val p=s.crystal
        s.suppress(.23f)
        assertEquals(Phase.AIM,s.phase);assertEquals(1f,s.readyGlow,.001f)
        assertEquals(p,s.crystal);assertTrue(s.seedReady)
    }
    @Test fun circleOverridesArchButTwoPensDoNot(){
        val s=arch()
        repeat(55){pair(s)}
        assertEquals(Phase.AIM,s.phase)
        assertFalse(s.door.travel);assertFalse(s.door.armed)
        s.redraw()
        repeat(55){s.tick(.01f,held(-.17f),held(.17f))}
        repeat(80){s.tick(.01f,held(-.17f-it*.002f,open=false),held(.17f+it*.002f,open=false))}
        assertTrue(s.hands.painting);assertEquals(2,s.hands.strokes.size)
        assertFalse(s.door.travel);assertFalse(s.seedReady)
    }
    @Test fun closeIndexesAreNotEnoughToCreateBall(){
        val s=Frost()
        repeat(66){
            fun split(k:Float)=held(k*.012f).copy(center=P(.118f*k,1f,-.55f),thumb=P(.09f*k,.934f,-.55f))
            s.tick(.01f,split(-1f),split(1f))
        }
        assertFalse(s.seedReady)
    }
    @Test fun curvedFernIsSweptBackAlongBothHands(){
        for(d in listOf(X,Y,X*(-1f),(X+Y+F*.4f).unit()))for(sign in listOf(-1f,1f))for(seed in 1..12){
            val start=P(.5f,1f,-.46f)
            val arc=FrostSpray(start,d,F,.133f,sign*.61f,seed.toFloat())
            assertTrue((arc.axis(0f)-start).len()<.00001f)
            assertTrue((arc.axis(1f)-start).dot(d)<-.1f)
            for(i in 1..24){
                val u=i/24f
                assertTrue(arc.lateral(u).finite())
                assertTrue((arc.axis(u)-arc.axis(u-1f/24)).len()<.016f)
                assertEquals(1f,arc.lateral(u).len(),.00001f)
            }
            assertTrue((arc.axis(.5f)-blend(start,arc.axis(1f),.5f)).len()>.003f)
        }
    }
    @Test fun rimIsClearedBeforeCrossing(){
        assertEquals(0f,RimeTiming.border(0f,1f,0f,0f),0f)
        assertEquals(1f,RimeTiming.border(1f,1f,0f,0f),0f)
        for(i in 23..100){
            assertEquals(0f,RimeTiming.border(1f,1f,0f,i/100f),0f)
            assertEquals(1f,RimeTiming.clearing(0f,i/100f),0f)
        }
    }
    @Test fun daughterStartsOnParentAndOutlivesIt(){
        val f=Frond(0,F,2)
        f.append(O,1f);f.append(X*.12f,1.24f);f.end(1.25f)
        val buds=f.tree.buds
        assertTrue(buds.any{it.level>=2})
        for(b in buds){
            val parent=b.parent?:continue
            assertTrue(b.root.stamp>=parent.ripe)
            val joint=parent.arc.axis(b.joint)+parent.arc.arch(b.joint)
            assertTrue((b.arc.axis(0f)-joint).len()<.00001f)
            assertEquals(3f,b.goneAt-b.ripe,.00001f)
            assertTrue(b.visible(parent.goneAt+.01f))
            assertFalse(b.visible(b.goneAt))
            assertTrue(b.reach(1f,b.ripe)>.999f)
            assertEquals(0f,b.reach(1f,b.goneAt),.00001f)
        }
        assertTrue(f.gone(f.tree.lastDeath+.001f))
    }
    @Test fun earlyRootsGrowBeforePinchEnds(){
        val canvas=HandCanvas()
        repeat(501){i->
            canvas.step(0,held(-.30f+.0012f*i,open=false),true,true,i*.01f,F)
        }
        val tree=canvas.pen(0)!!.tree
        assertTrue(tree.buds.any{it.level==0&&it.goneAt<5f})
        assertTrue(tree.buds.any{it.level==2&&it.visible(5f)})
        assertTrue(tree.buds.any{it.root.stamp>5f})
    }
    @Test fun indexOnlyEnlargesUnpinchedHand(){
        val s=Frost()
        repeat(44){s.tick(.01f,held(-.22f).copy(extended=true),held(.22f))}
        assertTrue(s.hands.pointing[0]);assertFalse(s.hands.pointing[1])
        assertTrue(s.hands.strokes.isEmpty())
        repeat(31){s.tick(.01f,held(-.22f+it*.004f,open=false).copy(extended=true),null)}
        assertFalse(s.hands.pointing[0]);assertNotNull(s.hands.pen(0))
        s.tick(.01f,null,null);assertFalse(s.hands.pointing.any{it})
    }
    @Test fun flakesFallInWorldAndFadeBeforeWrap(){
        assertEquals(0f,SnowMotion.footprint(.26f,2f),0f)
        assertEquals(0f,SnowMotion.footprint(2f,2f),0f)
        assertEquals(1f,SnowMotion.footprint(1f,2f),.001f)
        for(i in -31..31){
            val x=i/3f
            val local=SnowMotion.wrap(x,2f)
            assertTrue(local>=-2f&&local<2f)
            assertEquals(local,SnowMotion.wrap(x+4f,2f),.0001f)
        }
    }
    @Test fun coastingFrostClearsAtRestAndAtTheCentre(){
        val s=winter();val trip=s.door.trip
        assertEquals(0f,trip.windFrost,0f)
        trip.beginSlide();repeat(334){s.tick(.01f,null,null)}
        assertTrue(trip.windFrost>.97f)
        assertEquals(.5f,SnowMotion.coord(0f,1f,true),0f)
        assertTrue(SnowMotion.coord(.2f,1f,true)<.71f)
        repeat(370){s.tick(.01f,null,null)}
        assertEquals(Descent.ARRIVED,trip.stage)
        assertEquals(0f,trip.windFrost,0f)
    }
    @Test fun fanHasOneOriginAndOpensAcrossTheStroke(){
        val a=FrostSpray(O,X,F,.13f,-1.13f,2.7f)
        val b=FrostSpray(O,X,F,.13f,1.13f,4.8f)
        assertEquals(a.axis(0f),b.axis(0f))
        assertTrue((a.axis(.06f)-b.axis(.06f)).len()<.006f)
        assertTrue((a.axis(1f)-b.axis(1f)).len()>.2f)
    }
    @Test fun rimWaitsForFullGlass(){
        val s=Frost();Rehearsal().runTo(s,22)
        assertEquals(Phase.SEAL,s.phase)
        assertEquals(1f,s.heightRatio,.002f)
        assertEquals(0f,RimeTiming.border(1f,s.glassAge,0f,0f),0f)
        assertEquals(0f,RimeTiming.border(.95f,1.5f,0f,0f),0f)
        repeat(39){s.tick(.01f,null,null)}
        assertTrue(RimeTiming.border(1f,s.glassAge,0f,0f) in .25f.. .7f)
        repeat(60){s.tick(.01f,null,null)}
        assertEquals(1f,RimeTiming.border(1f,s.glassAge,0f,0f),0f)
    }
    @Test fun fogPartsInTheMiddleBeforeTheSides(){
        for(w in listOf(-1f,0f,1f)){
            assertTrue(RimeTiming.bank(0f,0f,w)>.325f)
            assertTrue(RimeTiming.bank(0f,.5f,w)<.024f)
            assertTrue(RimeTiming.bank(.96f,.5f,w)>.32f)
            assertTrue(RimeTiming.bank(1f,1f,w)<.01f)
        }
    }
    @Test fun softBurstStartsAtLandingAndDropsUnderGravity(){
        for(i in 0..100){
            val theta=.06283f*i
            fun at(t:Float)=PowderFlight.offset(t,theta,.63f,1.9f,.48f,F)
            assertEquals(0f,at(0f).len(),.00001f)
            assertTrue(at(.17f).y>0f)
            assertTrue(at(.9f).y<0f)
            assertTrue((at(.21f)-at(.2f)).len()<.036f)
        }
    }
    @Test fun openingDoesNotBringBackTheMist(){
        val s=Frost()
        val tour=Rehearsal()
        var prior=1f
        repeat(2300){
            tour.tick(s,.01f)
            if(s.phase==Phase.COMPLETE){
                val a=1f-RimeTiming.clearing(s.door.veilSpread,s.door.progress)
                assertTrue(a<=prior+.00001f)
                prior=a
            }
        }
        assertEquals(Passage.SNOW,s.door.place)
        assertEquals(0f,prior,0f)
    }
}
