package netclean;

import arc.Core;
import arc.files.Fi;
import arc.mock.MockSettings;

import java.io.File;

public class SettingsTest{
    static int fail;
    static void check(String n, Object got, Object exp){
        boolean ok = got == null ? exp == null : got.equals(exp);
        System.out.println((ok ? "ok   " : "FAIL ") + n + " -> " + got + " expected " + exp);
        if(!ok) fail++;
    }
    public static void main(String[] a) throws Exception{
        // ---- 1) 旧 config.properties 迁移 ----
        Core.settings = new MockSettings();

        Fi dir = new Fi(new File("/tmp/netclean-settings-test"));
        dir.deleteDirectory(); dir.mkdirs();
        dir.child("config.properties").writeString("auto.host=old.example.com\nauto.port=7000\nauto.delay=12\nchat.enabled=false\n");

        ModConfig legacy = new ModConfig(dir); legacy.load();
        ModSettings s = new ModSettings();
        s.migrate(legacy, dir);

        check("migrated delay", s.integer(ModSettings.AUTO_DELAY, 0), 12);
        check("migrated chat", s.bool(ModSettings.CHAT_ENABLED, true), false);
        check("smart exit default", s.bool(ModSettings.AUTO_SMART_EXIT, false), true);
        check("popup default", s.bool(ModSettings.POPUP_ENABLED, false), true);
        check("debug default", s.bool(ModSettings.DEBUG, true), false);
        check("retry join fail default", s.bool(ModSettings.AUTO_RETRY_JOIN_FAIL, true), false);
        check("rules nonempty", s.str(ModSettings.CHAT_RULES, "").length() > 50, true);
        check("chat whitelist default", s.str(ModSettings.CHAT_WHITELIST, "").length() > 50, true);

        s.put(ModSettings.POPUP_ENABLED, false);
        check("popup off", s.bool(ModSettings.POPUP_ENABLED, true), false);

        s.resetAll();
        check("reset popup", s.bool(ModSettings.POPUP_ENABLED, false), true);
        check("reset debug", s.bool(ModSettings.DEBUG, true), false);
        check("reset retry join fail", s.bool(ModSettings.AUTO_RETRY_JOIN_FAIL, true), false);

        // ---- 2) v1.4 futa.* 键迁移到 netclean.* ----
        Core.settings = new MockSettings();
        Core.settings.put("futa.auto.enabled", false);
        Core.settings.put("futa.auto.smartExit", false);
        Core.settings.put("futa.chat.rules", "abc");
        Core.settings.put("futa.chat.debug", true);
        Core.settings.put("futa.migrated", true);

        ModSettings s2 = new ModSettings();
        s2.migrate(null, null);

        check("old auto.enabled copied", s2.bool(ModSettings.AUTO_ENABLED, true), false);
        check("old smartExit copied", s2.bool(ModSettings.AUTO_SMART_EXIT, true), false);
        check("old chat rules copied", s2.str(ModSettings.CHAT_RULES, ""), "abc");
        check("old chat.debug merged into debug", s2.bool(ModSettings.DEBUG, false), true);

        // ---- 3) 新键已存在时不被旧键覆盖 ----
        Core.settings = new MockSettings();
        Core.settings.put("futa.auto.enabled", false);
        Core.settings.put("netclean.auto.enabled", true);
        ModSettings s3 = new ModSettings();
        s3.migrate(null, null);
        check("new key wins", s3.bool(ModSettings.AUTO_ENABLED, false), true);

        System.out.println(fail == 0 ? "SETTINGS TEST PASS" : "SETTINGS TEST FAIL " + fail);
        if(fail != 0) System.exit(1);
    }
}
