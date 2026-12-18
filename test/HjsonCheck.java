import arc.util.serialization.Jval;
import java.nio.file.*;
public class HjsonCheck{
    public static void main(String[] a) throws Exception{
        String s = new String(Files.readAllBytes(Paths.get("mod.hjson")), "UTF-8");
        Jval j = Jval.read(s);
        System.out.println(j.getString("name") + " v" + j.getString("version") + " min=" + j.getString("minGameVersion") + " main=" + j.getString("main"));
        System.out.println(j.getString("description").substring(0, 30));
    }
}
