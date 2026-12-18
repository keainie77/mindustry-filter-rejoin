package netclean;

import arc.util.Log;
import arc.util.Strings;

import java.util.regex.Pattern;

/**
 * 服务器弹窗规则。
 *
 * 一行一条 Java 正则，默认对「标题 + 正文 + 按钮」整体匹配；
 * 支持前缀精确匹配某个字段：
 *   title:...   标题（MenuBuilder 的 title）
 *   content:... 正文（label/field/check 的 text）
 *   button:...  按钮文本
 *   type:...    数据包类型（menu/info/announce）
 * 以 # 开头的行是注释；白名单优先于规则。
 * AI 注意：DEFAULT_RULES / DEFAULT_WHITELIST 现在只有注释示例（默认不拦截任何弹窗），
 * 这是用户的明确要求，不要恢复成旧版的“欢迎/投票”默认规则。
 */
class PopupRules{
    enum Field{
        ANY, TITLE, CONTENT, BUTTON, TYPE
    }

    static final class Rule{
        final Field field;
        final Pattern pattern;
        final String source;

        Rule(Field field, Pattern pattern, String source){
            this.field = field;
            this.pattern = pattern;
            this.source = source;
        }
    }

    private volatile Rule[] rules = new Rule[0];
    private volatile Rule[] whitelist = new Rule[0];

    void setRules(String text){
        rules = compile(text, "弹窗规则");
    }

    void setWhitelist(String text){
        whitelist = compile(text, "弹窗白名单");
    }

    int ruleCount(){
        return rules.length;
    }

    int whitelistCount(){
        return whitelist.length;
    }

    boolean blocked(String type, String title, String content, String buttons){
        if(matches(whitelist, type, title, content, buttons)) return false;
        return matches(rules, type, title, content, buttons);
    }

    private static boolean matches(Rule[] list, String type, String title, String content, String buttons){
        for(int i = 0; i < list.length; i++){
            Rule rule = list[i];
            String target;
            switch(rule.field){
                case TITLE: target = title; break;
                case CONTENT: target = content; break;
                case BUTTON: target = buttons; break;
                case TYPE: target = type; break;
                default: target = join(title, content, buttons); break;
            }
            if(contains(rule.pattern, target)) return true;
        }
        return false;
    }

    private static boolean contains(Pattern pattern, String text){
        if(text == null || text.isEmpty()) return false;
        try{
            if(pattern.matcher(text).find()) return true;
            String stripped = Strings.stripColors(text);
            return stripped != null && !stripped.equals(text) && pattern.matcher(stripped).find();
        }catch(Throwable ignored){
            return false;
        }
    }

    private static String join(String title, String content, String buttons){
        StringBuilder sb = new StringBuilder();
        if(title != null && !title.isEmpty()) sb.append(title).append('\n');
        if(content != null && !content.isEmpty()) sb.append(content).append('\n');
        if(buttons != null && !buttons.isEmpty()) sb.append(buttons);
        return sb.toString();
    }

    private static Rule[] compile(String text, String what){
        if(text == null) text = "";
        String[] lines = text.split("\\r?\\n", -1);
        Rule[] out = new Rule[lines.length];
        int count = 0;

        for(int i = 0; i < lines.length; i++){
            String line = lines[i].trim();
            if(i == 0 && !line.isEmpty() && line.charAt(0) == '\uFEFF') line = line.substring(1).trim();
            if(line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue;

            Field field = Field.ANY;
            String regex = line;
            int colon = line.indexOf(':');
            if(colon > 0){
                String prefix = line.substring(0, colon).trim().toLowerCase();
                if(prefix.equals("title")) field = Field.TITLE;
                else if(prefix.equals("content")) field = Field.CONTENT;
                else if(prefix.equals("button")) field = Field.BUTTON;
                else if(prefix.equals("type")) field = Field.TYPE;

                if(field != Field.ANY){
                    regex = line.substring(colon + 1).trim();
                }
            }

            if(regex.isEmpty()) continue;
            try{
                out[count++] = new Rule(field, Pattern.compile(regex), line);
            }catch(Throwable t){
                Log.err(NetCleanMod.TAG + what + "第 " + (i + 1) + " 行无效，已跳过：" + line + " (" + t.getMessage() + ")");
            }
        }

        Rule[] result = new Rule[count];
        System.arraycopy(out, 0, result, 0, count);
        return result;
    }

    /**
     * 默认弹窗规则：只放注释示例，不启用任何匹配（每个人想屏蔽的弹窗不同）。
     * 需要旧版行为（屏蔽欢迎/投票）时，去掉对应示例行首的 # 即可。
     */
    static final String DEFAULT_RULES =
        "# 一行一条 Java 正则；支持前缀 title: / content: / button: / type:，无前缀 = 标题+正文+按钮。\n" +
        "# 默认不启用任何规则；下面是示例，去掉行首 # 才生效。\n" +
        "\n" +
        "# 入服欢迎（MenuBuilder 或原生 infoMessage）\n" +
        "# 欢迎.*来到\n" +
        "# Welcome to this Server\n" +
        "\n" +
        "# 投票表决界面（标题「投票」或正文含「发起…投票」）\n" +
        "# title:^\\s*投票\\s*$\n" +
        "# content:.*发起.*投票.*\n" +
        "\n" +
        "# 在线奖励（有样本后再启用）\n" +
        "# content:.*在线奖励.*\n";

    static final String DEFAULT_WHITELIST =
        "# 白名单优先于规则，前缀用法同上；默认不启用。\n" +
        "# 示例：放行帮助中心 / 规则页\n" +
        "# title:^Help\n" +
        "# title:^帮助中心\n" +
        "# title:^Rules For\n";
}
