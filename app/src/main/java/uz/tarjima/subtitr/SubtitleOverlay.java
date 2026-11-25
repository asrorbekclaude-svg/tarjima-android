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

/** Boshqa ilovalar ustida turadigan, surib qo'yish mumkin bo'lgan subtitr oynasi. */
public class SubtitleOverlay {
    private final WindowManager wm;
    private final LinearLayout root;
    private final TextView main;
    private final TextView original;
    private final WindowManager.LayoutParams lp;
    private boolean shown;

    public SubtitleOverlay(Context ctx, float textSizeSp, boolean showOriginal) {
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);

        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(ctx, 10);
        root.setPadding(pad, pad / 2, pad, pad / 2);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(170, 0, 0, 0));
        bg.setCornerRadius(dp(ctx, 10));
        root.setBackground(bg);

        original = new TextView(ctx);
        original.setTextColor(Color.argb(200, 220, 220, 220));
        original.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(11f, textSizeSp * 0.6f));
        original.setGravity(Gravity.CENTER);
        original.setMaxLines(2);
        original.setVisibility(showOriginal ? View.VISIBLE : View.GONE);

        main = new TextView(ctx);
        main.setTextColor(Color.WHITE);
        main.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
        main.setGravity(Gravity.CENTER);
        main.setMaxLines(3);
        main.setShadowLayer(4f, 1f, 1f, Color.BLACK);
        main.setText("Tinglanmoqda…");

        root.addView(original);
        root.addView(main);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(ctx, 60);
        int margin = dp(ctx, 8);
        lp.horizontalMargin = 0;
        root.setPadding(pad + margin, pad / 2, pad + margin, pad / 2);

        // Barmoq bilan yuqoriga/pastga surish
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

    private static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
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

    public void setText(String translated, String orig) {
        main.setText(translated);
        original.setText(orig == null ? "" : orig);
    }

    public void setStatus(String s) {
        main.setText(s);
        original.setText("");
    }
}
