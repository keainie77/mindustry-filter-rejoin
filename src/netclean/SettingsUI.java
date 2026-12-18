package netclean;

import arc.Core;
import arc.Events;
import arc.func.Boolc;
import arc.func.Cons;
import arc.func.Floatc;
import arc.scene.ui.Label;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.gen.Icon;
import mindustry.ui.dialogs.SettingsMenuDialog;
import mindustry.ui.dialogs.SettingsMenuDialog.SettingsTable;
import mindustry.ui.dialogs.SettingsMenuDialog.SettingsTable.Setting;

/**
 * 设置 → 模组 → Chat Filter & Rejoin。
 *
 * 这里不用 SettingsTable.checkPref/textPref/sliderPref：它们内部会用
 * Core.bundle 的 settings.<key> 查文案，某些客户端不加载 mod bundles 时会显示原始 key。
 * 所以行和文案全部自己建，文案统一走 BundleFallback.text()。
 */
class SettingsUI{
    private final NetCleanMod mod;
    private boolean installed;

    SettingsUI(NetCleanMod mod){
        this.mod = mod;
    }

    void install(){
        Events.on(ClientLoadEvent.class, new Cons<ClientLoadEvent>(){
            @Override
            public void get(ClientLoadEvent event){
                addCategory();
            }
        });
    }

    private void addCategory(){
        if(installed || Vars.headless || Vars.ui == null || Vars.ui.settings == null) return;
        try{
            BundleFallback.install();
            Vars.ui.settings.addCategory(BundleFallback.text("netclean.settings.title"), Icon.settings,
                new Cons<SettingsTable>(){
                    @Override
                    public void get(SettingsTable table){
                        // 用 Setting 包一层，SettingsTable.rebuild() 时自定义行不会丢。
                        // name 用 AUTO_ENABLED：游戏自带的“重设为预设值”只会 remove Setting.name 再 rebuild，
                        // 这样检测到它被删除时就能执行模组完整重置（见 build() 开头）。
                        table.pref(new Setting(ModSettings.AUTO_ENABLED){
                            @Override
                            public void add(SettingsTable target){
                                build(target);
                            }
                        });
                    }
                });
            installed = true;
        }catch(Throwable t){
            Log.err(NetCleanMod.TAG + "创建设置分类失败", t);
        }
    }

    private void build(SettingsTable t){
        // 游戏自带的“重设为预设值”按钮只会移除注册过的 Setting.name 再 rebuild。
        // 本页只注册了一个 Setting（name = AUTO_ENABLED），所以它被移除就代表按了重置按钮：
        // 这里执行一次完整重置（所有设置、规则、自动进服状态），之后 UI 会按默认值重新构建。
        if(mod.settings() != null && !Core.settings.has(ModSettings.AUTO_ENABLED)){
            mod.resetAll();
        }

        // ---------------- 日志 ----------------
        section(t, "netclean.section.log", "netclean.section.log.desc");
        check(t, ModSettings.DEBUG, ModSettings.DEF_DEBUG, null);

        // ---------------- 自动进服 ----------------
        section(t, "netclean.section.auto", "netclean.section.auto.desc");

        check(t, ModSettings.AUTO_ENABLED, ModSettings.DEF_AUTO_ENABLED, new Boolc(){
            @Override
            public void get(boolean value){
                if(value && mod.autoJoin() != null) mod.autoJoin().rearm();
            }
        });
        check(t, ModSettings.AUTO_SMART_EXIT, ModSettings.DEF_AUTO_SMART_EXIT, null);
        check(t, ModSettings.AUTO_DISABLE_ON_MANUAL_EXIT, ModSettings.DEF_AUTO_DISABLE_ON_MANUAL_EXIT, null);
        check(t, ModSettings.AUTO_RECONNECT_KICK, ModSettings.DEF_AUTO_RECONNECT_KICK, null);
        check(t, ModSettings.AUTO_RETRY_JOIN_FAIL, ModSettings.DEF_AUTO_RETRY_JOIN_FAIL, null);
        slider(t, ModSettings.AUTO_DELAY, ModSettings.DEF_AUTO_DELAY, 3, 60, seconds());
        slider(t, ModSettings.AUTO_TIMEOUT, ModSettings.DEF_AUTO_TIMEOUT, 10, 180, seconds());
        slider(t, ModSettings.AUTO_MAX_RETRIES, ModSettings.DEF_AUTO_MAX_RETRIES, -1, 30, retries());

        t.button(BundleFallback.text("netclean.button.reconnectNow"), new Runnable(){
            @Override
            public void run(){
                if(mod.autoJoin() != null){
                    mod.autoJoin().rearm();
                    notifyUser(BundleFallback.text("netclean.toast.rearmed"));
                }
            }
        }).growX().height(48f).padTop(8f).row();

        // ---------------- 聊天过滤 ----------------
        section(t, "netclean.section.chat", "netclean.section.chat.desc");
        check(t, ModSettings.CHAT_ENABLED, ModSettings.DEF_CHAT_ENABLED, null);
        check(t, ModSettings.CHAT_SWEEP, ModSettings.DEF_CHAT_SWEEP, null);
        t.button(BundleFallback.text("netclean.button.editChatRules"), new Runnable(){
            @Override
            public void run(){
                RuleEditor.open(mod, ModSettings.CHAT_RULES, "netclean.editor.chatRules",
                    "rules.txt", FilterRules.DEFAULT_TEXT);
            }
        }).growX().height(48f).padTop(8f).row();
        t.button(BundleFallback.text("netclean.button.editChatWhitelist"), new Runnable(){
            @Override
            public void run(){
                RuleEditor.open(mod, ModSettings.CHAT_WHITELIST, "netclean.editor.chatWhitelist",
                    "chat_whitelist.txt", FilterRules.DEFAULT_WHITELIST);
            }
        }).growX().height(48f).padTop(4f).row();

        // ---------------- 服务器弹窗过滤 ----------------
        section(t, "netclean.section.popup", "netclean.section.popup.desc");
        check(t, ModSettings.POPUP_ENABLED, ModSettings.DEF_POPUP_ENABLED, null);
        check(t, ModSettings.POPUP_MENU, ModSettings.DEF_POPUP_MENU, null);
        check(t, ModSettings.POPUP_NATIVE, ModSettings.DEF_POPUP_NATIVE, null);
        t.button(BundleFallback.text("netclean.button.editPopupRules"), new Runnable(){
            @Override
            public void run(){
                RuleEditor.open(mod, ModSettings.POPUP_RULES, "netclean.editor.popupRules",
                    "popup_rules.txt", PopupRules.DEFAULT_RULES);
            }
        }).growX().height(48f).padTop(8f).row();
        t.button(BundleFallback.text("netclean.button.editPopupWhitelist"), new Runnable(){
            @Override
            public void run(){
                RuleEditor.open(mod, ModSettings.POPUP_WHITELIST, "netclean.editor.popupWhitelist",
                    "popup_whitelist.txt", PopupRules.DEFAULT_WHITELIST);
            }
        }).growX().height(48f).padTop(4f).row();
    }

