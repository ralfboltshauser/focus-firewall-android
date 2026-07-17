package dev.ralf.focusfirewall;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int VPN_PERMISSION_REQUEST = 100;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 101;
    private static final int PAPER = Color.rgb(244, 245, 240);
    private static final int INK = Color.rgb(23, 26, 23);
    private static final int MUTED = Color.rgb(89, 96, 89);
    private static final int ACCENT = Color.rgb(36, 84, 58);

    private TextView trafficStatus;
    private TextView trafficDetail;
    private Button trafficButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(PAPER);
        getWindow().setNavigationBarColor(PAPER);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        setContentView(buildContent());
    }

    private View buildContent() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PAPER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(32));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                view.setPadding(dp(24) + bars.left, dp(24) + bars.top,
                        dp(24) + bars.right, dp(32) + bars.bottom);
                return insets;
            });
        }

        TextView eyebrow = text("FOCUS FIREWALL", 12, ACCENT, Typeface.BOLD);
        eyebrow.setLetterSpacing(0.14f);
        root.addView(eyebrow);

        TextView title = text("Make distraction unreachable.", 34, INK, Typeface.BOLD);
        title.setLineSpacing(0, 0.94f);
        root.addView(title, marginParams(-1, -2, 0, 14, 0, 0));

        TextView intro = text("Blocks two distracting websites. Every other domain is forwarded unchanged.",
                17, MUTED, Typeface.NORMAL);
        intro.setLineSpacing(dp(3), 1f);
        root.addView(intro, marginParams(-1, -2, 0, 12, 0, 0));

        TextView platforms = text("YouTube   •   Instagram", 14, ACCENT, Typeface.BOLD);
        root.addView(platforms, marginParams(-1, -2, 0, 22, 0, 0));

        LinearLayout trafficCard = card();
        trafficStatus = text("Traffic filter", 20, INK, Typeface.BOLD);
        trafficCard.addView(trafficStatus);
        trafficDetail = text("Checking…", 15, MUTED, Typeface.NORMAL);
        trafficCard.addView(trafficDetail, marginParams(-1, -2, 0, 6, 0, 0));
        trafficButton = button("Start traffic blocking", true);
        trafficButton.setOnClickListener(view -> toggleTrafficFilter());
        trafficCard.addView(trafficButton, marginParams(-1, dp(50), 0, 16, 0, 0));
        root.addView(trafficCard, marginParams(-1, -2, 0, 20, 0, 0));

        TextView persistenceTitle = text("Keep it running", 17, INK, Typeface.BOLD);
        root.addView(persistenceTitle);
        TextView persistenceDetail = text("After activation, set this VPN to Always-on in Android settings. " +
                "Leave “Block connections without VPN” off for this DNS-only VPN.", 14, MUTED, Typeface.NORMAL);
        persistenceDetail.setLineSpacing(dp(2), 1f);
        root.addView(persistenceDetail, marginParams(-1, -2, 0, 5, 0, 0));
        Button vpnSettings = button("Open VPN settings", false);
        vpnSettings.setOnClickListener(view -> startActivity(new Intent(Settings.ACTION_VPN_SETTINGS)));
        root.addView(vpnSettings, marginParams(-1, dp(50), 0, 14, 0, 0));

        TextView privacy = text("On-device only. No account, analytics, remote server, or browsing log.",
                12, MUTED, Typeface.NORMAL);
        privacy.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(privacy, marginParams(-1, -2, 0, 20, 0, 0));

        return scroll;
    }

    private void toggleTrafficFilter() {
        if (BlockingVpnService.isRunning()) {
            startService(new Intent(this, BlockingVpnService.class).setAction(BlockingVpnService.ACTION_STOP));
            trafficButton.postDelayed(this::refreshStatus, 250);
            return;
        }
        Intent permission = VpnService.prepare(this);
        if (permission != null) {
            startActivityForResult(permission, VPN_PERMISSION_REQUEST);
        } else {
            startTrafficService();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VPN_PERMISSION_REQUEST) {
            if (resultCode == RESULT_OK) {
                startTrafficService();
            } else {
                Toast.makeText(this, "VPN permission is required for traffic blocking", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startTrafficService() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIFICATION_PERMISSION_REQUEST);
        }
        Intent start = new Intent(this, BlockingVpnService.class).setAction(BlockingVpnService.ACTION_START);
        startForegroundService(start);
        trafficButton.postDelayed(this::refreshStatus, 400);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        boolean trafficActive = BlockingVpnService.isRunning();
        trafficStatus.setText(trafficActive ? "Traffic filter  ·  ON" : "Traffic filter  ·  OFF");
        trafficStatus.setTextColor(trafficActive ? ACCENT : INK);
        int blocked = BlockingVpnService.blockedQueryCount();
        trafficDetail.setText(trafficActive
                ? String.format(Locale.ROOT, "Active now · %d blocked DNS %s", blocked,
                blocked == 1 ? "request" : "requests")
                : "Blocked websites can currently resolve normally.");
        trafficButton.setText(trafficActive ? "Stop traffic blocking" : "Start traffic blocking");
    }

    private LinearLayout card() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), Color.rgb(222, 225, 216));
        layout.setBackground(background);
        layout.setElevation(dp(1));
        return layout;
    }

    private TextView text(String value, int sp, int color, int style) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans", style));
        return view;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans", Typeface.BOLD));
        button.setTextColor(primary ? Color.WHITE : ACCENT);
        GradientDrawable background = new GradientDrawable();
        background.setColor(primary ? ACCENT : Color.TRANSPARENT);
        background.setCornerRadius(dp(14));
        background.setStroke(dp(1), ACCENT);
        button.setBackground(background);
        return button;
    }

    private LinearLayout.LayoutParams marginParams(int width, int height,
                                                    int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
