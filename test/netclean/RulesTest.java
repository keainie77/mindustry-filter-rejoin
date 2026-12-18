package netclean;

public class RulesTest{
    static final String LEGACY_RULES =
        "\\[CYAN\\]\\[\\+\\]来自\\[gold\\].*?\\[\\]的 .*?\\[goldenrod\\]突然出现了\n" +
        "\\[coral\\]\\[-\\]野生的 .*?\\[brick\\]突然消失了\n" +
        "\\[sky\\]翻译系统已自动(启用|关闭)\n" +
        "\\[sky\\]欢迎来自 .*?的 .*?\n" +
        "\\[CYAN\\]\\[投票系统\\].*?(已赞成|已反对)\n" +
        "\\[YELLOW\\]在线奖励\n";
    static int fail;
    static void check(FilterRules r, String text, boolean expected){
        boolean got = r.matches(text);
        if(got != expected){ fail++; System.out.println("FAIL expected=" + expected + " got=" + got + " :: " + text); }
    }
    public static void main(String[] args){
        // 默认规则只是注释示例：默认不应命中任何内容
        FilterRules empty = new FilterRules(FilterRules.DEFAULT_TEXT);
        if(empty.size() != 0){ fail++; System.out.println("FAIL default rules should be empty, got " + empty.size()); }
        if(empty.matches("[white]你好")){ fail++; System.out.println("FAIL default rules matched a normal message"); }

        // 旧版 v1.4 的默认规则作为测试数据（当前默认已改为注释示例）
        // 默认白名单同样为空：不影响规则命中
        FilterRules emptyWhite = new FilterRules(FilterRules.DEFAULT_TEXT);
        emptyWhite.setWhitelist(FilterRules.DEFAULT_WHITELIST);
        if(emptyWhite.whitelistSize() != 0){ fail++; System.out.println("FAIL default chat whitelist should be empty, got " + emptyWhite.whitelistSize()); }

        // 白名单优先于聊天规则：命中白名单的消息不会被屏蔽
        FilterRules whitelisted = new FilterRules(LEGACY_RULES);
        whitelisted.setWhitelist("管理员");
        check(whitelisted, "[YELLOW]在线奖励: +100（管理员：某某）", false);
        check(whitelisted, "[YELLOW]在线奖励: +100", true);
        check(whitelisted, "[white]你好", false);

        FilterRules r = new FilterRules(LEGACY_RULES);
        check(r, "[CYAN][+]来自[gold]ABC[]的 [goldenrod]突然出现了", true);
        check(r, "[coral][-]野生的 abc[brick]突然消失了", true);
        check(r, "[sky]翻译系统已自动启用", true);
        check(r, "[sky]翻译系统已自动关闭", true);
        check(r, "[sky]欢迎来自 1.2.3.4 的 某人", true);
        check(r, "[CYAN][投票系统][GREEN]\"WHITE\" ([YELLOW]玩家[])[]屑mico喵[WHITE]|[gray]qk2[][acid]已赞成[WHITE] [acid]3[]/...", true);
        check(r, "[CYAN][投票系统][]\"WHITE\" ([YELLOW]玩家[])[]Haoruo[WHITE]|[gray]Ill[][scarlet]已反对[WHITE] [acid]7[]/...", true);
        check(r, "[YELLOW]在线奖励: +100", true);
        check(r, "[CYAN][投票系统][YELLOW]\"WHITE\" ([YELLOW]玩家[])[]烟花易冷[WHITE]|[gray]hU6[][YELLOW]发起跳波(7波)[YELLOW]投票", false);
        check(r, "[CYAN][投票系统][YELLOW]跳波(7波)[YELLOW]投票结束,投票成功.[WHITE] [acid]9[]/[scarlet]1[]/[violet]5[]/[CYAN]15[]", false);
        check(r, "[white]你好", false);
        check(r, "", false);
        check(r, null, false);
        System.out.println(fail == 0 ? "CHAT RULES PASS" : "CHAT RULES FAIL " + fail);
        if(fail != 0) System.exit(1);
    }
}
