package com.os4.musiccover.pixel;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Tonal artwork for a bound player only. Never a candidate in the artwork resolver. */
final class MissingCover {
    private int accent,ink,base,secondary;
    private Bitmap cached;

    Bitmap get(Context context) {
        int a=context.getColor(android.R.color.system_accent1_200);
        int i=context.getColor(android.R.color.system_accent1_900);
        int b=context.getColor(android.R.color.system_neutral1_900);
        int s=context.getColor(android.R.color.system_accent3_200);
        if (cached==null || a!=accent || i!=ink || b!=base || s!=secondary) {
            accent=a; ink=i; base=b; secondary=s;
            cached=draw(a,i,b,s);
        }
        return cached;
    }

    // A soft scallop around the same note, play cutout and sparkle as the launcher.
    private static Path bloom() {
        Path shape=new Path();
        for (int n=0;n<120;n++) {
            double angle=n*Math.PI/60;
            float r=(float)(26.6+1.8*Math.cos(10*angle+1.55));
            float x=(float)(54+r*Math.cos(angle)),y=(float)(54+r*Math.sin(angle));
            if (n==0) shape.moveTo(x,y); else shape.lineTo(x,y);
        }
        shape.close();
        return shape;
    }

    private static Bitmap draw(int accent,int ink,int base,int secondary) {
        Bitmap tile=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(tile);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        c.drawColor(DockColors.blend(base,ink,.52f));
        c.translate(256,256);
        c.scale(6.55f,6.55f);
        c.translate(-54,-54);
        Path flower=bloom();
        c.save();
        c.rotate(18,54,54);
        c.scale(1.21f,1.21f,54,54);
        p.setColor(DockColors.blend(ink,accent,.20f));
        c.drawPath(flower,p);
        c.restore();
        p.setColor(accent);
        c.drawPath(flower,p);

        Path mark=new Path();
        mark.moveTo(54,42.5f);
        mark.cubicTo(54,40.6f,55.2f,39,57,38.5f);
        mark.lineTo(67,35.8f);
        mark.cubicTo(69,35.3f,70.5f,36.6f,70.5f,38.7f);
        mark.lineTo(70.5f,43.4f);
        mark.cubicTo(70.5f,45.1f,69.25f,46.6f,67.6f,47);
        mark.lineTo(60.5f,48.9f);
        mark.lineTo(60.5f,60);
        mark.cubicTo(60.5f,66.7f,55,72,48.3f,72);
        mark.cubicTo(42.1f,72,37.5f,67.8f,37.5f,62.3f);
        mark.cubicTo(37.5f,56.1f,43.1f,50.9f,49.7f,50.9f);
        mark.quadTo(52,50.9f,54,51.7f);
        mark.close();
        p.setColor(ink);
        c.drawPath(mark,p);
        mark.reset();
        mark.moveTo(46.2f,57.7f);
        mark.quadTo(46.2f,56,47.8f,56.9f);
        mark.lineTo(54.1f,60.5f);
        mark.quadTo(55.5f,61.35f,54.1f,62.2f);
        mark.lineTo(47.8f,65.8f);
        mark.quadTo(46.2f,66.7f,46.2f,65);
        mark.close();
        p.setColor(secondary);
        c.drawPath(mark,p);
        mark.reset();
        mark.moveTo(43.3f,35.2f);
        mark.quadTo(43.9f,33.2f,44.5f,35.2f);
        mark.cubicTo(45.4f,38.9f,46.8f,40.1f,50,41);
        mark.quadTo(52,41.6f,50,42.2f);
        mark.cubicTo(46.5f,43.1f,45.4f,44.6f,44.5f,48);
        mark.quadTo(43.9f,50,43.3f,48);
        mark.cubicTo(42.4f,44.6f,41,43.1f,37.6f,42.2f);
        mark.quadTo(35.6f,41.6f,37.6f,41);
        mark.cubicTo(41,40.1f,42.4f,38.7f,43.3f,35.2f);
        mark.close();
        p.setColor(DockColors.blend(ink,secondary,.19f));
        c.drawPath(mark,p);
        return tile;
    }
}
