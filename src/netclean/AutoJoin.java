package netclean;

import arc.Events;
import arc.func.Cons;
import arc.net.Connection;
import arc.util.Log;
import arc.util.Reflect;
import arc.util.Time;
import mindustry.Vars;
import mindustry.core.GameState;
import mindustry.game.EventType;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.StateChangeEvent;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

/**
 * 自动进服 / 断线重连。
 *
 * 当前行为（v1.5，别再改回旧逻辑）：
 *  - 没有服务器地址/端口/启动延迟设置；应用启动后不自动连接。
 *  - 只有真正进入游戏世界（Vars.state.isGame() 且网络已连接）才算“进服成功”，
 *    然后记录当前服务器并打开自动进服。仅仅 TCP 连上、被满人服拒绝、收到“连接关闭”，
 *    都不算进服成功（v1.4 就是因为只看 net.active() 而误判，进而对满人服无限重连）。
 *  - 手动退出判定：不再依赖 NetClient.quiet —— quiet 在“快照超时 / 数据超时 / 网络错误 /
 *    被踢”时也会被游戏置为 true，之前会把网络问题误判成手动退出。
 *    现在改为在 StateChangeEvent(→menu) 发生的同一时刻检查暂停菜单是否还显示着：
 *    玩家从暂停菜单点“退出”时，logic.reset() 会先触发 StateChangeEvent，之后才 hide() 暂停框，
 *    所以那一刻 ui.paused.isShown() 为 true；网络错误、超时、被踢时暂停框不在。
 *  - 被踢：PopupFilter 在收到 KickCallPacket* 时调用 notifyKicked()，默认暂停，不关总开关。
 *  - 手动进服失败：默认不开启自动进服（并暂停之前的状态）；设置里打开
 *    “加入失败时仍自动进服”后才会把尝试的地址设为目标并持续重试。
 *
 * AI 维护提示：
 *  - 不要恢复对 NetClient.quiet 的依赖；也不要恢复“net.active() 就算进服”。
 *  - 不要恢复启动自动连固定服务器；不要恢复 host/port 设置。
 *  - 连接流程必须带 Vars.netClient.beginConnecting()，否则 NetClient.update() 会立刻断开。
 *  - 重连地址记录的是 IP:port（远端 TCP 地址优先），不是域名。
 */
class AutoJoin{
    private final ModSettings settings;

    private float tickTimer;

    private long lastAttempt;
    private int retries;
    private boolean wasOnline;
    private boolean gaveUp;
    private boolean attemptActive;

    private boolean suppressed;
    private boolean kickedFlag;

    /** 用户手动发起、尚未结束的加入尝试（不是本模组发起的重连）。 */
    private boolean joinTracking;
    private String joinHost;
    private int joinPort;

    /** 当前所在服务器（进入时记录，掉线重连用）。 */
    private String activeHost;
    private int activePort;

    AutoJoin(ModSettings settings){
        this.settings = settings;
    }

    void install(){
        Events.on(ClientLoadEvent.class, new Cons<ClientLoadEvent>(){
            @Override
            public void get(ClientLoadEvent event){
                onClientLoad();
            }
        });

        Events.on(StateChangeEvent.class, new Cons<StateChangeEvent>(){
            @Override
            public void get(StateChangeEvent event){
                onStateChange(event);
            }
        });

        Events.run(EventType.Trigger.update, new Runnable(){
            @Override
            public void run(){
                update();
            }
        });
    }

    private void onClientLoad(){
        tickTimer = 0f;
        lastAttempt = 0L;
        retries = 0;
        wasOnline = false;
        gaveUp = false;
        attemptActive = false;
        suppressed = false;
        kickedFlag = false;
        joinTracking = false;
        joinHost = null;
        joinPort = 0;
        activeHost = null;
        activePort = 0;

        debug("自动进服已就绪：进入服务器后会自动开启");
    }

    /** 被服务器踢出：给 StateChangeEvent 用，区分手动退出和网络掉线。 */
    void notifyKicked(){
        kickedFlag = true;
    }

