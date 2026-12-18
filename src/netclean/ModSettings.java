package netclean;

import arc.Core;
import arc.files.Fi;
import arc.util.Log;

/**
 * 统一设置存储：全部放在游戏标准 Core.settings 里，可由设置页、文件和命令共同修改。
 *
 * AI 维护提示：
 *  - 所有设置键以 "netclean." 开头，不要再改回 / 增加 "futa."；
 *    旧版（v1.4 及以前，名字叫 futa-java）的设置会在 migrate() 里用 copyOldPrefix() 自动复制过来。
 *  - 新增设置时：这里加常量 + 默认值，SettingsUI 里加一行，
 *    并在 BundleFallback 和 bundles/*.properties 两处同步加 "settings.<key>" 文案。
 *  - 这里没有服务器地址/端口/启动延迟设置（用户明确删掉了）；不要再加回来。
 */
class ModSettings{
    static final String AUTO_ENABLED = "netclean.auto.enabled";
    static final String AUTO_SMART_EXIT = "netclean.auto.smartExit";
    static final String AUTO_RECONNECT_KICK = "netclean.auto.reconnectOnKick";
    /** 加入失败（满人 / 被拒 / 连接关闭）时，是否也算“进服成功”并开启自动进服重试。 */
    static final String AUTO_RETRY_JOIN_FAIL = "netclean.auto.retryJoinFail";
    static final String AUTO_DELAY = "netclean.auto.delay";
    static final String AUTO_TIMEOUT = "netclean.auto.timeout";
    static final String AUTO_MAX_RETRIES = "netclean.auto.maxRetries";
    static final String AUTO_DISABLE_ON_MANUAL_EXIT = "netclean.auto.disableOnManualExit";
    static final String LAST_HOST = "netclean.auto.lastHost";
    static final String LAST_PORT = "netclean.auto.lastPort";

    static final String CHAT_ENABLED = "netclean.chat.enabled";
    static final String CHAT_SWEEP = "netclean.chat.sweep";
    static final String CHAT_RULES = "netclean.chat.rules";
    static final String CHAT_WHITELIST = "netclean.chat.whitelist";

    static final String POPUP_ENABLED = "netclean.popup.enabled";
    static final String POPUP_NATIVE = "netclean.popup.native";
    static final String POPUP_MENU = "netclean.popup.menu";
    static final String POPUP_RULES = "netclean.popup.rules";
    static final String POPUP_WHITELIST = "netclean.popup.whitelist";

    /** 总调试日志开关：进服/断线/被踢/重连/拦截详情等平时不打印，开启后才写日志。 */
    static final String DEBUG = "netclean.debug";

    private static final String MIGRATED = "netclean.migrated";

    // ---- 默认值 ----
    static final boolean DEF_AUTO_ENABLED = true;
    static final boolean DEF_AUTO_SMART_EXIT = true;
    static final boolean DEF_AUTO_RECONNECT_KICK = false;
    static final boolean DEF_AUTO_RETRY_JOIN_FAIL = false;
    static final int DEF_AUTO_DELAY = 8;
    static final int DEF_AUTO_TIMEOUT = 45;
    static final int DEF_AUTO_MAX_RETRIES = -1;
    static final boolean DEF_AUTO_DISABLE_ON_MANUAL_EXIT = true;

    static final boolean DEF_CHAT_ENABLED = true;
    static final boolean DEF_CHAT_SWEEP = true;

    static final boolean DEF_POPUP_ENABLED = true;
    static final boolean DEF_POPUP_NATIVE = true;
    static final boolean DEF_POPUP_MENU = true;

    static final boolean DEF_DEBUG = false;

    /** v1.4 及以前（模组名 futa-java）用过的设置后缀，迁移时整组搬到 netclean.* 下。 */
    private static final String[] OLD_PREFIX_SUFFIXES = {
        "auto.enabled", "auto.smartExit", "auto.reconnectOnKick", "auto.delay", "auto.timeout",
        "auto.maxRetries", "auto.disableOnManualExit", "auto.lastHost", "auto.lastPort",
        "chat.enabled", "chat.sweep", "chat.rules", "chat.whitelist",
        "popup.enabled", "popup.native", "popup.menu", "popup.rules", "popup.whitelist",
        "migrated"
    };

    boolean bool(String key, boolean def){
        try{
            Object v = Core.settings.get(key, null);
            if(v instanceof Boolean) return (Boolean)v;
            if(v instanceof String){
                String s = ((String)v).trim();
                return s.equalsIgnoreCase("true") || s.equals("1") || s.equalsIgnoreCase("on") || s.equalsIgnoreCase("yes");
            }
            return def;
        }catch(Throwable t){
            return def;
        }
    }

