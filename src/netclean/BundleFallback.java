package netclean;

import arc.Core;
import arc.util.I18NBundle;

import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Map;

/**
 * 兜底文案：某些客户端/安装方式不会加载模组的 bundles/ 目录，
 * 会导致设置页显示 netclean.auto.enabled 这种原始 key。
 * 这里在初始化时检查当前 bundle，必要时把中英文文案直接合并进去。
 * 正常情况下 bundles/ 已经加载，这里不会覆盖已有中文。
 *
 * AI 注意（最容易出错的地方）：新增/修改任何 UI 文案，必须在同一提交里同步：
 *   1) 本文件的 ZH[] 和 EN[] 两个数组；
 *   2) bundles/bundle.properties、bundle_zh_CN.properties、bundle_zh_TW.properties。
 * 两边键名缺一个，设置页就会显示原始 key 或英文。测试 BundleTextTest / BundleCheck 会检查一部分。
 */
final class BundleFallback{
    private static final Map<String, String> ZH_MAP = new HashMap<String, String>();
    private static final Map<String, String> EN_MAP = new HashMap<String, String>();

    private static final String[] ZH = {
        "netclean.settings.title=Chat Filter & Rejoin",
        "netclean.section.auto=自动进服",
        "netclean.section.auto.desc=真正进入服务器（加载完世界）后自动开启；网络掉线重连当前服务器；手动退出、被踢、加入失败按下方设置处理。",
        "netclean.section.chat=聊天过滤",
        "netclean.section.chat.desc=在网络包到达 UI 之前丢弃；规则和白名单都支持 Java 正则，命中白名单的消息不会被屏蔽。",
        "netclean.section.popup=服务器弹窗过滤",
        "netclean.section.popup.desc=拦截 MenuBuilder 菜单和原生信息弹窗，整包丢弃，不显示。",
        "netclean.section.log.desc=开启后记录进服、断线、被踢、重连与拦截详情；关闭时只保留启动摘要和错误。",
        "netclean.section.log=日志",
        "settings.netclean.auto.enabled=启用自动进服",
        "settings.netclean.auto.enabled.desc=真正进入服务器后自动开启；关闭后不再自动重连，直到再次真正进服或在这里重新开启。",
        "settings.netclean.auto.smartExit=智能退出检测",
        "settings.netclean.auto.smartExit.desc=手动退出或被踢时暂停；网络掉线仍会重连当前服务器。不再用 quiet 标志判断手动退出。",
        "settings.netclean.auto.reconnectOnKick=被踢后仍重连",
        "settings.netclean.auto.reconnectOnKick.desc=关闭时，被服务器踢出不会自动重连。",
        "settings.netclean.auto.retryJoinFail.desc=开启后，满人、被拒或提示“连接关闭”的加入失败会把该服务器记为目标并持续重试。关闭时加入失败不会开启自动进服。",
        "settings.netclean.auto.retryJoinFail=加入失败时仍自动进服",
        "settings.netclean.auto.delay=断线重连间隔",
        "settings.netclean.auto.delay.desc=两次连接尝试之间的最短间隔。",
        "settings.netclean.auto.timeout=连接超时",
        "settings.netclean.auto.timeout.desc=超过这个时间仍未进服就静默断开并重试。",
        "settings.netclean.auto.maxRetries=最大重试次数",
        "settings.netclean.auto.maxRetries.desc=-1 表示无限重试。",
        "settings.netclean.chat.enabled=启用聊天过滤",
        "settings.netclean.chat.enabled.desc=命中规则的聊天消息不会显示。",
        "settings.netclean.chat.sweep=兜底 UI 清理",
        "settings.netclean.chat.sweep.desc=仅在网络层注入失败时使用，会有短暂闪现。",
        "settings.netclean.popup.enabled=启用服务器弹窗过滤",
        "settings.netclean.popup.enabled.desc=命中规则的弹窗在网络层直接丢弃。",
        "settings.netclean.popup.menu=过滤服务器菜单（MenuBuilder）",
        "settings.netclean.popup.menu.desc=入服欢迎、投票表决、帮助中心等复杂菜单。",
        "settings.netclean.popup.native=过滤原生信息弹窗",
        "settings.netclean.popup.native.desc=infoMessage 对话框和 announce 浮动提示。",
        "settings.netclean.debug.desc=写入 logcat / 日志文件。排查问题或调整规则时再开启，平时关闭即可。",
        "settings.netclean.debug=调试日志",
        "netclean.button.reconnectNow=立即重新连接",
        "netclean.button.editChatRules=编辑聊天规则…",
        "netclean.button.editChatWhitelist=编辑聊天白名单…",
        "netclean.button.editPopupRules=编辑弹窗规则…",
        "netclean.button.editPopupWhitelist=编辑弹窗白名单…",
        "netclean.toast.rearmed=已重新启用自动进服",
        "netclean.unit.seconds=秒",
        "netclean.value.infinite=无限",
        "netclean.editor.chatRules=聊天过滤规则",
        "netclean.editor.chatWhitelist=聊天白名单",
        "netclean.editor.popupRules=服务器弹窗规则",
        "netclean.editor.popupWhitelist=服务器弹窗白名单",
        "netclean.editor.hint=一行一条 Java 正则；匹配方式为 find()，等价于 JS RegExp.test()。",
        "netclean.editor.import=从文件导入",
        "netclean.editor.export=导出到文件",
        "netclean.editor.defaults=恢复默认规则",
        "netclean.editor.save=保存",
        "netclean.editor.cancel=取消",
        "netclean.editor.saved=规则已保存",
        "netclean.editor.imported=已从文件导入",
        "netclean.editor.exported=已导出到 {0}",
        "netclean.editor.importMissing=文件不存在：{0}",
        "netclean.editor.failed=操作失败，请查看日志",
        "netclean.editor.defaultsLoaded=已载入默认规则（点保存后生效）",
        "settings.netclean.auto.disableOnManualExit=手动退出后关闭自动进服",
        "settings.netclean.auto.disableOnManualExit.desc=开启时，手动退出会关闭自动进服；下次进服会自动重新开启。",
        "netclean.editor.helpTitle=规则说明",
        "netclean.editor.hint2=支持 title: / content: / button: / type: 前缀；# 开头的行是注释，空行忽略。默认规则只有注释示例，去掉行首 # 才生效。",
        "netclean.editor.hint3=不要粘贴带 /.../ 的 JS 字面量，只写中间那一段；长度不限，可粘贴。",
        "netclean.confirm.importTitle=导入规则",
        "netclean.confirm.import=导入会覆盖编辑框里的内容，未保存的修改会丢失。继续导入 {0} 吗？",
        "netclean.confirm.exportTitle=导出规则",
        "netclean.confirm.export=确定覆盖导出文件吗？ {0}",
        "netclean.confirm.defaultsTitle=恢复默认规则",
        "netclean.confirm.defaults=确定把编辑框内容替换为默认规则吗？未保存的修改会丢失。",
    };

