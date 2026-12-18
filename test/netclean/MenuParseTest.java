package netclean;

import arc.struct.Seq;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.gen.MenuBuilderCallPacket;
import mindustry.io.TypeIO;
import mindustry.ui.builder.UiBuilder;
import mindustry.ui.builder.UiBuilder.NodeBuilder;

import java.io.*;
import java.lang.reflect.Field;

public class MenuParseTest{
    static Field typeF, entriesF, keyF, valueF;

    static void init() throws Exception{
        typeF = NodeBuilder.class.getDeclaredField("type"); typeF.setAccessible(true);
        entriesF = NodeBuilder.class.getDeclaredField("entries"); entriesF.setAccessible(true);
        Class<?> entry = Class.forName("mindustry.ui.builder.UiBuilder$Entry");
        keyF = entry.getDeclaredField("key"); keyF.setAccessible(true);
        valueF = entry.getDeclaredField("value"); valueF.setAccessible(true);
    }

    static void walk(NodeBuilder<?> node, String indent, StringBuilder content, StringBuilder buttons) throws Exception{
        Object type = typeF.get(node);
        String tn = String.valueOf(type);
        Seq<?> entries = (Seq<?>)entriesF.get(node);
        System.out.println(indent + "node " + tn + " entries=" + (entries == null ? -1 : entries.size));
        for(int i = 0; i < entries.size; i++){
            Object e = entries.get(i);
            Object key = keyF.get(e);
            Object value = valueF.get(e);
            System.out.println(indent + "  entry key=" + key + " valueType=" + (value == null ? "null" : value.getClass().getName()));
            if(value instanceof NodeBuilder){
                walk((NodeBuilder<?>)value, indent + "    ", content, buttons);
            }else if("text".equals(String.valueOf(key)) && value instanceof String){
                if(tn.contains("button")) buttons.append((String)value).append('\n');
                else content.append((String)value).append('\n');
            }
        }
    }

    public static void main(String[] a) throws Exception{
        init();
        NodeBuilder<?> ui = UiBuilder.table()
            .add(UiBuilder.label("欢迎[游客]七七来到本服务器"))
            .add(UiBuilder.label("玩家守则"))
            .add(UiBuilder.button("加入服务器群"))
            .add(UiBuilder.button("关闭"));

        MenuBuilderCallPacket p = new MenuBuilderCallPacket();
        p.id = 7; p.token = 123L; p.title = "投票"; p.hideOnClick = true; p.hidePrevious = true; p.fillScreen = true; p.builder = ui;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Writes w = new Writes(new DataOutputStream(out));
        p.write(w); w.close();
        byte[] data = out.toByteArray();
        System.out.println("bytes=" + data.length);

        Reads r = new Reads(new DataInputStream(new ByteArrayInputStream(data)));
        int id = r.i();
        long token = r.l();
        String title = TypeIO.readString(r);
        boolean h1 = r.bool(), h2 = r.bool(), h3 = r.bool();
        NodeBuilder<?> parsed = TypeIO.readUiBuilder(r);
        System.out.println("id=" + id + " token=" + token + " title=" + title + " flags=" + h1 + "," + h2 + "," + h3);
        StringBuilder content = new StringBuilder(), buttons = new StringBuilder();
        walk(parsed, "", content, buttons);
        System.out.println("CONTENT:\n" + content);
        System.out.println("BUTTONS:\n" + buttons);
    }
}
