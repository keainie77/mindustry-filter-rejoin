package netclean;

import arc.struct.IntSet;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.Strings;
import arc.util.io.Reads;
import mindustry.gen.AnnounceCallPacket;
import mindustry.gen.ClientPacketReliableCallPacket;
import mindustry.gen.ClientPacketUnreliableCallPacket;
import mindustry.gen.InfoMessageCallPacket;
import mindustry.gen.KickCallPacket;
import mindustry.gen.KickCallPacket2;
import mindustry.gen.MenuBuilderCallPacket;
import mindustry.gen.MenuBuilderUpdateCallPacket;
import mindustry.io.TypeIO;
import mindustry.ui.builder.UiBuilder.NodeBuilder;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 服务器弹窗过滤。
 *
 * 关键：Mindustry 160 的服务器复杂菜单走官方 MenuBuilder 协议
 * （MenuBuilderCallPacket / MenuBuilderUpdateCallPacket），标题、正文、按钮全部在包里。
 * 我们在网络线程解析这个包，按规则命中就整包丢弃——客户端根本不会创建 Dialog，
 * 因此是真正的「完全不显示」，不需要 UI 扫描。
 *
 * 同时处理原生的 InfoMessageCallPacket / AnnounceCallPacket。
 */
class PopupFilter implements PacketDropFilter{
    private final ModSettings settings;
    private final PopupRules rules;
    private final AtomicInteger blocked = new AtomicInteger();
    private final IntSet suppressedMenus = new IntSet();

    private final Map<Class<?>, Field> dataFields = new HashMap<Class<?>, Field>();
    private final MenuParser parser = new MenuParser();

    PopupFilter(ModSettings settings, PopupRules rules){
        this.settings = settings;
        this.rules = rules;
    }

    @Override
    public boolean shouldDrop(Object packet){
        if(packet == null) return false;

        // 先记录被踢，供 AutoJoin 区分「被踢」和「网络掉线」；不要丢弃 Kick 包
        if(isKick(packet)){
            NetCleanMod mod = NetCleanMod.get();
            if(mod != null) mod.notifyKicked();
            return false;
        }

        if(!settings.bool(ModSettings.POPUP_ENABLED, true)) return false;

        try{
            if(packet instanceof InfoMessageCallPacket){
                return dropNative(packet, "info");
            }
            if(packet instanceof AnnounceCallPacket){
                return dropNative(packet, "announce");
            }
            if(packet instanceof MenuBuilderCallPacket){
                return dropMenu(packet);
            }
            if(packet instanceof MenuBuilderUpdateCallPacket){
                return dropMenuUpdate(packet);
            }
            if(settings.debug()
                && (packet instanceof ClientPacketReliableCallPacket || packet instanceof ClientPacketUnreliableCallPacket)){
                debugCustom(packet);
            }
        }catch(Throwable t){
            if(settings.debug()){
                Log.err(NetCleanMod.TAG + "弹窗包解析失败（已放行）", t);
            }
        }
        return false;
    }

    private boolean isKick(Object packet){
        return packet instanceof KickCallPacket || packet instanceof KickCallPacket2;
    }

    private boolean dropNative(Object packet, String type){
        if(!settings.bool(ModSettings.POPUP_NATIVE, true)) return false;
        String message = firstString(packet);
        if(message == null || message.isEmpty()) return false;

        if(rules.blocked(type, "", message, "")){
            countAndLog(type, "", message, "");
            return true;
        }
        return false;
    }

    private boolean dropMenu(Object packet){
        if(!settings.bool(ModSettings.POPUP_MENU, true)) return false;

        MenuData data = parseMenu(packet);
        if(data == null) return false;

        // 新菜单可能复用 id：先清除旧标记
        suppressedMenus.remove(data.id);

        boolean hit = rules.blocked("menu", data.title, data.contentText(), data.buttonsText());
        debugMenu("menu", data, hit);
        if(hit){
            suppressedMenus.add(data.id);
            countAndLog("menu", data.title, data.contentText(), data.buttonsText());
            return true;
        }
        return false;
    }

