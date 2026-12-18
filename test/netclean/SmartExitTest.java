package netclean;

import arc.Core;
import arc.mock.MockSettings;
import mindustry.Vars;
import mindustry.core.GameState;
import mindustry.core.NetClient;
import mindustry.game.EventType.StateChangeEvent;
import mindustry.net.ArcNetProvider;
import mindustry.net.Net;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 手动退出 / 网络掉线 / 被踢 / 加入失败 的分类测试。
 * 注意：手动退出不再看 NetClient.quiet，而是看 StateChangeEvent 那一刻暂停菜单是否显示。
 * 这里通过覆盖 AutoJoin.isPausedMenuShown() 来模拟，不依赖 UI。
 */
public class SmartExitTest{
    static int fail;
    static void check(String n, boolean got, boolean exp){
        System.out.println((got == exp ? "ok   " : "FAIL ") + n + " -> " + got);
        if(got != exp) fail++;
    }
    static Field field(Class<?> c, String name) throws Exception{
        Field f = c.getDeclaredField(name); f.setAccessible(true); return f;
    }
    public static void main(String[] a) throws Exception{
        Core.settings = new MockSettings();
        Vars.net = new Net(new ArcNetProvider());
        Vars.netClient = new NetClient();

        ModSettings s = new ModSettings();
        s.migrate(null, null);

        final boolean[] paused = {false};
        AutoJoin aj = new AutoJoin(s){
            @Override
            boolean isPausedMenuShown(){
                return paused[0];
            }
        };
        Field wasOnline = field(AutoJoin.class, "wasOnline");
        Field suppressed = field(AutoJoin.class, "suppressed");
        Method onState = AutoJoin.class.getDeclaredMethod("onStateChange", StateChangeEvent.class);
        onState.setAccessible(true);
        Field quiet = field(NetClient.class, "quiet");
        Method onJoinFailed = AutoJoin.class.getDeclaredMethod("onJoinFailed", String.class, int.class);
        onJoinFailed.setAccessible(true);
        Field activeHost = field(AutoJoin.class, "activeHost");
        Field activePort = field(AutoJoin.class, "activePort");

        StateChangeEvent ev = new StateChangeEvent(GameState.State.playing, GameState.State.menu);

        // 手动退出：暂停菜单仍在显示 -> 暂停并关闭自动进服
        paused[0] = true; wasOnline.setBoolean(aj, true); suppressed.setBoolean(aj, false);
        onState.invoke(aj, ev);
        check("manual exit suppressed", suppressed.getBoolean(aj), true);
        check("manual exit disables setting", s.bool(ModSettings.AUTO_ENABLED, true), false);

        // 网络掉线：游戏把 quiet 设为 true，但暂停菜单没显示 -> 仍然应当重连
        paused[0] = false;
        s.put(ModSettings.AUTO_ENABLED, true);
        wasOnline.setBoolean(aj, true); suppressed.setBoolean(aj, false); quiet.setBoolean(Vars.netClient, true);
        onState.invoke(aj, ev);
        check("network drop with quiet=true not suppressed", suppressed.getBoolean(aj), false);

        // 被踢：kick 标记优先 -> 默认暂停，但总开关保持开启
        s.put(ModSettings.AUTO_ENABLED, true);
        wasOnline.setBoolean(aj, true); suppressed.setBoolean(aj, false);
        aj.notifyKicked();
        onState.invoke(aj, ev);
        check("kick suppressed", suppressed.getBoolean(aj), true);
        check("kick keeps setting on", s.bool(ModSettings.AUTO_ENABLED, false), true);

        // 被踢但设置允许重连 -> 不暂停
        s.put(ModSettings.AUTO_RECONNECT_KICK, true);
        wasOnline.setBoolean(aj, true); suppressed.setBoolean(aj, false);
        aj.notifyKicked();
        onState.invoke(aj, ev);
        check("kick reconnect allowed", suppressed.getBoolean(aj), false);

        // 手动退出但关闭“退出后禁用” -> 只暂停，总开关不变
        s.put(ModSettings.AUTO_RECONNECT_KICK, false);
        s.put(ModSettings.AUTO_DISABLE_ON_MANUAL_EXIT, false);
        s.put(ModSettings.AUTO_ENABLED, true);
        paused[0] = true;
        wasOnline.setBoolean(aj, true); suppressed.setBoolean(aj, false);
        onState.invoke(aj, ev);
        check("manual pause only", suppressed.getBoolean(aj), true);
        check("manual keeps setting", s.bool(ModSettings.AUTO_ENABLED, false), true);

        // 关闭智能退出 -> 永远不暂停
        paused[0] = false;
        s.put(ModSettings.AUTO_SMART_EXIT, false);
        s.put(ModSettings.AUTO_ENABLED, true);
        wasOnline.setBoolean(aj, true); suppressed.setBoolean(aj, false);
        onState.invoke(aj, ev);
        check("smart exit off", suppressed.getBoolean(aj), false);

        // 加入失败（满人 / 连接关闭）：默认不开启自动进服，也不记录目标
        s.put(ModSettings.AUTO_SMART_EXIT, true);
        s.put(ModSettings.AUTO_ENABLED, true);
        s.put(ModSettings.AUTO_RETRY_JOIN_FAIL, false);
        suppressed.setBoolean(aj, false);
        activeHost.set(aj, null); activePort.setInt(aj, 0);
        onJoinFailed.invoke(aj, "1.2.3.4", 6567);
        check("join fail default suppressed", suppressed.getBoolean(aj), true);
        check("join fail default no target", activeHost.get(aj) == null, true);
        check("join fail default keeps setting", s.bool(ModSettings.AUTO_ENABLED, false), true);

        // 加入失败但开启“加入失败时仍自动进服”：记录目标并保持可重试
        s.put(ModSettings.AUTO_RETRY_JOIN_FAIL, true);
        suppressed.setBoolean(aj, true);
        onJoinFailed.invoke(aj, "1.2.3.4", 6567);
        check("join fail retry not suppressed", suppressed.getBoolean(aj), false);
        check("join fail retry target", "1.2.3.4".equals(activeHost.get(aj)), true);
        check("join fail retry port", activePort.getInt(aj) == 6567, true);

        System.out.println(fail == 0 ? "SMART EXIT TEST PASS" : "SMART EXIT TEST FAIL " + fail);
        if(fail != 0) System.exit(1);
    }
}
