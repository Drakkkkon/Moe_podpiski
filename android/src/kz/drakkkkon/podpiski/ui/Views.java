package kz.drakkkkon.podpiski.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import java.util.List;

/** Свои анимированные элементы. */
public final class Views {
    private Views() {}

    /** картинка подписки; пока её нет — цветной квадрат с буквой */
    public static final class Avatar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF box = new RectF();
        private final String letter;
        private final int color;
        private Bitmap picture;
        private float shown;

        public Avatar(Context c, String letter, int color) {
            super(c);
            this.letter = letter;
            this.color = color;
        }

        public void picture(Bitmap b, boolean animate) {
            picture = b;
            image.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            if (animate && isAttachedToWindow()) {
                ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(250);
                a.addUpdateListener(v -> {
                    shown = (float) v.getAnimatedValue();
                    invalidate();
                });
                a.start();
            } else shown = 1;
            invalidate();
        }

        public boolean hasPicture() { return picture != null; }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = w * .3f;
            box.set(0, 0, w, h);
            if (shown < 1) {
                paint.setColor(color);
                canvas.drawRoundRect(box, r, r, paint);
                paint.setColor(0xffffffff);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setFakeBoldText(true);
                paint.setTextSize(h * .42f);
                canvas.drawText(letter, w / 2, h / 2 - (paint.ascent() + paint.descent()) / 2, paint);
            }
            if (picture != null && shown > 0) {
                Matrix m = new Matrix();
                m.setScale(w / picture.getWidth(), h / picture.getHeight());
                image.getShader().setLocalMatrix(m);
                // белая подложка под значками с прозрачным фоном
                if (picture.hasAlpha()) {
                    paint.setColor(0xffffffff);
                    paint.setAlpha(Math.round(shown * 255));
                    canvas.drawRoundRect(box, r, r, paint);
                    paint.setAlpha(255);
                }
                image.setAlpha(Math.round(shown * 255));
                canvas.drawRoundRect(box, r, r, image);
            }
        }
    }

    /** полоса долей: кто сколько занимает в расходах за месяц */
    public static final class Bar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        public static final class Part {
            final float value; final int color;
            public Part(float value, int color) { this.value = value; this.color = color; }
        }
        private final List<Part> parts;
        private float progress = 1;

        public Bar(Context c, List<Part> parts) {
            super(c);
            this.parts = parts;
        }

        public void grow() {
            ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(800);
            a.setInterpolator(new DecelerateInterpolator(1.6f));
            a.addUpdateListener(v -> {
                progress = (float) v.getAnimatedValue();
                invalidate();
            });
            a.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), total = 0, gap = h * .3f;
            clip.reset();
            clip.addRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, Path.Direction.CW);
            canvas.clipPath(clip);
            paint.setColor(0x33141810);
            canvas.drawRect(0, 0, w, h, paint);
            for (Part p : parts) total += p.value;
            if (total <= 0) return;
            float x = 0;
            for (Part p : parts) {
                float part = p.value / total * w * progress;
                paint.setColor(p.color);
                canvas.drawRect(x, 0, x + Math.max(1, part - gap), h, paint);
                x += part;
            }
        }
    }

    /** галочка «готово», рисуется по ходу */
    public static final class Check extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress;

        public Check(Context c) {
            super(c);
            ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(700);
            a.addUpdateListener(v -> {
                progress = (float) v.getAnimatedValue();
                invalidate();
            });
            a.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float s = Math.min(getWidth(), getHeight());
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.ACC);
            canvas.drawCircle(s / 2, s / 2, s / 2 * Math.min(1, progress * 2), paint);
            Path path = new Path();
            path.moveTo(s * .27f, s * .52f);
            path.lineTo(s * .43f, s * .68f);
            path.lineTo(s * .74f, s * .35f);
            PathMeasure m = new PathMeasure(path, false);
            Path part = new Path();
            m.getSegment(0, m.getLength() * Math.max(0, progress * 2 - 1), part, true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * .09f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(Ui.AINK);
            canvas.drawPath(part, paint);
        }
    }

    /** «радар», пока идёт поиск по сообщениям */
    public static final class Radar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), sweep = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ValueAnimator spin = ValueAnimator.ofFloat(0, 360);
        private float angle;

        public Radar(Context c) {
            super(c);
            spin.setDuration(1200);
            spin.setRepeatCount(ValueAnimator.INFINITE);
            spin.setInterpolator(new LinearInterpolator());
            spin.addUpdateListener(v -> {
                angle = (float) v.getAnimatedValue();
                invalidate();
            });
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            spin.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            spin.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) - 4;
            sweep.setShader(new SweepGradient(cx, cy, 0x00c8f169, 0xaac8f169));
            canvas.save();
            canvas.rotate(angle, cx, cy);
            canvas.drawCircle(cx, cy, r, sweep);
            canvas.restore();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3);
            paint.setColor(Ui.ACC);
            for (int i = 1; i <= 3; i++) canvas.drawCircle(cx, cy, r * i / 3, paint);
        }
    }
}