    /**
     * 判断此刻是否属于玩家主动退出。
     *
     * 不要改回读取 NetClient.quiet：网络错误（showError → disconnectQuietly）、
     * 快照超时、数据超时、被踢时 quiet 同样为 true。暂停菜单在手动退出那一瞬间一定还显示着
     * （PausedDialog.showQuitConfirm → runExitSave() 里先 disconnectQuietly + logic.reset，
     * 之后才 hide()），因此以它为准。子类可在测试里覆盖。
     */
    boolean isPausedMenuShown(){
        try{
            return Vars.ui != null && Vars.ui.paused != null && Vars.ui.paused.isShown();
        }catch(Throwable t){
            return false;
        }
    }

    private void onStateChange(StateChangeEvent event){
        if(event == null || event.from == null || event.to == null) return;
        if(event.to != GameState.State.menu) return;
        if(event.from == GameState.State.menu) return;

        boolean kicked = kickedFlag;
        kickedFlag = false;

        if(!wasOnline) return;
        wasOnline = false;
        joinTracking = false;

        if(!settings.bool(ModSettings.AUTO_ENABLED, ModSettings.DEF_AUTO_ENABLED)) return;

        boolean manual = isPausedMenuShown();

        if(!settings.bool(ModSettings.AUTO_SMART_EXIT, ModSettings.DEF_AUTO_SMART_EXIT)){
            lastAttempt = 0L;
            return;
        }

        if(kicked){
            if(settings.bool(ModSettings.AUTO_RECONNECT_KICK, ModSettings.DEF_AUTO_RECONNECT_KICK)){
                debug("被服务器踢出，但设置为仍然重连");
                lastAttempt = 0L;
                return;
            }
            suppressed = true;
            debug("被服务器踢出，已暂停自动进服（设置里重新开启后恢复）");
            return;
        }

        if(manual){
            suppressed = true;
            if(settings.bool(ModSettings.AUTO_DISABLE_ON_MANUAL_EXIT, ModSettings.DEF_AUTO_DISABLE_ON_MANUAL_EXIT)){
                settings.put(ModSettings.AUTO_ENABLED, false);
                settings.save();
                debug("检测到手动退出，已关闭自动进服（下次进服会自动重新开启）");
            }else{
                debug("检测到手动退出，已暂停自动进服（手动进服或设置里重新开启后恢复）");
            }
        }else{
            suppressed = false;
            lastAttempt = 0L;
            debug("检测到网络断开，准备重连当前服务器");
        }
    }

    /** 设置页/控制台重新开启；如果正在服务器里也会记录当前地址。 */
    void rearm(){
        if(Vars.net != null && Vars.net.active() && Vars.net.client()){
            captureCurrentServer(false);
        }
        settings.put(ModSettings.AUTO_ENABLED, true);
        settings.save();
        suppressed = false;
        kickedFlag = false;
        tickTimer = 0f;
        lastAttempt = 0L;
        retries = 0;
        gaveUp = false;
        attemptActive = false;
        joinTracking = false;
    }

