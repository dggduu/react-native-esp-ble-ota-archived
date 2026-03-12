package com.espbleota

import com.facebook.react.TurboReactPackage
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.module.model.ReactModuleInfo
import com.facebook.react.module.model.ReactModuleInfoProvider

class EspBleOtaPackage : TurboReactPackage() {
    override fun getModule(name: String, reactContext: ReactApplicationContext): NativeModule? {
        return if (name == EspBleOtaModule.NAME) {
            EspBleOtaModule(reactContext)
        } else {
            null
        }
    }

    override fun getReactModuleInfoProvider(): ReactModuleInfoProvider {
        return ReactModuleInfoProvider {
            val moduleInfos = mutableMapOf<String, ReactModuleInfo>()
            moduleInfos[EspBleOtaModule.NAME] = ReactModuleInfo(
                EspBleOtaModule.NAME,
                EspBleOtaModule::class.java.name,
                false,
                false,
                true,
                false,
                true
            )
            moduleInfos
        }
    }
}
