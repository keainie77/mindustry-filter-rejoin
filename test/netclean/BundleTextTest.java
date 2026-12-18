package netclean;

import arc.Core;
import arc.files.Fi;
import arc.util.I18NBundle;

import java.io.File;
import java.util.Locale;

public class BundleTextTest{
    public static void main(String[] a) throws Exception{
        Fi dir = new Fi(new File("/tmp/netclean-bundle-text"));
        dir.deleteDirectory(); dir.mkdirs();
        dir.child("bundle.properties").writeString("");
        dir.child("bundle_zh_CN.properties").writeString("");

        Core.bundle = I18NBundle.createBundle(dir.child("bundle"), Locale.CHINA);
        System.out.println("zh=" + BundleFallback.text("settings.netclean.auto.enabled"));
        System.out.println("zh.debug=" + BundleFallback.text("settings.netclean.debug"));
        System.out.println("zh.retryJoinFail=" + BundleFallback.text("settings.netclean.auto.retryJoinFail"));

        Fi dir2 = new Fi(new File("/tmp/netclean-bundle-text2"));
        dir2.deleteDirectory(); dir2.mkdirs();
        dir2.child("bundle.properties").writeString("");
        Core.bundle = I18NBundle.createBundle(dir2.child("bundle"), Locale.US);
        System.out.println("en=" + BundleFallback.text("settings.netclean.auto.enabled"));
        System.out.println("format=" + BundleFallback.format("netclean.editor.exported", "/tmp/x"));
    }
}
