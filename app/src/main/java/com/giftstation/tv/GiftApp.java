package com.giftstation.tv;

import android.app.Application;

public class GiftApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        SettingsStore.init(this);
        BlessingStore.init(this);
        BanquetStore.init(this);
        // 载入对应 ABI 的原生库（库只提供一个用于校验的签名方法）
        NativeBridge.signature();
        ChannelManager.init(this);
        AdminServer.init(this);
    }
}
