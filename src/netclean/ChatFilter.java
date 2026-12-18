package netclean;

import arc.Events;
import arc.func.Cons;
import arc.net.Connection;
import arc.net.DcReason;
import arc.net.NetListener;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.Reflect;
import arc.util.Time;
import arc.util.io.Reads;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.io.TypeIO;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 聊天过滤 + 网络层统一拦截入口。
 *
 * 在 Arc Client.listeners 外面包一层，网络线程收到包时：
 *   1. 先交给 PopupFilter：MenuBuilder / infoMessage / announce 命中就整包丢弃；
 *   2. 再处理 SendMessageCallPacket* 聊天消息；
 *   3. 最后才交给 Mindustry 原监听器（post 到主线程）。
 *
 * 因为丢包发生在 post 之前，命中的弹窗和聊天都不会进入 UI，不会闪现。
 *
 * AI 维护提示：
 *  - 这个类运行在网络线程；只能读 packet 的 DATA 字节（懒反序列化，字段此时还为 null），
 *    绝不能调用 handled()，也不要动 Packet 的静态共享缓冲；
 *  - 聊天包 matcher 在 PacketMatcher 里，弹窗逻辑在 PopupFilter；Kick 包绝不能丢（AutoJoin 要用）；
 *  - listener 注入失败时才退回 handler / sweep 模式，sweep 会闪现；
 *  - 运行期提示日志一律用 settings.debug() 包一层。
 */
class ChatFilter{
    private final ModSettings settings;
    private final FilterRules rules;
    private final PacketDropFilter popup;

    private final AtomicInteger blocked = new AtomicInteger();
    private final PacketMatcher matcher;

    private String mode = "none";
    private Throwable installError;

    private Field messagesField;
    private Class<?> messagesClass;

    private float sweepTimer;
    private float hookTimer = 1f;

    ChatFilter(ModSettings settings, FilterRules rules, PacketDropFilter popup){
        this.settings = settings;
        this.rules = rules;
        this.popup = popup;
        this.matcher = PacketMatcher.create();
    }

    void install(){
        if(Vars.headless){
            mode = "off(headless)";
            return;
        }

        if(matcher != null && Vars.net != null && installListenerHook()){
            mode = "listener";
        }else if(matcher != null && Vars.net != null && installHandlerHook()){
            mode = "handler";
        }else{
            mode = "sweep";
            Log.warn(NetCleanMod.TAG + "网络层注入未成功，聊天退化为 UI 清理。原因：" + installError);
        }

        Events.run(EventType.Trigger.update, new Runnable(){
            @Override
            public void run(){
                update();
            }
        });

        if(settings.debug()) Log.info(NetCleanMod.TAG + "网络过滤已安装：聊天模式 @，弹窗模式 @", mode, popup == null ? "off" : popup.mode());
    }

    // ------------------------------------------------------------------
    // 方案一：包装 Arc Connection.listeners
    // ------------------------------------------------------------------

    private boolean installListenerHook(){
        try{
            Object provider = Reflect.get(Vars.net, "provider");
            if(provider == null) throw new IllegalStateException("Net.provider == null");

            Object client = null;
            try{
                client = Reflect.get(provider, "client");
            }catch(Throwable ignored){
            }
            if(!(client instanceof Connection)){
                Object inner = null;
                try{
                    inner = Reflect.get(provider, "provider");
                }catch(Throwable ignored){
                }
                if(inner != null) client = Reflect.get(inner, "client");
            }
            if(!(client instanceof Connection)){
                throw new IllegalStateException("找不到 arc.net.Client（provider=" + provider.getClass().getName() + "）");
            }

            Connection connection = (Connection)client;
            NetListener[] current = null;
            try{
                current = Reflect.get(Connection.class, connection, "listeners");
            }catch(Throwable ignored){
            }
            if(current == null) current = new NetListener[0];

            for(int i = 0; i < current.length; i++){
                if(current[i] instanceof FilterListener) return true;
            }

            Reflect.set(Connection.class, connection, "listeners", new NetListener[]{new FilterListener(current)});
            if(settings.debug()) Log.info(NetCleanMod.TAG + "已在网络层注入（原监听器 " + current.length + " 个）");
            return true;
        }catch(Throwable t){
            installError = t;
            Log.warn(NetCleanMod.TAG + "注入网络监听失败：" + t);
            return false;
        }
    }

    private final class FilterListener implements NetListener{
        private final NetListener[] original;

        FilterListener(NetListener[] original){
            this.original = original;
        }

        @Override
        public void connected(Connection connection){
            for(int i = 0; i < original.length; i++) original[i].connected(connection);
        }

