import java.io.*;
import java.util.*;
public class BundleCheck{
    public static void main(String[] a) throws Exception{
        for(String f : new String[]{"bundles/bundle_zh_CN.properties","bundles/bundle.properties"}){
            Properties p = new Properties();
            Reader r = new InputStreamReader(new FileInputStream(f), "UTF-8");
            p.load(r); r.close();
            System.out.println(f + " keys=" + p.size());
            for(String k : new String[]{"netclean.settings.title","settings.netclean.debug","netclean.editor.hint","netclean.button.editChatWhitelist","netclean.editor.chatWhitelist"}){
                if(!p.containsKey(k)) System.out.println("  MISSING " + k);
            }
            System.out.println("  sample=" + p.getProperty("netclean.editor.hint"));
        }
    }
}
