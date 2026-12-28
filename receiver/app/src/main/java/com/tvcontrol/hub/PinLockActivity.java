package com.tvcontrol.hub;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Full-screen D-pad 4-digit PIN lock shown when a restricted app is opened. */
public class PinLockActivity extends Activity {

    private String targetPkg = "";
    private String entered = "";
    private TextView dots;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        targetPkg = getIntent().getStringExtra("target_pkg");
        if (targetPkg == null) targetPkg = "";
        String appName = StatsUtil.appLabel(getPackageManager(), targetPkg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF080B12);

        TextView title = new TextView(this);
        title.setText("Parental Lock: " + appName);
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Enter 4-digit PIN to unlock for 30 minutes");
        sub.setTextColor(0xFFA0AEC0);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = 12;
        root.addView(sub, sp);

        dots = new TextView(this);
        dots.setText("○ ○ ○ ○");
        dots.setTextColor(0xFF38BDF8);
        dots.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp.topMargin = 20;
        dp.bottomMargin = 24;
        root.addView(dots, dp);

        String[][] rows = {{"1","2","3"},{"4","5","6"},{"7","8","9"},{"⌫","0","Home"}};
        for (String[] r : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            for (String key : r) {
                Button b = new Button(this);
                b.setText(key);
                b.setAllCaps(false);
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
                b.setTextColor(Color.WHITE);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(0xFF1A2235);
                bg.setCornerRadius(18);
                bg.setStroke(2, 0x33FFFFFF);
                b.setBackground(bg);
                b.setOnClickListener(v -> onKey(key));
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(150, 74);
                bp.setMargins(8, 8, 8, 8);
                row.addView(b, bp);
            }
            root.addView(row);
        }

        setContentView(root);
    }

    private void onKey(String key) {
        if ("Home".equals(key)) {
            goHome();
            return;
        }
        if ("⌫".equals(key)) {
            if (!entered.isEmpty()) entered = entered.substring(0, entered.length() - 1);
            updateDots();
            return;
        }
        if (entered.length() < 4) entered += key;
        updateDots();
        if (entered.length() == 4) {
            if (HubPrefs.checkPin(this, entered)) {
                HubPrefs.tempUnlock(this, targetPkg, 30L * 60_000L);
                finish();
            } else {
                Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                entered = "";
                updateDots();
            }
        }
    }

    private void updateDots() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) sb.append(" ");
            sb.append(i < entered.length() ? "●" : "○");
        }
        dots.setText(sb.toString());
    }

    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(home);
        finish();
    }

    @Override
    public void onBackPressed() {
        goHome();
    }
}
