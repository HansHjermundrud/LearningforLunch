package es.vecino;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import static es.vecino.VecinoClient.*;

/** Local presentation only. The caption and lesson clock never change during an animation. */
final class TutorHud {
    private static long start;
    private static String body="", detail="";

    static void begin(){
        start=System.nanoTime();
        int split=caption.indexOf('\n');
        if(split>=0){
            detail=caption.substring(0,split);
            body=caption.substring(split+1);
        }else{
            int key=pose.equals("listen")?caption.lastIndexOf("  ["):-1;
            body=key<0?caption:caption.substring(0,key);
            detail=key<0?"":caption.substring(key+2);
        }
    }

    private static String expression(double seconds){
        boolean first=seconds<0.42, speaking=seconds<1.35;
        return switch(pose){
            case "cheer" -> first?"wow":speaking?"cheer":"proud";
            case "yes" -> first?"yes":speaking && opts.jokes?"wink":"proud";
            case "hint" -> first?"think":speaking?"hint":"talk";
            case "explain" -> first?"think":speaking?"explain":"ready";
            case "listen" -> first?"talk":speaking?"think":"listen";
            default -> pose;
        };
    }

    static void draw(DrawContext d){
        var font=MinecraftClient.getInstance().textRenderer;
        int width=d.getScaledWindowWidth(),height=d.getScaledWindowHeight();
        int bottom=height-54;
        int maxWidth=Math.min(230,width-36);
        String footer=Antonio.translation.isEmpty()?detail:Antonio.translation;
        int wrap=Math.clamp(Math.max(font.getWidth(body),font.getWidth(footer)),Math.min(100,maxWidth),maxWidth);
        var lines=font.wrapLines(Text.literal(body),wrap);
        var info=font.wrapLines(Text.literal(footer),wrap);
        boolean extra=!footer.isBlank();
        int box=12+11*lines.size()+(extra?7+11*info.size():0);
        int size=opts.hidePortrait?0:Math.min(opts.size,Math.min(width/4,Math.max(0,bottom-box-18)));
        int x=opts.left?9:width-wrap-23;
        int y=bottom-size-box-7;
        int portrait=opts.left?9:width-size-9;
        int accent=switch(pose){
            case "yes","cheer" -> 0xff7cf2bc;
            case "hint","explain" -> 0xffffcf77;
            default -> 0xff8ddbff;
        };
        double t=(System.nanoTime()-start)*1e-9;
        double slide=Math.pow(Math.max(0,1-t/0.26),3);
        var m=d.getMatrices();
        m.push();
        m.translate((float)((opts.left?-1:1)*7*slide),(float)(4*slide),0);
        d.fill(x,y+2,x+wrap+14,y+box+2,0x66000000);
        d.fill(x,y,x+wrap+14,y+box,0xf2112027);
        d.fill(x,y,x+wrap+14,y+2,accent);
        int row=y+7;
        for(var line:lines){
            d.drawTextWithShadow(font,line,x+7,row,0xfffff6e1);
            row+=11;
        }
        if(extra){
            d.fill(x+7,row+1,x+wrap+7,row+2,0xff405459);
            row+=7;
            for(var line:info){
                d.drawTextWithShadow(font,line,x+7,row,accent);
                row+=11;
            }
        }
        if(size>0){
            // A single nod or bounce resolves into a quiet idle pose.
            double pulse=Math.sin(Math.PI*Math.min(1,t/0.52));
            double motion=switch(pose){
                case "yes" -> 0.055*pulse;
                case "cheer" -> -0.09*pulse;
                default -> -0.025*pulse;
            };
            m.translate(0,(float)(size*motion+Math.sin(t*2.8)*0.8),0);
            d.drawTexture(Vecino.id("textures/tutor/"+expression(t)+".png"),portrait,bottom-size,
                    size,size,0,0,512,512,512,512);
        }
        m.pop();
    }
}
