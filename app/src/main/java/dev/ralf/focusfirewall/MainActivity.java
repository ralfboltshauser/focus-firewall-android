package dev.ralf.focusfirewall;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.Locale;

public final class MainActivity extends Activity {
    static final String ACTION_SHOW_BLOCKED = "dev.ralf.focusfirewall.SHOW_BLOCKED";
    static final String EXTRA_BLOCKED_SERVICE = "blocked_service";

    private static final int VPN_PERMISSION_REQUEST = 100;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 101;
    private static final String STATE_PENDING_START = "pending_focus_start";
    private static final String STATE_PENDING_END = "pending_focus_end";
    private static final int PAPER = Color.rgb(7, 9, 8);
    private static final int SURFACE = Color.rgb(15, 18, 16);
    private static final int SURFACE_RAISED = Color.rgb(20, 24, 21);
    private static final int INK = Color.rgb(244, 246, 242);
    private static final int MUTED = Color.rgb(151, 158, 152);
    private static final int SUBTLE = Color.rgb(102, 109, 103);
    private static final int ACCENT = Color.rgb(133, 235, 173);
    private static final int ACCENT_SOFT = Color.rgb(21, 50, 33);
    private static final int HAIRLINE = Color.rgb(40, 46, 41);
    private static final int WARNING = Color.rgb(242, 200, 116);

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable uiTicker = new Runnable() {
        @Override
        public void run() {
            if (!showingBlockedScreen) {
                refreshStatus();
                uiHandler.postDelayed(this, 1000L);
            }
        }
    };

    private FocusStateStore focusState;
    private FocusStatsStore statsStore;
    private FocusSchedule pendingFocusSchedule;
    private ShieldStatusView statusVisual;
    private TextView trafficStatus;
    private TextView trafficDetail;
    private Button trafficButton;
    private TextView statsTitle;
    private TextView statsHero;
    private TextView statsDetail;
    private TextView statsToday;
    private TextView statsRequests;
    private TextView statsStreak;
    private TextView statsLevel;
    private FocusWeekChartView statsChart;
    private UnlockProgressView statsLevelProgress;
    private TextView focusLabel;
    private TextView focusTitle;
    private TextView focusDetail;
    private Button focusButton;
    private boolean showingBlockedScreen;
    private Runnable cancelActiveHold;
    private boolean relockRequestedFromUi;
    private boolean restoreRequestedFromUi;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        focusState = new FocusStateStore(this);
        statsStore = new FocusStatsStore(this);
        if (savedInstanceState != null) {
            long startsAt = savedInstanceState.getLong(STATE_PENDING_START, 0L);
            long endsAt = savedInstanceState.getLong(STATE_PENDING_END, 0L);
            if (startsAt > 0 && endsAt > startsAt) {
                pendingFocusSchedule = new FocusSchedule(startsAt, endsAt);
            }
        }
        getWindow().setStatusBarColor(PAPER);
        getWindow().setNavigationBarColor(PAPER);
        getWindow().setNavigationBarDividerColor(PAPER);
        getWindow().getDecorView().setSystemUiVisibility(0);
        showFromIntent(getIntent());
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (pendingFocusSchedule != null) {
            outState.putLong(STATE_PENDING_START, pendingFocusSchedule.startsAtMillis);
            outState.putLong(STATE_PENDING_END, pendingFocusSchedule.locksUntilMillis);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showFromIntent(intent);
    }

    private void showFromIntent(Intent intent) {
        BlockRules.BlockedService blockedService = null;
        if (intent != null && ACTION_SHOW_BLOCKED.equals(intent.getAction())) {
            blockedService = BlockRules.BlockedService.fromKey(
                    intent.getStringExtra(EXTRA_BLOCKED_SERVICE));
        }
        if (blockedService == null) {
            showDashboard();
        } else {
            showBlockedScreen(blockedService);
        }
    }

    private void showDashboard() {
        showingBlockedScreen = false;
        setContentView(buildDashboard());
        refreshStatus();
    }

