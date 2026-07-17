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
import android.os.ParcelFileDescriptor;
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
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class BlockingVpnService extends VpnService {
    public static final String ACTION_START = "dev.ralf.focusfirewall.START";
    public static final String ACTION_STOP = "dev.ralf.focusfirewall.STOP";
    private static final String TAG = "FocusVpn";
    private static final String CHANNEL_ID = "focus_firewall";
    private static final int NOTIFICATION_ID = 1;
    private static final String VPN_ADDRESS = "10.77.0.2";
    private static final String DNS_ADDRESS = "10.77.0.1";

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final AtomicInteger BLOCKED_QUERIES = new AtomicInteger(0);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService dnsExecutor = Executors.newFixedThreadPool(4);
    private final Object outputLock = new Object();
    private ParcelFileDescriptor tunnel;

    public static boolean isRunning() {
        return RUNNING.get();
    }

    public static int blockedQueryCount() {
        return BLOCKED_QUERIES.get();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            shutdown();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (RUNNING.get()) {
            return START_STICKY;
        }

        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification());

        try {
            tunnel = new Builder()
                    .setSession("Focus Firewall")
                    .setConfigureIntent(PendingIntent.getActivity(this, 0,
                            new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                    .setMtu(1500)
                    .addAddress(VPN_ADDRESS, 32)
                    .addRoute(DNS_ADDRESS, 32)
                    .addDnsServer(DNS_ADDRESS)
                    .setBlocking(true)
                    .establish();
            if (tunnel == null) {
                throw new IOException("Android refused to establish the VPN interface");
            }
            RUNNING.set(true);
            executor.execute(this::packetLoop);
            return START_STICKY;
        } catch (IOException | RuntimeException error) {
            Log.e(TAG, "Could not start DNS filter", error);
            shutdown();
            stopSelf();
            return START_NOT_STICKY;
        }
    }

    private void packetLoop() {
        Log.i(TAG, "DNS filter started; allowed queries use the current non-VPN network");
        try (FileInputStream input = new FileInputStream(tunnel.getFileDescriptor());
             FileOutputStream output = new FileOutputStream(tunnel.getFileDescriptor())) {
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
                byte[] response;
                if (BlockRules.isBlockedHost(host)) {
                    response = DnsMessage.errorResponse(query.dnsPayload(), 3);
                    BLOCKED_QUERIES.incrementAndGet();
                    Log.d(TAG, "Blocked DNS query");
                    writeDnsResponse(output, query, response);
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
            shutdown();
            stopSelf();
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

    private static final class UpstreamDns {
        final InetAddress address;

        UpstreamDns(InetAddress address) {
            this.address = address;
        }
    }

    private Notification buildNotification() {
        PendingIntent contentIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stopIntent = PendingIntent.getService(this, 1,
                new Intent(this, BlockingVpnService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle("Focus Firewall is active")
                .setContentText("YouTube and Instagram websites are blocked")
                .setContentIntent(contentIntent)
                .addAction(new Notification.Action.Builder(null, "Stop", stopIntent).build())
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                "Blocking status", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Shows while the local traffic filter is active");
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override
    public void onRevoke() {
        shutdown();
        stopSelf();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        shutdown();
        executor.shutdownNow();
        dnsExecutor.shutdownNow();
        super.onDestroy();
    }

    private synchronized void shutdown() {
        RUNNING.set(false);
        if (tunnel != null) {
            try {
                tunnel.close();
            } catch (IOException ignored) {
            }
            tunnel = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
    }
}