    private void check(SettingsTable t, final String key, boolean def, final Boolc changed){
        String label = BundleFallback.text("settings." + key);
        String desc = BundleFallback.text("settings." + key + ".desc");
        t.check(label, Core.settings.getBool(key, def), new Boolc(){
            @Override
            public void get(boolean value){
                Core.settings.put(key, value);
                if(changed != null) changed.get(value);
            }
        }).left().padTop(8f).row();
        if(!desc.isEmpty()) t.add("[lightgray]" + desc).left().wrap().padBottom(2f).row();
    }

    private void text(SettingsTable t, final String key, String def){
        String label = BundleFallback.text("settings." + key);
        String desc = BundleFallback.text("settings." + key + ".desc");
        t.add(label).left().padTop(8f).row();
        t.field(Core.settings.getString(key, def), new Cons<String>(){
            @Override
            public void get(String value){
                Core.settings.put(key, value);
            }
        }).growX().row();
        if(!desc.isEmpty()) t.add("[lightgray]" + desc).left().wrap().padBottom(2f).row();
    }

    private void slider(SettingsTable t, final String key, int def, final int min, int max, final SettingsMenuDialog.StringProcessor sp){
        String label = BundleFallback.text("settings." + key);
        String desc = BundleFallback.text("settings." + key + ".desc");
        t.add(label).left().padTop(8f).row();

        int current = Core.settings.getInt(key, def);
        if(current < min) current = min;
        if(current > max) current = max;
        final int currentValue = current;
        final Label valueLabel = new Label(sp.get(current));
        t.table(new Cons<Table>(){
            @Override
            public void get(Table row){
                row.slider(min, max, 1, currentValue, new Floatc(){
                    @Override
                    public void get(float value){
                        int v = (int)value;
                        Core.settings.put(key, v);
                        valueLabel.setText(sp.get(v));
                    }
                }).growX();
                row.add(valueLabel).width(90f).right();
            }
        }).growX().row();
        if(!desc.isEmpty()) t.add("[lightgray]" + desc).left().wrap().padBottom(2f).row();
    }

    private static void section(SettingsTable t, String titleKey, String descKey){
        t.row();
        t.add("[accent]" + BundleFallback.text(titleKey)).left().padTop(16f).padBottom(3f).row();
        t.add("[lightgray]" + BundleFallback.text(descKey)).left().wrap().padBottom(4f).row();
    }

    private static SettingsMenuDialog.StringProcessor seconds(){
        return new SettingsMenuDialog.StringProcessor(){
            @Override
            public String get(int value){
                return value + " " + BundleFallback.text("netclean.unit.seconds");
            }
        };
    }

    private static SettingsMenuDialog.StringProcessor retries(){
        return new SettingsMenuDialog.StringProcessor(){
            @Override
            public String get(int value){
                return value < 0 ? BundleFallback.text("netclean.value.infinite") : String.valueOf(value);
            }
        };
    }

    private static void confirm(String title, String text, Runnable yes){
        if(Vars.ui == null){
            yes.run();
            return;
        }
        try{
            Vars.ui.showConfirm(title, text, yes);
        }catch(Throwable t){
            Log.err(NetCleanMod.TAG + "无法显示确认框，直接执行", t);
            yes.run();
        }
    }

    private static void notifyUser(String text){
        if(Vars.ui != null){
            try{
                Vars.ui.showInfoFade(text);
            }catch(Throwable ignored){
            }
        }
    }
}
