package es.vecino;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import static es.vecino.VecinoClient.*;

/** Local presentation only. The caption and lesson clock never change during an animation. */
final class TutorHud {
    private static long start,gesture;
    private static int duration,speech,variation;
    private static String body="", detail="";

    static void begin(String message,String footer){
        start=gesture=System.nanoTime();
        speech=Antonio.speechId;
        variation++;
        duration=remaining;
        body=message;
        detail=footer;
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
        String title=pose.equals("cheer") && detail.isBlank()?(beginner()?"First craft!":"¡Primera vez!"):"Antonio";
        String key=lesson.pending()?(pose.equals("listen")?"Reply":"Resume"):Antonio.canAdvance()?"Next":Antonio.canPracticeCaption()?"Practice":"";
        if(!key.isEmpty())key="["+answer.getBoundKeyLocalizedText().getString()+"] "+key;
        if(Antonio.hudSpeech && Antonio.canReplay()){
            String action="["+replay.getBoundKeyLocalizedText().getString()+"] Replay";
            if(Antonio.voiceStatus.startsWith("Voice unavailable"))action="Voice off · "+action;
            if(!key.isEmpty())action=key+"  "+action;
            if(font.getWidth(action)+font.getWidth(title)+5>maxWidth)title="";
            key=action;
        }
        String footer=detail;
        int wrap=Math.clamp(Math.max(font.getWidth(body),font.getWidth(footer)),Math.min(Math.max(120,font.getWidth(key)+font.getWidth(title)+5),maxWidth),maxWidth);
        var lines=font.wrapLines(Text.literal(body),wrap);
        var info=font.wrapLines(Text.literal(footer),wrap);
        boolean extra=!footer.isBlank();
        int rows=lines.size()+info.size();
        int spacing=Math.clamp((bottom-96)/Math.max(1,rows),10,12);
        int box=24+spacing*lines.size()+(extra?6+spacing*info.size():0);
        int headroom=opts.left?12:70;
        boolean expressive=!opts.personality.equals("calm") && !pose.equals("listen") && !pose.equals("talk");
        int size=opts.hidePortrait?0:Math.min(expressive?opts.size*5/4:opts.size,Math.min(width/4,Math.max(0,bottom-box-headroom)));
        int x=opts.left?9:width-wrap-23;
        int y=bottom-box;
        int portrait=opts.left?9:width-size-9;
        int accent=switch(pose){
            case "yes","cheer" -> 0xff7cf2bc;
            case "hint","explain" -> 0xffffcf77;
            case "pout","tease","laugh","facepalm" -> 0xffffae95;
            case "relief","proud","wink" -> 0xffaee5d4;
            default -> 0xff8ddbff;
        };
        long now=System.nanoTime();
        if(Antonio.hudSpeech && speech!=Antonio.speechId){
            // Replaying a line restarts the gesture, never the panel's entrance.
            speech=Antonio.speechId;
            gesture=now;
        }
        double t=(now-start)*1e-9;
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
        d.fill(x,bottom-2,x+(wrap+14)*Math.min(remaining,duration)/duration,bottom,accent);
        if(size>=24){
            double elapsed=(now-gesture)*1e-9;
            String frame=Personality.frame(pose,elapsed,opts.jokes,opts.personality,variation);
            double rise=size*Personality.lift(pose,elapsed,opts.personality,variation);
            m.translate(0,(float)-Math.max(-2,rise),0);
            m.translate(portrait,y-size-2,0);
            m.scale(size/512f,size/512f,1);
            portrait(d,frame,elapsed);
        }
        m.pop();
    }