    private static final String[] EN = {
        "netclean.settings.title=Chat Filter & Rejoin",
        "netclean.section.auto=Auto-join",
        "netclean.section.auto.desc=Armed after you actually enter a server world; reconnects to that server after network drops; manual exit, kick and failed joins follow the options below.",
        "netclean.section.chat=Chat filter",
        "netclean.section.chat.desc=Drop matching chat packets before they reach the UI. Rules and whitelist use Java regex; whitelisted messages are never dropped.",
        "netclean.section.popup=Server popup filter",
        "netclean.section.popup.desc=Drop matching MenuBuilder menus and native info popups before display.",
        "netclean.section.log.desc=When on, log joins, disconnects, kicks, reconnects and filter details. When off, only the startup summary and errors are kept.",
        "netclean.section.log=Logging",
        "settings.netclean.auto.enabled=Enable auto-join",
        "settings.netclean.auto.enabled.desc=Armed after you actually enter a server. Turning it off stops reconnects until you enter a server again or re-enable it here.",
        "settings.netclean.auto.smartExit=Smart exit detection",
        "settings.netclean.auto.smartExit.desc=Pause on manual exit or kick; still reconnect after network drops. Manual exit is no longer detected via the quiet flag.",
        "settings.netclean.auto.reconnectOnKick=Reconnect after kick",
        "settings.netclean.auto.reconnectOnKick.desc=When off, a server kick will not trigger a reconnect.",
        "settings.netclean.auto.retryJoinFail.desc=On: a full/rejected server or a 'connection closed' join failure is recorded as the target and retried. Off: failed joins do not enable auto-join.",
        "settings.netclean.auto.retryJoinFail=Auto-join after failed join",
        "settings.netclean.auto.delay=Reconnect interval",
        "settings.netclean.auto.delay.desc=Minimum seconds between connection attempts.",
        "settings.netclean.auto.timeout=Connect timeout",
        "settings.netclean.auto.timeout.desc=Abort a stuck attempt after this many seconds and retry.",
        "settings.netclean.auto.maxRetries=Max retries",
        "settings.netclean.auto.maxRetries.desc=-1 means unlimited.",
        "settings.netclean.chat.enabled=Enable chat filter",
        "settings.netclean.chat.enabled.desc=Matching chat messages will not be shown.",
        "settings.netclean.chat.sweep=Fallback UI sweep",
        "settings.netclean.chat.sweep.desc=Only used when the network hook fails; may flash briefly.",
        "settings.netclean.popup.enabled=Enable popup filter",
        "settings.netclean.popup.enabled.desc=Drop matching popups at the network layer.",
        "settings.netclean.popup.menu=Filter server menus (MenuBuilder)",
        "settings.netclean.popup.menu.desc=Welcome, vote, help-center and other complex menus.",
        "settings.netclean.popup.native=Filter native info popups",
        "settings.netclean.popup.native.desc=infoMessage dialogs and announce toasts.",
        "settings.netclean.debug.desc=Writes to logcat / the log file. Turn on when troubleshooting or tuning rules.",
        "settings.netclean.debug=Debug log",
        "netclean.button.reconnectNow=Reconnect now",
        "netclean.button.editChatRules=Edit chat rules…",
        "netclean.button.editChatWhitelist=Edit chat whitelist…",
        "netclean.button.editPopupRules=Edit popup rules…",
        "netclean.button.editPopupWhitelist=Edit popup whitelist…",
        "netclean.toast.rearmed=Auto-join re-enabled",
        "netclean.unit.seconds=s",
        "netclean.value.infinite=Infinite",
        "netclean.editor.chatRules=Chat filter rules",
        "netclean.editor.chatWhitelist=Chat whitelist",
        "netclean.editor.popupRules=Server popup rules",
        "netclean.editor.popupWhitelist=Server popup whitelist",
        "netclean.editor.hint=One Java regex per line; matching is find(), equivalent to JS RegExp.test().",
        "netclean.editor.import=Import from file",
        "netclean.editor.export=Export to file",
        "netclean.editor.defaults=Restore default rules",
        "netclean.editor.save=Save",
        "netclean.editor.cancel=Cancel",
        "netclean.editor.saved=Rules saved",
        "netclean.editor.imported=Imported from file",
        "netclean.editor.exported=Exported to {0}",
        "netclean.editor.importMissing=File not found: {0}",
        "netclean.editor.failed=Operation failed, check the log",
        "netclean.editor.defaultsLoaded=Default rules loaded (save to apply)",
        "settings.netclean.auto.disableOnManualExit=Disable auto-join after manual exit",
        "settings.netclean.auto.disableOnManualExit.desc=When on, a manual exit disables auto-join; joining again re-arms it.",
        "netclean.editor.helpTitle=Rule syntax",
        "netclean.editor.hint2=Prefixes: title: / content: / button: / type:. Lines starting with # are comments. Default rules are commented examples; remove the leading # to enable one.",
        "netclean.editor.hint3=Do not paste JS literals with /.../; write only the inner pattern. No length limit.",
        "netclean.confirm.importTitle=Import rules",
        "netclean.confirm.import=Importing will overwrite the editor content and discard unsaved changes. Import {0}?",
        "netclean.confirm.exportTitle=Export rules",
        "netclean.confirm.export=Overwrite the export file? {0}",
        "netclean.confirm.defaultsTitle=Restore default rules",
        "netclean.confirm.defaults=Replace the editor content with default rules? Unsaved changes will be lost.",
    };