    private boolean dropMenuUpdate(Object packet){
        if(!settings.bool(ModSettings.POPUP_MENU, true)) return false;

        MenuData data = parseMenuUpdate(packet);
        if(data == null) return false;

        // 初始菜单已经被丢弃，后续更新也必须丢弃，避免客户端收到半截数据
        if(suppressedMenus.contains(data.id)){
            debugMenu("menu-update(suppressed)", data, true);
            return true;
        }

        boolean hit = rules.blocked("menu", "", data.contentText(), data.buttonsText());
        debugMenu("menu-update", data, hit);
        if(hit){
            suppressedMenus.add(data.id);
            countAndLog("menu", "", data.contentText(), data.buttonsText());
            return true;
        }
        return false;
    }

    private void countAndLog(String type, String title, String content, String buttons){
        int n = blocked.incrementAndGet();
        // 默认不刷控制台；需要排查时在设置里打开「调试日志」
        if(settings.debug()){
            Log.info(NetCleanMod.TAG + "已丢弃服务器弹窗（" + type + "，累计 " + n + "）："
                + shorten(Strings.stripColors(title)) + " | "
                + shorten(Strings.stripColors(content)) + " | "
                + shorten(Strings.stripColors(buttons)));
        }
    }

    /** 只记录不丢弃：如果某个弹窗不是 MenuBuilder，可以用它定位包类型。 */
    private void debugCustom(Object packet){
        try{
            Reads r = reads(packet);
            if(r == null) return;
            String type = TypeIO.readString(r);
            String contents = TypeIO.readString(r);
            Log.info(NetCleanMod.TAG + "[popup:custom] type=" + shorten(type) + " contents=" + shorten(contents));
        }catch(Throwable t){
            // 二进制/非文本自定义包，忽略
        }
    }

    private void debugMenu(String kind, MenuData data, boolean hit){
        if(!settings.debug()) return;
        Log.info(NetCleanMod.TAG + "[popup:" + kind + (hit ? " HIT" : "") + "] title="
            + shorten(data.title) + " buttons=" + shorten(data.buttonsText())
            + " content=" + shorten(data.contentText()));
    }

    @Override
    public int blockedCount(){
        return blocked.get();
    }

    @Override
    public String mode(){
        boolean e = settings.bool(ModSettings.POPUP_ENABLED, true);
        boolean n = settings.bool(ModSettings.POPUP_NATIVE, true);
        boolean m = settings.bool(ModSettings.POPUP_MENU, true);
        if(!e) return "off";
        return (m ? "menu" : "") + (n ? (m ? "+native" : "native") : "");
    }

    // ------------------------------------------------------------------
    // 数据包解析
    // ------------------------------------------------------------------

    private Field dataField(Class<?> type){
        Field f = dataFields.get(type);
        if(f != null) return f;
        try{
            f = type.getDeclaredField("DATA");
            f.setAccessible(true);
            dataFields.put(type, f);
            return f;
        }catch(Throwable t){
            dataFields.put(type, null);
            return null;
        }
    }

    private byte[] data(Object packet){
        Field f = dataField(packet.getClass());
        if(f == null) return null;
        try{
            return (byte[])f.get(packet);
        }catch(Throwable t){
            return null;
        }
    }

    private Reads reads(Object packet){
        byte[] data = data(packet);
        if(data == null || data.length == 0) return null;
        return new Reads(new DataInputStream(new ByteArrayInputStream(data)));
    }

    private String firstString(Object packet){
        Reads r = reads(packet);
        if(r == null) return null;
        try{
            return TypeIO.readString(r);
        }catch(Throwable t){
            return null;
        }
    }

