package es.vecino;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.util.math.RotationAxis;

/** Antonio's laugh in the 512 px coordinate system of the supplied portrait. */
final class Laugh {
    private static final int EDGE = 0xff783b27, SHADE = 0xffb85f39, SIDE = 0xffdf7c49;
    private static final int SKIN = 0xffffa668, LIGHT = 0xffffc084, GLOW = 0xffffdcab;

    static void draw(DrawContext d, double t) {
        var m = d.getMatrices();
        var texture = Vecino.id("textures/tutor/laugh.png");
        double beat = Math.sin(16*t);
        double thrust = Math.pow(.5 + .5*Math.cos(8*t - 2.7), 2);
        m.push();
        // Rock the shoulders and head together. Anchor the pose at the waist.
        m.translate(250, 503 - 5*beat, 0);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float)(1.1*beat)));
        m.translate(-250, -512, 0);
        // Exclude the original hanging arm from the right side of the sprite.
        d.drawTexture(texture, 0, 0, 0f, 0f, 337, 512, 512, 512);
        d.drawTexture(texture, 337, 0, 337f, 0f, 175, 253, 512, 512);
        raisedArm(d, (int)(6*beat));
        crown(d);
        point(d, thrust, (int)(5*beat));
        tear(d, 180, 165, t*1.8, -1);
        tear(d, 291, 179, t*1.8 + .45, 1);
        m.pop();
        d.draw();
    }

    private static void raisedArm(DrawContext d, int swing) {
        // The elbow moves out and back, keeping the wrist planted on the hair.
        int x = 459 + swing, y = 185 - swing;
        face(d, EDGE, 346,272, x-21,y-38, x+43,y+19, 398,322);
        face(d, SHADE, 368,278, x-14,y-29, x+36,y+16, 395,315);
        face(d, SKIN, 351,275, x-23,y-22, x+18,y+3, 384,308);
        // Rolled-up sleeve with a shaded underside.
        face(d, 0xffbe925f, 332,263, 363,251, 387,336, 332,351);
        face(d, 0xffffdfab, 332,264, 366,258, 373,332, 332,344);
        face(d, 0xffa67e50, 337,265, 389,226, 439,278, 382,343);
        face(d, 0xffe0b57b, 337,293, 390,263, 428,278, 382,337);
        face(d, 0xffffe2a8, 337,264, 375,245, 412,282, 373,330);
        face(d, 0xfffff1ce, 337,264, 386,224, 407,239, 354,277);
        face(d, 0xffffcf8f, 373,241, 386,225, 433,272, 416,291);
        // Forearm runs diagonally from the elbow, wrapping around the temple.
        face(d, EDGE, 330,89, 374,26, x+42,y-29, x-11,y+32);
        face(d, SHADE, 339,86, 379,42, x+36,y-28, x-12,y+25);
        face(d, SKIN, 344,74, 372,32, x+34,y-29, x-4,y+6);
        face(d, LIGHT, 364,43, 373,33, x+34,y-29, x+23,y-18);
        face(d, 0xfff59558, 397,123, 410,109, 436,135, 424,149);
    }

    private static void crown(DrawContext d) {
        // The arm ends in one four-pixel-wide block resting across the hair.
        var m=d.getMatrices();
        m.push();
        m.translate(252,28,0);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(8));
        d.fill(-1,62,94,79,0xff47241b);
        face(d, GLOW, 0,0, 40,-14, 112,-14, 72,0);
        face(d, SIDE, 72,0, 112,-14, 112,56, 72,72);
        face(d, SKIN, 72,0, 112,-14, 112,26, 72,40);
        squareEnd(d,18);
        m.pop();
    }

    private static void squareEnd(DrawContext d, int pixel) {
        // Vanilla-style skin texels, aligned to the end face of each cuboid.
        int size=4*pixel;
        d.fill(0,0,size,size,SKIN);
        d.fill(0,0,size,pixel,LIGHT);
        d.fill(0,0,pixel,pixel,GLOW);
        d.fill(0,pixel,2*pixel,2*pixel,0xffffb87a);
        d.fill(2*pixel,2*pixel,3*pixel,3*pixel,0xfff49559);
        d.fill(0,3*pixel,size,size,0xffef9057);
        d.fill(3*pixel,3*pixel,size,size,SIDE);
    }

    private static void point(DrawContext d, double thrust, int bob) {
        // Fixed shoulder, expanding square end. The long top and side planes
        // converge at the sleeve as the arm thrusts towards the camera.
        int x=189+(int)(12*thrust), y=326-(int)(13*thrust)+bob;
        int pixel=29+(int)(6*thrust), side=pixel*4;
        face(d, EDGE, 106,289, 197,268, x+side+4,y-4, x-4,y-4);
        face(d, LIGHT, 112,293, 196,274, x+side,y, x,y);
        face(d, GLOW, 112,293, 143,286, x+pixel,y, x,y);
        face(d, 0xffffad6c, 164,291, 190,286, 231,300, 207,304);
        face(d, EDGE, 106,289, x,y-4, x,y+side+4, 124,376);
        face(d, SHADE, 112,294, x,y, x,y+side, 130,373);
        face(d, SIDE, 112,294, x,y, x,y+2*pixel, 122,337);
        face(d, 0xffed9356, 129,303, 148,310, 151,334, 134,326);
        var m=d.getMatrices();
        m.push();
        m.translate(x,y,0);
        d.fill(-5,-5,side+5,side+5,EDGE);
        squareEnd(d,pixel);
        // Comic rays stay beyond the leading edge of the block.
        m.translate(side+20,side/2,0);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-40));
        for (int i=0; i<3; i++) {
            face(d, 0xff54271e, 12,-6, 71,-17, 71,17, 12,6);
            face(d, 0xffffea6a, 19,-3, 65,-10, 65,10, 19,3);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(40));
        }
        m.pop();
    }

    private static void tear(DrawContext d, int x, int y, double cycle, int side) {
        double u=cycle-Math.floor(cycle);
        x += side*(int)(55*u);
        y += (int)(147*u*u);
        d.fill(x-7,y,x+7,y+19,0xffb7f9ff);
        d.fill(x-13,y+12,x+13,y+37,0xff238bdb);
        d.fill(x-13,y+12,x+9,y+32,0xff52d4ff);
        d.fill(x-10,y+10,x+1,y+22,0xfff3ffff);
    }

    // Clockwise screen-space faces, emitted in the same winding as DrawContext.fill.
    private static void face(DrawContext d, int color, int ax,int ay, int bx,int by, int cx,int cy, int dx,int dy) {
        var matrix=d.getMatrices().peek().getPositionMatrix();
        var vertices=d.getVertexConsumers().getBuffer(RenderLayer.getGui());
        vertices.vertex(matrix,ax,ay,0).color(color);
        vertices.vertex(matrix,dx,dy,0).color(color);
        vertices.vertex(matrix,cx,cy,0).color(color);
        vertices.vertex(matrix,bx,by,0).color(color);
    }
}
