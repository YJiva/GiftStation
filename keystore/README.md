# Release 签名密钥

公开仓库**不包含** release 签名 keystore。仓库中的 `.gitignore` 已排除 `keystore/*.jks` 和 `keystore/*.keystore`。

- v3.0.0 的 release APK 由作者本地持有的密钥签名，因此可以正常覆盖升级同一签名的旧版本。
- 只编译和调试可以直接运行 `assembleDebug`；构建 `assembleRelease` 前请先配置自己的签名。
- 若要构建正式签名包，请生成自己的 keystore，并修改 [`app/build.gradle`](../app/build.gradle) 中的 `signingConfigs.release`：

```powershell
keytool -genkeypair -v `
  -keystore keystore/giftstation.jks `
  -alias giftstation `
  -keyalg RSA -keysize 4096 -validity 10000 `
  -dname "CN=GiftStation, O=GiftStation, C=CN"
```

`keytool` 会交互式询问 store password 和 key password；也可以在命令中传入，但请不要把真实密码提交到仓库。

然后让 `app/build.gradle` 的 `signingConfigs.release` 指向你的 `storeFile`，并使用你选择的 `storePassword`、`keyAlias`、`keyPassword`。

> 不要把正式 keystore、密码、`keystore.properties` 或任何签名密钥提交到公开仓库。替换签名密钥后，新 APK 无法直接覆盖安装旧密钥签名的版本，用户需要先卸载旧版。
