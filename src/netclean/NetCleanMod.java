package netclean;

import arc.Events;
import arc.files.Fi;
import arc.func.Cons;
import arc.util.CommandHandler;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.mod.Mod;

/**
 * Chat Filter & Rejoin（内部名 filter-rejoin；历史名字 netclean / futa-java）：
 * 聊天过滤 + 服务器弹窗过滤 + 自动进服/断线重连。
 *
 * 全部设置集中在 设置 → 模组 → Chat Filter & Rejoin，存储于 Core.settings；
 * 聊天规则/白名单、弹窗规则/白名单都可在游戏内用独立 TextArea 编辑（不受聊天输入 150 字限制）。
 * 命令：/netclean [status|reload|filter|popup|autojoin|test]（命令名沿用 netclean）。
 *
 * AI 维护提示见仓库根目录 AGENTS.md；改名前后的存储键迁移见 ModSettings.copyOldPrefix()。
 */
public class NetCleanMod extends Mod{
    public static final String TAG = "[filter-rejoin] ";

    private static NetCleanMod instance;

    private Fi configDir;
    private ModConfig legacy;
    private ModSettings settings;
    private FilterRules chatRules;
    private PopupRules popupRules;
    private PacketDropFilter popupFilter;
    private ChatFilter chatFilter;
    private AutoJoin autoJoin;

    public static NetCleanMod get(){
        return instance;
    }

    public Fi configDir(){
        return configDir;
    }

    public ModSettings settings(){
        return settings;
    }

    public AutoJoin autoJoin(){
        return autoJoin;
    }

    public ChatFilter chatFilter(){
        return chatFilter;
    }

    public PacketDropFilter popupFilter(){
        return popupFilter;
    }

    @Override
    public void init(){
        instance = this;
        try{
            BundleFallback.install();

            try{
                configDir = getConfigFolder();
            }catch(Throwable t){
                configDir = Vars.modDirectory.child("netclean");
                Log.warn(TAG + "无法取得标准配置目录，改用 " + configDir.absolutePath());
            }

            legacy = new ModConfig(configDir);
            legacy.load();

            settings = new ModSettings();
            settings.migrate(legacy, configDir);

            // 旧版规则顶部那段长说明已移到编辑器外面的提示框，这里只清理已保存的旧文本
            String savedChat = settings.str(ModSettings.CHAT_RULES, FilterRules.DEFAULT_TEXT);
            String cleanChat = RuleText.stripOldHeader(savedChat);
            if(!cleanChat.equals(savedChat)){
                settings.put(ModSettings.CHAT_RULES, cleanChat);
                settings.save();
            }
            String savedPopup = settings.str(ModSettings.POPUP_RULES, PopupRules.DEFAULT_RULES);
            String cleanPopup = RuleText.stripOldHeader(savedPopup);
            if(!cleanPopup.equals(savedPopup)){
                settings.put(ModSettings.POPUP_RULES, cleanPopup);
                settings.save();
            }
            String savedWhite = settings.str(ModSettings.POPUP_WHITELIST, PopupRules.DEFAULT_WHITELIST);
            String cleanWhite = RuleText.stripOldHeader(savedWhite);
            if(!cleanWhite.equals(savedWhite)){
                settings.put(ModSettings.POPUP_WHITELIST, cleanWhite);
                settings.save();
            }
            String savedChatWhite = settings.str(ModSettings.CHAT_WHITELIST, FilterRules.DEFAULT_WHITELIST);
            String cleanChatWhite = RuleText.stripOldHeader(savedChatWhite);
            if(!cleanChatWhite.equals(savedChatWhite)){
                settings.put(ModSettings.CHAT_WHITELIST, cleanChatWhite);
                settings.save();
            }

            chatRules = new FilterRules(cleanChat);
            chatRules.setWhitelist(cleanChatWhite);

            popupRules = new PopupRules();
            popupRules.setRules(cleanPopup);
            popupRules.setWhitelist(cleanWhite);

            // 把可能不存在的 160 专属类隔离在 try 里；失败只影响弹窗过滤
            try{
                popupFilter = new PopupFilter(settings, popupRules);
            }catch(Throwable t){
                popupFilter = null;
                Log.warn(TAG + "服务器弹窗过滤初始化失败（聊天不受影响）：" + t);
            }

            try{
                chatFilter = new ChatFilter(settings, chatRules, popupFilter);
                chatFilter.install();
            }catch(Throwable t){
                Log.err(TAG + "聊天过滤初始化失败，已跳过", t);
            }

            if(!Vars.headless){
                try{
                    autoJoin = new AutoJoin(settings);
                    autoJoin.install();
                }catch(Throwable t){
                    Log.err(TAG + "自动连接初始化失败，已跳过", t);
                }
                try{
                    new SettingsUI(this).install();
                }catch(Throwable t){
                    Log.err(TAG + "设置页初始化失败，已跳过", t);
                }
            }

            Log.info(TAG + "已启动：聊天模式 @，弹窗模式 @，规则 @ 条",
                chatFilter == null ? "未启用" : chatFilter.mode(),
                popupFilter == null ? "off" : popupFilter.mode(),
                chatRules == null ? 0 : chatRules.size());
            if(settings.debug()) Log.info(TAG + "配置目录：@", configDir.absolutePath());
        }catch(Throwable t){
            Log.err(TAG + "初始化失败，本模组将保持停用", t);
        }
    }

