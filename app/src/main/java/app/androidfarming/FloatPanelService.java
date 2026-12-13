package app.androidfarming;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * The control button: a square dashboard button. It stays on top of every floating window and is always fully visible.
 * Tap: opens a menu (English labels) with the window actions and each open link's Stop / Resume.
 * Drag to move it anywhere on the screen; the place is kept. It stays until "Hide button" is chosen,
 * and comes back when a window opens again.
 */
public class FloatPanelService extends Service {
    private static final long POLL_MS = 1500L;
    private static final long IDLE_POLL_MS = 5000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refresh;
    private Context ui;
    private WindowManager wm;
    private ImageView fab;
    private WindowManager.LayoutParams params;
    private boolean attached;
    private int x = -1;
    private int y = -1;
    private View menu;
    private WindowManager.LayoutParams menuParams;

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
        refresh();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        this.handler.removeCallbacksAndMessages(null);
        hideMenu();
        try {
            if (this.wm != null && this.fab != null && this.attached) {
                this.wm.removeView(this.fab);
            }
        } catch (Throwable ignored) {
        }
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
        // A square control with small corners, like a dashboard button.
        this.fab.setBackground(Ui.card(this.ui, Ui.dp(this.ui, 10.0f)));
        this.fab.setClipToOutline(true);
        this.fab.setElevation(Ui.dp(this.ui, 8.0f));
        this.fab.setContentDescription("Window controls");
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

    /** Tap opens or closes the menu; a drag moves the button and does not count as a tap. */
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
                            hideMenu();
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

        column.addView(menuItem(small ? "Expand windows" : "Shrink windows",
                () -> BgWork.run(() -> Popups.shrinkAll(app, !small))));
        column.addView(menuItem(paused ? "Resume all" : "Stop all",
                () -> BgWork.run(() -> WindowToggle.toggle(app))));

        // Each link that is open or waiting: Stop holds it and closes its windows; Resume starts it again.
        Map<String, String> titles = new HashMap<>();
        for (RunStore.Run run : RunStore.all(app)) {
            titles.put(run.linkId, run.title != null ? run.title : run.url);
        }
        for (final String linkId : Popups.activeLinks(app)) {
            final boolean held = Prefs.isLinkHeld(app, linkId);
            LinearLayout row = new LinearLayout(this.ui);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            String title = titles.get(linkId);
            TextView name = Ui.text(this.ui, title == null ? "Link" : title, 13.0f, R.color.text, false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setMaxWidth(Ui.dp(this.ui, 180.0f));
            row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
            row.addView(menuItem(held ? "Resume" : "Stop", () -> BgWork.run(() -> {
                if (held) {
                    Prefs.setLinkHeld(app, linkId, false);
                    Popups.restartLink(app, linkId, true);
                } else {
                    Prefs.setLinkHeld(app, linkId, true);
                    Popups.stopLink(app, linkId);
                }
            })));
            column.addView(row);
        }
        column.addView(menuItem("Hide button", () -> stopSelf()));

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = this.params.width;
        int gap = Ui.dp(this.ui, 10.0f);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                Compat.OVERLAY_TYPE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Math.max(Ui.dp(this.ui, 8.0f), Math.min(this.x - Ui.dp(this.ui, 120.0f), dm.widthPixels - Ui.dp(this.ui, 320.0f)));
        int height = Ui.dp(this.ui, 52.0f) * (column.getChildCount() + 1);
        lp.y = this.y - height - gap;
        if (lp.y < 0) {
            lp.y = this.y + size + gap;
        }
        this.menuParams = lp;
        try {
            this.wm.addView(column, lp);
            this.menu = column;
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
        if (this.menu != null && this.wm != null) {
            try {
                this.wm.removeView(this.menu);
            } catch (Throwable ignored) {
                // already gone
            }
        }
        this.menu = null;
        this.menuParams = null;
    }

    /**
     * Puts the button, and the menu if it is open, on top of every window. Called whenever a window opens
     * or is raised, so no window ever covers the control button.
     */
    private void raise() {
        if (this.attached && this.wm != null && this.fab != null) {
            try {
                this.wm.removeView(this.fab);
            } catch (Throwable ignored) {
            }
            this.attached = false;
        }
        place();
        if (this.menu != null && this.wm != null && this.menuParams != null) {
            try {
                this.wm.removeView(this.menu);
            } catch (Throwable ignored) {
            }
            try {
                this.wm.addView(this.menu, this.menuParams);
            } catch (Throwable ignored) {
                hideMenu();
            }
        }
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

    /** Keeps the button fully visible and refreshes it. It stays until it is hidden from its menu. */
    private void refresh() {
        if (this.fab == null) {
            return;
        }
        final Context app = getApplicationContext();
        BgWork.run(() -> {
            boolean any = !Popups.openWindows(app).isEmpty() || WindowToggle.paused(app);
            handler.post(() -> {
                if (this.fab == null) {
                    return;
                }
                this.fab.setAlpha(1.0f);
                this.handler.removeCallbacks(this.poll);
                this.handler.postDelayed(this.poll, any ? POLL_MS : IDLE_POLL_MS);
            });
        });
    }
}