    private MenuData parseMenu(Object packet){
        Reads r = reads(packet);
        if(r == null) return null;
        try{
            MenuData data = new MenuData();
            data.id = r.i();
            r.l(); // token
            data.title = TypeIO.readString(r);
            r.bool(); // hideOnClick
            r.bool(); // hidePrevious
            r.bool(); // fillScreen
            NodeBuilder<?> node = TypeIO.readUiBuilder(r);
            parser.extract(node, data);
            parser.fillTitle(data);
            return data;
        }catch(Throwable t){
            if(settings.debug()){
                Log.err(NetCleanMod.TAG + "MenuBuilder 包解析失败（已放行）", t);
            }
            return null;
        }
    }

    private MenuData parseMenuUpdate(Object packet){
        Reads r = reads(packet);
        if(r == null) return null;
        try{
            MenuData data = new MenuData();
            data.id = r.i();
            TypeIO.readString(r); // tableId
            NodeBuilder<?> node = TypeIO.readUiBuilder(r);
            parser.extract(node, data);
            return data;
        }catch(Throwable t){
            if(settings.debug()){
                Log.err(NetCleanMod.TAG + "MenuBuilderUpdate 包解析失败（已放行）", t);
            }
            return null;
        }
    }

    static final class MenuData{
        int id;
        String title = "";
        final StringBuilder content = new StringBuilder();
        final StringBuilder buttons = new StringBuilder();
        String contentText(){
            return content.toString();
        }
        String buttonsText(){
            return buttons.toString();
        }
    }

    /** 反射遍历 UiBuilder.NodeBuilder，收集 label/field/check 的正文和 button 的文本。 */
    static final class MenuParser{
        private final Field nodeType;
        private final Field nodeEntries;
        private final Field entryKey;
        private final Field entryValue;

        MenuParser(){
            try{
                nodeType = NodeBuilder.class.getDeclaredField("type");
                nodeEntries = NodeBuilder.class.getDeclaredField("entries");
                nodeType.setAccessible(true);
                nodeEntries.setAccessible(true);

                Class<?> entry = Class.forName("mindustry.ui.builder.UiBuilder$Entry");
                entryKey = entry.getDeclaredField("key");
                entryValue = entry.getDeclaredField("value");
                entryKey.setAccessible(true);
                entryValue.setAccessible(true);
            }catch(Throwable t){
                throw new RuntimeException("无法反射 UiBuilder.NodeBuilder", t);
            }
        }

        void extract(NodeBuilder<?> node, MenuData data){
            walk(node, data, 0);
        }

        private void walk(NodeBuilder<?> node, MenuData data, int depth){
            if(node == null || depth > 64) return;
            try{
                Object type = nodeType.get(node);
                String typeName = String.valueOf(type);
                Seq<?> entries = (Seq<?>)nodeEntries.get(node);
                if(entries == null) return;

                for(int i = 0; i < entries.size; i++){
                    Object entry = entries.get(i);
                    Object key = entryKey.get(entry);
                    Object value = entryValue.get(entry);

                    if(value instanceof NodeBuilder){
                        walk((NodeBuilder<?>)value, data, depth + 1);
                    }else if("text".equals(String.valueOf(key)) && value instanceof String){
                        if(typeName.contains("button")){
                            data.buttons.append((String)value).append('\n');
                        }else{
                            data.content.append((String)value).append('\n');
                        }
                    }
                }
            }catch(Throwable t){
                // 单个节点解析失败不影响其它节点
            }
        }

        /** 自定义菜单的标题常直接写成正文第一行；title 为空时用它参与 title: 规则。 */
        void fillTitle(MenuData data){
            if(data.title != null && !data.title.trim().isEmpty()) return;
            String content = data.content.toString();
            int nl = content.indexOf('\n');
            String first = (nl < 0 ? content : content.substring(0, nl)).trim();
            if(!first.isEmpty()) data.title = first;
        }
    }

    private static String shorten(String s){
        if(s == null) return "";
        s = s.replace('\n', ' ').trim();
        return s.length() <= 100 ? s : s.substring(0, 100) + "...";
    }
}
