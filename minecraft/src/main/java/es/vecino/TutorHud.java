package es.vecino;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import static es.vecino.VecinoClient.*;

/** Local presentation only. The caption and lesson clock never change during an animation. */
final class TutorHud {
    private static long start;
    private static int duration;
    private static String body="", detail="";

    static void begin(String message,String footer){
        start=System.nanoTime();
        duration=remaining;
        body=message;
        detail=footer;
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

    static void drawStatus(DrawContext d,String text){
        if(text.isEmpty())return;
        var font=MinecraftClient.getInstance().textRenderer;
        int width=font.getWidth(text)+14;
        int x=opts.left?8:d.getScaledWindowWidth()-width-8;
        int y=d.getScaledWindowHeight()-70;
        d.fill(x,y,x+width,y+17,0xde112027);
        d.drawTextWithShadow(font,text,x+7,y+4,0xffa8e2ed);
    }

    static void draw(DrawContext d){
        var font=MinecraftClient.getInstance().textRenderer;
        int width=d.getScaledWindowWidth(),height=d.getScaledWindowHeight();
        int bottom=height-54;
        // Keep the crosshair clear at every GUI scale, including 320x240.
        int maxWidth=Math.min(232,width/2-34);
        String title=pose.equals("cheer")?"¡Primera vez!":"Antonio";
        String key=pose.equals("listen")?"Reply":Antonio.canAdvance()?"Next":"";
        if(!key.isEmpty())key="["+answer.getBoundKeyLocalizedText().getString()+"] "+key;
        String footer=detail;
        int wrap=Math.clamp(Math.max(font.getWidth(body),font.getWidth(footer)),Math.min(120,maxWidth),maxWidth);
        var lines=font.wrapLines(Text.literal(body),wrap);
        var info=font.wrapLines(Text.literal(footer),wrap);
        boolean extra=!footer.isBlank();
        int rows=lines.size()+info.size();
        int spacing=Math.clamp((bottom-96)/Math.max(1,rows),10,12);
        int box=24+spacing*lines.size()+(extra?6+spacing*info.size():0);
        int headroom=opts.left?12:70;
        int size=opts.hidePortrait?0:Math.min(opts.size,Math.min(width/4,Math.max(0,bottom-box-headroom)));
        int x=opts.left?9:width-wrap-23;
        int y=bottom-box;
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
        d.drawTextWithShadow(font,title,x+7,y+6,accent);
        key=font.trimToWidth(key,wrap-font.getWidth(title)-5);
        d.drawTextWithShadow(font,key,x+wrap+7-font.getWidth(key),y+6,0xfff8f5dd);
        int row=y+20;
        for(var line:lines){
            d.drawTextWithShadow(font,line,x+7,row,0xfffff6e1);
            row+=spacing;
        }
        if(extra){
            d.fill(x+7,row+1,x+wrap+7,row+2,0xff405459);
            row+=6;
            for(var line:info){
                d.drawTextWithShadow(font,line,x+7,row,accent);
                row+=spacing;
            }
        }
        // Show the remaining reading time without changing the caption or reflowing text.
        d.fill(x,bottom-2,x+wrap+14,bottom,0xff405459);
        d.fill(x,bottom-2,x+(wrap+14)*remaining/duration,bottom,accent);
        if(size>=24){
            // A single nod or bounce resolves into a quiet idle pose.
            double pulse=Math.sin(Math.PI*Math.min(1,t/0.52));
            double motion=switch(pose){
                case "yes" -> 0.055*pulse;
                case "cheer" -> -0.09*pulse;
                default -> -0.025*pulse;
            };
            m.translate(0,(float)(size*motion+Math.sin(t*2.8)*0.8),0);
            d.drawTexture(Vecino.id("textures/tutor/"+expression(t)+".png"),portrait,y-size-2,
                    size,size,0,0,512,512,512,512);
        }
        m.pop();
    }
}
