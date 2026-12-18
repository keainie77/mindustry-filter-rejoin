package netclean;

import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.gen.MenuBuilderCallPacket;
import mindustry.gen.MenuBuilderUpdateCallPacket;
import mindustry.ui.builder.UiBuilder;
import mindustry.ui.builder.UiBuilder.NodeBuilder;

import java.io.*;

public class PopupUpdateTest{
    static final String TEST_RULES =
        "欢迎.*来到\n" +
        "Welcome to this Server\n" +
        "title:^\\s*投票\\s*$\n" +
        "content:.*发起.*投票.*";
    static final String TEST_WHITELIST =
        "title:^Help\n" +
        "title:^帮助中心\n" +
        "title:^Rules For";

    static byte[] bytes(MenuBuilderCallPacket p) throws Exception{
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Writes w = new Writes(new DataOutputStream(out)); p.write(w); w.close(); return out.toByteArray();
    }
    static byte[] bytes(MenuBuilderUpdateCallPacket p) throws Exception{
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Writes w = new Writes(new DataOutputStream(out)); p.write(w); w.close(); return out.toByteArray();
    }
    static MenuBuilderCallPacket menu(int id, String title, NodeBuilder<?> ui) throws Exception{
        MenuBuilderCallPacket p = new MenuBuilderCallPacket(); p.id=id; p.token=1; p.title=title; p.builder=ui;
        byte[] b=bytes(p); MenuBuilderCallPacket r=new MenuBuilderCallPacket();
        r.read(new Reads(new DataInputStream(new ByteArrayInputStream(b))), b.length); return r;
    }
    static MenuBuilderUpdateCallPacket update(int id, String tableId, NodeBuilder<?> ui) throws Exception{
        MenuBuilderUpdateCallPacket p = new MenuBuilderUpdateCallPacket(); p.id=id; p.tableId=tableId; p.builder=ui;
        byte[] b=bytes(p); MenuBuilderUpdateCallPacket r=new MenuBuilderUpdateCallPacket();
        r.read(new Reads(new DataInputStream(new ByteArrayInputStream(b))), b.length); return r;
    }
    static int fail;
    static void check(String n, boolean got, boolean exp){ System.out.println((got==exp?"ok   ":"FAIL ")+n+" -> "+got); if(got!=exp) fail++; }

    public static void main(String[] a) throws Exception{
        ModSettings s = new ModSettings();
        PopupRules r = new PopupRules(); r.setRules(TEST_RULES); r.setWhitelist(TEST_WHITELIST);
        PopupFilter f = new PopupFilter(s, r);

        NodeBuilder<?> welcome = UiBuilder.table().add(UiBuilder.label("欢迎来到本服务器")).add(UiBuilder.button("关闭"));
        NodeBuilder<?> help = UiBuilder.table().add(UiBuilder.label("Help: /")).add(UiBuilder.button("返回"));

        check("initial welcome blocked", f.shouldDrop(menu(9, null, welcome)), true);
        check("update of blocked id", f.shouldDrop(update(9, "x", help)), true);
        check("new menu same id allowed", f.shouldDrop(menu(9, "Help: /", help)), false);
        check("update of allowed id", f.shouldDrop(update(9, "x", help)), false);

        System.out.println(fail==0 ? "UPDATE TEST PASS" : "UPDATE TEST FAIL "+fail);
        if(fail!=0) System.exit(1);
    }
}