    /** 设置页保存规则后调用。 */
    public void reloadRules(){
        if(settings == null) return;
        String chat = RuleText.stripOldHeader(settings.str(ModSettings.CHAT_RULES, FilterRules.DEFAULT_TEXT));
        String chatWhite = RuleText.stripOldHeader(settings.str(ModSettings.CHAT_WHITELIST, FilterRules.DEFAULT_WHITELIST));
        String popup = RuleText.stripOldHeader(settings.str(ModSettings.POPUP_RULES, PopupRules.DEFAULT_RULES));
        String white = RuleText.stripOldHeader(settings.str(ModSettings.POPUP_WHITELIST, PopupRules.DEFAULT_WHITELIST));
        if(chatRules != null){
            chatRules.setText(chat);
            chatRules.setWhitelist(chatWhite);
        }
        if(popupRules != null){
            popupRules.setRules(popup);
            popupRules.setWhitelist(white);
        }
    }

    public void resetAll(){
        if(settings == null) return;
        settings.resetAll();
        reloadRules();
        if(autoJoin != null) autoJoin.rearm();
    }

    public void notifyKicked(){
        if(autoJoin != null) autoJoin.notifyKicked();
    }

    @Override
    public void registerClientCommands(CommandHandler handler){
        handler.register("netclean", "[status|reload|filter|popup|autojoin|test] [参数...]",
            "Chat Filter & Rejoin：状态 / 重载 / 开关过滤与自动连接 / 测试聊天文本",
            new Cons<String[]>(){
                @Override
                public void get(String[] args){
                    try{
                        handleCommand(args);
                    }catch(Throwable t){
                        Log.err(TAG + "命令执行失败", t);
                    }
                }
            });
    }

    private void handleCommand(String[] args){
        if(settings == null) return;
        String sub = args.length == 0 ? "status" : args[0].toLowerCase();

        if(sub.equals("status")){
            StringBuilder sb = new StringBuilder();
            sb.append("聊天：").append(settings.bool(ModSettings.CHAT_ENABLED, true) ? "开" : "关")
              .append("（").append(chatFilter == null ? "-" : chatFilter.mode()).append("）")
              .append("，已拦截 ").append(chatFilter == null ? 0 : chatFilter.blockedCount()).append(" 条");
            sb.append("\n弹窗：").append(settings.bool(ModSettings.POPUP_ENABLED, true) ? "开" : "关")
              .append("（").append(popupFilter == null ? "off" : popupFilter.mode()).append("）")
              .append("，已拦截 ").append(popupFilter == null ? 0 : popupFilter.blockedCount()).append(" 条");
            if(autoJoin != null){
                String address = autoJoin.activeAddress();
                sb.append("\n自动连接：").append(settings.bool(ModSettings.AUTO_ENABLED, true) ? "开" : "关")
                  .append("，目标 ").append(address.isEmpty() ? "（未记录，进入服务器后自动记录）" : address)
                  .append("，").append(autoJoin.statusText());
            }
            sb.append("\n聊天规则 ").append(chatRules == null ? 0 : chatRules.size()).append(" 条")
              .append("，聊天白名单 ").append(chatRules == null ? 0 : chatRules.whitelistSize()).append(" 条")
              .append("，弹窗规则 ").append(popupRules == null ? 0 : popupRules.ruleCount()).append(" 条")
              .append("，弹窗白名单 ").append(popupRules == null ? 0 : popupRules.whitelistCount()).append(" 条");
            info(sb.toString());

        }else if(sub.equals("reload")){
            reloadRules();
            info("已重载规则：聊天 " + (chatRules == null ? 0 : chatRules.size()) +
                " 条，弹窗 " + (popupRules == null ? 0 : popupRules.ruleCount()) + " 条");

        }else if(sub.equals("filter")){
            boolean on = args.length > 1 && args[1].equalsIgnoreCase("on");
            settings.put(ModSettings.CHAT_ENABLED, on);
            settings.save();
            info("聊天过滤已" + (on ? "开启" : "关闭"));

        }else if(sub.equals("popup")){
            boolean on = args.length > 1 && args[1].equalsIgnoreCase("on");
            settings.put(ModSettings.POPUP_ENABLED, on);
            settings.save();
            info("弹窗过滤已" + (on ? "开启" : "关闭"));

        }else if(sub.equals("autojoin")){
            boolean on = args.length > 1 && args[1].equalsIgnoreCase("on");
            settings.put(ModSettings.AUTO_ENABLED, on);
            settings.save();
            if(on && autoJoin != null) autoJoin.rearm();
            info("自动连接已" + (on ? "开启" : "关闭"));

        }else if(sub.equals("test")){
            StringBuilder text = new StringBuilder();
            for(int i = 1; i < args.length; i++){
                if(i > 1) text.append(' ');
                text.append(args[i]);
            }
            String s = text.toString();
            boolean hit = chatRules != null && chatRules.matches(s);
            info(hit ? "聊天会被拦截：" + truncate(s, 200) : "聊天不会拦截：" + truncate(s, 200));

        }else{
            info("用法：netclean [status|reload|filter on/off|popup on/off|autojoin on/off|test 文本]");
        }
    }

    private void info(String message){
        Log.info(TAG + message);
        if(!Vars.headless && Vars.ui != null){
            try{
                Vars.ui.showInfoFade(message);
            }catch(Throwable ignored){
            }
        }
    }

    private static String truncate(String s, int max){
        if(s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
