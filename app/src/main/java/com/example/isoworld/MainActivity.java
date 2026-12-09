package com.example.isoworld;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;

public class MainActivity extends Activity {
    private GameView game;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

        FrameLayout root = new FrameLayout(this);
        game = new GameView(this);
        root.addView(game);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER);

        addButton(left, "ВПЕРЁД", () -> game.setMove(1), () -> game.setMove(0));
        addButton(left, "НАЗАД", () -> game.toggleFaceCamera(), null);
        addButton(right, "◀ 45°", () -> game.turn(-1), null);
        addButton(right, "45° ▶", () -> game.turn(1), null);
        addButton(right, "180°", () -> game.turnAround(), null);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            dp(148), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL);
        lp.leftMargin = dp(12);
        root.addView(left, lp);

        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(
            dp(172), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL);
        rp.rightMargin = dp(12);
        root.addView(right, rp);
        LinearLayout sunPanel = new LinearLayout(this);
        sunPanel.setOrientation(LinearLayout.VERTICAL);
        sunPanel.setGravity(Gravity.CENTER);
        sunPanel.setPadding(dp(14), dp(7), dp(14), dp(7));
        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(0xCC17232D);
        panelBg.setCornerRadius(dp(14));
        sunPanel.setBackground(panelBg);
        TextView sunLabel = new TextView(this);
        sunLabel.setText("СОЛНЦЕ · 225°");
        sunLabel.setTextColor(Color.WHITE);
        sunLabel.setTextSize(10);
        sunLabel.setTypeface(Typeface.DEFAULT_BOLD);
        sunLabel.setGravity(Gravity.CENTER);
        sunPanel.addView(sunLabel, new LinearLayout.LayoutParams(-1, dp(18)));
        SeekBar sunSlider = new SeekBar(this);
        sunSlider.setMax(359);
        sunSlider.setProgress(225);
        sunSlider.setContentDescription("Положение солнца");
        sunSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                game.setSunAngle(value);
                sunLabel.setText("СОЛНЦЕ · " + value + "°");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        sunPanel.addView(sunSlider, new LinearLayout.LayoutParams(dp(220), dp(34)));
        TextView blurLabel = new TextView(this);
        blurLabel.setText("РАЗМЫТИЕ · 65%");
        blurLabel.setTextColor(Color.WHITE);
        blurLabel.setTextSize(10);
        blurLabel.setTypeface(Typeface.DEFAULT_BOLD);
        blurLabel.setGravity(Gravity.CENTER);
        sunPanel.addView(blurLabel, new LinearLayout.LayoutParams(-1, dp(18)));
        SeekBar blurSlider = new SeekBar(this);
        blurSlider.setMax(100);
        blurSlider.setProgress(65);
        blurSlider.setContentDescription("Сила размытия вдали от персонажа");
        blurSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                game.setBlurStrength(value / 100f);
                blurLabel.setText("РАЗМЫТИЕ · " + value + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        sunPanel.addView(blurSlider, new LinearLayout.LayoutParams(dp(220), dp(34)));
        TextView lightLabel = new TextView(this);
        lightLabel.setText("ЗАТЕМНЕНИЕ · 65%");
        lightLabel.setTextColor(Color.WHITE);
        lightLabel.setTextSize(10);
        lightLabel.setTypeface(Typeface.DEFAULT_BOLD);
        lightLabel.setGravity(Gravity.CENTER);
        sunPanel.addView(lightLabel, new LinearLayout.LayoutParams(-1, dp(18)));
        SeekBar lightSlider = new SeekBar(this);
        lightSlider.setMax(100);
        lightSlider.setProgress(65);
        lightSlider.setContentDescription("Сила затемнения дальних и невидимых областей");
        lightSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                game.setLightStrength(value / 100f);
                lightLabel.setText("ЗАТЕМНЕНИЕ · " + value + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        sunPanel.addView(lightSlider, new LinearLayout.LayoutParams(dp(220), dp(34)));
        FrameLayout.LayoutParams sunLp = new FrameLayout.LayoutParams(
            dp(260), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        sunLp.bottomMargin = dp(16);
        root.addView(sunPanel, sunLp);

        setContentView(root);
    }

    private interface Action { void run(); }

    private void addButton(LinearLayout box, String label, Action down, Action up) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(11);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xCC263746));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(52));
        params.topMargin = dp(5);
        params.bottomMargin = dp(5);
        box.addView(button, params);

        button.setOnTouchListener((v, event) -> {
            int action = event.getAction();
            if (up == null) {
                if (action == MotionEvent.ACTION_UP) down.run();
                return true;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                down.run();
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                up.run();
                return true;
            }
            return true;
        });
    }

    private int dp(float value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override protected void onPause() {
        super.onPause();
        if (game != null) game.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (game != null) game.onResume();
    }
}
