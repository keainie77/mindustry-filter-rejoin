package netclean;

import arc.Core;
import arc.files.Fi;
import arc.scene.ui.Dialog;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextArea;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import arc.util.Align;
import arc.util.Log;
import mindustry.Vars;
import mindustry.ui.Styles;

/**
 * 游戏内规则编辑器：独立 TextArea（maxLength=0，不受聊天输入长度限制）。
 * 说明文字放在编辑框外的高亮框里（不要重新塞进规则正文）。
 * 保存流程：写 Core.settings → forceSave() → NetCleanMod.reloadRules()；
 * 文案全部走 BundleFallback，新增按钮/确认框要同步 bundles 与 BundleFallback。
 */
class RuleEditor{
    static void open(final NetCleanMod mod, final String settingsKey, String titleKey,
                     final String fileName, final String defaultText){
        final String title = BundleFallback.text(titleKey);
        final Dialog dialog = new Dialog(title);
        final TextArea area = new TextArea(Core.settings.getString(settingsKey, defaultText));
        area.setMaxLength(0); // 0 = 不限制
        area.setPrefRows(12f);

        ScrollPane pane = new ScrollPane(area);
        pane.setScrollingDisabled(true, false);
        pane.setFadeScrollBars(false);

        // 用 Scene 宽度（与 Dialog.centerWindow 同一坐标系）算内容宽度，并给手机留出边距。
        // 只调用 dialog.cont.setWidth() 没用：Dialog.show() 会 pack()，宽度由 Cell 的 prefWidth 决定，
        // 而 Table 的 prefWidth 不会读取显式 setWidth —— 所以必须给每个 Cell 设 width（见下）。
        float sceneWidth = Core.scene != null ? Core.scene.getWidth() : Core.graphics.getWidth() / Scl.scl(1f);
        float width = Math.max(220f, Math.min(760f, sceneWidth - 80f));
        dialog.cont.margin(6f);

        // 说明放在文本区外面，做成高亮框；规则文件里不再塞长注释
        Table hintBox = new Table();
        hintBox.background(Styles.black3);
        hintBox.margin(8f);
        hintBox.add("[accent]" + BundleFallback.text("netclean.editor.helpTitle")).left().padBottom(3f).row();
        hintBox.add("[lightgray]" + hintText()).left().wrap().growX().labelAlign(Align.left).row();
        dialog.cont.add(hintBox).width(width).pad(4f).row();

        dialog.cont.add(pane).width(width).height(Scl.scl(240f)).pad(4f).row();

        dialog.cont.button(BundleFallback.text("netclean.editor.import"), new Runnable(){
            @Override
            public void run(){
                final Fi file = mod.configDir().child(fileName);
                if(!file.exists()){
                    toast(BundleFallback.format("netclean.editor.importMissing", file.absolutePath()));
                    return;
                }
                confirm(BundleFallback.text("netclean.confirm.importTitle"),
                    BundleFallback.format("netclean.confirm.import", file.absolutePath()),
                    new Runnable(){
                        @Override
                        public void run(){
                            try{
                                area.setText(file.readString());
                                toast(BundleFallback.text("netclean.editor.imported"));
                            }catch(Throwable t){
                                Log.err(NetCleanMod.TAG + "导入规则失败", t);
                                toast(BundleFallback.text("netclean.editor.failed"));
                            }
                        }
                    });
            }
        }).width(width).height(44f).padTop(4f).row();

        dialog.cont.button(BundleFallback.text("netclean.editor.export"), new Runnable(){
            @Override
            public void run(){
                final Fi file = mod.configDir().child(fileName);
                confirm(BundleFallback.text("netclean.confirm.exportTitle"),
                    BundleFallback.format("netclean.confirm.export", file.absolutePath()),
                    new Runnable(){
                        @Override
                        public void run(){
                            try{
                                file.writeString(area.getText());
                                toast(BundleFallback.format("netclean.editor.exported", file.absolutePath()));
                            }catch(Throwable t){
                                Log.err(NetCleanMod.TAG + "导出规则失败", t);
                                toast(BundleFallback.text("netclean.editor.failed"));
                            }
                        }
                    });
            }
        }).width(width).height(44f).padTop(4f).row();

        dialog.cont.button(BundleFallback.text("netclean.editor.defaults"), new Runnable(){
            @Override
            public void run(){
                confirm(BundleFallback.text("netclean.confirm.defaultsTitle"),
                    BundleFallback.text("netclean.confirm.defaults"),
                    new Runnable(){
                        @Override
                        public void run(){
                            area.setText(defaultText);
                            toast(BundleFallback.text("netclean.editor.defaultsLoaded"));
                        }
                    });
            }
        }).width(width).height(44f).padTop(4f).row();

        dialog.buttons.defaults().height(50f).pad(4f);
        dialog.buttons.button(BundleFallback.text("netclean.editor.save"), new Runnable(){
            @Override
            public void run(){
                try{
                    Core.settings.put(settingsKey, area.getText());
                    Core.settings.forceSave();
                    mod.reloadRules();
                    toast(BundleFallback.text("netclean.editor.saved"));
                    dialog.hide();
                }catch(Throwable t){
                    Log.err(NetCleanMod.TAG + "保存规则失败", t);
                    toast(BundleFallback.text("netclean.editor.failed"));
                }
            }
        }).width(160f);

        dialog.buttons.button(BundleFallback.text("netclean.editor.cancel"), new Runnable(){
            @Override
            public void run(){
                dialog.hide();
            }
        }).width(160f);

        dialog.closeOnBack();
        dialog.show();
    }

    private static String hintText(){
        return BundleFallback.text("netclean.editor.hint") + "\n" +
            BundleFallback.text("netclean.editor.hint2") + "\n" +
            BundleFallback.text("netclean.editor.hint3");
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

    private static void toast(String text){
        if(Vars.ui != null){
            try{
                Vars.ui.showInfoFade(text);
            }catch(Throwable ignored){
            }
        }
    }
}
