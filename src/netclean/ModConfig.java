package netclean;

import arc.files.Fi;
import arc.util.Log;

import java.io.Reader;
import java.io.Writer;
import java.util.Properties;

/**
 * 简单的 properties 配置（旧版遗留）。
 * AI 注意：这是 v1.2 时代 config.properties 的读取/兼容代码，现在只用于一次性迁移旧配置；
 * 新设置全部走 ModSettings（Core.settings），不要把新选项加到这里。
 */
class ModConfig{
    private static final String FILE_NAME = "config.properties";

    private final Fi folder;
    private final Fi file;
    private final Properties props = new Properties();

    ModConfig(Fi folder){
        this.folder = folder;
        this.file = folder.child(FILE_NAME);
    }

    void load(){
        props.clear();
        try{
            folder.mkdirs();
            if(file.exists()){
                Reader reader = null;
                try{
                    reader = file.reader();
                    props.load(reader);
                }finally{
                    if(reader != null) reader.close();
                }
            }else{
                // 只在内存里给迁移用默认值，不生成一个会误导人的旧配置文件
                putDefaults();
            }
        }catch(Throwable t){
            Log.err(NetCleanMod.TAG + "读取配置失败，使用默认值", t);
            props.clear();
            putDefaults();
        }
    }

    void save(){
        try{
            folder.mkdirs();
            Writer writer = null;
            try{
                writer = file.writer(false);
                props.store(writer, "netclean (chat filter + auto join)");
            }finally{
                if(writer != null) writer.close();
            }
        }catch(Throwable t){
            Log.err(NetCleanMod.TAG + "保存配置失败", t);
        }
    }

    private void putDefaults(){
        props.setProperty("chat.enabled", "true");
        props.setProperty("chat.sweep", "true");
        props.setProperty("chat.sweepInterval", "0.5");
        props.setProperty("chat.handlerFallback", "true");
        props.setProperty("chat.debug", "false");

        props.setProperty("auto.enabled", "true");
        props.setProperty("auto.host", "new.xem8k5.top");
        props.setProperty("auto.port", "6567");
        props.setProperty("auto.delay", "8");
        props.setProperty("auto.timeout", "45");
        props.setProperty("auto.startDelay", "3");
        props.setProperty("auto.maxRetries", "-1");
    }

    String str(String key, String def){
        String v = props.getProperty(key);
        return v == null || v.trim().isEmpty() ? def : v.trim();
    }

    int integer(String key, int def){
        try{
            return Integer.parseInt(str(key, Integer.toString(def)));
        }catch(Throwable t){
            return def;
        }
    }

    float flt(String key, float def){
        try{
            return Float.parseFloat(str(key, Float.toString(def)));
        }catch(Throwable t){
            return def;
        }
    }

    boolean bool(String key, boolean def){
        String v = str(key, Boolean.toString(def));
        return v.equalsIgnoreCase("true") || v.equalsIgnoreCase("on") || v.equals("1") || v.equalsIgnoreCase("yes");
    }

    void putBool(String key, boolean value){
        props.setProperty(key, Boolean.toString(value));
    }

    String path(){
        return file.absolutePath();
    }
}