    private View buildDashboard() {
        Page page = page();
        LinearLayout root = page.root;

        LinearLayout masthead = new LinearLayout(this);
        masthead.setGravity(Gravity.CENTER_VERTICAL);
        TextView wordmark = text("FOCUS / FIREWALL", 12, INK, Typeface.BOLD);
        wordmark.setLetterSpacing(0.16f);
        masthead.addView(wordmark, new LinearLayout.LayoutParams(0, -2, 1f));
        trafficStatus = statusPill("CHECKING", MUTED);
        masthead.addView(trafficStatus);
        root.addView(masthead, marginParams(-1, -2, 0, 2, 0, 24));

        TextView heroEyebrow = sectionLabel("YOUR ATTENTION");
        root.addView(heroEyebrow);
        TextView title = text("Quiet, by default.", 46, INK, Typeface.BOLD);
        title.setLineSpacing(0, 0.92f);
        title.setLetterSpacing(-0.025f);
        root.addView(title, marginParams(-1, -2, 0, 8, 0, 0));
        trafficDetail = text("Checking the private filter…", 16, MUTED, Typeface.NORMAL);
        trafficDetail.setLineSpacing(dp(3), 1f);
        root.addView(trafficDetail, marginParams(-1, -2, 0, 0, 0, 14));

        statusVisual = new ShieldStatusView(this, ACCENT, ACCENT_SOFT, HAIRLINE, INK);
        root.addView(statusVisual, marginParams(-1, dp(156), 0, 0, 0, 10));
        trafficButton = button("Start traffic blocking", true);
        trafficButton.setOnClickListener(view -> toggleTrafficFilter());
        root.addView(trafficButton, marginParams(-1, dp(56), 0, 0, 0, 30));

        root.addView(divider(), marginParams(-1, dp(1), 0, 0, 0, 28));
        root.addView(sectionLabel("TODAY"));
        statsTitle = text("The moat is quiet.", 15, MUTED, Typeface.NORMAL);
        root.addView(statsTitle, marginParams(-1, -2, 0, 6, 0, 0));
        statsHero = text("~0m", 52, INK, Typeface.BOLD);
        statsHero.setLetterSpacing(-0.035f);
        root.addView(statsHero, marginParams(-1, -2, 0, 4, 0, 0));
        TextView reclaimedLabel = text("estimated attention reclaimed", 13, SUBTLE, Typeface.NORMAL);
        root.addView(reclaimedLabel, marginParams(-1, -2, 0, 0, 0, 22));
        statsDetail = text("No interrupted detours yet.", 13, MUTED, Typeface.NORMAL);

        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        statsToday = text("0", 22, INK, Typeface.BOLD);
        statsRequests = text("0", 22, INK, Typeface.BOLD);
        statsStreak = text("0", 22, INK, Typeface.BOLD);
        metrics.addView(metric("DETOURS", statsToday, true), weightedParams());
        metrics.addView(verticalDivider(), new LinearLayout.LayoutParams(dp(1), -1));
        metrics.addView(metric("DNS BLOCKS", statsRequests, false), weightedParams());
        metrics.addView(verticalDivider(), new LinearLayout.LayoutParams(dp(1), -1));
        metrics.addView(metric("DAY STREAK", statsStreak, false), weightedParams());
        root.addView(metrics, marginParams(-1, -2, 0, 0, 0, 28));

        LinearLayout statsCard = card();
        LinearLayout statsHeading = new LinearLayout(this);
        statsHeading.setGravity(Gravity.CENTER_VERTICAL);
        TextView weekLabel = sectionLabel("PROTECTED TIME");
        statsHeading.addView(weekLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView weekRange = text("LAST 7 DAYS", 10, SUBTLE, Typeface.BOLD);
        weekRange.setLetterSpacing(0.08f);
        statsHeading.addView(weekRange);
        statsCard.addView(statsHeading);
        statsChart = new FocusWeekChartView(this, Color.rgb(47, 57, 50),
                ACCENT, MUTED, HAIRLINE);
        statsCard.addView(statsChart, marginParams(-1, dp(132), 0, 12, 0, 12));

        statsLevel = text("Shield 01", 14, INK, Typeface.BOLD);
        statsCard.addView(statsLevel);
        statsLevelProgress = new UnlockProgressView(this, HAIRLINE, ACCENT);
        statsLevelProgress.setContentDescription("Progress toward the next shield level");
        statsCard.addView(statsLevelProgress, marginParams(-1, dp(14), 0, 7, 0, 8));
        statsCard.addView(statsDetail);
        Button statsInfo = quietButton("How these numbers work  ↗");
        statsInfo.setOnClickListener(view -> showStatsMethodology());
        statsCard.addView(statsInfo, marginParams(-1, dp(46), 0, 10, 0, 0));
        root.addView(statsCard, marginParams(-1, -2, 0, 0, 0, 28));

        LinearLayout focusCard = card();
        focusLabel = sectionLabel("COMMITMENT");
        focusCard.addView(focusLabel);
        focusTitle = text("Make the decision once.", 23, INK, Typeface.BOLD);
        focusTitle.setLetterSpacing(-0.015f);
        focusCard.addView(focusTitle, marginParams(-1, -2, 0, 8, 0, 0));
        focusDetail = text("Choose a window in which even the one-minute unlock disappears.",
                14, MUTED, Typeface.NORMAL);
        focusDetail.setLineSpacing(dp(3), 1f);
        focusCard.addView(focusDetail);
        focusButton = button("Set a focus lock", false);
        focusCard.addView(focusButton, marginParams(-1, dp(52), 0, 16, 0, 0));
        root.addView(focusCard, marginParams(-1, -2, 0, 0, 0, 26));

        TextView persistenceTitle = text("Built to stay out of the way.", 16, INK, Typeface.BOLD);
        root.addView(persistenceTitle);
        TextView persistenceDetail = text("For stronger persistence, set this VPN to Always-on in Android. " +
                "Leave “Block connections without VPN” off.",
                13, MUTED, Typeface.NORMAL);
        persistenceDetail.setLineSpacing(dp(2), 1f);
        root.addView(persistenceDetail, marginParams(-1, -2, 0, 6, 0, 18));

        TextView privacy = text("PRIVATE BY DESIGN  ·  ON-DEVICE ONLY  ·  NO BROWSING LOG",
                10, SUBTLE, Typeface.BOLD);
        privacy.setLetterSpacing(0.08f);
        privacy.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(privacy);

        return page.scroll;
    }

    private void showBlockedScreen(BlockRules.BlockedService service) {
        showingBlockedScreen = true;
        uiHandler.removeCallbacks(uiTicker);
        trafficStatus = null;
        trafficDetail = null;
        trafficButton = null;
        statusVisual = null;
        statsTitle = null;
        statsHero = null;
        statsDetail = null;
        statsToday = null;
        statsRequests = null;
        statsStreak = null;
        statsLevel = null;
        statsChart = null;
        statsLevelProgress = null;
        focusLabel = null;
        focusTitle = null;
        focusDetail = null;
        focusButton = null;
        setContentView(buildBlockedScreen(service));
    }

    private View buildBlockedScreen(BlockRules.BlockedService service) {
        Page page = page();
        LinearLayout root = page.root;

        LinearLayout masthead = new LinearLayout(this);
        masthead.setGravity(Gravity.CENTER_VERTICAL);
        TextView eyebrow = text("FOCUS / FIREWALL", 12, INK, Typeface.BOLD);
        eyebrow.setLetterSpacing(0.16f);
        masthead.addView(eyebrow, new LinearLayout.LayoutParams(0, -2, 1f));
        masthead.addView(statusPill("BLOCKED", ACCENT));
        root.addView(masthead, marginParams(-1, -2, 0, 2, 0, 34));

        ShieldStatusView blockedVisual =
                new ShieldStatusView(this, ACCENT, ACCENT_SOFT, HAIRLINE, INK);
        blockedVisual.setState(true, false);
        LinearLayout.LayoutParams visualParams = new LinearLayout.LayoutParams(dp(104), dp(104));
        visualParams.gravity = Gravity.START;
        root.addView(blockedVisual, visualParams);

        TextView label = sectionLabel(service.displayName().toUpperCase(Locale.ROOT) + " STOPPED");
        root.addView(label, marginParams(-1, -2, 0, 22, 0, 0));

        TextView title = text("The impulse\nends here.", 46, INK, Typeface.BOLD);
        title.setLetterSpacing(-0.03f);
        title.setLineSpacing(0, 0.9f);
        root.addView(title, marginParams(-1, -2, 0, 10, 0, 0));

        TextView detail = text("Nothing was sent to " + service.displayName() +
                ". You have a small moment back—keep it.",
                17, MUTED, Typeface.NORMAL);
        detail.setLineSpacing(dp(3), 1f);
        root.addView(detail, marginParams(-1, -2, 0, 0, 0, 26));

        LinearLayout reset = card();
        reset.addView(sectionLabel("A TEN-SECOND RESET"));
        TextView resetTitle = text("Breathe in  ·  4\nHold  ·  2\nBreathe out  ·  4",
                20, INK, Typeface.NORMAL);
        resetTitle.setLineSpacing(dp(8), 1f);
        reset.addView(resetTitle, marginParams(-1, -2, 0, 14, 0, 0));
        root.addView(reset, marginParams(-1, -2, 0, 0, 0, 22));

        Button home = button("Return to what matters", true);
        home.setOnClickListener(view -> returnToHome());
        root.addView(home, marginParams(-1, dp(56), 0, 0, 0, 0));

        Button dashboard = quietButton("Open firewall");
        dashboard.setOnClickListener(view -> showDashboard());
        root.addView(dashboard, marginParams(-1, dp(50), 0, 8, 0, 0));

        TextView privacy = text("THIS MOMENT STAYS ON YOUR DEVICE",
                10, SUBTLE, Typeface.BOLD);
        privacy.setLetterSpacing(0.08f);
        privacy.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(privacy, marginParams(-1, -2, 0, 20, 0, 0));

        return page.scroll;
    }

    private void returnToHome() {
        Intent home = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(home);
        finish();
    }

    private Page page() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PAPER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(32));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                view.setPadding(dp(20) + bars.left, dp(18) + bars.top,
                        dp(20) + bars.right, dp(32) + bars.bottom);
                return insets;
            });
        }
        return new Page(scroll, root);
    }

    private void toggleTrafficFilter() {
        long now = System.currentTimeMillis();
        FocusSchedule session = currentSession(now);
        long bypassUntil = focusState.bypassUntilMillis();
        if (bypassUntil > now) {
            sendServiceAction(BlockingVpnService.ACTION_END_TEMPORARY_UNLOCK);
            Toast.makeText(this, "Blocking restored", Toast.LENGTH_SHORT).show();
            uiHandler.postDelayed(this::refreshStatus, 150L);
            return;
        }
        if (BlockingVpnService.isRunning()) {
            if (session != null) {
                Toast.makeText(this, session.isScheduled(now)
                                ? "Cancel the scheduled lock before requesting an unlock"
                                : "Focus lock is active until " + timeWithDay(session.locksUntilMillis),
                        Toast.LENGTH_LONG).show();
            } else {
                showHoldToUnlockDialog();
            }
            return;
        }
        requestVpnPermission(null);
    }

    private void requestVpnPermission(FocusSchedule schedule) {
        pendingFocusSchedule = schedule;
        Intent permission = VpnService.prepare(this);
        if (permission != null) {
            startActivityForResult(permission, VPN_PERMISSION_REQUEST);
        } else if (pendingFocusSchedule != null) {
            commitPendingFocusSchedule();
        } else {
            startTrafficService();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != VPN_PERMISSION_REQUEST) {
            return;
        }
        if (resultCode == RESULT_OK) {
            if (pendingFocusSchedule != null) {
                commitPendingFocusSchedule();
            } else {
                startTrafficService();
            }
        } else {
            pendingFocusSchedule = null;
            Toast.makeText(this, "VPN permission is required for traffic blocking",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void startTrafficService() {
        requestNotificationPermissionIfNeeded();
        sendServiceAction(BlockingVpnService.ACTION_START);
        if (trafficButton != null) {
            trafficButton.postDelayed(this::refreshStatus, 400L);
        }
    }

    private void commitPendingFocusSchedule() {
        FocusSchedule schedule = pendingFocusSchedule;
        pendingFocusSchedule = null;
        if (schedule == null) {
            return;
        }
        focusState.saveSession(schedule);
        requestNotificationPermissionIfNeeded();
        sendServiceAction(BlockingVpnService.ACTION_APPLY_FOCUS);
        boolean scheduled = schedule.isScheduled(System.currentTimeMillis());
        Toast.makeText(this, scheduled
                        ? "Focus lock scheduled for " + timeWithDay(schedule.startsAtMillis)
                        : "Focus lock active until " + timeWithDay(schedule.locksUntilMillis),
                Toast.LENGTH_LONG).show();
        uiHandler.postDelayed(this::refreshStatus, 200L);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIFICATION_PERMISSION_REQUEST);
        }
    }

    private void sendServiceAction(String action) {
        Intent intent = new Intent(this, BlockingVpnService.class).setAction(action);
        startForegroundService(intent);
    }

    private void showFocusSetup() {
        final boolean[] delayed = {false};
        final boolean[] midnight = {false};

        Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetContent();
        sheet.addView(sheetEyebrow("NEW COMMITMENT"));
        sheet.addView(text("When should focus be non-negotiable?", 27, INK, Typeface.BOLD),
                marginParams(-1, -2, 0, 8, 0, 0));
        TextView explanation = text("Choose when the lock begins and when unlock controls return.",
                15, MUTED, Typeface.NORMAL);
        explanation.setLineSpacing(dp(2), 1f);
        sheet.addView(explanation, marginParams(-1, -2, 0, 0, 0, 18));

        sheet.addView(text("STARTS", 11, MUTED, Typeface.BOLD));
        Button nowChoice = choiceButton("Now");
        Button laterChoice = choiceButton("In 15 min");
        sheet.addView(choiceRow(nowChoice, laterChoice), marginParams(-1, dp(48), 0, 6, 0, 16));

        sheet.addView(text("UNLOCK CONTROLS RETURN", 11, MUTED, Typeface.BOLD));
        Button hourChoice = choiceButton("1 hour later");
        Button midnightChoice = choiceButton("At midnight");
        sheet.addView(choiceRow(hourChoice, midnightChoice), marginParams(-1, dp(48), 0, 6, 0, 16));

        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        preview.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable previewBackground = new GradientDrawable();
        previewBackground.setColor(ACCENT_SOFT);
        previewBackground.setCornerRadius(dp(14));
        preview.setBackground(previewBackground);
        TextView previewTitle = text("", 15, ACCENT, Typeface.BOLD);
        TextView previewDetail = text("", 13, MUTED, Typeface.NORMAL);
        preview.addView(previewTitle);
        preview.addView(previewDetail, marginParams(-1, -2, 0, 3, 0, 0));
        sheet.addView(preview, marginParams(-1, -2, 0, 0, 0, 16));

        TextView boundary = text("Once it starts, this app will not shorten the lock. Android VPN " +
                "settings and uninstall remain device-level escape routes.",
                12, MUTED, Typeface.NORMAL);
        boundary.setLineSpacing(dp(2), 1f);
        sheet.addView(boundary, marginParams(-1, -2, 0, 0, 0, 16));

        Button commit = button("Lock for 1 hour", true);
        sheet.addView(commit, marginParams(-1, dp(52), 0, 0, 0, 0));
        Button dismiss = button("Not now", false);
        dismiss.setOnClickListener(view -> dialog.dismiss());
        sheet.addView(dismiss, marginParams(-1, dp(48), 0, 9, 0, 0));

        Runnable update = () -> {
            styleChoice(nowChoice, !delayed[0]);
            styleChoice(laterChoice, delayed[0]);
            styleChoice(hourChoice, !midnight[0]);
            styleChoice(midnightChoice, midnight[0]);
            FocusSchedule schedule = draftSchedule(delayed[0], midnight[0]);
            previewTitle.setText((schedule.isScheduled(System.currentTimeMillis())
                    ? "Starts " + timeWithDay(schedule.startsAtMillis)
                    : "Starts now") + "  →  " + timeWithDay(schedule.locksUntilMillis));
            previewDetail.setText("Blocking remains on afterward; only unlock controls return.");
            if (delayed[0]) {
                commit.setText(midnight[0] ? "Schedule lock until midnight" : "Schedule 1-hour lock");
            } else {
                commit.setText(midnight[0] ? "Lock until midnight" : "Lock for 1 hour");
            }
        };
        nowChoice.setOnClickListener(view -> {
            delayed[0] = false;
            update.run();
        });
        laterChoice.setOnClickListener(view -> {
            delayed[0] = true;
            update.run();
        });
        hourChoice.setOnClickListener(view -> {
            midnight[0] = false;
            update.run();
        });
        midnightChoice.setOnClickListener(view -> {
            midnight[0] = true;
            update.run();
        });
        commit.setOnClickListener(view -> {
            FocusSchedule schedule = draftSchedule(delayed[0], midnight[0]);
            dialog.dismiss();
            requestVpnPermission(schedule);
        });
        update.run();

        dialog.setContentView(sheet);
        showBottomSheet(dialog);
    }

    private FocusSchedule draftSchedule(boolean delayed, boolean midnight) {
        long now = System.currentTimeMillis();
        return midnight
                ? FocusSchedule.untilMidnight(now, delayed, ZoneId.systemDefault())
                : FocusSchedule.forOneHour(now, delayed);
    }

    private void showHoldToUnlockDialog() {
        UnlockHold hold = new UnlockHold();
        final boolean[] completed = {false};
        final Runnable[] ticker = new Runnable[1];
        final Runnable[] cancel = new Runnable[1];

        Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetContent();
        sheet.addView(sheetEyebrow("TEMPORARY UNLOCK"));
        sheet.addView(text("Hold for one full minute.", 28, INK, Typeface.BOLD),
                marginParams(-1, -2, 0, 8, 0, 0));
        TextView detail = text("Keep your finger down continuously. Lifting it—even near the end—" +
                "resets the progress. A completed hold unlocks the firewall for 15 minutes only.",
                16, MUTED, Typeface.NORMAL);
        detail.setLineSpacing(dp(3), 1f);
        sheet.addView(detail, marginParams(-1, -2, 0, 0, 0, 18));

        Button holdButton = button("Press and hold · 1:00", true);
        holdButton.setContentDescription(
                "Press and hold continuously for one minute to unlock for fifteen minutes");
        sheet.addView(holdButton, marginParams(-1, dp(58), 0, 0, 0, 0));

        UnlockProgressView progress = new UnlockProgressView(this, HAIRLINE, ACCENT);
        sheet.addView(progress, marginParams(-1, dp(22), 0, 8, 0, 0));
        TextView progressLabel = text("0% · Lift to reset", 12, MUTED, Typeface.BOLD);
        progressLabel.setGravity(Gravity.CENTER_HORIZONTAL);
        sheet.addView(progressLabel, marginParams(-1, -2, 0, 2, 0, 16));

        cancel[0] = () -> {
            uiHandler.removeCallbacks(ticker[0]);
            hold.release();
            if (!completed[0]) {
                progress.setProgress(0f);
                holdButton.setText("Press and hold · 1:00");
                progressLabel.setText("0% · Lift to reset");
            }
        };
        cancelActiveHold = cancel[0];

        ticker[0] = new Runnable() {
            @Override
            public void run() {
                if (!hold.isHolding() || completed[0]) {
                    return;
                }
                long now = SystemClock.elapsedRealtime();
                float value = hold.progress(now);
                progress.setProgress(value);
                long remaining = UnlockHold.REQUIRED_HOLD_MILLIS - hold.heldMillis(now);
                holdButton.setText("Keep holding · " + countdown(remaining));
                progressLabel.setText(String.format(Locale.ROOT, "%d%% · Lift to reset",
                        Math.min(100, Math.round(value * 100f))));
                if (hold.isComplete(now)) {
                    completed[0] = true;
                    hold.release();
                    progress.setProgress(1f);
                    progressLabel.setText("100% · Unlocked for 15 minutes");
                    holdButton.setText("Temporary unlock active");
                    holdButton.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
                    sendServiceAction(BlockingVpnService.ACTION_BEGIN_TEMPORARY_UNLOCK);
                    Toast.makeText(MainActivity.this,
                            "Firewall unlocked for 15 minutes — it will lock again automatically",
                            Toast.LENGTH_LONG).show();
                    uiHandler.postDelayed(() -> {
                        dialog.dismiss();
                        refreshStatus();
                    }, 350L);
                    return;
                }
                uiHandler.postDelayed(this, 50L);
            }
        };

        holdButton.setOnTouchListener((view, event) -> {
            if (completed[0]) {
                return true;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    cancel[0].run();
                    hold.press(SystemClock.elapsedRealtime());
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    ticker[0].run();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (event.getX() < 0f || event.getX() > view.getWidth()
                            || event.getY() < 0f || event.getY() > view.getHeight()) {
                        cancel[0].run();
                        view.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    cancel[0].run();
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                default:
                    return true;
            }
        });

        Button keepBlocking = button("Keep blocking", false);
        keepBlocking.setOnClickListener(view -> dialog.dismiss());
        sheet.addView(keepBlocking, marginParams(-1, dp(48), 0, 9, 0, 0));

        dialog.setOnDismissListener(ignored -> {
            cancel[0].run();
            if (cancelActiveHold == cancel[0]) {
                cancelActiveHold = null;
            }
        });
        dialog.setContentView(sheet);
        showBottomSheet(dialog);
    }

    private void confirmCancelSchedule(FocusSchedule session) {
        new AlertDialog.Builder(this)
                .setTitle("Cancel scheduled lock?")
                .setMessage("It has not started yet. Blocking will remain " +
                        (BlockingVpnService.isRunning() ? "on." : "off."))
                .setNegativeButton("Keep schedule", null)
                .setPositiveButton("Cancel schedule", (dialog, which) -> {
                    focusState.clearSession();
                    sendServiceAction(BlockingVpnService.ACTION_CANCEL_FOCUS);
                    Toast.makeText(this, "Scheduled focus lock canceled", Toast.LENGTH_SHORT).show();
                    uiHandler.postDelayed(this::refreshStatus, 150L);
                })
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        uiHandler.removeCallbacks(uiTicker);
        if (!showingBlockedScreen) {
            refreshStatus();
            uiHandler.postDelayed(uiTicker, 1000L);
        }
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(uiTicker);
        if (cancelActiveHold != null) {
            cancelActiveHold.run();
        }
        super.onPause();
    }

    private void refreshStatus() {
        if (trafficStatus == null || trafficDetail == null || trafficButton == null ||
                focusLabel == null || focusTitle == null || focusDetail == null || focusButton == null) {
            return;
        }
        long now = System.currentTimeMillis();
        FocusSchedule session = currentSession(now);
        long bypassUntil = focusState.bypassUntilMillis();
        if (bypassUntil > 0L && bypassUntil <= now && !BlockingVpnService.isRunning()) {
            if (!relockRequestedFromUi) {
                relockRequestedFromUi = true;
                sendServiceAction(BlockingVpnService.ACTION_END_TEMPORARY_UNLOCK);
            }
            bypassUntil = 0L;
        } else {
            relockRequestedFromUi = false;
        }
        boolean trafficActive = BlockingVpnService.isRunning();
        boolean temporarilyUnlocked = bypassUntil > now;
        if (temporarilyUnlocked && !BlockingVpnService.isServiceActive()
                && !restoreRequestedFromUi) {
            restoreRequestedFromUi = true;
            sendServiceAction(BlockingVpnService.ACTION_RESTORE);
        } else if (BlockingVpnService.isServiceActive() || !temporarilyUnlocked) {
            restoreRequestedFromUi = false;
        }
        trafficStatus.setText(temporarilyUnlocked ? "PAUSED" : trafficActive ? "PROTECTED" : "OFFLINE");
        trafficStatus.setTextColor(temporarilyUnlocked ? WARNING : trafficActive ? ACCENT : MUTED);
        if (statusVisual != null) {
            statusVisual.setState(trafficActive, temporarilyUnlocked);
        }
        int blocked = BlockingVpnService.blockedQueryCount();
        refreshStats(now);

        if (temporarilyUnlocked) {
            trafficDetail.setText("A temporary opening. Protection returns in " +
                    countdown(bypassUntil - now) + ".");
            trafficButton.setText("Lock again now");
        } else if (!trafficActive) {
            trafficDetail.setText(session != null && session.isScheduled(now)
                    ? "Offline now. Your commitment begins at " + timeWithDay(session.startsAtMillis) + "."
                    : "YouTube and Instagram can currently reach you.");
            trafficButton.setText(session != null ? "Start blocking now" : "Start traffic blocking");
        } else if (session != null && session.isLocked(now)) {
            trafficDetail.setText("Commitment active until " + timeWithDay(session.locksUntilMillis) +
                    ". Nothing to negotiate.");
            trafficButton.setText("Locked until " + timeWithDay(session.locksUntilMillis));
        } else if (session != null && session.isScheduled(now)) {
            trafficDetail.setText("Protected now. Commitment begins at " +
                    timeWithDay(session.startsAtMillis) + ".");
            trafficButton.setText("Focus lock scheduled");
        } else {
            trafficDetail.setText("YouTube and Instagram are unreachable. " + blockedCount(blocked) + ".");
            trafficButton.setText("Request a 15-minute opening");
        }

        if (session != null && session.isScheduled(now)) {
            focusLabel.setText("FOCUS LOCK  •  SCHEDULED");
            focusTitle.setText("Starts at " + timeWithDay(session.startsAtMillis));
            focusDetail.setText("Then locked until " + timeWithDay(session.locksUntilMillis) +
                    ". You can cancel freely before it begins.");
            focusButton.setText("Cancel scheduled lock");
            setButtonEnabled(focusButton, true);
            focusButton.setOnClickListener(view -> confirmCancelSchedule(session));
        } else if (session != null && session.isLocked(now)) {
            focusLabel.setText("FOCUS LOCK  •  ACTIVE");
            focusTitle.setText("Locked until " + timeWithDay(session.locksUntilMillis));
            focusDetail.setText("No unlock request is available during this commitment. " +
                    "The normal one-minute hold returns afterward.");
            focusButton.setText("Commitment active");
            setButtonEnabled(focusButton, false);
            focusButton.setOnClickListener(null);
        } else if (temporarilyUnlocked) {
            focusLabel.setText("TEMPORARY UNLOCK");
            focusTitle.setText("Locks again in " + countdown(bypassUntil - now));
            focusDetail.setText("The 15-minute window ends at " + timeWithDay(bypassUntil) +
                    ". You can restore blocking sooner.");
            focusButton.setText("Lock again now");
            setButtonEnabled(focusButton, true);
            focusButton.setOnClickListener(view -> {
                sendServiceAction(BlockingVpnService.ACTION_END_TEMPORARY_UNLOCK);
                Toast.makeText(this, "Blocking restored", Toast.LENGTH_SHORT).show();
                uiHandler.postDelayed(this::refreshStatus, 150L);
            });
        } else {
            focusLabel.setText("FOCUS LOCK");
            focusTitle.setText("Make it non-negotiable.");
            focusDetail.setText("Unlocking requires a continuous one-minute hold and lasts at most 15 minutes.");
            focusButton.setText("Set a focus lock");
            setButtonEnabled(focusButton, true);
            focusButton.setOnClickListener(view -> showFocusSetup());
        }
    }

    private FocusSchedule currentSession(long now) {
        FocusSchedule session = focusState.session();
        if (session != null && session.isExpired(now)) {
            focusState.clearSession();
            return null;
        }
        return session;
    }

    private String blockedCount(int count) {
        return String.format(Locale.ROOT, "%d blocked DNS %s", count,
                count == 1 ? "request" : "requests");
    }

    private void refreshStats(long nowMillis) {
        if (statsHero == null || statsChart == null || statsLevelProgress == null) {
            return;
        }
        FocusStatsSnapshot stats = statsStore.snapshot(nowMillis);
        statsHero.setText("~" + formatDuration(stats.estimatedSavedMillis()));
        statsTitle.setText(detourHeadline(stats.todayDetours));
        statsDetail.setText(String.format(Locale.ROOT,
                "%d interrupted %s total · YouTube %d · Instagram %d",
                stats.totalDetours, stats.totalDetours == 1 ? "detour" : "detours",
                stats.youtubeDetours, stats.instagramDetours));
        statsToday.setText(String.format(Locale.ROOT, "%d", stats.todayDetours));
        statsRequests.setText(String.format(Locale.ROOT, "%d", stats.totalBlockedRequests));
        statsStreak.setText(String.format(Locale.ROOT, "%d", stats.shieldStreakDays));
        statsChart.setData(stats.weekEpochDays, stats.weekProtectedMillis);
        statsLevel.setText(String.format(Locale.ROOT, "SHIELD %02d  ·  %s PROTECTED",
                stats.shieldLevel,
                formatDuration(stats.totalProtectedMillis).toUpperCase(Locale.ROOT)));
        statsLevelProgress.setProgress(stats.shieldLevelProgress);
    }

    private String detourHeadline(long todayDetours) {
        if (todayDetours <= 0L) {
            return "The moat is quiet.";
        }
        if (todayDetours == 1L) {
            return "One detour met the moat.";
        }
        return todayDetours + " detours hit the moat. The castle is fine.";
    }

    private String formatDuration(long millis) {
        long safeMillis = Math.max(0L, millis);
        long totalMinutes = safeMillis / 60_000L;
        if (safeMillis % 60_000L >= 30_000L && totalMinutes < Long.MAX_VALUE) {
            totalMinutes++;
        }
        if (totalMinutes < 60L) {
            return totalMinutes + " min";
        }
        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;
        if (hours < 48L) {
            return minutes == 0L ? hours + "h" : hours + "h " + minutes + "m";
        }
        long days = hours / 24L;
        long remainingHours = hours % 24L;
        return remainingHours == 0L ? days + "d" : days + "d " + remainingHours + "h";
    }

    private String countdown(long millis) {
        long totalSeconds = Math.max(0L, (millis + 999L) / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
    }

    private String timeWithDay(long millis) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        LocalDate target = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate();
        String formattedTime = android.text.format.DateFormat.getTimeFormat(this)
                .format(new Date(millis));
        if (today.equals(target)) {
            return formattedTime;
        }
        return android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(millis)) +
                " · " + formattedTime;
    }

    private void showStatsMethodology() {
        Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetContent();
        sheet.addView(sheetEyebrow("ABOUT YOUR LEDGER"));
        TextView title = text("Honest numbers,\nnot dopamine bait.", 30, INK, Typeface.BOLD);
        title.setLetterSpacing(-0.02f);
        title.setLineSpacing(0, 0.94f);
        sheet.addView(title, marginParams(-1, -2, 0, 10, 0, 0));
        TextView intro = text("The app keeps the measurement deliberately simple and inspectable.",
                15, MUTED, Typeface.NORMAL);
        intro.setLineSpacing(dp(3), 1f);
        sheet.addView(intro, marginParams(-1, -2, 0, 0, 0, 22));
        sheet.addView(methodRow("01", "DNS blocks are exact",
                "Every blocked lookup is counted on this phone."));
        sheet.addView(methodRow("02", "Detours are human-scale",
                "Repeated lookups within 20 seconds count as one interrupted detour."),
                marginParams(-1, -2, 0, 16, 0, 0));
        sheet.addView(methodRow("03", "Reclaimed time is an estimate",
                "Each detour represents five minutes you may have kept."),
                marginParams(-1, -2, 0, 16, 0, 0));
        sheet.addView(methodRow("04", "Progress rewards protection",
                "Streaks and shield levels use protected time—not attempts to visit blocked sites."),
                marginParams(-1, -2, 0, 16, 0, 22));
        Button done = button("Understood", true);
        done.setOnClickListener(view -> dialog.dismiss());
        sheet.addView(done, marginParams(-1, dp(54), 0, 0, 0, 0));
        dialog.setContentView(sheet);
        showBottomSheet(dialog);
    }

    private LinearLayout methodRow(String number, String title, String detail) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView index = text(number, 11, ACCENT, Typeface.BOLD);
        index.setLetterSpacing(0.08f);
        row.addView(index, new LinearLayout.LayoutParams(dp(42), -2));
        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(text(title, 15, INK, Typeface.BOLD));
        TextView body = text(detail, 13, MUTED, Typeface.NORMAL);
        body.setLineSpacing(dp(2), 1f);
        copy.addView(body, marginParams(-1, -2, 0, 3, 0, 0));
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        return row;
    }

    private Dialog bottomSheet() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }

    private LinearLayout sheetContent() {
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(22), dp(24), dp(22), dp(24));
        GradientDrawable background = new GradientDrawable();
        background.setColor(SURFACE_RAISED);
        background.setCornerRadii(new float[]{dp(26), dp(26), dp(26), dp(26), 0, 0, 0, 0});
        background.setStroke(dp(1), HAIRLINE);
        sheet.setBackground(background);
        return sheet;
    }

    private TextView sheetEyebrow(String value) {
        TextView label = text(value, 11, ACCENT, Typeface.BOLD);
        label.setLetterSpacing(0.13f);
        return label;
    }

    private LinearLayout choiceRow(Button first, Button second) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams firstParams = new LinearLayout.LayoutParams(0, -1, 1f);
        firstParams.setMarginEnd(dp(5));
        row.addView(first, firstParams);
        LinearLayout.LayoutParams secondParams = new LinearLayout.LayoutParams(0, -1, 1f);
        secondParams.setMarginStart(dp(5));
        row.addView(second, secondParams);
        return row;
    }

    private Button choiceButton(String label) {
        Button choice = new Button(this);
        choice.setText(label);
        choice.setTextSize(13);
        choice.setAllCaps(false);
        choice.setTypeface(Typeface.create("sans", Typeface.BOLD));
        choice.setPadding(dp(8), 0, dp(8), 0);
        return choice;
    }

    private void styleChoice(Button choice, boolean selected) {
        choice.setTextColor(selected ? ACCENT : MUTED);
        GradientDrawable background = new GradientDrawable();
        background.setColor(selected ? ACCENT_SOFT : SURFACE);
        background.setCornerRadius(dp(13));
        background.setStroke(dp(1), selected ? ACCENT : HAIRLINE);
        choice.setBackground(background);
    }

    private void showBottomSheet(Dialog dialog) {
        dialog.show();
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        window.setGravity(Gravity.BOTTOM);
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.dimAmount = 0.68f;
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setAttributes(attributes);
    }

    private LinearLayout card() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(18), dp(19), dp(18), dp(18));
        GradientDrawable background = new GradientDrawable();
        background.setColor(SURFACE);
        background.setCornerRadius(dp(20));
        background.setStroke(dp(1), HAIRLINE);
        layout.setBackground(background);
        return layout;
    }

    private LinearLayout metric(String label, TextView value, boolean first) {
        LinearLayout metric = new LinearLayout(this);
        metric.setOrientation(LinearLayout.VERTICAL);
        metric.setPadding(first ? 0 : dp(14), 0, 0, 0);
        TextView labelView = text(label, 9, SUBTLE, Typeface.BOLD);
        labelView.setLetterSpacing(0.08f);
        metric.addView(labelView);
        metric.addView(value, marginParams(-1, -2, 0, 4, 0, 0));
        return metric;
    }

    private TextView sectionLabel(String value) {
        TextView label = text(value, 10, ACCENT, Typeface.BOLD);
        label.setLetterSpacing(0.15f);
        return label;
    }

    private TextView statusPill(String value, int color) {
        TextView pill = text(value, 9, color, Typeface.BOLD);
        pill.setLetterSpacing(0.1f);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(11), dp(6), dp(11), dp(6));
        GradientDrawable background = new GradientDrawable();
        background.setColor(SURFACE);
        background.setCornerRadius(dp(99));
        background.setStroke(dp(1), HAIRLINE);
        pill.setBackground(background);
        return pill;
    }

    private View divider() {
        View line = new View(this);
        line.setBackgroundColor(HAIRLINE);
        return line;
    }

    private View verticalDivider() {
        View line = divider();
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(1), -1);
        params.setMargins(0, dp(2), 0, dp(2));
        line.setLayoutParams(params);
        return line;
    }

    private LinearLayout.LayoutParams weightedParams() {
        return new LinearLayout.LayoutParams(0, -2, 1f);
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
        Button result = new Button(this);
        result.setText(label);
        result.setTextSize(14);
        result.setAllCaps(false);
        result.setTypeface(Typeface.create("sans", Typeface.BOLD));
        result.setTextColor(primary ? PAPER : INK);
        GradientDrawable background = new GradientDrawable();
        background.setColor(primary ? INK : SURFACE);
        background.setCornerRadius(dp(16));
        background.setStroke(dp(1), primary ? INK : HAIRLINE);
        result.setBackground(background);
        return result;
    }

    private Button quietButton(String label) {
        Button result = button(label, false);
        result.setTextColor(MUTED);
        result.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        result.setPadding(0, 0, 0, 0);
        result.setBackgroundColor(Color.TRANSPARENT);
        return result;
    }

    private void setButtonEnabled(Button button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.52f);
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

    private static final class Page {
        final ScrollView scroll;
        final LinearLayout root;

        Page(ScrollView scroll, LinearLayout root) {
            this.scroll = scroll;
            this.root = root;
        }
    }
}
