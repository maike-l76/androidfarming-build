package app.androidfarming;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * The single floating button. Tap: opens a small menu beside it with two actions: make the windows small
 * (or big again), and close every open window or open the closed ones again. Drag to move it anywhere on
 * the screen; the place is kept.
 */
public class FloatPanelService extends Service {
    private static final long POLL_MS = 1500L;
    /** Polls with no window and no pause before the button goes away (a window may still be starting). */
    private static final int IDLE_POLLS_TO_STOP = 3;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refresh;
    private Context ui;
    private WindowManager wm;
    private ImageView fab;
    private WindowManager.LayoutParams params;
    private boolean attached;
    private int x = -1;
    private int y = -1;
    private int idlePolls;
    private View menu;
    private final Runnable hideMenuLater = this::hideMenu;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (this.fab == null) {
            build();
        }
        raise();
        idlePolls = 0;
        refresh();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        this.handler.removeCallbacksAndMessages(null);
        try {
            if (this.wm != null && this.fab != null && this.attached) {
                this.wm.removeView(this.fab);
            }
        } catch (Throwable ignored) {
        }
        hideMenu();
        this.attached = false;
        this.fab = null;
        super.onDestroy();
    }

    private void build() {
        this.ui = new ContextThemeWrapper(this, R.style.AppTheme);
        this.wm = (WindowManager) getSystemService("window");
        int size = Ui.dp(this.ui, 56.0f);
        this.fab = new ImageView(this.ui);
        this.fab.setImageResource(R.mipmap.ic_launcher);
        this.fab.setScaleType(ImageView.ScaleType.CENTER_CROP);
        this.fab.setBackground(Ui.card(this.ui, size / 2.0f));
        this.fab.setClipToOutline(true);
        this.fab.setElevation(Ui.dp(this.ui, 8.0f));
        this.fab.setContentDescription("Close all windows / open them again");
        this.fab.setOnTouchListener(touch());

        DisplayMetrics dm = getResources().getDisplayMetrics();
        this.x = Prefs.panelX(this);
        this.y = Prefs.panelY(this);
        if (this.x < 0 || this.y < 0) {
            // First place: bottom right, above the navigation bar.
            this.x = dm.widthPixels - size - Ui.dp(this.ui, 16.0f);
            this.y = dm.heightPixels - size - Ui.dp(this.ui, 120.0f);
        }
        this.params = new WindowManager.LayoutParams(size, size, Compat.OVERLAY_TYPE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        this.params.gravity = Gravity.TOP | Gravity.START;
        place();
    }

    /** Tap toggles; a drag moves the button and does not count as a tap. */
    private View.OnTouchListener touch() {
        return new View.OnTouchListener() {
            private float downX;
            private float downY;
            private int startX;
            private int startY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        this.downX = e.getRawX();
                        this.downY = e.getRawY();
                        this.startX = FloatPanelService.this.x;
                        this.startY = FloatPanelService.this.y;
                        this.moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - this.downX);
                        int dy = (int) (e.getRawY() - this.downY);
                        if (Math.abs(dx) > Ui.dp(FloatPanelService.this.ui, 6.0f)
                                || Math.abs(dy) > Ui.dp(FloatPanelService.this.ui, 6.0f)) {
                            this.moved = true;
                        }
                        if (this.moved) {
                            FloatPanelService.this.x = this.startX + dx;
                            FloatPanelService.this.y = this.startY + dy;
                            place();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (this.moved) {
                            Prefs.setPanelPos(getApplicationContext(), FloatPanelService.this.x, FloatPanelService.this.y);
                        } else {
                            toggleMenu();
                            handler.postDelayed(poll, 300L);
                        }
                        return true;
                    default:
                        return true;
                }
            }
        };
    }

    /** Keeps the button inside the screen and puts it at its place. */
    private void place() {
        if (this.wm == null || this.fab == null) {
            return;
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = this.params.width;
        this.x = Math.max(0, Math.min(this.x, dm.widthPixels - size));
        this.y = Math.max(0, Math.min(this.y, dm.heightPixels - size));
        this.params.x = this.x;
        this.params.y = this.y;
        try {
            if (!this.attached) {
                this.wm.addView(this.fab, this.params);
                this.attached = true;
            } else {
                this.wm.updateViewLayout(this.fab, this.params);
            }
        } catch (Throwable ignored) {
            // the screen may be changing; the next update places it again
        }
    }

    /** Tap on the button: opens or closes the small menu beside it. */
    private void toggleMenu() {
        if (this.menu != null) {
            hideMenu();
        } else {
            showMenu();
        }
    }

    private void showMenu() {
        if (this.wm == null || this.fab == null) {
            return;
        }
        final Context app = getApplicationContext();
        final boolean small = Prefs.compact(app);
        final boolean paused = WindowToggle.paused(app);
        LinearLayout column = new LinearLayout(this.ui);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this.ui, 6.0f);
        column.setPadding(pad, pad, pad, pad);
        column.setBackground(Ui.card(this.ui, Ui.dp(this.ui, 18.0f)));
        column.setElevation(Ui.dp(this.ui, 8.0f));

        // Whole-screen actions.
        LinearLayout top = new LinearLayout(this.ui);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(menuItem(small ? "\u09ac\u09a1\u09bc \u0995\u09b0\u09c1\u09a8" : "\u099b\u09cb\u099f \u0995\u09b0\u09c1\u09a8",
                () -> BgWork.run(() -> Popups.shrinkAll(app, !small))));
        top.addView(menuItem("\u09b8\u09cd\u099f\u09aa \u0985\u09b2", () -> BgWork.run(() -> Popups.stopAll(app))));
        if (paused) {
            top.addView(menuItem("\u0986\u09ac\u09be\u09b0 \u0996\u09c1\u09b2\u09c1\u09a8", () -> BgWork.run(() -> WindowToggle.toggle(app))));
        }
        column.addView(top);

        // The links that are open or waiting: each one can be stopped (held) or resumed from here.
        java.util.Map<String, String> titles = new java.util.HashMap<>();
        for (RunStore.Run run : RunStore.all(app)) {
            titles.put(run.linkId, run.title != null ? run.title : run.url);
        }
        int links = 0;
        for (final String linkId : Popups.activeLinks(app)) {
            links++;
            final boolean held = Prefs.isLinkHeld(app, linkId);
            LinearLayout row = new LinearLayout(this.ui);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            String title = titles.get(linkId);
            TextView name = Ui.text(this.ui, title == null ? "\u09b2\u09bf\u0982\u0995" : title, 13.0f, R.color.text, false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setMaxWidth(Ui.dp(this.ui, 180.0f));
            row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
            if (held) {
                row.addView(menuItem("\u099a\u09be\u09b2\u09c1", () -> BgWork.run(() -> {
                    Prefs.setLinkHeld(app, linkId, false);
                    Popups.restartLink(app, linkId, true);
                })));
            } else {
                row.addView(menuItem("\u09ac\u09a8\u09cd\u09a7", () -> BgWork.run(() -> {
                    Prefs.setLinkHeld(app, linkId, true);
                    Popups.stopLink(app, linkId);
                })));
            }
            column.addView(row);
        }

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = this.params.width;
        int gap = Ui.dp(this.ui, 10.0f);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                Compat.OVERLAY_TYPE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Math.max(Ui.dp(this.ui, 8.0f), Math.min(this.x - Ui.dp(this.ui, 120.0f), dm.widthPixels - Ui.dp(this.ui, 320.0f)));
        int height = Ui.dp(this.ui, 60.0f) + Ui.dp(this.ui, 46.0f) * links;
        lp.y = this.y - height - gap;
        if (lp.y < 0) {
            lp.y = this.y + size + gap;
        }
        try {
            this.wm.addView(column, lp);
            this.menu = column;
            this.handler.removeCallbacks(this.hideMenuLater);
            this.handler.postDelayed(this.hideMenuLater, 12000L);
        } catch (Throwable ignored) {
            // the screen may be changing; the menu is simply not shown
        }
    }

    private View menuItem(String label, final Runnable action) {
        TextView item = Ui.text(this.ui, label, 14.0f, R.color.text, true);
        int h = Ui.dp(this.ui, 12.0f);
        int v = Ui.dp(this.ui, 10.0f);
        item.setPadding(h, v, h, v);
        item.setOnClickListener(view -> {
            hideMenu();
            action.run();
        });
        return item;
    }

    private void hideMenu() {
        this.handler.removeCallbacks(this.hideMenuLater);
        if (this.menu != null && this.wm != null) {
            try {
                this.wm.removeView(this.menu);
            } catch (Throwable ignored) {
                // already gone
            }
        }
        this.menu = null;
    }

    /** Puts the button back on top of the windows, so no window ever covers it. */
    private void raise() {
        hideMenu();
        if (this.attached && this.wm != null && this.fab != null) {
            try {
                this.wm.removeView(this.fab);
            } catch (Throwable ignored) {
            }
            this.attached = false;
        }
        place();
    }

    /** Shows the paused state, and stops the service once there is nothing left to show. */
    private void refresh() {
        if (this.fab == null) {
            return;
        }
        final Context app = getApplicationContext();
        BgWork.run(() -> {
            boolean paused = WindowToggle.paused(app);
            boolean any = !Popups.openWindows(app).isEmpty();
            handler.post(() -> {
                if (this.fab == null) {
                    return;
                }
                if (paused || any) {
                    idlePolls = 0;
                } else {
                    idlePolls++;
                }
                if (idlePolls >= IDLE_POLLS_TO_STOP) {
                    stopSelf();
                    return;
                }
                this.fab.setAlpha(paused ? 0.45f : 1.0f);
                this.handler.removeCallbacks(this.poll);
                this.handler.postDelayed(this.poll, POLL_MS);
            });
        });
    }
}
