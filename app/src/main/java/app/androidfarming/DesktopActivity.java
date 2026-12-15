package app.androidfarming;

import android.app.Activity;
import android.app.LocalActivityManager;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The desktop of the app. Every screen opens as a window on it: a window can be moved, resized,
 * minimised, maximised and closed, and the taskbar at the bottom switches between them. On a small
 * screen (a phone held upright) every window fills the screen.
 */
public class DesktopActivity extends BaseActivity {
    @Override
    protected int readableMaxDp() {
        return 0;
    }

    /** One screen the desktop can open. */
    private static final class App {
        final Class<?> type;
        final int titleRes;
        final String tab;
        final String letter;

        App(Class<?> type, int titleRes, String tab, String letter) {
            this.type = type;
            this.titleRes = titleRes;
            this.tab = tab;
            this.letter = letter;
        }
    }

    private static final App[] APPS = {
        new App(MainActivity.class, R.string.desk_new_order, "order", "N"),
        new App(MainActivity.class, R.string.desk_accounts, "accounts", "A"),
        new App(MainActivity.class, R.string.desk_pages, "pages", "P"),
        new App(AccountCheckActivity.class, R.string.desk_account_check, null, "C"),
        new App(LinksActivity.class, R.string.desk_links, null, "L"),
        new App(SettingsActivity.class, R.string.desk_settings, null, "S"),
    };

    /** One open window. The top of the list is the focused one. */
    private final class DeskWindow {
        final App app;
        final String id;
        final FrameLayout root;
        final FrameLayout frame;
        final View titleBar;
        boolean minimized;
        boolean maximized;
        int x;
        int y;
        int w;
        int h;
        int savedX;
        int savedY;
        int savedW;
        int savedH;

        DeskWindow(App app, String id, FrameLayout root, FrameLayout frame, View titleBar) {
            this.app = app;
            this.id = id;
            this.root = root;
            this.frame = frame;
            this.titleBar = titleBar;
        }
    }