        @Override
        public void disconnected(Connection connection, DcReason reason){
            for(int i = 0; i < original.length; i++) original[i].disconnected(connection, reason);
        }

        @Override
        public void received(Connection connection, Object object){
            boolean drop = false;
            try{
                // 弹窗优先：Kick 包会被记录但不丢弃，MenuBuilder/info/announce 命中则丢弃
                if(popup != null && popup.shouldDrop(object)){
                    drop = true;
                }else{
                    String message = matcher == null ? null : matcher.messageOf(object);
                    drop = message != null && shouldBlock(message);
                }
            }catch(Throwable t){
                Log.err(NetCleanMod.TAG + "网络包检查异常（已放行）", t);
            }
            if(drop) return;

            for(int i = 0; i < original.length; i++) original[i].received(connection, object);
        }

        @Override
        public void idle(Connection connection){
            for(int i = 0; i < original.length; i++) original[i].idle(connection);
        }
    }

    /** 别的模组可能在初始化之后才 addListener；Arc 会把它追加到数组里，绕过我们的拦截。定期重新包裹。 */
    private void refreshListenerHook(){
        if(!"listener".equals(mode) || Vars.net == null) return;
        try{
            Object provider = Reflect.get(Vars.net, "provider");
            if(provider == null) return;

            Object client = null;
            try{
                client = Reflect.get(provider, "client");
            }catch(Throwable ignored){
            }
            if(!(client instanceof Connection)){
                Object inner = null;
                try{
                    inner = Reflect.get(provider, "provider");
                }catch(Throwable ignored){
                }
                if(inner != null) client = Reflect.get(inner, "client");
            }
            if(!(client instanceof Connection)) return;

            Connection connection = (Connection)client;
            NetListener[] current = Reflect.get(Connection.class, connection, "listeners");
            if(current == null) return;
            if(current.length == 1 && current[0] instanceof FilterListener) return;

            Seq<NetListener> flat = new Seq<NetListener>();
            for(int i = 0; i < current.length; i++){
                NetListener listener = current[i];
                if(listener instanceof FilterListener){
                    NetListener[] originals = ((FilterListener)listener).original;
                    for(int j = 0; j < originals.length; j++) flat.add(originals[j]);
                }else{
                    flat.add(listener);
                }
            }

            NetListener[] array = new NetListener[flat.size];
            for(int i = 0; i < array.length; i++) array[i] = flat.get(i);
            Reflect.set(Connection.class, connection, "listeners", new NetListener[]{new FilterListener(array)});
            if(settings.debug()) Log.info(NetCleanMod.TAG + "检测到新的网络监听器，已重新包裹（共 " + array.length + " 个）");
        }catch(Throwable ignored){
        }
    }

    // ------------------------------------------------------------------
    // 方案二：覆盖 Net 的聊天包处理器（listener 失败时兜底）
    // ------------------------------------------------------------------

