package dev.ralf.focusfirewall;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class BlockingVpnService extends VpnService {
    public static final String ACTION_START = "dev.ralf.focusfirewall.START";
    public static final String ACTION_APPLY_FOCUS = "dev.ralf.focusfirewall.APPLY_FOCUS";
    public static final String ACTION_CANCEL_FOCUS = "dev.ralf.focusfirewall.CANCEL_FOCUS";
    public static final String ACTION_BEGIN_TEMPORARY_UNLOCK =
            "dev.ralf.focusfirewall.BEGIN_TEMPORARY_UNLOCK";
    public static final String ACTION_END_TEMPORARY_UNLOCK =
            "dev.ralf.focusfirewall.END_TEMPORARY_UNLOCK";
    public static final String ACTION_RESTORE = "dev.ralf.focusfirewall.RESTORE";

    private static final String TAG = "FocusVpn";
    private static final String STATUS_CHANNEL_ID = "focus_firewall";
    private static final String BLOCK_ALERT_CHANNEL_ID = "blocked_attempts";
    private static final int STATUS_NOTIFICATION_ID = 1;
    private static final int BLOCK_ALERT_NOTIFICATION_ID = 2;
    private static final String VPN_ADDRESS = "10.77.0.2";
    private static final String DNS_ADDRESS = "10.77.0.1";
    private static final long RELOCK_RETRY_MILLIS = 5_000L;

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final AtomicBoolean SERVICE_ACTIVE = new AtomicBoolean(false);
    private static final AtomicInteger BLOCKED_QUERIES = new AtomicInteger(0);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService dnsExecutor = Executors.newFixedThreadPool(4);
    private final BlockAlertLimiter blockAlertLimiter = new BlockAlertLimiter();
    private final Object outputLock = new Object();
    private final Handler stateHandler = new Handler(Looper.getMainLooper());
    private final Runnable stateTimer = () -> synchronizeState(false);

    private FocusStateStore focusState;
    private FocusStatsStore focusStats;
    private ParcelFileDescriptor tunnel;
    private volatile boolean destroying;

    public static boolean isRunning() {
        return RUNNING.get();
    }

    public static boolean isServiceActive() {
        return SERVICE_ACTIVE.get();
    }

    public static int blockedQueryCount() {
        return BLOCKED_QUERIES.get();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        SERVICE_ACTIVE.set(true);
        focusState = new FocusStateStore(this);
        focusStats = new FocusStatsStore(this);
        createNotificationChannels();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        long now = System.currentTimeMillis();
        FocusSchedule session = currentSession(now);
        startForeground(STATUS_NOTIFICATION_ID,
                buildStatusNotification(session, focusState.bypassUntilMillis()));

        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            focusState.clearTemporaryBypass();
            synchronizeState(true);
            return START_STICKY;
        }
        if (ACTION_CANCEL_FOCUS.equals(action)) {
            if (session != null && session.isScheduled(now)) {
                focusState.clearSession();
            }
            synchronizeState(false);
            return START_STICKY;
        }
        if (ACTION_BEGIN_TEMPORARY_UNLOCK.equals(action)) {
            beginTemporaryUnlock();
            return START_STICKY;
        }
        if (ACTION_END_TEMPORARY_UNLOCK.equals(action)) {
            focusState.expireTemporaryBypass(now);
            synchronizeState(false);
            return START_STICKY;
        }

        boolean manualStart = intent == null;
        synchronizeState(manualStart);
        return START_STICKY;
    }

    private void synchronizeState(boolean manualStart) {
        if (destroying) {
            return;
        }
        stateHandler.removeCallbacks(stateTimer);
        long now = System.currentTimeMillis();
        FocusSchedule session = currentSession(now);
        long bypassUntil = focusState.bypassUntilMillis();
        boolean bypassExpired = bypassUntil > 0L && bypassUntil <= now;

        if (session != null && session.isScheduled(now)) {
            focusState.clearTemporaryBypass();
            updateStatusNotification(session, 0L);
            scheduleStateTimer(session.startsAtMillis, now);
            return;
        }

        if (session != null && session.isLocked(now)) {
            focusState.clearTemporaryBypass();
            if (establishTunnelIfNeeded()) {
                updateStatusNotification(session, 0L);
                scheduleStateTimer(session.locksUntilMillis, now);
            }
            return;
        }

        if (bypassUntil > now) {
            closeTunnel();
            updateStatusNotification(null, bypassUntil);
            scheduleStateTimer(bypassUntil, now);
            return;
        }

        if (bypassExpired) {
            if (establishTunnelIfNeeded()) {
                focusState.clearTemporaryBypass();
                updateStatusNotification(null, 0L);
            } else {
                updateStatusNotification(null, bypassUntil);
                scheduleStateTimer(now + RELOCK_RETRY_MILLIS, now);
            }
            return;
        }

        if (RUNNING.get()) {
            updateStatusNotification(null, 0L);
            return;
        }

        if (manualStart) {
            if (establishTunnelIfNeeded()) {
                updateStatusNotification(null, 0L);
            }
        } else {
            stopCompletely();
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

    private void beginTemporaryUnlock() {
        long now = System.currentTimeMillis();
        FocusSchedule session = currentSession(now);
        if (session != null) {
            focusState.clearTemporaryBypass();
            updateStatusNotification(session, 0L);
            scheduleNextState(session, now);
            return;
        }
        if (!RUNNING.get()) {
            stopCompletely();
            return;
        }
        long bypassUntil = focusState.beginTemporaryBypass(now);
        closeTunnel();
        updateStatusNotification(null, bypassUntil);
        scheduleStateTimer(bypassUntil, now);
    }

    private void scheduleNextState(FocusSchedule session, long now) {
        if (session != null) {
            scheduleStateTimer(session.isScheduled(now)
                    ? session.startsAtMillis : session.locksUntilMillis, now);
        }
    }

    private void scheduleStateTimer(long atMillis, long nowMillis) {
        stateHandler.removeCallbacks(stateTimer);
        stateHandler.postDelayed(stateTimer, Math.max(1L, atMillis - nowMillis));
    }

    private boolean establishTunnelIfNeeded() {
        if (RUNNING.get()) {
            return true;
        }
        try {
            ParcelFileDescriptor establishedTunnel = new Builder()
                    .setSession("Focus Firewall")
                    .setConfigureIntent(PendingIntent.getActivity(this, 0,
                            new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                    .setMtu(1500)
                    .addAddress(VPN_ADDRESS, 32)
                    .addRoute(DNS_ADDRESS, 32)
                    .addDnsServer(DNS_ADDRESS)
                    .setBlocking(true)
                    .establish();
            if (establishedTunnel == null) {
                throw new IOException("Android refused to establish the VPN interface");
            }
            tunnel = establishedTunnel;
            RUNNING.set(true);
            focusStats.startProtection(System.currentTimeMillis());
            executor.execute(() -> packetLoop(establishedTunnel));
            return true;
        } catch (IOException | RuntimeException error) {
            Log.e(TAG, "Could not start DNS filter", error);
            closeTunnel();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return false;
        }
    }

    private void packetLoop(ParcelFileDescriptor ownedTunnel) {
        Log.i(TAG, "DNS filter started; allowed queries use the current non-VPN network");
        try (FileInputStream input = new FileInputStream(ownedTunnel.getFileDescriptor());
             FileOutputStream output = new FileOutputStream(ownedTunnel.getFileDescriptor())) {
            byte[] packetBuffer = new byte[65535];
            while (RUNNING.get()) {
                int length = input.read(packetBuffer);
                if (length <= 0) {
                    continue;
                }
                IpPacket.ParsedDnsQuery query = IpPacket.parseDnsQuery(packetBuffer, length);
                if (query == null) {
                    continue;
                }

                String host = DnsMessage.firstQuestionName(query.dnsPayload(), query.dnsPayload().length);
                BlockRules.BlockedService blockedService =
                        BlockRules.blockedServiceForHost(host);
                if (blockedService != null) {
                    byte[] response = DnsMessage.errorResponse(query.dnsPayload(), 3);
                    BLOCKED_QUERIES.incrementAndGet();
                    writeDnsResponse(output, query, response);
                    boolean newDetour = showBlockedAlertIfNeeded(blockedService);
                    focusStats.recordBlockedRequest(blockedService, newDetour,
                            System.currentTimeMillis());
                    Log.d(TAG, "Blocked " + blockedService.displayName() + " DNS query");
                } else {
                    try {
                        dnsExecutor.execute(() -> writeDnsResponse(output, query,
                                forwardDns(query.dnsPayload())));
                    } catch (RejectedExecutionException stopping) {
                        if (RUNNING.get()) {
                            Log.w(TAG, "DNS worker rejected an allowed query", stopping);
                        }
                    }
                }
            }
        } catch (IOException error) {
            if (RUNNING.get()) {
                Log.e(TAG, "DNS packet loop failed", error);
            }
        } finally {
            closeTunnel(ownedTunnel);
            if (!destroying) {
                stateHandler.post(() -> synchronizeState(false));
            }
        }
    }

    private void writeDnsResponse(FileOutputStream output, IpPacket.ParsedDnsQuery query,
                                  byte[] dnsResponse) {
        if (dnsResponse == null || !RUNNING.get()) {
            return;
        }
        byte[] packet = IpPacket.buildDnsResponse(query, dnsResponse);
        synchronized (outputLock) {
            if (!RUNNING.get()) {
                return;
            }
            try {
                output.write(packet);
            } catch (IOException error) {
                if (RUNNING.get()) {
                    Log.w(TAG, "Could not write DNS response", error);
                }
            }
        }
    }

    private byte[] forwardDns(byte[] query) {
        UpstreamDns upstream = findUpstreamDns();
        try (DatagramSocket socket = new DatagramSocket()) {
            if (!protect(socket)) {
                throw new IOException("Could not protect upstream DNS socket from VPN routing");
            }
            socket.connect(upstream.address, 53);
            socket.setSoTimeout(2000);
            socket.send(new DatagramPacket(query, query.length));
            byte[] responseBuffer = new byte[65535];
            DatagramPacket response = new DatagramPacket(responseBuffer, responseBuffer.length);
            socket.receive(response);
            byte[] data = Arrays.copyOf(response.getData(), response.getLength());
            if (data.length < 2 || query.length < 2 || data[0] != query[0] || data[1] != query[1]) {
                Log.w(TAG, "Ignored upstream DNS response with a mismatched transaction ID");
                return DnsMessage.errorResponse(query, 2);
            }
            return data;
        } catch (SocketTimeoutException timeout) {
            Log.w(TAG, "Upstream DNS timed out");
            return DnsMessage.errorResponse(query, 2);
        } catch (IOException error) {
            if (RUNNING.get()) {
                Log.w(TAG, "Upstream DNS request failed", error);
            }
            return DnsMessage.errorResponse(query, 2);
        }
    }

    private UpstreamDns findUpstreamDns() {
        ConnectivityManager connectivity = getSystemService(ConnectivityManager.class);
        if (connectivity != null) {
            UpstreamDns active = upstreamFor(connectivity, connectivity.getActiveNetwork(), false);
            if (active != null) {
                return active;
            }
            Network[] networks = connectivity.getAllNetworks();
            for (boolean requireValidated : new boolean[]{true, false}) {
                for (Network network : networks) {
                    UpstreamDns candidate = upstreamFor(connectivity, network, requireValidated);
                    if (candidate != null) {
                        return candidate;
                    }
                }
            }
        }
        try {
            return new UpstreamDns(InetAddress.getByAddress(new byte[]{1, 1, 1, 1}));
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private UpstreamDns upstreamFor(ConnectivityManager connectivity, Network network,
                                    boolean requireValidated) {
        if (network == null) {
            return null;
        }
        NetworkCapabilities capabilities = connectivity.getNetworkCapabilities(network);
        if (capabilities == null
                || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                || (requireValidated
                && !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))) {
            return null;
        }
        LinkProperties properties = connectivity.getLinkProperties(network);
        List<InetAddress> servers = properties == null ? null : properties.getDnsServers();
        if (servers == null || servers.isEmpty()) {
            return null;
        }
        for (InetAddress server : servers) {
            if (server instanceof Inet4Address) {
                return new UpstreamDns(server);
            }
        }
        return new UpstreamDns(servers.get(0));
    }

    private boolean showBlockedAlertIfNeeded(BlockRules.BlockedService blockedService) {
        if (!blockAlertLimiter.shouldAlert(blockedService, SystemClock.elapsedRealtime())) {
            return false;
        }
        Intent blockedIntent = new Intent(this, MainActivity.class)
                .setAction(MainActivity.ACTION_SHOW_BLOCKED)
                .putExtra(MainActivity.EXTRA_BLOCKED_SERVICE, blockedService.key())
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(this,
                100 + blockedService.ordinal(), blockedIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification alert = new Notification.Builder(this, BLOCK_ALERT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shield)
                .setColor(0xff24543a)
                .setContentTitle(blockedService.displayName() + " is blocked")
                .setContentText("That detour ended here. Tap for a reset.")
                .setSubText("Focus Firewall")
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setPriority(Notification.PRIORITY_HIGH)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
        try {
            getSystemService(NotificationManager.class).notify(BLOCK_ALERT_NOTIFICATION_ID, alert);
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not show blocked-attempt notification", error);
        }
        return true;
    }

    private Notification buildStatusNotification(FocusSchedule session, long bypassUntil) {
        long now = System.currentTimeMillis();
        PendingIntent contentIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, STATUS_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shield)
                .setColor(0xff24543a)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE);

        if (session != null && session.isScheduled(now)) {
            builder.setContentTitle("Focus lock scheduled")
                    .setContentText((RUNNING.get() ? "Blocking is on · locks at " : "Blocking starts at ")
                            + time(session.startsAtMillis));
            builder.addAction(serviceAction("Cancel schedule", ACTION_CANCEL_FOCUS, 4));
        } else if (session != null && session.isLocked(now)) {
            builder.setContentTitle("Focus lock is active")
                    .setContentText("Blocking is locked until " + time(session.locksUntilMillis));
        } else if (bypassUntil > now) {
            builder.setContentTitle("Focus Firewall is temporarily unlocked")
                    .setContentText("Blocking returns automatically at " + time(bypassUntil));
            builder.addAction(serviceAction("Lock again now", ACTION_END_TEMPORARY_UNLOCK, 3));
        } else if (RUNNING.get()) {
            builder.setContentTitle("Focus Firewall is active")
                    .setContentText("Hold for one minute in the app to unlock temporarily");
        } else {
            builder.setContentTitle("Focus Firewall")
                    .setContentText("Preparing traffic blocking");
        }
        return builder.build();
    }

    private Notification.Action serviceAction(String label, String action, int requestCode) {
        PendingIntent intent = PendingIntent.getService(this, requestCode,
                new Intent(this, BlockingVpnService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(null, label, intent).build();
    }

    private String time(long millis) {
        return android.text.format.DateFormat.getTimeFormat(this).format(new Date(millis));
    }

    private void updateStatusNotification(FocusSchedule session, long bypassUntil) {
        Notification notification = buildStatusNotification(session, bypassUntil);
        getSystemService(NotificationManager.class).notify(STATUS_NOTIFICATION_ID, notification);
    }

    private void createNotificationChannels() {
        NotificationChannel statusChannel = new NotificationChannel(STATUS_CHANNEL_ID,
                "Blocking status", NotificationManager.IMPORTANCE_LOW);
        statusChannel.setDescription("Shows while the local traffic filter or a schedule is active");

        NotificationChannel alertChannel = new NotificationChannel(BLOCK_ALERT_CHANNEL_ID,
                "Blocked attempts", NotificationManager.IMPORTANCE_HIGH);
        alertChannel.setDescription("Shows a quiet prompt when a distracting website is blocked");
        alertChannel.setSound(null, null);
        alertChannel.enableVibration(false);

        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(statusChannel);
        notifications.createNotificationChannel(alertChannel);
    }

    private synchronized void closeTunnel() {
        RUNNING.set(false);
        ParcelFileDescriptor currentTunnel = tunnel;
        tunnel = null;
        if (currentTunnel != null) {
            focusStats.stopProtection(System.currentTimeMillis());
            try {
                currentTunnel.close();
            } catch (IOException ignored) {
            }
        }
    }

    private synchronized void closeTunnel(ParcelFileDescriptor ownedTunnel) {
        if (tunnel != ownedTunnel) {
            return;
        }
        RUNNING.set(false);
        tunnel = null;
        focusStats.stopProtection(System.currentTimeMillis());
        try {
            ownedTunnel.close();
        } catch (IOException ignored) {
        }
    }

    private void stopCompletely() {
        stateHandler.removeCallbacks(stateTimer);
        closeTunnel();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onRevoke() {
        stopCompletely();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        destroying = true;
        SERVICE_ACTIVE.set(false);
        stateHandler.removeCallbacks(stateTimer);
        closeTunnel();
        stopForeground(STOP_FOREGROUND_REMOVE);
        executor.shutdownNow();
        dnsExecutor.shutdownNow();
        super.onDestroy();
    }

    private static final class UpstreamDns {
        final InetAddress address;

        UpstreamDns(InetAddress address) {
            this.address = address;
        }
    }
}
