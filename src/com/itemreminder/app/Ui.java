package com.itemreminder.app;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

public class Ui {
    public static final int TEAL = Color.parseColor("#0E7C66");
    public static final int TEAL_DARK = Color.parseColor("#0A5F4F");
    public static final int INK = Color.parseColor("#1C2420");
    public static final int MUTED = Color.parseColor("#6B7670");
    public static final int BG = Color.parseColor("#F6F7F9");
    public static final int CARD = Color.WHITE;
    public static final int LINE = Color.parseColor("#E4E8E5");
    public static final int RED = Color.parseColor("#D64541");
    public static final int RED_BG = Color.parseColor("#FDECEA");
    public static final int AMBER = Color.parseColor("#E8A13A");
    public static final int AMBER_BG = Color.parseColor("#FFF4E0");
    public static final int TEAL_BG = Color.parseColor("#E3F2EE");

    public static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable rounded(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable roundedStroke(int color, int strokeColor, int strokePx, int radiusPx) {
        GradientDrawable d = rounded(color, radiusPx);
        d.setStroke(strokePx, strokeColor);
        return d;
    }

    public static LinearLayout column(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static ScrollView scroll(Activity a, View content) {
        ScrollView s = new ScrollView(a);
        s.setBackgroundColor(BG);
        s.setFillViewport(true);
        s.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    public static TextView text(Activity a, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    public static TextView label(Activity a, String s) {
        TextView t = text(a, s, 13, MUTED, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(a, 18);
        lp.bottomMargin = dp(a, 6);
        t.setLayoutParams(lp);
        return t;
    }

    public static EditText input(Activity a, String hint, String value, int inputType) {
        EditText e = new EditText(a);
        e.setHint(hint);
        if (value != null) e.setText(value);
        e.setTextSize(16);
        e.setTextColor(INK);
        e.setHintTextColor(Color.parseColor("#9AA39E"));
        e.setInputType(inputType);
        e.setSingleLine(inputType != (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE));
        e.setBackground(roundedStroke(Color.WHITE, LINE, dp(a, 1), dp(a, 12)));
        e.setPadding(dp(a, 14), dp(a, 12), dp(a, 14), dp(a, 12));
        e.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    public static Button primaryButton(Activity a, String s) {
        Button b = new Button(a);
        b.setText(s);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setBackground(rounded(TEAL, dp(a, 14)));
        b.setPadding(dp(a, 16), dp(a, 12), dp(a, 16), dp(a, 12));
        b.setStateListAnimator(null);
        return b;
    }

    public static Button secondaryButton(Activity a, String s) {
        Button b = new Button(a);
        b.setText(s);
        b.setTextSize(15);
        b.setTextColor(TEAL_DARK);
        b.setAllCaps(false);
        b.setBackground(roundedStroke(Color.WHITE, LINE, dp(a, 1), dp(a, 14)));
        b.setPadding(dp(a, 14), dp(a, 10), dp(a, 14), dp(a, 10));
        b.setStateListAnimator(null);
        return b;
    }

    public static Button dangerButton(Activity a, String s) {
        Button b = secondaryButton(a, s);
        b.setTextColor(RED);
        return b;
    }

    public static LinearLayout card(Activity a) {
        LinearLayout l = column(a);
        l.setBackground(roundedStroke(CARD, LINE, dp(a, 1), dp(a, 18)));
        l.setPadding(dp(a, 16), dp(a, 16), dp(a, 16), dp(a, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(a, 12);
        l.setLayoutParams(lp);
        l.setElevation(dp(a, 1));
        return l;
    }

    public static TextView chip(Activity a, String s, int bg, int fg) {
        TextView t = text(a, s, 12, fg, true);
        t.setBackground(rounded(bg, dp(a, 999)));
        t.setPadding(dp(a, 10), dp(a, 4), dp(a, 10), dp(a, 4));
        return t;
    }

    /** Header with optional back arrow. */
    public static LinearLayout header(final Activity a, String title, String subtitle, boolean back) {
        LinearLayout root = column(a);
        LinearLayout top = row(a);
        if (back) {
            TextView arrow = text(a, "‹", 30, TEAL_DARK, false);
            arrow.setPadding(0, 0, dp(a, 10), 0);
            arrow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { a.finish(); }
            });
            top.addView(arrow);
        }
        top.addView(text(a, title, 26, INK, true));
        root.addView(top);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(a, subtitle, 14, MUTED, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(a, 4);
            sub.setLayoutParams(lp);
            root.addView(sub);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(a, 16);
        root.setLayoutParams(lp);
        return root;
    }

    public static View spacer(Activity a, int heightDp) {
        View v = new View(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(a, heightDp)));
        return v;
    }

    public static void setMargins(View v, Activity a, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        LinearLayout.LayoutParams lp;
        if (p instanceof LinearLayout.LayoutParams) lp = (LinearLayout.LayoutParams) p;
        else lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(a, left), dp(a, top), dp(a, right), dp(a, bottom));
        v.setLayoutParams(lp);
    }

    /** Load a downsampled bitmap from an internal file path, or null. */
    public static Bitmap loadBitmap(String path, int maxSize) {
        if (path == null || path.isEmpty()) return null;
        File f = new File(path);
        if (!f.exists()) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > maxSize * 2) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try {
            return BitmapFactory.decodeFile(path, opts);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    public static ImageView photoView(Activity a, String path, int sizeDp) {
        ImageView iv = new ImageView(a);
        int size = dp(a, sizeDp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        iv.setLayoutParams(lp);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(rounded(TEAL_BG, dp(a, 14)));
        iv.setClipToOutline(true);
        Bitmap bmp = loadBitmap(path, sizeDp * 3);
        if (bmp != null) iv.setImageBitmap(bmp);
        else iv.setImageResource(android.R.drawable.ic_menu_gallery);
        iv.setColorFilter(bmp == null ? TEAL : 0);
        if (bmp != null) iv.clearColorFilter();
        return iv;
    }
}
