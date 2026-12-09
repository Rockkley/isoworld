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