    String str(String key, String def){
        try{
            Object v = Core.settings.get(key, null);
            return v == null ? def : String.valueOf(v);
        }catch(Throwable t){
            return def;
        }
    }

    int integer(String key, int def){
        try{
            Object v = Core.settings.get(key, null);
            if(v instanceof Number) return ((Number)v).intValue();
            if(v instanceof String) return Integer.parseInt(((String)v).trim());
            return def;
        }catch(Throwable t){
            return def;
        }
    }

    void put(String key, Object value){
        try{
            Core.settings.put(key, value);
        }catch(Throwable t){
            Log.err(NetCleanMod.TAG + "保存设置失败：" + key, t);
        }
    }

    void save(){
        try{
            Core.settings.forceSave();
        }catch(Throwable ignored){
        }
    }

    /** 是否开启详细日志。所有运行期提示/统计都应当用它包一层。 */
    boolean debug(){
        return bool(DEBUG, DEF_DEBUG);
    }

    /**
     * 首次启动：把旧 config.properties / rules.txt 迁移进 Core.settings。
     * 同时兼容 v1.4 及以前 futa-java 的 Core.settings 键（futa.* → netclean.*）。
     */
    void migrate(ModConfig legacy, Fi configDir){
        try{
            copyOldPrefix();

            if(Core.settings.getBool(MIGRATED, false)){
                // 老用户也要补上后续版本新增的设置键（ensureDefaults 只补缺失的键）
                ensureDefaults();
                return;
            }

            if(legacy != null){
                copyBool(legacy, "auto.enabled", AUTO_ENABLED, DEF_AUTO_ENABLED);
                copyInt(legacy, "auto.delay", AUTO_DELAY, DEF_AUTO_DELAY);
                copyInt(legacy, "auto.timeout", AUTO_TIMEOUT, DEF_AUTO_TIMEOUT);
                copyInt(legacy, "auto.maxRetries", AUTO_MAX_RETRIES, DEF_AUTO_MAX_RETRIES);
                copyBool(legacy, "chat.enabled", CHAT_ENABLED, DEF_CHAT_ENABLED);
                copyBool(legacy, "chat.sweep", CHAT_SWEEP, DEF_CHAT_SWEEP);
            }

            if(configDir != null){
                copyFileRule(configDir, "rules.txt", CHAT_RULES, FilterRules.DEFAULT_TEXT);
                copyFileRule(configDir, "popup_rules.txt", POPUP_RULES, PopupRules.DEFAULT_RULES);
                copyFileRule(configDir, "popup_whitelist.txt", POPUP_WHITELIST, PopupRules.DEFAULT_WHITELIST);
            }

            ensureDefaults();
            Core.settings.put(MIGRATED, true);
            Core.settings.forceSave();
            if(debug()) Log.info(NetCleanMod.TAG + "设置已迁移到游戏设置（Core.settings）");
        }catch(Throwable t){
            Log.err(NetCleanMod.TAG + "设置迁移失败，使用默认值", t);
            ensureDefaults();
        }
    }

    /** 把旧模组名（futa-java）的键复制到新的 netclean.* 键；新键已存在时不覆盖。 */
    private void copyOldPrefix(){
        try{
            for(int i = 0; i < OLD_PREFIX_SUFFIXES.length; i++){
                String suffix = OLD_PREFIX_SUFFIXES[i];
                String oldKey = "futa." + suffix;
                String newKey = "netclean." + suffix;
                if(!Core.settings.has(newKey) && Core.settings.has(oldKey)){
                    put(newKey, Core.settings.get(oldKey, null));
                }
            }
            // 旧版有两个调试开关，合并成一个总开关
            boolean oldDebug = Core.settings.getBool("futa.chat.debug", false)
                || Core.settings.getBool("futa.popup.debug", false);
            if(oldDebug && !Core.settings.has(DEBUG)) put(DEBUG, true);
        }catch(Throwable ignored){
        }
    }

