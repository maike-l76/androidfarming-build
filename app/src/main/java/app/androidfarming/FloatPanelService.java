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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The control button: a square dashboard button. It stays on top of every floating window and is always fully visible.
 * Tap: opens a menu (English labels) with the window actions and each open link's Stop / Resume.
 * The menu stays open until it is closed ("Close" or a second tap on the button); its actions do not close it,
 * and its contents update in place while it is open. Drag to move the button; the place is kept.
 * It stays until "Hide button" is chosen, and comes back when a window opens again.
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
    private TextView menuHeader;
    private LinearLayout menuBody;
    /** The group frame: a full-screen panel with a centre card. The windows of a run sit inside the card. */
    private View frame;
    private TextView frameCount;

    /** Everything the menu shows, read once per update. */
    private static final class MenuData {
        boolean small;
        boolean paused;
        int open;
        int limit;
        int queued;
        final Map<String, String> titles = new HashMap<>();
        final List<String> links = new ArrayList<>();
        final Set<String> held = new HashSet<>();
    }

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
        try {
            if (this.wm != null && this.frame != null) {
                this.wm.removeView(this.frame);
            }
        } catch (Throwable ignored) {
        }
        this.frame = null;
        this.frameCount = null;
        this.attached = false;
        this.fab = null;
        super.onDestroy();
    }

    private void build() {
        this.ui = new ContextThemeWrapper(this, R.style.AppTheme);
        this.wm = (WindowManager) getSystemService("window");
        buildFrame();
        int size = Ui.dp(this.ui, 56.0f);
        this.fab = new ImageView(this.ui);
        Ui.setPrimaryLogo(this.fab, this);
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

    /**
     * The group frame: a dark full-screen panel with a centre card and the running count of followed pages.
     * It is added before the windows, so they sit on top of it; it shows only while windows are open.
     */
    private void buildFrame() {
        if (this.frame != null || this.wm == null) {
            return;
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int status = systemBar("status_bar_height");
        int nav = systemBar("navigation_bar_height");
        int h = Math.max(1, dm.heightPixels - status - nav);
        int w = dm.widthPixels;
        FrameLayout root = new FrameLayout(this.ui);
        root.setBackgroundColor(Ui.color(this.ui, R.color.floating_panel));
        LinearLayout card = new LinearLayout(this.ui);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(Ui.color(this.ui, R.color.surface), Ui.dp(this.ui, 18.0f)));
        this.frameCount = Ui.text(this.ui, "Followed: 0", 20.0f, R.color.text, true);
        this.frameCount.setGravity(Gravity.CENTER);
        card.addView(this.frameCount, new LinearLayout.LayoutParams(-1, Math.round(h * 0.09f)));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(Math.round(w * 0.92f), Math.round(h * 0.86f));
        cardLp.leftMargin = Math.round(w * 0.04f);
        cardLp.topMargin = status + Math.round(h * 0.10f);
        root.addView(card, cardLp);
        this.frame = root;
        root.setVisibility(View.GONE);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1, Compat.OVERLAY_TYPE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        try {
            this.wm.addView(root, lp);
        } catch (Throwable ignored) {
            this.frame = null;
            return;
        }
        // Windows opened before the frame existed must sit on top of it: place them again.
        if (!Popups.openWindows(getApplicationContext()).isEmpty()) {
            Popups.arrange(getApplicationContext());
        }
    }

    private int systemBar(String name) {
        int id = getResources().getIdentifier(name, "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    /** Shows the frame while windows are open, and the number of followed pages across all batches. */
    private void updateFrame(int followed, boolean open) {
        if (this.frame == null) {
            return;
        }
        this.frame.setVisibility(open ? View.VISIBLE : View.GONE);
        if (this.frameCount != null) {
            this.frameCount.setText("Followed: " + followed);
        }
    }

    /** A tap opens or closes the menu; a drag moves the button and does not count as a tap. */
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
                            // Dragging moves only the button; an open menu stays open (it has a fixed place).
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

        LinearLayout panel = new LinearLayout(this.ui);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.shape(Ui.color(this.ui, R.color.surface), Ui.dp(this.ui, Ui.RADIUS_CARD)));
        panel.setElevation(Ui.dp(this.ui, 4.0f));

        // A small grab handle, like a bottom sheet, so the panel reads as one fixed, professional block.
        View handle = new View(this.ui);
        handle.setBackground(Ui.shape(Ui.color(this.ui, R.color.outline), Ui.dp(this.ui, 3.0f)));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(Ui.dp(this.ui, 36.0f), Ui.dp(this.ui, 4.0f));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.topMargin = Ui.dp(this.ui, 8.0f);
        handleLp.bottomMargin = Ui.dp(this.ui, 6.0f);
        panel.addView(handle, handleLp);

        // Header: what the panel controls and how many windows are open (updated in place).
        this.menuHeader = Ui.text(this.ui, "WINDOWS", 11.0f, R.color.muted, true);
        this.menuHeader.setLetterSpacing(0.08f);
        this.menuHeader.setGravity(Gravity.CENTER_HORIZONTAL);
        this.menuHeader.setPadding(Ui.dp(this.ui, 14.0f), 0, Ui.dp(this.ui, 14.0f), Ui.dp(this.ui, 8.0f));
        panel.addView(this.menuHeader, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(Ui.divider(this.ui));

        // The rows; rebuilt in place on every update while the menu is open.
        this.menuBody = new LinearLayout(this.ui);
        this.menuBody.setOrientation(LinearLayout.VERTICAL);
        panel.addView(this.menuBody, new LinearLayout.LayoutParams(-1, -2));

        panel.addView(Ui.divider(this.ui));
        panel.addView(menuItem("Close", R.color.text, this::hideMenu));
        panel.addView(menuItem("Hide button", R.color.muted, () -> stopSelf()));

        // Fixed at the bottom, centered, with equal margins on both sides: not tied to the button's
        // position, so it always reads the same way, however the button was dragged.
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int sideMargin = Ui.dp(this.ui, 20.0f);
        int panelWidth = Math.min(dm.widthPixels - sideMargin * 2, Ui.dp(this.ui, 420.0f));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                panelWidth, WindowManager.LayoutParams.WRAP_CONTENT,
                Compat.OVERLAY_TYPE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.y = Ui.dp(this.ui, 36.0f);
        this.menuParams = lp;
        try {
            this.wm.addView(panel, lp);
            this.menu = panel;
            BgWork.run(() -> {
                MenuData data = loadMenuData(app);
                handler.post(() -> {
                    if (this.menu != null) {
                        fillMenu(data);
                    }
                });
            });
        } catch (Throwable ignored) {
            // the screen may be changing; the menu is simply not shown
            hideMenu();
        }
    }

    /** Reads everything the menu shows. Safe to call off the UI thread. */
    private static MenuData loadMenuData(Context app) {
        MenuData d = new MenuData();
        d.small = Prefs.compact(app);
        d.paused = WindowToggle.paused(app);
        d.open = Popups.openWindows(app).size();
        d.limit = Popups.capacity(app);
        Set<String> activeAccounts = Popups.busyAccounts(app);
        for (RunStore.Run run : RunStore.all(app)) {
            d.titles.put(run.linkId, run.title != null ? run.title : run.url);
            int claimed = 0;
            for (String accountId : activeAccounts) {
                if (run.linkId.equals(Popups.linkOf(app, accountId))) {
                    claimed++;
                }
            }
            d.queued += Math.max(0, run.waiting() - claimed);
        }
        d.links.addAll(Popups.activeLinks(app));
        for (String linkId : d.links) {
            if (Prefs.isLinkHeld(app, linkId)) {
                d.held.add(linkId);
            }
        }
        return d;
    }

    /** Rebuilds the menu rows from the data, on the UI thread. The panel itself stays on screen. */
    private void fillMenu(MenuData d) {
        if (this.menu == null || this.menuBody == null || this.menuHeader == null) {
            return;
        }
        final Context app = getApplicationContext();
        this.menuHeader.setText("WINDOWS  ·  " + d.open + " / " + d.limit);
        this.menuBody.removeAllViews();

        this.menuBody.addView(menuItem(d.small ? "Expand windows" : "Shrink windows", R.color.text,
                () -> BgWork.run(() -> Popups.shrinkAll(app, !d.small))));
        this.menuBody.addView(menuItem(d.paused ? "Resume all" : "Stop all", R.color.text,
                () -> BgWork.run(() -> WindowToggle.toggle(app))));
        if (d.queued > 0) {
            TextView queue = Ui.text(this.ui, "Queued: " + d.queued + " pages waiting for a free window",
                    12.0f, R.color.muted, false);
            queue.setPadding(Ui.dp(this.ui, 16.0f), Ui.dp(this.ui, 4.0f),
                    Ui.dp(this.ui, 16.0f), Ui.dp(this.ui, 8.0f));
            this.menuBody.addView(queue, new LinearLayout.LayoutParams(-1, -2));
        }

        // Each link that is open or waiting: Stop holds it and closes its windows; Resume starts it again.
        if (d.links.isEmpty()) {
            TextView none = Ui.text(this.ui, "No links running", 13.0f, R.color.muted, false);
            none.setPadding(Ui.dp(this.ui, 16.0f), Ui.dp(this.ui, 8.0f), Ui.dp(this.ui, 16.0f), Ui.dp(this.ui, 12.0f));
            this.menuBody.addView(none, new LinearLayout.LayoutParams(-1, -2));
        } else {
            this.menuBody.addView(Ui.divider(this.ui));
            for (final String linkId : d.links) {
                final boolean held = d.held.contains(linkId);
                String title = d.titles.get(linkId);
                this.menuBody.addView(menuItem((held ? "Resume  " : "Stop  ") + (title == null ? "link" : title),
                        held ? R.color.primary : R.color.danger, () -> BgWork.run(() -> {
                            if (held) {
                                Prefs.setLinkHeld(app, linkId, false);
                                Popups.restartLink(app, linkId, true);
                            } else {
                                Prefs.setLinkHeld(app, linkId, true);
                                Popups.stopLink(app, linkId);
                            }
                        })));
            }
        }
    }

    /** One full-width row of the panel: a label in the given colour, with a press highlight. The menu stays open. */
    private View menuItem(String label, int colorRes, final Runnable action) {
        TextView item = Ui.text(this.ui, label, 14.0f, colorRes, false);
        item.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        item.setSingleLine(true);
        item.setEllipsize(TextUtils.TruncateAt.END);
        int h = Ui.dp(this.ui, 16.0f);
        item.setPadding(h, Ui.dp(this.ui, 9.0f), h, Ui.dp(this.ui, 9.0f));
        item.setMinHeight(Ui.dp(this.ui, Ui.TOUCH_MIN));
        item.setBackground(Ui.ripple(this.ui, null, 0.0f));
        item.setOnClickListener(view -> action.run());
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
        this.menuHeader = null;
        this.menuBody = null;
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

    /**
     * Keeps the button fully visible and refreshes it. While the menu is open its rows are refreshed in place
     * (window counts, Stop / Resume) without closing it. It stays until it is hidden from its menu.
     */
    private void refresh() {
        if (this.fab == null) {
            return;
        }
        final Context app = getApplicationContext();
        final boolean menuOpen = this.menu != null; // read on the UI thread
        BgWork.run(() -> {
            boolean open = !Popups.openWindows(app).isEmpty();
            boolean any = open || WindowToggle.paused(app);
            // A single window opens full screen: the group frame is shown only for several windows.
            boolean frame = open && Popups.groupFrame(app);
            int followed = 0;
            for (RunStore.Run run : RunStore.all(app)) {
                followed += OpenedStore.finishedFor(app, run.linkId).size();
            }
            final int total = followed;
            final MenuData data = menuOpen ? loadMenuData(app) : null;
            handler.post(() -> {
                if (this.fab == null) {
                    return;
                }
                updateFrame(total, frame);
                this.fab.setAlpha(1.0f);
                if (data != null) {
                    fillMenu(data);
                }
                this.handler.removeCallbacks(this.poll);
                this.handler.postDelayed(this.poll, any ? POLL_MS : IDLE_POLL_MS);
            });
        });
    }
}
