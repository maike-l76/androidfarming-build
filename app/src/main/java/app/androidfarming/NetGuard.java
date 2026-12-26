package app.androidfarming;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The app needs the internet: while there is none, a full-screen notice covers the screen and blocks every tap. */
final class NetGuard {
    private final Activity activity;
    private final ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback callback;
    private FrameLayout overlay;

    NetGuard(Activity activity) {
        this.activity = activity;
        this.cm = (ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    static boolean online(Context c) {
        try {
            ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = m.getActiveNetwork();
            if (n == null) {
                return false;
            }
            NetworkCapabilities caps = m.getNetworkCapabilities(n);
            return caps != null
                    && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Throwable th) {
            return false;
        }
    }

    void start() {
        update();
        if (cm == null || callback != null) {
            return;
        }
        callback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                post();
            }

            @Override
            public void onLost(Network network) {
                post();
            }

            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                post();
            }
        };
        try {
            cm.registerDefaultNetworkCallback(callback);
        } catch (Throwable th) {
            callback = null;
        }
    }

    void stop() {
        if (cm != null && callback != null) {
            try {
                cm.unregisterNetworkCallback(callback);
            } catch (Throwable ignored) {
            }
        }
        callback = null;
        removeOverlay();
    }

    private void removeOverlay() {
        FrameLayout current = overlay;
        overlay = null;
        if (current == null) {
            return;
        }
        try {
            current.animate().cancel();
            if (current.getParent() instanceof ViewGroup) {
                ((ViewGroup) current.getParent()).removeView(current);
            }
        } catch (Throwable ignored) {
            // The Activity may already have removed its decor view.
        }
    }

    private void post() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                update();
            }
        });
    }

    private void update() {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (online(activity)) {
            if (overlay != null) {
                final FrameLayout o = overlay;
                overlay = null;
                o.animate().alpha(0f).setDuration(220).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        ViewGroup p = (ViewGroup) o.getParent();
                        if (p != null) {
                            p.removeView(o);
                        }
                    }
                }).start();
            }
            return;
        }
        if (overlay != null) {
            return;
        }
        ViewGroup root = (ViewGroup) activity.getWindow().getDecorView();
        FrameLayout o = new FrameLayout(activity);
        o.setBackgroundColor(Ui.color(activity, R.color.bg));
        o.setClickable(true);
        o.setFocusable(true);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(activity, 28.0f);
        box.setPadding(pad, pad, pad, pad);
        View icon = Ui.icon(activity, R.drawable.ic_globe, 40, R.color.warn);
        FrameLayout disc = new FrameLayout(activity);
        disc.setBackground(Ui.shape(Ui.color(activity, R.color.warn_soft), Ui.dp(activity, 44.0f)));
        disc.addView(icon, new FrameLayout.LayoutParams(Ui.dp(activity, 40.0f), Ui.dp(activity, 40.0f), Gravity.CENTER));
        box.addView(disc, new LinearLayout.LayoutParams(Ui.dp(activity, 88.0f), Ui.dp(activity, 88.0f)));
        TextView title = Ui.text(activity, "No internet connection", 20.0f, R.color.text, true);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = Ui.dp(activity, 20.0f);
        box.addView(title, tp);
        TextView body = Ui.text(activity, "Android Farming needs the internet to work. Reconnect to Wi-Fi or mobile data and it will continue by itself.", 14.0f, R.color.muted, false);
        body.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.topMargin = Ui.dp(activity, 8.0f);
        box.addView(body, bp);
        TextView wait = Ui.text(activity, "Waiting for connection...", 13.0f, R.color.primary_text, true);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.topMargin = Ui.dp(activity, 18.0f);
        box.addView(wait, wp);
        wait.animate().alpha(0.3f).setDuration(900).withEndAction(new Runnable() {
            @Override
            public void run() {
            }
        }).start();
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(Ui.dp(activity, 380.0f), -2, Gravity.CENTER);
        o.addView(box, bl);
        o.setAlpha(0f);
        root.addView(o, new FrameLayout.LayoutParams(-1, -1));
        o.animate().alpha(1f).setDuration(200).start();
        overlay = o;
    }
}
