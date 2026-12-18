package netclean;

import arc.util.Log;

import java.util.regex.Pattern;

/**
 * 聊天过滤规则 + 白名单：一行一条 Java 正则，匹配语义等价于 JS 的 RegExp.test()（find，不要求整串）。
 * 规则文本存放在 Core.settings（设置页可编辑、导入/导出文件）。
 *
 * 白名单优先于规则：命中白名单的聊天消息一定不会被屏蔽（和弹窗白名单语义一致）。
 * AI 注意：DEFAULT_TEXT / DEFAULT_WHITELIST 都只有注释示例（默认不拦截任何聊天），改之前先看 AGENTS.md；
 * 测试里自带规则夹具，不要依赖默认规则来测旧行为。
 */
class FilterRules{
    private volatile Pattern[] patterns = new Pattern[0];
    private volatile Pattern[] whitelist = new Pattern[0];
    private volatile String source = "";
    private volatile String whitelistSource = "";

    FilterRules(String text){
        setText(text);
    }

    void setText(String text){
        source = text == null ? "" : text;
        patterns = compile(source, "聊天规则");
    }

    /** 设置聊天白名单；命中的消息不会被前面的规则屏蔽。 */
    void setWhitelist(String text){
        whitelistSource = text == null ? "" : text;
        whitelist = compile(whitelistSource, "聊天白名单");
    }

    String text(){
        return source;
    }

    String whitelistText(){
        return whitelistSource;
    }

    int size(){
        return patterns.length;
    }

    int whitelistSize(){
        return whitelist.length;
    }

    boolean matches(String text){
        if(text == null || text.isEmpty()) return false;
        if(matchesAny(whitelist, text)) return false;
        return matchesAny(patterns, text);
    }

    private static boolean matchesAny(Pattern[] list, String text){
        for(int i = 0; i < list.length; i++){
            try{
                if(list[i].matcher(text).find()) return true;
            }catch(Throwable ignored){
            }
        }
        return false;
    }

    private static Pattern[] compile(String text, String what){
        String[] lines = text.split("\\r?\\n", -1);
        Pattern[] compiled = new Pattern[lines.length];
        int count = 0;

        for(int i = 0; i < lines.length; i++){
            String line = lines[i].trim();
            if(i == 0 && !line.isEmpty() && line.charAt(0) == '\uFEFF') line = line.substring(1).trim();
            if(line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue;
            try{
                compiled[count++] = Pattern.compile(line);
            }catch(Throwable t){
                Log.err(NetCleanMod.TAG + what + "第 " + (i + 1) + " 行无效，已跳过：" + line + " (" + t.getMessage() + ")");
            }
        }

        Pattern[] result = new Pattern[count];
        System.arraycopy(compiled, 0, result, 0, count);
        return result;
    }

    /**
     * 默认规则只放注释示例，不启用任何匹配：每个人想屏蔽的内容不同。
     * 想恢复旧版（v1.4）的默认行为，把下面示例行首的 # 去掉即可。
     */
    static final String DEFAULT_TEXT =
        "# 一行一条 Java 正则（find() 匹配）。# 开头是注释，空行忽略。\n" +
        "# 默认不启用任何规则；按需去掉下面示例的 #，或自己写。\n" +
        "\n" +
        "# 玩家加入 / 退出\n" +
        "# \\[CYAN\\]\\[\\+\\]来自\\[gold\\].*?\\[\\]的 .*?\\[goldenrod\\]突然出现了\n" +
        "# \\[coral\\]\\[-\\]野生的 .*?\\[brick\\]突然消失了\n" +
        "\n" +
        "# 翻译系统 / 欢迎消息\n" +
        "# \\[sky\\]翻译系统已自动(启用|关闭)\n" +
        "# \\[sky\\]欢迎来自 .*?的 .*?\n" +
        "\n" +
        "# 投票系统：只屏蔽成员的「已赞成 / 已反对」进度，保留发起与结束\n" +
        "# \\[CYAN\\]\\[投票系统\\].*?(已赞成|已反对)\n" +
        "\n" +
        "# 在线奖励播报\n" +
        "# \\[YELLOW\\]在线奖励\n";

    /**
     * 聊天白名单默认值：同样只有注释示例、默认不启用。
     * 白名单优先于规则：命中的聊天消息不会被屏蔽。
     */
    static final String DEFAULT_WHITELIST =
        "# 一行一条 Java 正则（find() 匹配）。# 开头是注释，空行忽略。\n" +
        "# 白名单优先于上面的聊天规则：命中的聊天消息一定不会被屏蔽。默认不启用。\n" +
        "\n" +
        "# 示例：放行包含「管理员」或「公告」的消息\n" +
        "# .*管理员.*\n" +
        "# .*公告.*\n";
}
