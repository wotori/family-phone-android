package io.wotori.family;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;

import android.view.View;

/** Small vector illustrations in a 64 unit square. */
final class Art extends View {
    enum Shape { MOM, DAD, VOICE, VIDEO, PHONE, CAMERA, GALLERY, ARROW, FLIP, NOTE, PLAY, LOCK, WAVE }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shape shape;
    private final Drawable glyph;

    public Art(Context context) { this(context, Shape.WAVE); }

    Art(Context context, Shape shape) {
        super(context);
        this.shape = shape;
        int data = switch (shape) {
            case VOICE -> R.drawable.ic_voice;
            case VIDEO -> R.drawable.ic_video;
            case PHONE -> R.drawable.ic_phone;
            case CAMERA -> R.drawable.ic_camera;
            case GALLERY -> R.drawable.ic_gallery;
            case ARROW -> R.drawable.ic_arrow;
            case FLIP -> R.drawable.ic_flip;
            case NOTE -> R.drawable.ic_note;
            case PLAY -> R.drawable.ic_play;
            case LOCK -> R.drawable.ic_lock;
            case WAVE -> R.drawable.ic_wave;
            default -> 0;
        };
        glyph = data==0 ? null : context.getDrawable(data);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    private void circle(Canvas c, int x, int y, int r, int color) {
        p.setColor(color);
        c.drawCircle(x, y, r, p);
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth()-getPaddingLeft()-getPaddingRight(),
                getHeight()-getPaddingTop()-getPaddingBottom()) / 64f;
        c.translate((getWidth()-64*s)/2, (getHeight()-64*s)/2);
        c.scale(s,s);
        if (shape == Shape.MOM || shape == Shape.DAD) {
            boolean mom = shape == Shape.MOM;
            p.setStyle(Paint.Style.FILL);
            circle(c,32,32,32,mom ? 0xffffc0a2 : 0xffb4d9ff);
            int hair = mom ? 0xff773d35 : 0xff443335;
            circle(c,32,29,22,hair);
            if (mom) {
                circle(c,21,41,13,hair);
                circle(c,43,41,13,hair);
            }
            circle(c,32,34,18,0xffffdbb5);
            circle(c,24,17,10,hair);
            circle(c,40,16,8,hair);
            circle(c,25,33,2,MainActivity.INK);
            circle(c,39,33,2,MainActivity.INK);
            if (!mom) {
                p.setColor(hair);
                c.drawArc(14,21,50,53,14,152,true,p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.3f);
            p.setColor(mom ? hair : 0xffffdbb5);
            c.drawArc(26,34,38,44,25,130,false,p);
            return;
        }
        glyph.setBounds(0,0,64,64);
        glyph.draw(c);
    }
}
