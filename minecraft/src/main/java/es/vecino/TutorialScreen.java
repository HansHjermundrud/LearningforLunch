package es.vecino;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.Text;
import static es.vecino.VecinoClient.*;

/** Paused until the player is ready. No lesson timers run during setup. */
final class TutorialScreen extends Screen {
    static final String SAMPLE = "Buenas, soy Antonio y vamos a jugar juntos.";
    private boolean controls;

    TutorialScreen() {
        super(Text.literal("Spanish with Antonio"));
    }

    private void button(int x, int y, int width, String label, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                .dimensions(this.width/2+x, height/2+y, width, 20).build());
    }

    @Override protected void init() {
        if (!controls) {
            button(-136,-5,272,"Beginner  ·  Very slow speech + hints",()->choose("gentle"));
            button(-136,19,272,"Intermediate  ·  Slower speech + hints",()->choose("steady"));
            button(-136,43,272,"Advanced  ·  Natural speed",()->choose("challenge"));
        } else {
            button(-136,69,66,"Back",()->{
                Lessons.stopSpeech();
                controls=false;
                clearAndInit();
            });
            button(-66,69,102,opts.voice?"Replay voice":"Voice off",this::sample);
            button(40,69,96,"Start playing",this::close);
        }
    }

    private void sample() {
        if(opts.voice && !opts.quiet && opts.volume>0) Antonio.audio(SAMPLE,opts.speed);
    }

    private void choose(String difficulty) {
        opts.preset(difficulty);
        controls=true;
        clearAndInit();
        sample();
    }

    @Override public void close() {
        if(!controls) opts.preset("gentle");
        opts.tutorialComplete=true;
        opts.save();
        super.close();
    }

    private String key(KeyBinding binding) {
        return "["+binding.getBoundKeyLocalizedText().getString()+"] ";
    }

    private void line(DrawContext draw, int y, String text, int color) {
        draw.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(text,280),width/2,height/2+y,color);
    }

    @Override public void render(DrawContext draw,int x,int y,float delta) {
        super.renderBackground(draw,x,y,delta);
        draw.fill(width/2-146,height/2-104,width/2+146,height/2+100,0xf2112027);
        int gold=0xffce76, mint=0x9ee3d4, white=0xfff8ea;
        if(!controls){
            draw.drawTexture(Vecino.id("textures/tutor/wink.png"),width/2-134,height/2-95,44,44,0,0,512,512,512,512);
            draw.drawTextWithShadow(textRenderer,"¡Buenas! I'm Antonio.",width/2-80,height/2-89,gold);
            draw.drawTextWithShadow(textRenderer,"Let's learn Spanish as you play.",width/2-80,height/2-72,white);
            line(draw,-45,"Each world has its own lessons and progress.",mint);
            line(draw,-25,"How much Spanish do you know?",white);
            line(draw,76,"Unsure? Try Beginner. Esc also starts there.",mint);
        }else{
            line(draw,-92,SAMPLE,gold);
            line(draw,-79,"Hi, I'm Antonio. Let's play together.",white);
            line(draw,-60,"Chop wood or craft something. I'll teach you",mint);
            line(draw,-48,"a phrase, then ask you to try it. Take your time.",mint);
            line(draw,-28,key(answer)+"Practice this word or answer a question.",white);
            line(draw,-15,key(phrases)+"Feedback and practice.   "+key(replay)+"Replay voice.",white);
            line(draw,-2,key(later)+"Hide a message.   "+key(quiet)+"Quiet mode.",white);
            line(draw,18,opts.hints?"Mistakes are fine. Ask for a hint if stuck.":"Mistakes are fine. You can turn hints on.",mint);
            line(draw,31,"Pause > Spanish settings to change the pace.",mint);
            line(draw,49,Antonio.voiceStatus,gold);
        }
        for(var child:children()) if(child instanceof ButtonWidget b) b.render(draw,x,y,delta);
    }
}
