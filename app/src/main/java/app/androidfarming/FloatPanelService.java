package app.androidfarming;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * The single floating button. Tap: close every open window. Tap again: open the closed ones again.
 * Drag to move it anywhere on the screen; the place is kept.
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
                            final Context app = getApplicationContext();
                            BgWork.run(() -> WindowToggle.toggle(app));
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

    /** Puts the button back on top of the windows, so no window ever covers it. */
    private void raise() {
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
