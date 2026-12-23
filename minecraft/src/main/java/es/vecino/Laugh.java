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
        m.push();
        // A forward jab projects the end of the index towards the viewer.
        m.translate(191 + 5*thrust, 375 - 7*thrust + 5*beat, 0);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float)(13 + 3*beat)));
        float scale = (float)(1 + .18*thrust);
        m.scale(scale, scale, 1);
        m.translate(-191, -375, 0);
        point(d, thrust);
        m.pop();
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
        // Palm lies across the sloping top of the head. Fingers curl down over
        // the front edge, with a contact shadow on the hair below each fingertip.
        face(d, 0xff43231b, 231,44, 373,63, 363,111, 225,87);
        face(d, EDGE, 238,35, 275,16, 376,27, 347,77);
        face(d, LIGHT, 242,37, 277,21, 374,31, 341,67);
        face(d, GLOW, 250,36, 278,21, 334,28, 307,42);
        face(d, SKIN, 313,52, 371,31, 382,76, 341,94);
        for (int i=0; i<4; i++) {
            int x = 233 + 25*i, y = 36 + 4*i;
            int end = y + (i == 0 ? 31 : i == 3 ? 40 : 46);
            face(d, EDGE, x,y, x+27,y+4, x+22,end+5, x-6,end);
            face(d, SKIN, x+2,y, x+24,y+4, x+19,end-3, x-3,end-6);
            face(d, LIGHT, x+2,y, x+24,y+3, x+22,y+17, x,y+14);
            face(d, GLOW, x+3,y, x+23,y+3, x+23,y+9, x+2,y+6);
        }
        face(d, EDGE, 332,66, 366,74, 352,117, 321,107);
        face(d, SKIN, 335,65, 361,74, 349,111, 326,104);
        face(d, LIGHT, 335,64, 349,68, 337,102, 326,100);
    }

    private static void point(DrawContext d, double thrust) {
        final int ink=0xff54271e;
        // A thumb rises clear of the silhouette, separate from the index.
        face(d, ink, 69,285, 118,263, 164,341, 101,378);
        face(d, SIDE, 79,288, 115,273, 153,338, 106,367);
        face(d, LIGHT, 79,288, 106,277, 139,336, 103,351);
        face(d, GLOW, 80,288, 113,274, 121,289, 87,304);
        // The outside of the hand connects the wrist to the folded fingers.
        face(d, ink, 99,332, 178,305, 212,432, 131,457);
        face(d, SIDE, 106,337, 174,314, 204,428, 137,449);
        face(d, SKIN, 106,337, 154,318, 172,419, 130,426);
        for (int i=0; i<3; i++) {
            int x=138+3*i, y=358+30*i, right=253-5*i;
            face(d, ink, x,y, right,y-5, right-2,y+32, x+5,y+39);
            face(d, SHADE, x+9,y+6, right-7,y+2, right-9,y+26, x+10,y+31);
            face(d, SKIN, x+10,y+6, right-23,y+2, right-23,y+22, x+11,y+26);
            face(d, LIGHT, x+10,y+6, x+42,y+4, x+43,y+23, x+11,y+26);
        }
        // Long index in three-quarter perspective. Keep a clear gap above
        // the curled fingers and grow the front plane during each jab.
        face(d, ink, 135,315, 315,301, 322,380, 142,365);
        face(d, SHADE, 142,323, 313,309, 315,371, 148,358);
        face(d, SKIN, 142,322, 313,309, 315,354, 147,348);
        face(d, LIGHT, 142,322, 313,309, 313,326, 146,335);
        face(d, GLOW, 145,321, 218,315, 215,325, 146,334);
        face(d, ink, 293,304, 351,292, 366,364, 306,381);
        face(d, SIDE, 301,311, 345,301, 356,358, 312,371);
        face(d, LIGHT, 301,311, 345,301, 353,344, 310,356);
        face(d, GLOW, 301,311, 345,301, 348,315, 304,326);
        // Constant impact rays pulse in time with the laugh.
        int x = 374 + (int)(9*thrust);
        face(d, ink, x-8,306, x+33,274, x+54,295, x+2,318);
        face(d, ink, x+1,327, x+66,315, x+64,346, x+2,346);
        face(d, ink, x+5,355, x+61,380, x+39,408, x-4,369);
        face(d, 0xffffea6a, x-2,306, x+33,281, x+45,294, x+2,312);
        face(d, 0xffffea6a, x+6,331, x+60,321, x+59,341, x+7,341);
        face(d, 0xffffea6a, x+7,362, x+53,382, x+39,400, x+3,368);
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
