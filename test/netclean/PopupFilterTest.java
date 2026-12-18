package netclean;

import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.gen.AnnounceCallPacket;
import mindustry.gen.InfoMessageCallPacket;
import mindustry.gen.MenuBuilderCallPacket;
import mindustry.ui.builder.UiBuilder;
import mindustry.ui.builder.UiBuilder.NodeBuilder;

import java.io.*;

public class PopupFilterTest{
    static final String TEST_RULES =
        "欢迎.*来到\n" +
        "Welcome to this Server\n" +
        "title:^\\s*投票\\s*$\n" +
        "content:.*发起.*投票.*";
    static final String TEST_WHITELIST =
        "title:^Help\n" +
        "title:^帮助中心\n" +
        "title:^Rules For";

    static byte[] write(MenuBuilderCallPacket p) throws Exception{
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Writes w = new Writes(new DataOutputStream(out));
        p.write(w); w.close();
        return out.toByteArray();
    }
    static MenuBuilderCallPacket menu(int id, String title, NodeBuilder<?> ui) throws Exception{
        MenuBuilderCallPacket p = new MenuBuilderCallPacket();
        p.id = id; p.token = 1L; p.title = title; p.hideOnClick = true; p.hidePrevious = true; p.fillScreen = true; p.builder = ui;
        byte[] b = write(p);
        MenuBuilderCallPacket r = new MenuBuilderCallPacket();
        r.read(new Reads(new DataInputStream(new ByteArrayInputStream(b))), b.length);
        return r;
    }
    static InfoMessageCallPacket info(String msg) throws Exception{
        InfoMessageCallPacket p = new InfoMessageCallPacket();
        p.message = msg;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Writes w = new Writes(new DataOutputStream(out));
        p.write(w); w.close();
        byte[] b = out.toByteArray();
        InfoMessageCallPacket r = new InfoMessageCallPacket();
        r.read(new Reads(new DataInputStream(new ByteArrayInputStream(b))), b.length);
        return r;
    }
    static AnnounceCallPacket announce(String msg) throws Exception{
        AnnounceCallPacket p = new AnnounceCallPacket();
        p.message = msg;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Writes w = new Writes(new DataOutputStream(out));
        p.write(w); w.close();
        byte[] b = out.toByteArray();
        AnnounceCallPacket r = new AnnounceCallPacket();
        r.read(new Reads(new DataInputStream(new ByteArrayInputStream(b))), b.length);
        return r;
    }
    static void check(String name, boolean got, boolean expected){
        System.out.println((got == expected ? "ok   " : "FAIL ") + name + " -> " + got + " expected " + expected);
        if(got != expected) failures++;
    }
    static int failures = 0;

    public static void main(String[] a) throws Exception{
        ModSettings settings = new ModSettings();
        PopupRules rules = new PopupRules();
        rules.setRules(TEST_RULES);
        rules.setWhitelist(TEST_WHITELIST);
        PopupFilter f = new PopupFilter(settings, rules);

        NodeBuilder<?> welcome = UiBuilder.table()
            .add(UiBuilder.label("Welcome to this Server"))
            .add(UiBuilder.label("欢迎[游客]七七~lacs来到本服务器"))
            .add(UiBuilder.button("确定"));
        check("welcome menu", f.shouldDrop(menu(1, "Welcome to this Server", welcome)), true);

        NodeBuilder<?> welcome2 = UiBuilder.table()
            .add(UiBuilder.label("欢迎[未登录]七七~lacs来到幽柠之境"))
            .add(UiBuilder.label("玩家守则(简)"))
            .add(UiBuilder.button("加入服务器群"))
            .add(UiBuilder.button("关闭"));
        check("welcome menu (no title packet)", f.shouldDrop(menu(2, null, welcome2)), true);

        NodeBuilder<?> help = UiBuilder.table()
            .add(UiBuilder.label("点击选项将直接执行指令"))
            .add(UiBuilder.button("/help(帮助)"))
            .add(UiBuilder.button("->"));
        check("help menu", f.shouldDrop(menu(3, "Help: /", help)), false);

        NodeBuilder<?> help2 = UiBuilder.table()
            .add(UiBuilder.label("点击下方指令即可快捷执行"))
            .add(UiBuilder.button("/godpatches 投票开启/关闭神秘补丁"))
            .add(UiBuilder.button("返回"));
        check("help center menu", f.shouldDrop(menu(4, "帮助中心 //", help2)), false);

        NodeBuilder<?> rulesMenu = UiBuilder.table()
            .add(UiBuilder.label("Rules For >III> FISH servers"))
            .add(UiBuilder.label("#1: No griefing."))
            .add(UiBuilder.button("I agree to abide by these rules"));
        check("rules menu", f.shouldDrop(menu(5, "Rules For >III> FISH servers", rulesMenu)), false);

        NodeBuilder<?> vote = UiBuilder.table()
            .add(UiBuilder.label("[游客]七七~lacs 发起投降投票"))
            .add(UiBuilder.button("赞成"))
            .add(UiBuilder.button("中立"))
            .add(UiBuilder.button("反对"))
            .add(UiBuilder.button("待定"));
        check("vote menu", f.shouldDrop(menu(6, "投票", vote)), true);

        check("infoMessage welcome", f.shouldDrop(info("[sky]欢迎[游客]七七来到本服务器")), true);
        check("infoMessage normal", f.shouldDrop(info("[green]服务器将在 5 分钟后重启")), false);
        check("announce welcome", f.shouldDrop(announce("欢迎来到本服务器")), true);
        check("announce normal", f.shouldDrop(announce("请勿刷屏")), false);

        System.out.println("blocked=" + f.blockedCount());
        System.out.println(failures == 0 ? "POPUP TEST PASS" : "POPUP TEST FAIL " + failures);
        if(failures != 0) System.exit(1);
    }
}