    private void ensureDefaults(){
        if(!Core.settings.has(AUTO_DELAY)) put(AUTO_DELAY, DEF_AUTO_DELAY);
        if(!Core.settings.has(AUTO_TIMEOUT)) put(AUTO_TIMEOUT, DEF_AUTO_TIMEOUT);
        if(!Core.settings.has(AUTO_MAX_RETRIES)) put(AUTO_MAX_RETRIES, DEF_AUTO_MAX_RETRIES);
        if(!Core.settings.has(AUTO_DISABLE_ON_MANUAL_EXIT)) put(AUTO_DISABLE_ON_MANUAL_EXIT, DEF_AUTO_DISABLE_ON_MANUAL_EXIT);

        if(!Core.settings.has(AUTO_ENABLED)) put(AUTO_ENABLED, DEF_AUTO_ENABLED);
        if(!Core.settings.has(AUTO_SMART_EXIT)) put(AUTO_SMART_EXIT, DEF_AUTO_SMART_EXIT);
        if(!Core.settings.has(AUTO_RECONNECT_KICK)) put(AUTO_RECONNECT_KICK, DEF_AUTO_RECONNECT_KICK);
        if(!Core.settings.has(AUTO_RETRY_JOIN_FAIL)) put(AUTO_RETRY_JOIN_FAIL, DEF_AUTO_RETRY_JOIN_FAIL);

        if(!Core.settings.has(CHAT_ENABLED)) put(CHAT_ENABLED, DEF_CHAT_ENABLED);
        if(!Core.settings.has(CHAT_SWEEP)) put(CHAT_SWEEP, DEF_CHAT_SWEEP);
        if(!Core.settings.has(CHAT_RULES)) put(CHAT_RULES, FilterRules.DEFAULT_TEXT);
        if(!Core.settings.has(CHAT_WHITELIST)) put(CHAT_WHITELIST, FilterRules.DEFAULT_WHITELIST);

        if(!Core.settings.has(POPUP_ENABLED)) put(POPUP_ENABLED, DEF_POPUP_ENABLED);
        if(!Core.settings.has(POPUP_NATIVE)) put(POPUP_NATIVE, DEF_POPUP_NATIVE);
        if(!Core.settings.has(POPUP_MENU)) put(POPUP_MENU, DEF_POPUP_MENU);
        if(!Core.settings.has(POPUP_RULES)) put(POPUP_RULES, PopupRules.DEFAULT_RULES);
        if(!Core.settings.has(POPUP_WHITELIST)) put(POPUP_WHITELIST, PopupRules.DEFAULT_WHITELIST);

        if(!Core.settings.has(DEBUG)) put(DEBUG, DEF_DEBUG);
    }

    /** 恢复本模组全部默认值（规则也恢复）。 */
    void resetAll(){
        put(AUTO_ENABLED, DEF_AUTO_ENABLED);
        put(AUTO_SMART_EXIT, DEF_AUTO_SMART_EXIT);
        put(AUTO_RECONNECT_KICK, DEF_AUTO_RECONNECT_KICK);
        put(AUTO_RETRY_JOIN_FAIL, DEF_AUTO_RETRY_JOIN_FAIL);
        put(AUTO_DELAY, DEF_AUTO_DELAY);
        put(AUTO_TIMEOUT, DEF_AUTO_TIMEOUT);
        put(AUTO_MAX_RETRIES, DEF_AUTO_MAX_RETRIES);
        put(AUTO_DISABLE_ON_MANUAL_EXIT, DEF_AUTO_DISABLE_ON_MANUAL_EXIT);

        put(CHAT_ENABLED, DEF_CHAT_ENABLED);
        put(CHAT_SWEEP, DEF_CHAT_SWEEP);
        put(CHAT_RULES, FilterRules.DEFAULT_TEXT);
        put(CHAT_WHITELIST, FilterRules.DEFAULT_WHITELIST);

        put(POPUP_ENABLED, DEF_POPUP_ENABLED);
        put(POPUP_NATIVE, DEF_POPUP_NATIVE);
        put(POPUP_MENU, DEF_POPUP_MENU);
        put(POPUP_RULES, PopupRules.DEFAULT_RULES);
        put(POPUP_WHITELIST, PopupRules.DEFAULT_WHITELIST);

        put(DEBUG, DEF_DEBUG);
        put(LAST_HOST, "");
        put(LAST_PORT, 0);
        save();
    }

    private void copyBool(ModConfig legacy, String oldKey, String newKey, boolean def){
        if(Core.settings.has(newKey)) return;
        put(newKey, legacy.bool(oldKey, def));
    }

    private void copyInt(ModConfig legacy, String oldKey, String newKey, int def){
        if(Core.settings.has(newKey)) return;
        put(newKey, legacy.integer(oldKey, def));
    }

    private void copyFileRule(Fi dir, String fileName, String key, String def){
        if(Core.settings.has(key)) return;
        try{
            Fi file = dir.child(fileName);
            put(key, file.exists() ? file.readString() : def);
        }catch(Throwable t){
            put(key, def);
        }
    }
}