    // Coordinates are in the supplied 512px portrait space. Keep all gestures
    // inside the sprite so neither the label nor the hotbar moves.
    private static void portrait(DrawContext d,String frame,double t){
        var tex=Vecino.id("textures/tutor/"+frame+".png");
        if(frame.equals("laugh")){
            Laugh.draw(d,t);
            return;
        }
        boolean animated=!opts.personality.equals("calm") && t<4;
        var m=d.getMatrices();
        m.push();
        if(animated){
            double lean=switch(frame){
                case "sorry" -> pose.equals("sad")?5*Math.sin(t*2):0;
                case "panic" -> 5*Math.sin(t*17);
                case "shock","wow" -> -7*Math.exp(-1.8*t);
                case "facepalm" -> 6*Math.sin(Math.min(t,1)*Math.PI/2);
                case "pout","side_eye" -> -5*Math.sin(t*2);
                case "cheer" -> 5*Math.sin(t*9);
                case "sleep" -> 4*Math.sin(t*2);
                default -> 0;
            };
            m.translate(256,500,0);
            m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees((float)lean));
            m.translate(-256,-500,0);
        }
        boolean angry=pose.equals("angry") && frame.equals("annoyed");
        int shake=angry?(int)(6*Math.sin(t*34)):0;
        d.drawTexture(tex,shake,0,0f,0f,512,512,512,512);
        boolean sad=pose.equals("sad") && frame.equals("sorry");
        if(animated && sad){
            tear(d,197,205,t*.91,-1);
            tear(d,294,202,t*1.08+.55,1);
        }
        m.pop();
        if(!animated)return;
        if(sad){
            // A pixel heart splits, then the halves fall away.
            double u=(t/1.8)%1;
            int gap=(int)(24*Math.max(0, u-.35));
            int y=42+(int)(87*u*u);
            for(int side:new int[]{-1,1}){
                int x=409+side*gap;
                for(int row=0;row<7;row++){
                    int width=row==0?3:Math.min(5,8-row);
                    int offset=row==0?1:row>2?0:row%2;
                    d.fill(x+side*offset*9,y+row*9,x+side*(offset+width)*9,y+row*9+9,
                            row<3?0xffff7284:0xffdc3453);
                }
            }
        }else if(angry){
            d.fill(172+shake,208,214+shake,228+shake,0xaafa5235);
            d.fill(282+shake,207,327+shake,227+shake,0xaafa5235);
            // A pulsing, four-pronged comic anger mark.
            int gap=6+(int)(3*Math.sin(13*t));
            for(int a:new int[]{-1,1})for(int b:new int[]{-1,1}){
                int x=363+a*(gap+6),y=78+b*(gap+6);
                d.fill(x-6,y-6,x+6,y+b*32,0xffff5441);
                d.fill(x-6,y-6,x+a*32,y+6,0xffff5441);
            }
        }
        accents(d,frame,t);
    }
    private static void spark(DrawContext d,int x,int y,int size,int color){
        d.fill(x-size,y-5,x+size,y+5,color);
        d.fill(x-5,y-size,x+5,y+size,color);
        d.fill(x-9,y-9,x+9,y+9,0xfffff6c5);
    }
    private static void accents(DrawContext d,String frame,double t){
        switch(frame){
            case "yes","cheer","proud","wink" -> {
                if(t>3)return;
                for(int i=0;i<7;i++){
                    double u=(t*.88+i*.27)%1;
                    int x=(i%2==0?65:446)+(int)(31*Math.sin(i*5+t*3));
                    int y=245-(int)(208*u);
                    int size=(int)(24*Math.sin(Math.PI*u));
                    if(size>8)spark(d,x,y,size,i%2==0?0xffffce49:0xff68ffde);
                }
            }
            case "panic","shock","wow" -> {
                int x=78+(int)(10*Math.sin(t*14));
                int y=25+(int)(14*Math.abs(Math.sin(t*9)));
                d.fill(x-16,y,x+16,y+76,0xff542f25);
                d.fill(x-10,y+5,x+10,y+69,0xffffd13c);
                d.fill(x-12,y+82,x+12,y+106,0xffffd13c);
                if(frame.equals("panic"))tear(d,410,90,t*1.9,1);
            }
            case "sleep" -> {
                for(int i=0;i<2;i++){
                    double u=(t*.65+i*.5)%1;
                    int x=111-(int)(88*u),y=185-(int)(150*u);
                    int n=7+(int)(5*u);
                    for(int k=0;k<5;k++)d.fill(x+k*n,y+(4-k)*n,x+(k+1)*n,y+(5-k)*n,0xffbdeeff);
                    d.fill(x,y,x+5*n,y+n,0xffbdeeff);
                    d.fill(x,y+4*n,x+5*n,y+5*n,0xffbdeeff);
                }
            }
            case "side_eye","doubt" -> {
                int x=395+(int)(12*Math.cos(t*5)),y=40+(int)(16*Math.sin(t*5));
                d.fill(x,y,x+60,y+14,0xffffcf58);
                d.fill(x,y+14,x+15,y+30,0xffffcf58);
                d.fill(x+44,y+14,x+60,y+51,0xffffcf58);
                d.fill(x+21,y+37,x+44,y+51,0xffffcf58);
                d.fill(x+21,y+51,x+37,y+68,0xffffcf58);
                d.fill(x+21,y+80,x+37,y+96,0xffffcf58);
            }
            case "facepalm","confused" -> tear(d,388,70,t*.85,1);
            case "pout","annoyed" -> {
                for(int side:new int[]{-1,1}){
                    double u=(t*1.6+(side+1)*.19)%1;
                    int x=256+side*(137+(int)(78*u)),y=241-(int)(92*u*u);
                    int n=10+(int)(16*u);
                    int color=(int)(220*(1-u))<<24 | 0xfff3e0;
                    d.fill(x-n,y-n,x+n,y+n,color);
                    d.fill(x-2*n,y-n/2,x+n*2,y+n/2,color);
                }
            }
        }
    }
    private static void tear(DrawContext d,int x,int y,double cycle,int side){
        double u=cycle-Math.floor(cycle);
        x+=side*(int)(28*u);
        y+=(int)(165*u*u);
        d.fill(x-6,y,x+6,y+15,0xffa3efff);
        d.fill(x-11,y+12,x+11,y+33,0xff53c6fb);
        d.fill(x-7,y+10,x+2,y+21,0xffe4fcff);
    }
}
