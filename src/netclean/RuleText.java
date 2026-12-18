package netclean;

/**
 * 清理旧版默认规则顶部那段长说明注释，保留用户规则。
 * 旧版（v1.4 及以前）的头部以 "# futa-java" 开头，改名后新头部是 "# netclean-java"，
 * 两种都要能识别，否则老用户升级后旧说明不会被清掉。
 */
final class RuleText{
    private RuleText(){
    }

    static String stripOldHeader(String text){
        if(text == null) return null;
        String[] lines = text.split("\\r?\\n", -1);

        int i = 0;
        while(i < lines.length && lines[i].trim().isEmpty()) i++;
        if(i >= lines.length) return text;
        String head = lines[i].trim();
        if(!head.startsWith("# futa-java") && !head.startsWith("# netclean-java")) return text;

        // 只跳过顶部连续注释和紧随其后的一个空行，保留后面的分区注释
        while(i < lines.length && lines[i].trim().startsWith("#")) i++;
        if(i < lines.length && lines[i].trim().isEmpty()) i++;

        StringBuilder sb = new StringBuilder();
        for(; i < lines.length; i++){
            if(sb.length() > 0) sb.append('\n');
            sb.append(lines[i]);
        }
        return sb.toString();
    }
}