    private void update(){
        if(Vars.net == null || Vars.netClient == null || Vars.state == null) return;

        boolean connecting = Vars.netClient.isConnecting();
        boolean online = Vars.net.active() && Vars.net.client() && !connecting && Vars.state.isGame();

        if(online){
            if(!wasOnline){
                boolean fromReconnect = attemptActive;
                attemptActive = false;
                joinTracking = false;
                // 重连成功时如果读不到地址，保留原目标；手动进服（含重连途中改连别的服）则重新读取。
                captureCurrentServer(fromReconnect);
                enableOnJoin();
                retries = 0;
                gaveUp = false;
                debug("已进入服务器，自动进服已开启" +
                    (activeHost == null ? "" : "（" + activeHost + ":" + activePort + "）"));
            }
            wasOnline = true;
            suppressed = false;
            kickedFlag = false;
            return;
        }

        wasOnline = false;

        // 识别“用户手动进服，但最终没进到游戏里”（满人、被拒、连接关闭、主动取消）。
        if(connecting && !attemptActive){
            if(!joinTracking){
                joinTracking = true;
                joinHost = null;
                joinPort = 0;
                kickedFlag = false;
            }
            if(joinHost == null || joinPort <= 0){
                captureAttemptedServer();
            }
        }else if(joinTracking && !connecting){
            joinTracking = false;
            onJoinFailed(joinHost, joinPort);
            joinHost = null;
            joinPort = 0;
        }

        if(!settings.bool(ModSettings.AUTO_ENABLED, ModSettings.DEF_AUTO_ENABLED)) return;
        if(suppressed) return;
        if(activeHost == null || activeHost.isEmpty() || activePort <= 0) return;

        if(Vars.net.server()) return;
        if(Vars.ui != null && Vars.ui.join != null && Vars.ui.join.isShown()) return;
        if(!Vars.net.active() && Vars.state.isGame()) return;

        tickTimer -= Time.delta;
        if(tickTimer > 0f) return;
        tickTimer = 0.5f;

        long now = Time.millis();
        long timeout = (long)(Math.max(5f, settings.integer(ModSettings.AUTO_TIMEOUT, ModSettings.DEF_AUTO_TIMEOUT)) * 1000L);

        if(Vars.net.active() || connecting){
            if(attemptActive && lastAttempt > 0L && now - lastAttempt > timeout){
                debug("连接超时（" + timeout / 1000 + " 秒），断开后重试");
                try{
                    Vars.netClient.disconnectQuietly();
                    if(Vars.ui != null) Vars.ui.loadfrag.hide();
                }catch(Throwable t){
                    Log.err(NetCleanMod.TAG + "超时断开失败", t);
                }
                attemptActive = false;
                lastAttempt = now;
            }
            return;
        }

        attemptActive = false;

        int maxRetries = settings.integer(ModSettings.AUTO_MAX_RETRIES, ModSettings.DEF_AUTO_MAX_RETRIES);
        if(maxRetries >= 0 && retries >= maxRetries){
            if(!gaveUp){
                gaveUp = true;
                // 这里只记录到调试日志：默认日志保持干净，可在设置页/命令里查看状态
                debug("已达到最大重试次数 " + maxRetries + "，停止自动连接");
            }
            return;
        }

        long delay = (long)(Math.max(0f, settings.integer(ModSettings.AUTO_DELAY, ModSettings.DEF_AUTO_DELAY)) * 1000L);
        if(lastAttempt > 0L && now - lastAttempt < delay) return;

        connect();
    }

    /** 手动进服尝试失败（或用户取消加入）时调用。 */
    private void onJoinFailed(String host, int port){
        kickedFlag = false;

        if(settings.bool(ModSettings.AUTO_RETRY_JOIN_FAIL, ModSettings.DEF_AUTO_RETRY_JOIN_FAIL)
            && host != null && !host.isEmpty() && port > 0){
            activeHost = host;
            activePort = port;
            settings.put(ModSettings.LAST_HOST, host);
            settings.put(ModSettings.LAST_PORT, port);
            if(!settings.bool(ModSettings.AUTO_ENABLED, ModSettings.DEF_AUTO_ENABLED)){
                settings.put(ModSettings.AUTO_ENABLED, true);
            }
            settings.save();
            suppressed = false;
            lastAttempt = 0L;
            retries = 0;
            gaveUp = false;
            debug("加入失败（" + host + ":" + port + "），按设置仍将自动进服/重试");
        }else{
            // 默认：加入失败不开启自动进服，也暂停之前可能存在的重连，避免对满人服反复重连。
            suppressed = true;
            debug("加入失败，未开启自动进服（可在设置里开启「加入失败时仍自动进服」）");
        }
    }

    /** 进入服务器即开启（除非网络层已关闭）；手动退出会关闭，下次进服再开。 */
    private void enableOnJoin(){
        if(!settings.bool(ModSettings.AUTO_ENABLED, ModSettings.DEF_AUTO_ENABLED)){
            settings.put(ModSettings.AUTO_ENABLED, true);
            settings.save();
        }
    }

    /**
     * 读取当前尝试连接的服务器地址：优先底层 TCP 远端地址，其次 JoinDialog 的 lastIp/lastPort。
     * 返回 {host, port字符串}，读不到返回 null。
     */
    private String[] readAddress(){
        try{
            String host = null;
            int port = 0;

            Object provider = Reflect.get(Vars.net, "provider");
            Object client = provider == null ? null : Reflect.get(provider, "client");
            if(client instanceof Connection){
                SocketAddress address = ((Connection)client).getRemoteAddressTCP();
                if(address instanceof InetSocketAddress){
                    InetSocketAddress tcp = (InetSocketAddress)address;
                    host = tcp.getAddress() == null ? tcp.getHostString() : tcp.getAddress().getHostAddress();
                    port = tcp.getPort();
                }
            }

            if((host == null || host.isEmpty() || port <= 0) && Vars.ui != null && Vars.ui.join != null){
                Object ip = Reflect.get(Vars.ui.join, "lastIp");
                Object p = Reflect.get(Vars.ui.join, "lastPort");
                if(ip instanceof String && p instanceof Integer && (Integer)p > 0){
                    String[] hp = splitAddress((String)ip);
                    if(!hp[0].isEmpty()){
                        host = hp[0];
                        port = (Integer)p;
                        int hpPort = parseInt(hp[1], -1);
                        if(hpPort > 0) port = hpPort;
                    }
                }
            }

            if(host == null || host.isEmpty() || port <= 0) return null;
            return new String[]{host, String.valueOf(port)};
        }catch(Throwable ignored){
            return null;
        }
    }

