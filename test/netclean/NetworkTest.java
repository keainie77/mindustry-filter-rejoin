package netclean;

import arc.net.Connection;
import arc.net.NetListener;
import arc.util.Reflect;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.gen.InfoMessageCallPacket;
import mindustry.gen.MenuBuilderCallPacket;
import mindustry.gen.SendMessageCallPacket;
import mindustry.net.ArcNetProvider;
import mindustry.net.Net;
import mindustry.ui.builder.UiBuilder;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

public class NetworkTest{
    static final String TEST_RULES =
        "欢迎.*来到\n" +
        "Welcome to this Server\n" +
        "title:^\\s*投票\\s*$\n" +
        "content:.*发起.*投票.*";
    static final String TEST_WHITELIST =
        "title:^Help\n" +
        "title:^帮助中心\n" +
        "title:^Rules For";

    static byte[] write(SendMessageCallPacket p) throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream(); Writes w=new Writes(new DataOutputStream(o)); p.write(w); w.close(); return o.toByteArray();
    }
    static byte[] write(InfoMessageCallPacket p) throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream(); Writes w=new Writes(new DataOutputStream(o)); p.write(w); w.close(); return o.toByteArray();
    }
    static byte[] write(MenuBuilderCallPacket p) throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream(); Writes w=new Writes(new DataOutputStream(o)); p.write(w); w.close(); return o.toByteArray();
    }
    static SendMessageCallPacket chat(String msg) throws Exception{
        SendMessageCallPacket p=new SendMessageCallPacket(); p.message=msg;
        byte[] b=write(p); SendMessageCallPacket r=new SendMessageCallPacket();
        r.read(new Reads(new DataInputStream(new ByteArrayInputStream(b))), b.length); return r;
    }
    static InfoMessageCallPacket info(String msg) throws Exception{
        InfoMessageCallPacket p=new InfoMessageCallPacket(); p.message=msg;
        byte[] b=write(p); InfoMessageCallPacket r=new InfoMessageCallPacket();
        r.read(new Reads(new DataInputStream(new ByteArrayInputStream(b))), b.length); return r;
    }
    static MenuBuilderCallPacket menu() throws Exception{
        MenuBuilderCallPacket p=new MenuBuilderCallPacket(); p.id=1; p.title="Welcome to this Server";
        p.builder=UiBuilder.table().add(UiBuilder.label("欢迎来到本服务器")).add(UiBuilder.button("关闭"));
        byte[] b=write(p); MenuBuilderCallPacket r=new MenuBuilderCallPacket();
        r.read(new Reads(new DataInputStream(new ByteArrayInputStream(b))), b.length); return r;
    }
    public static void main(String[] a) throws Exception{
        ArcNetProvider provider = new ArcNetProvider();
        Net net = new Net(provider);
        Vars.net = net;
        Connection client = Reflect.get(provider, "client");
        NetListener[] before = Reflect.get(Connection.class, client, "listeners");
        client.removeListener(before[0]);

        final List<Object> got = new ArrayList<Object>();
        client.addListener(new NetListener(){
            public void received(Connection c, Object o){ got.add(o); }
        });

        ModSettings settings = new ModSettings();
        FilterRules chatRules = new FilterRules("\\[YELLOW\\]在线奖励");
        PopupRules popupRules = new PopupRules();
        popupRules.setRules(TEST_RULES);
        popupRules.setWhitelist(TEST_WHITELIST);
        PopupFilter popup = new PopupFilter(settings, popupRules);
        ChatFilter filter = new ChatFilter(settings, chatRules, popup);
        filter.install();
        System.out.println("mode=" + filter.mode());

        NetListener wrapper = Reflect.<NetListener[]>get(Connection.class, client, "listeners")[0];
        wrapper.received(client, menu());
        System.out.println("menu delivered=" + got.size() + " popupBlocked=" + popup.blockedCount());
        wrapper.received(client, info("[sky]欢迎来到本服务器"));
        System.out.println("info delivered=" + got.size() + " popupBlocked=" + popup.blockedCount());
        wrapper.received(client, chat("[YELLOW]在线奖励 +100"));
        System.out.println("chat blocked delivered=" + got.size() + " chatBlocked=" + filter.blockedCount());
        wrapper.received(client, chat("[white]hello"));
        System.out.println("chat allowed delivered=" + got.size() + " chatBlocked=" + filter.blockedCount());

        boolean ok = got.size()==1 && popup.blockedCount()==2 && filter.blockedCount()==1;
        System.out.println(ok ? "NETWORK TEST PASS" : "NETWORK TEST FAIL");
        if(!ok) System.exit(1);
    }
}
