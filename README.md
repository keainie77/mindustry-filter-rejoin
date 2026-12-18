### Chat filtering & auto-reconnect
### 聊天过滤 & 自动重连
****

Automatically filters server chat messages and server popups; automatically reconnects after a network drop once you have entered a server.
Works on desktop and Android.

自动过滤服务器聊天消息与服务器弹窗；进入服务器后掉线自动重连。
支持 桌面端 与 Android。


## Build

Requires JDK 17, the Mindustry 160.7 jar, and R8/d8. The source stays Java 8-compatible.

```bash
MINDUSTRY_JAR=/path/to/Mindustry-160.7.jar R8_JAR=/path/to/r8.jar ./build.sh
```

Outputs:

- `build/netclean.jar`
- `build/netclean.zip`
- `build/dex/classes.dex`

## Release

The GitHub repository must carry the `mindustry-mod` topic, have a valid `mod.hjson` at the repository root, attach a `.jar` to the Release, and use a semver version that is bumped for every release.