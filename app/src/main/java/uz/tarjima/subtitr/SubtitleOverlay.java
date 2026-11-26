package uz.tarjima.subtitr;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Boshqa ilovalar ustida turadigan subtitr oynasi: yuqorida oldingi gap (xira),
 * pastda hozirgi gap (yorqin). Matnlar bir-biriga qo'shilib ketmaydi.
 */
public class SubtitleOverlay {
    private static final int MAX_CHARS = 110;

    private final WindowManager wm;
    private final LinearLayout root;
    private final TextView prev, cur, orig;
    private final WindowManager.LayoutParams lp;
    private boolean shown;

    public SubtitleOverlay(Context ctx, float textSizeSp, boolean showOriginal) {
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);

        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(ctx, 12);
        root.setPadding(pad, pad / 2, pad, pad / 2);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(175, 0, 0, 0));
        bg.setCornerRadius(dp(ctx, 10));
        root.setBackground(bg);

        prev = makeText(ctx, textSizeSp * 0.85f, Color.argb(170, 255, 255, 255));
        cur = makeText(ctx, textSizeSp, Color.WHITE);
        orig = makeText(ctx, Math.max(11f, textSizeSp * 0.55f), Color.argb(190, 255, 225, 120));
        orig.setMaxLines(1);
        orig.setVisibility(showOriginal ? View.VISIBLE : View.GONE);
        cur.setText("Tinglanmoqda…");

        root.addView(prev);
        root.addView(cur);
        root.addView(orig);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(ctx, 60);

        root.setOnTouchListener(new View.OnTouchListener() {
            float startY;
            int startLpY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startY = e.getRawY();
                        startLpY = lp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.y = Math.max(0, startLpY - (int) (e.getRawY() - startY));
                        if (shown) wm.updateViewLayout(root, lp);
                        return true;
                }
                return false;
            }
        });
    }

    private static TextView makeText(Context ctx, float sp, int color) {
        TextView t = new TextView(ctx);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setShadowLayer(4f, 1f, 1f, Color.BLACK);
        return t;
    }

    private static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Uzun matnning faqat oxirgi qismini qoldiradi (so'z chegarasida). */
    static String tail(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.length() <= MAX_CHARS) return s;
        String t = s.substring(s.length() - MAX_CHARS);
        int sp = t.indexOf(' ');
        if (sp > 0 && sp < 25) t = t.substring(sp + 1);
        return "…" + t;
    }

    public void show() {
        if (!shown) {
            wm.addView(root, lp);
            shown = true;
        }
    }

    public void hide() {
        if (shown) {
            try {
                wm.removeView(root);
            } catch (Exception ignored) {
            }
            shown = false;
        }
    }

    public void setLines(String previous, String current, String original) {
        setOrHide(prev, tail(previous));
        setOrHide(cur, tail(current));
        orig.setText(tail(original));
    }

    private static void setOrHide(TextView t, String s) {
        t.setText(s);
        t.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    public void setStatus(String s) {
        setLines("", s, "");
    }
}
