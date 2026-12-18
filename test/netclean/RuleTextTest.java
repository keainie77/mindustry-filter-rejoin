package netclean;

public class RuleTextTest{
    static int fail;
    static void check(String name, boolean ok){ System.out.println((ok ? "ok   " : "FAIL ") + name); if(!ok) fail++; }
    public static void main(String[] a){
        String body = "# 玩家加入\nabc\n";
        String old = "# futa-java 聊天过滤规则\n# 一行一条 Java 正则；匹配方式为 find()。\n# 以 # 开头的行是注释。\n# 不要粘贴 /.../。\n\n" + body;
        String newer = "# netclean-java 聊天过滤规则\n# 说明\n\n" + body;
        check("old futa header stripped", body.equals(RuleText.stripOldHeader(old)));
        check("new netclean header stripped", body.equals(RuleText.stripOldHeader(newer)));
        String normal = "# 玩家加入\nabc\n";
        check("normal unchanged", normal.equals(RuleText.stripOldHeader(normal)));
        System.out.println(fail == 0 ? "RULE TEXT TEST PASS" : "RULE TEXT TEST FAIL " + fail);
        if(fail != 0) System.exit(1);
    }
}
