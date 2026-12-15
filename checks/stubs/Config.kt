package com.xiaomi.bluetooth.modules.airlibrary.utils
object Config {
    @JvmStatic fun isSupportConnectL2cap(type: String) = type == "1B20"
    @JvmStatic fun isSupportBasicNoise(type: String) = type == "1B20"
    @JvmStatic fun isSupportEarDetection(type: String) = type == "1B20"
}