    private BundleFallback(){
    }

    static{
        buildMap(ZH_MAP, ZH);
        buildMap(EN_MAP, EN);
    }

    static String text(String key){
        if(key == null) return "";
        String value = (isZh() ? ZH_MAP : EN_MAP).get(key);
        if(value == null){
            try{
                value = Core.bundle == null ? null : Core.bundle.get(key, key);
            }catch(Throwable ignored){
            }
        }
        return value == null ? key : value;
    }

    static String format(String key, Object... args){
        String text = text(key);
        try{
            return MessageFormat.format(text, args);
        }catch(Throwable t){
            return text;
        }
    }

    private static boolean isZh(){
        String language = "";
        try{
            I18NBundle bundle = Core.bundle;
            if(bundle != null && bundle.getLocale() != null) language = bundle.getLocale().getLanguage();
        }catch(Throwable ignored){
        }
        if(language == null || language.isEmpty()){
            try{
                language = Core.settings.getString("locale", "");
            }catch(Throwable ignored){
            }
        }
        return language != null && language.toLowerCase().startsWith("zh");
    }

    private static void buildMap(Map<String, String> map, String[] entries){
        for(int i = 0; i < entries.length; i++){
            String line = entries[i];
            int eq = line.indexOf('=');
            if(eq > 0) map.put(line.substring(0, eq), line.substring(eq + 1));
        }
    }