    private boolean installHandlerHook(){
        try{
            if(matcher == null) return false;
            if(hasExistingHandler(matcher.packet1) || hasExistingHandler(matcher.packet2)){
                Log.warn(NetCleanMod.TAG + "已有其它模组注册了聊天包处理器，跳过覆盖以避免冲突");
                return false;
            }
            registerHandler(matcher.packet1);
            registerHandler(matcher.packet2);
            if(settings.debug()) Log.info(NetCleanMod.TAG + "已通过 Net.handleClient 覆盖聊天包处理器");
            return true;
        }catch(Throwable t){
            installError = t;
            Log.warn(NetCleanMod.TAG + "覆盖聊天包处理器失败：" + t);
            return false;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean hasExistingHandler(Class<?> packetClass){
        try{
            Object value = Reflect.get(Vars.net, "clientListeners");
            if(value instanceof arc.struct.ObjectMap){
                return ((arc.struct.ObjectMap)value).containsKey(packetClass);
            }
        }catch(Throwable ignored){
        }
        return false;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void registerHandler(final Class<?> packetClass){
        Vars.net.handleClient((Class)packetClass, new Cons<Object>(){
            @Override
            public void get(Object packet){
                String message = matcher.messageOf(packet);
                if(message != null && shouldBlock(message)) return;
                matcher.originalHandle(packet);
            }
        });
    }

    // ------------------------------------------------------------------
    // 方案三：反射清理 ChatFragment.messages（聊天兜底）
    // ------------------------------------------------------------------

    private void update(){
        if(Vars.ui == null) return;

        float dt = Time.delta;

        hookTimer -= dt;
        if(hookTimer <= 0f){
            hookTimer = 1f;
            refreshListenerHook();
        }

        sweepTimer -= dt;
        if(sweepTimer <= 0f){
            sweepTimer = 0.5f;
            sweep();
        }
    }

    private void sweep(){
        if(!settings.bool(ModSettings.CHAT_ENABLED, true)) return;
        if(!settings.bool(ModSettings.CHAT_SWEEP, true)) return;

        Object fragment = Vars.ui.chatfrag;
        if(fragment == null) return;

        Field field = messagesField(fragment.getClass());
        if(field == null) return;

        Object value = null;
        try{
            value = field.get(fragment);
        }catch(Throwable t){
            messagesField = null;
            messagesClass = null;
            Log.warn(NetCleanMod.TAG + "无法读取 ChatFragment.messages，UI 清理已停用：" + t);
            return;
        }
        if(!(value instanceof Seq)) return;

        Seq<?> messages = (Seq<?>)value;
        for(int i = messages.size - 1; i >= 0; i--){
            Object item = messages.get(i);
            if(item instanceof CharSequence && shouldBlock(item.toString())){
                messages.remove(i);
            }
        }
    }

    private Field messagesField(Class<?> type){
        if(messagesField != null && messagesClass == type) return messagesField;

        Class<?> c = type;
        while(c != null && c != Object.class){
            try{
                Field f = c.getDeclaredField("messages");
                f.setAccessible(true);
                messagesField = f;
                messagesClass = type;
                return f;
            }catch(NoSuchFieldException e){
                c = c.getSuperclass();
            }catch(Throwable t){
                return null;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------

    boolean shouldBlock(String message){
        if(message == null || message.isEmpty()) return false;
        if(!settings.bool(ModSettings.CHAT_ENABLED, true)) return false;
        if(!rules.matches(message)) return false;

        int count = blocked.incrementAndGet();
        if(settings.debug()){
            Log.info(NetCleanMod.TAG + "拦截聊天 #" + count + "：" + shorten(message));
        }
        return true;
    }

    int blockedCount(){
        return blocked.get();
    }

    String mode(){
        return mode;
    }

    private static String shorten(String s){
        s = s.replace('\n', ' ').trim();
        return s.length() <= 120 ? s : s.substring(0, 120) + "...";
    }

    /**
     * 反射定位聊天数据包，并用独立 Reads 解析 DATA 里的第一个字符串，
     * 避免调用 handled() 争用 Packet 的静态缓冲。
     */
    static final class PacketMatcher{
        final Class<?> packet1;
        final Class<?> packet2;
        final Field message1;
        final Field message2;
        final Field data1;
        final Field data2;
        final Method handle1;
        final Method handle2;

        private PacketMatcher(Class<?> packet1, Class<?> packet2, Field message1, Field message2,
                              Field data1, Field data2, Method handle1, Method handle2){
            this.packet1 = packet1;
            this.packet2 = packet2;
            this.message1 = message1;
            this.message2 = message2;
            this.data1 = data1;
            this.data2 = data2;
            this.handle1 = handle1;
            this.handle2 = handle2;
        }

        static PacketMatcher create(){
            try{
                Class<?> c1 = Class.forName("mindustry.gen.SendMessageCallPacket");
                Class<?> c2 = Class.forName("mindustry.gen.SendMessageCallPacket2");
                Field d1 = c1.getDeclaredField("DATA");
                Field d2 = c2.getDeclaredField("DATA");
                d1.setAccessible(true);
                d2.setAccessible(true);
                return new PacketMatcher(
                    c1, c2,
                    c1.getField("message"),
                    c2.getField("message"),
                    d1, d2,
                    c1.getMethod("handleClient"),
                    c2.getMethod("handleClient")
                );
            }catch(Throwable t){
                Log.warn(NetCleanMod.TAG + "未找到聊天数据包类：" + t);
                return null;
            }
        }

        String messageOf(Object object){
            if(object == null) return null;
            try{
                Field messageField;
                Field dataField;
                if(packet1.isInstance(object)){
                    messageField = message1;
                    dataField = data1;
                }else if(packet2.isInstance(object)){
                    messageField = message2;
                    dataField = data2;
                }else{
                    return null;
                }

                Object value = messageField.get(object);
                if(value != null) return (String)value;

                byte[] data = (byte[])dataField.get(object);
                if(data == null || data.length == 0) return null;
                Reads reads = new Reads(new DataInputStream(new ByteArrayInputStream(data)));
                return TypeIO.readString(reads);
            }catch(Throwable ignored){
            }
            return null;
        }

        void originalHandle(Object packet){
            try{
                if(packet1.isInstance(packet)){
                    handle1.invoke(packet);
                }else if(packet2.isInstance(packet)){
                    handle2.invoke(packet);
                }
            }catch(Throwable t){
                Log.err(NetCleanMod.TAG + "调用原聊天包处理器失败", t);
            }
        }
    }
}