    /**
     * 记录当前服务器：优先底层连接的真实远端地址，其次 JoinDialog 的 lastIp/lastPort。
     * @param keepOnMissing 读不到地址时是否保留旧目标（重连成功时用 true，避免把目标清空）
     */
    private void captureCurrentServer(boolean keepOnMissing){
        String[] address = readAddress();
        if(address == null){
            if(keepOnMissing) return;
            activeHost = null;
            activePort = 0;
            return;
        }
        activeHost = address[0];
        activePort = parseInt(address[1], 0);
        settings.put(ModSettings.LAST_HOST, activeHost);
        settings.put(ModSettings.LAST_PORT, activePort);
        settings.save();
    }

    /** 加入尝试过程中记录目标地址；不要覆盖 activeHost，等确认失败后再决定。 */
    private void captureAttemptedServer(){
        String[] address = readAddress();
        if(address == null) return;
        joinHost = address[0];
        joinPort = parseInt(address[1], 0);
    }

    private void connect(){
        if(activeHost == null || activePort <= 0) return;

        retries++;
        lastAttempt = Time.millis();
        attemptActive = true;
        debug("正在重连 @:@ ...（第 " + retries + " 次）", activeHost, activePort);

        try{
            Vars.logic.reset();
            Vars.net.reset();
            Vars.netClient.beginConnecting();
            Vars.net.connect(activeHost, activePort, new Runnable(){
                @Override
                public void run(){
                    debug("连接请求已建立 TCP，等待服务器数据");
                }
            });
        }catch(Throwable t){
            attemptActive = false;
            Log.err(NetCleanMod.TAG + "连接调用异常", t);
        }
    }

    /** 只处理明确的 host:port / [ipv6]:port，避免把 IPv6 地址拆坏。 */
    static String[] splitAddress(String raw){
        String value = raw == null ? "" : raw.trim();
        if(value.startsWith("[")){
            int close = value.indexOf(']');
            if(close > 0){
                String host = value.substring(1, close);
                if(value.length() > close + 2 && value.charAt(close + 1) == ':'){
                    return new String[]{host, value.substring(close + 2)};
                }
                return new String[]{host, ""};
            }
        }

        int colon = value.lastIndexOf(':');
        if(colon > 0 && colon == value.indexOf(':') && colon < value.length() - 1){
            String port = value.substring(colon + 1);
            if(isDigits(port)) return new String[]{value.substring(0, colon), port};
        }
        return new String[]{value, ""};
    }

    private static boolean isDigits(String s){
        if(s == null || s.isEmpty()) return false;
        for(int i = 0; i < s.length(); i++){
            if(!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private static int parseInt(String s, int def){
        try{
            return Integer.parseInt(s.trim());
        }catch(Throwable t){
            return def;
        }
    }

    /** 当前记录的服务器地址（给命令/状态用），没有则返回空串。 */
    String activeAddress(){
        return activeHost == null || activeHost.isEmpty() || activePort <= 0
            ? "" : activeHost + ":" + activePort;
    }

    private void debug(String message, Object... args){
        if(settings != null && settings.debug()){
            Log.info(NetCleanMod.TAG + message, args);
        }
    }

    String statusText(){
        if(Vars.net == null || Vars.netClient == null) return "未就绪";
        if(Vars.net.server()) return "自己开服，已跳过";
        if(suppressed) return "已暂停（手动退出 / 被踢 / 加入失败）";
        if(Vars.net.active() && Vars.net.client()){
            return Vars.netClient.isConnecting() ? "正在连接…" : "在线";
        }
        if(activeHost != null && settings.bool(ModSettings.AUTO_ENABLED, true)){
            return "等待重连 " + activeHost + ":" + activePort + "（已重试 " + retries + " 次）";
        }
        return "进入服务器后自动开启";
    }
}