    static void install(){
        try{
            I18NBundle bundle = Core.bundle;
            if(bundle == null) return;

            String language = "";
            try{
                if(bundle.getLocale() != null) language = bundle.getLocale().getLanguage();
            }catch(Throwable ignored){
            }
            if(language == null || language.isEmpty()){
                try{
                    language = Core.settings.getString("locale", "");
                }catch(Throwable ignored){
                }
            }
            boolean zhLocale = language != null && language.toLowerCase().startsWith("zh");
            String probe = bundle.get("netclean.section.auto", "netclean.section.auto");
            boolean hasChinese = hasHan(probe);

            if(zhLocale){
                // 中文环境下：完全没有中文才整体覆盖；已有旧版中文 bundle 时只补缺失的新 key
                inject(bundle, ZH, !hasChinese);
            }else if(!hasChinese){
                inject(bundle, EN, false);
            }
        }catch(Throwable ignored){
        }
    }

    private static void inject(I18NBundle bundle, String[] entries, boolean override){
        for(I18NBundle b = bundle; b != null; b = b.getParent()){
            for(int i = 0; i < entries.length; i++){
                String line = entries[i];
                int eq = line.indexOf('=');
                if(eq <= 0) continue;
                String key = line.substring(0, eq);
                String value = line.substring(eq + 1);
                try{
                    if(override || !b.getProperties().containsKey(key)){
                        b.getProperties().put(key, value);
                    }
                }catch(Throwable ignored){
                }
            }
        }
    }

    private static boolean hasHan(String text){
        if(text == null) return false;
        for(int i = 0; i < text.length(); i++){
            char c = text.charAt(i);
            if(c >= '\u4e00' && c <= '\u9fff') return true;
        }
        return false;
    }
}
