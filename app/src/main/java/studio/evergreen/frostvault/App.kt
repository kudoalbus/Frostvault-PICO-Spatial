package studio.evergreen.frostvault

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.*
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import com.pico.spatial.ui.design.PicoTheme

const val HALL="ice_atelier"
class LaunchActivity: SpatialLaunchActivity(){
    companion object {var demo=false;var still=0}
    override fun onCreate(savedInstanceState:android.os.Bundle?){
        demo=BuildConfig.DEBUG && intent.getBooleanExtra("rehearsal",false)
        still=if(BuildConfig.DEBUG)intent.getIntExtra("still",0).coerceIn(0,32) else 0
        super.onCreate(savedInstanceState)
    }
}
class SpatialApplication:Application(){
    override fun onCreate(){
        super.onCreate()
        launch(::registerScenes)
    }
}
fun registerScenes(scope:SpatialAppScope)=with(scope){
    DefaultWindowContainer{PicoTheme{Atelier(false)}}
    Stage(id=HALL){PicoTheme{Atelier(true)}}
}