    private LocalActivityManager manager;
    private FrameLayout desk;
    private LinearLayout taskbarApps;
    private LinearLayout taskbarWindows;
    private TextView clock;
    private final List<DeskWindow> windows = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            DesktopActivity.this.handler.postDelayed(this, 30000L);
        }
    };
    private int sequence;
    private int cascade;

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.manager = new LocalActivityManager(this, false);
        this.manager.dispatchCreate(null);
        setContentView(buildUi());
        this.desk.post(new Runnable() {
            @Override
            public void run() {
                openApp(APPS[0]);
            }
        });
        this.desk.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if ((r - l) != (or - ol) || (b - t) != (ob - ot)) {
                    fitAll();
                }
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        this.manager.dispatchResume();
        // A window whose screen finished itself (for example after a sign-out) closes on the desktop too.
        for (DeskWindow win : new ArrayList<>(this.windows)) {
            Activity activity = this.manager.getActivity(win.id);
            if (activity == null || activity.isFinishing()) {
                removeWindow(win);
            }
        }
        this.handler.post(this.tick);
    }

    @Override
    public void onPause() {
        this.handler.removeCallbacks(this.tick);
        this.manager.dispatchPause(isFinishing());
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        this.handler.removeCallbacks(this.tick);
        this.manager.dispatchDestroy(isFinishing());
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Back puts the focused window away first; with no window open it leaves the desktop.
        DeskWindow top = topVisible();
        if (top != null) {
            minimize(top);
            return;
        }
        super.onBackPressed();
    }

    // ---- Layout -----------------------------------------------------------

    /** The desktop is laid out at this fixed size (dp) and scaled to fit the phone screen, so every size and font stays in proportion. */
    private static final int CANVAS_W_DP = 1280;
    private static final int CANVAS_H_DP = 720;
    private static final int SIDEBAR_DP = 220;

    private View buildUi() {
        final LinearLayout canvas = new LinearLayout(this);
        canvas.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable wallpaper = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {Ui.color(this, R.color.bg), Ui.color(this, R.color.surface)});
        canvas.setBackground(wallpaper);

        canvas.addView(buildSidebar(), new LinearLayout.LayoutParams(Ui.dp(this, SIDEBAR_DP), -1));
        this.desk = new FrameLayout(this);
        canvas.addView(this.desk, new LinearLayout.LayoutParams(0, -1, 1.0f));

        FrameLayout stage = new FrameLayout(this) {
            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                fitCanvas(this, canvas);
            }
        };
        stage.setBackgroundColor(Ui.color(this, R.color.bg));
        stage.addView(canvas, new FrameLayout.LayoutParams(Ui.dp(this, CANVAS_W_DP), Ui.dp(this, CANVAS_H_DP)));
        return stage;
    }

    /** Scales the fixed-size desktop uniformly so it fills the screen, centred, without changing its proportions. */
    private static void fitCanvas(FrameLayout stage, View canvas) {
        int w = canvas.getWidth();
        int h = canvas.getHeight();
        if (w <= 0 || h <= 0 || stage.getWidth() <= 0 || stage.getHeight() <= 0) {
            return;
        }
        float scale = Math.min((float) stage.getWidth() / w, (float) stage.getHeight() / h);
        canvas.setPivotX(0f);
        canvas.setPivotY(0f);
        canvas.setScaleX(scale);
        canvas.setScaleY(scale);
        canvas.setTranslationX((stage.getWidth() - w * scale) / 2f);
        canvas.setTranslationY((stage.getHeight() - h * scale) / 2f);
    }

    /** The permanent side panel: the screens to open, the open windows, and the clock. */
    private View buildSidebar() {
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 10.0f));
        GradientDrawable background = Ui.shape(Ui.color(this, R.color.surface), 0.0f);
        background.setStroke(Ui.dp(this, 1.0f), Ui.color(this, R.color.outline));
        side.setBackground(background);

        LinearLayout items = new LinearLayout(this);
        items.setOrientation(LinearLayout.VERTICAL);
        this.taskbarApps = new LinearLayout(this);
        this.taskbarApps.setOrientation(LinearLayout.VERTICAL);
        for (App app : APPS) {
            this.taskbarApps.addView(launcher(app), pillParams());
        }
        items.addView(this.taskbarApps, new LinearLayout.LayoutParams(-1, -2));

        View divider = new View(this);
        divider.setBackgroundColor(Ui.color(this, R.color.outline));
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 1.0f));
        dividerParams.topMargin = Ui.dp(this, 6.0f);
        dividerParams.bottomMargin = Ui.dp(this, 6.0f);
        items.addView(divider, dividerParams);

        this.taskbarWindows = new LinearLayout(this);
        this.taskbarWindows.setOrientation(LinearLayout.VERTICAL);
        items.addView(this.taskbarWindows, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(items, new LinearLayout.LayoutParams(-1, -2));
        side.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        this.clock = new TextView(this);
        this.clock.setTextColor(Ui.color(this, R.color.muted));
        this.clock.setTextSize(14.0f);
        this.clock.setTypeface(null, android.graphics.Typeface.BOLD);
        this.clock.setGravity(Gravity.CENTER);
        side.addView(this.clock, new LinearLayout.LayoutParams(-1, -2));
        return side;
    }

    private LinearLayout.LayoutParams pillParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Ui.dp(this, 42.0f));
        params.bottomMargin = Ui.dp(this, 6.0f);
        return params;
    }

    private View launcher(final App app) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(Ui.dp(this, 6.0f), 0, Ui.dp(this, 14.0f), 0);
        pill.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12.0f)));
        TextView badge = new TextView(this);
        badge.setText(app.letter);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(Ui.color(this, R.color.on_primary));
        badge.setTextSize(13.0f);
        badge.setTypeface(null, android.graphics.Typeface.BOLD);
        badge.setBackground(Ui.shape(Ui.color(this, R.color.primary), Ui.dp(this, 9.0f)));
        pill.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 28.0f), Ui.dp(this, 28.0f)));
        TextView label = new TextView(this);
        label.setText(app.titleRes);
        label.setTextColor(Ui.color(this, R.color.text));
        label.setTextSize(13.0f);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-2, -2);
        labelParams.leftMargin = Ui.dp(this, 8.0f);
        pill.addView(label, labelParams);
        pill.setClickable(true);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openApp(app);
            }
        });
        return pill;
    }

    private void updateClock() {
        this.clock.setText(new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
    }

    /** Rebuilds the window buttons on the taskbar: the focused one is highlighted, minimised ones are dimmed. */
    private void refreshTaskbar() {
        this.taskbarWindows.removeAllViews();
        DeskWindow focused = topVisible();
        for (final DeskWindow win : this.windows) {
            TextView chip = new TextView(this);
            chip.setText(win.app.titleRes);
            chip.setSingleLine(true);
            chip.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 12.0f), 0);
            chip.setGravity(Gravity.CENTER);
            boolean active = win == focused;
            chip.setTextColor(Ui.color(this, active ? R.color.on_primary : (win.minimized ? R.color.muted : R.color.text)));
            chip.setTextSize(13.0f);
            chip.setBackground(Ui.shape(Ui.color(this, active ? R.color.primary : R.color.chip), Ui.dp(this, 10.0f)));
            chip.setClickable(true);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (win.minimized) {
                        focus(win);
                    } else if (win == topVisible()) {
                        minimize(win);
                    } else {
                        focus(win);
                    }
                }
            });
            this.taskbarWindows.addView(chip, pillParams());
        }
    }

    // ---- Windows ----------------------------------------------------------

    private void openApp(App app) {
        DeskWindow existing = find(app.type);
        if (existing != null) {
            if (app.tab != null && !app.tab.equals(existing.app.tab)) {
                // The accounts screen shows one tab at a time, so a different tab reopens it.
                removeWindow(existing);
            } else {
                focus(existing);
                return;
            }
        }
        openWindow(app);
    }

    private DeskWindow find(Class<?> type) {
        for (DeskWindow win : this.windows) {
            if (win.app.type == type) {
                return win;
            }
        }
        return null;
    }

    private void openWindow(App app) {
        String id = "win" + (++this.sequence);
        Intent intent = new Intent(this, app.type);
        if (app.tab != null) {
            intent.putExtra("tab", app.tab);
        }
        Window window = this.manager.startActivity(id, intent);
        View content = window.getDecorView();
        ViewGroup oldParent = (ViewGroup) content.getParent();
        if (oldParent != null) {
            oldParent.removeView(content);
        }

        final FrameLayout root = new FrameLayout(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable border = Ui.shape(Ui.color(this, R.color.surface), Ui.dp(this, 14.0f));
        border.setStroke(Ui.dp(this, 1.0f), Ui.color(this, R.color.outline_strong));
        column.setBackground(border);
        column.setClipToOutline(true);

        final TextView title = new TextView(this);
        title.setText(app.titleRes);
        title.setTextColor(Ui.color(this, R.color.text));
        title.setTextSize(14.0f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setSingleLine(true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setBackground(Ui.shape(Ui.color(this, R.color.chip), 0.0f));
        title.setPadding(Ui.dp(this, 14.0f), 0, Ui.dp(this, 6.0f), 0);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(title, new LinearLayout.LayoutParams(0, -1, 1.0f));

        final FrameLayout frame = new FrameLayout(this) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                // Any touch on the window brings it to the front, whatever the screen does with it.
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    focusFrom(this);
                }
                return false;
            }
        };
        frame.addView(content, new FrameLayout.LayoutParams(-1, -1));

        bar.addView(windowButton("–", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DeskWindow win = findById(root);
                if (win != null) {
                    minimize(win);
                }
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), -1));
        bar.addView(windowButton("□", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DeskWindow win = findById(root);
                if (win != null) {
                    toggleMaximize(win);
                }
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), -1));
        bar.addView(windowButton("×", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DeskWindow win = findById(root);
                if (win != null) {
                    removeWindow(win);
                }
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), -1));
        bar.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this, 40.0f)));

        column.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 40.0f)));
        column.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        View grip = new View(this);
        grip.setBackground(Ui.shape(Ui.color(this, R.color.outline_strong), Ui.dp(this, 3.0f)));
        FrameLayout.LayoutParams gripParams = new FrameLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f), Gravity.BOTTOM | Gravity.END);
        root.addView(grip, gripParams);

        DeskWindow win = new DeskWindow(app, id, root, frame, bar);
        this.windows.add(win);
        this.desk.addView(root, new FrameLayout.LayoutParams(0, 0));
        placeNew(win, grip);
        focus(win);
    }

    private View windowButton(String glyph, View.OnClickListener listener) {
        TextView button = new TextView(this);
        button.setText(glyph);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(16.0f);
        button.setTextColor(Ui.color(this, R.color.muted));
        button.setClickable(true);
        button.setOnClickListener(listener);
        return button;
    }

    /** Finds the window a root view belongs to (the buttons are created before the window object exists). */
    private DeskWindow findById(FrameLayout root) {
        for (DeskWindow win : this.windows) {
            if (win.root == root) {
                return win;
            }
        }
        return null;
    }

    /** Looks up the window that owns a frame by walking up to its root. */
    private void focusFrom(View frame) {
        View node = frame;
        while (node != null && node.getParent() != this.desk) {
            node = node.getParent() instanceof View ? (View) node.getParent() : null;
        }
        if (node instanceof FrameLayout) {
            DeskWindow win = findById((FrameLayout) node);
            if (win != null) {
                focus(win);
            }
        }
    }

    private void placeNew(DeskWindow win, View grip) {
        int deskW = this.desk.getWidth();
        int deskH = this.desk.getHeight();
        if (deskW <= 0 || deskH <= 0) {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            deskW = dm.widthPixels;
            deskH = dm.heightPixels - Ui.dp(this, 60.0f);
        }
        boolean small = isSmallScreen();
        int offset = Ui.dp(this, 28.0f) * (this.cascade % 6);
        this.cascade++;
        if (small) {
            win.maximized = true;
            win.x = 0;
            win.y = 0;
            win.w = deskW;
            win.h = deskH;
        } else {
            win.w = Math.min(deskW - Ui.dp(this, 24.0f), Math.max(Ui.dp(this, 460.0f), (int) (deskW * 0.72f)));
            win.h = Math.min(deskH - Ui.dp(this, 24.0f), Math.max(Ui.dp(this, 380.0f), (int) (deskH * 0.86f)));
            win.x = Math.min(Ui.dp(this, 12.0f) + offset, Math.max(0, deskW - win.w));
            win.y = Math.min(Ui.dp(this, 12.0f) + offset, Math.max(0, deskH - win.h));
        }
        applyBounds(win);
        grip.setVisibility(small ? View.GONE : View.VISIBLE);
        if (!small) {
            attachDrag(win);
            attachResize(win, grip);
        }
    }

    /** The screen is always a single full-size area beside the sidebar, so windows never float. */
    private boolean isSmallScreen() {
        return true;
    }

    private void applyBounds(DeskWindow win) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(win.w, win.h);
        params.leftMargin = win.x;
        params.topMargin = win.y;
        win.root.setLayoutParams(params);
    }

    /** Drag by the title bar. */
    private void attachDrag(final DeskWindow win) {
        win.titleBar.setOnTouchListener(new View.OnTouchListener() {
            private float startX;
            private float startY;
            private int originX;
            private int originY;

            @Override
            public boolean onTouch(View view, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        this.startX = ev.getRawX();
                        this.startY = ev.getRawY();
                        this.originX = win.x;
                        this.originY = win.y;
                        focus(win);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (win.maximized) {
                            return true;
                        }
                        win.x = clamp((int) (this.originX + ev.getRawX() - this.startX), 0, desk.getWidth() - win.w);
                        win.y = clamp((int) (this.originY + ev.getRawY() - this.startY), 0, desk.getHeight() - Ui.dp(DesktopActivity.this, 40.0f));
                        applyBounds(win);
                        return true;
                    default:
                        return true;
                }
            }
        });
    }

    /** Resize from the corner grip. */
    private void attachResize(final DeskWindow win, View grip) {
        grip.setOnTouchListener(new View.OnTouchListener() {
            private float startX;
            private float startY;
            private int originW;
            private int originH;

            @Override
            public boolean onTouch(View view, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        this.startX = ev.getRawX();
                        this.startY = ev.getRawY();
                        this.originW = win.w;
                        this.originH = win.h;
                        focus(win);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (win.maximized) {
                            return true;
                        }
                        int minW = Ui.dp(DesktopActivity.this, 320.0f);
                        int minH = Ui.dp(DesktopActivity.this, 260.0f);
                        win.w = clamp((int) (this.originW + ev.getRawX() - this.startX), minW, desk.getWidth() - win.x);
                        win.h = clamp((int) (this.originH + ev.getRawY() - this.startY), minH, desk.getHeight() - win.y);
                        applyBounds(win);
                        return true;
                    default:
                        return true;
                }
            }
        });
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, Math.max(min, max)));
    }

    private void focus(DeskWindow win) {
        if (win.minimized) {
            win.minimized = false;
            win.root.setVisibility(View.VISIBLE);
        }
        this.windows.remove(win);
        this.windows.add(win);
        win.root.bringToFront();
        this.desk.invalidate();
        refreshTaskbar();
    }

    private void minimize(DeskWindow win) {
        win.minimized = true;
        win.root.setVisibility(View.GONE);
        refreshTaskbar();
    }

    private void toggleMaximize(DeskWindow win) {
        if (win.maximized) {
            win.maximized = false;
            win.x = win.savedX;
            win.y = win.savedY;
            win.w = win.savedW;
            win.h = win.savedH;
        } else {
            win.savedX = win.x;
            win.savedY = win.y;
            win.savedW = win.w;
            win.savedH = win.h;
            win.maximized = true;
            win.x = 0;
            win.y = 0;
            win.w = desk.getWidth();
            win.h = desk.getHeight();
        }
        applyBounds(win);
        focus(win);
    }

    private void removeWindow(DeskWindow win) {
        this.manager.destroyActivity(win.id, true);
        this.desk.removeView(win.root);
        this.windows.remove(win);
        refreshTaskbar();
    }

    /** The focused window that is not minimised, or null. */
    private DeskWindow topVisible() {
        for (int i = this.windows.size() - 1; i >= 0; i--) {
            DeskWindow win = this.windows.get(i);
            if (!win.minimized) {
                return win;
            }
        }
        return null;
    }

    /** After the desktop changes size (rotation, split screen) every window is brought back inside it. */
    private void fitAll() {
        boolean small = isSmallScreen();
        int deskW = this.desk.getWidth();
        int deskH = this.desk.getHeight();
        for (DeskWindow win : this.windows) {
            if (small) {
                win.maximized = true;
            }
            if (win.maximized) {
                win.x = 0;
                win.y = 0;
                win.w = deskW;
                win.h = deskH;
            } else {
                win.w = Math.min(win.w, deskW);
                win.h = Math.min(win.h, deskH);
                win.x = clamp(win.x, 0, deskW - win.w);
                win.y = clamp(win.y, 0, deskH - win.h);
            }
            applyBounds(win);
        }
    }
}
