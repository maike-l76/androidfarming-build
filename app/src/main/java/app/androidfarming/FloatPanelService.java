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
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The control panel above the floating windows. Closed, it is a round app-icon button that can be dragged
 * anywhere; opened, it shows the controls. It stays above every window until the user closes it with ×.
 * Data is read in the background and the lists are only redrawn when something changed, so it never blocks the screen.
 */
public class FloatPanelService extends Service {
    private static final long POLL_MS = 1000L;
    private static final class Row {
        final String name;
        final int done;
        final int total;

        Row(String name, int done, int total) {
            this.name = name;
            this.done = done;
            this.total = total;
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refresh;
    private final Set<String> selected = new HashSet<>();
    private Context ui;
    private WindowManager wm;
    private LinearLayout panel;
    private LinearLayout body;
    private ImageView fab;
    private TextView subtitle;
    private TextView selectAll;
    private TextView closeSelected;
    private TextView emptyText;
    private ScrollView scroll;
    private LinearLayout list;
    private LinearLayout progressBox;
    private boolean attached;
    private boolean expanded;
    private int panelX = -1;
    private int panelY = -1;
    private int lastCount = -1;
    private String lastSignature = "";
    private List<String[]> shown = new ArrayList<>();

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (this.panel == null) {
            build();
        }
        // A window was opened or raised: the panel is put back on top of it.
        if (this.attached) {
            try {
                this.wm.removeView(this.panel);
            } catch (Throwable ignored) {
            }
            this.attached = false;
        }
        refresh();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        this.handler.removeCallbacksAndMessages(null);
        try {
            if (this.wm != null && this.panel != null && this.attached) {
                this.wm.removeView(this.panel);
            }
        } catch (Throwable ignored) {
        }
        this.attached = false;
        this.panel = null;
        super.onDestroy();
    }

    private void build() {
        this.ui = new ContextThemeWrapper(this, R.style.AppTheme);
        this.wm = (WindowManager) getSystemService("window");
        this.panelX = Prefs.panelX(this);
        this.panelY = Prefs.panelY(this);
        this.panel = new LinearLayout(this.ui);
        this.panel.setOrientation(LinearLayout.VERTICAL);

        // Closed: a round app-icon button. Tap it to open; drag it to move it.
        this.fab = new ImageView(this.ui);
        this.fab.setImageResource(R.mipmap.ic_launcher);
        this.fab.setScaleType(ImageView.ScaleType.CENTER_CROP);
        this.fab.setBackground(Ui.card(this.ui, Ui.dp(this.ui, 28.0f)));
        this.fab.setClipToOutline(true);
        this.fab.setElevation(Ui.dp(this.ui, 8.0f));
        this.fab.setOnTouchListener(drag(true));
        this.panel.addView(this.fab, new LinearLayout.LayoutParams(Ui.dp(this.ui, 56.0f), Ui.dp(this.ui, 56.0f)));

        this.body = new LinearLayout(this.ui);
        this.body.setOrientation(LinearLayout.VERTICAL);
        this.body.setBackground(Ui.card(this.ui, Ui.dp(this.ui, 18.0f)));
        this.body.setElevation(Ui.dp(this.ui, 8.0f));
        int pad = Ui.dp(this.ui, 14.0f);
        this.body.setPadding(pad, pad, pad, pad);
        this.panel.addView(this.body, new LinearLayout.LayoutParams(-1, -2));

        // Header: the icon and the title drag the panel; the – and × buttons stay outside the drag area.
        LinearLayout head = new LinearLayout(this.ui);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout grab = new LinearLayout(this.ui);
        grab.setOrientation(LinearLayout.HORIZONTAL);
        grab.setGravity(Gravity.CENTER_VERTICAL);
        grab.setOnTouchListener(drag(false));
        ImageView icon = new ImageView(this.ui);
        icon.setImageResource(R.mipmap.ic_launcher);
        grab.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this.ui, 32.0f), Ui.dp(this.ui, 32.0f)));
        LinearLayout titles = new LinearLayout(this.ui);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.leftMargin = Ui.dp(this.ui, 10.0f);
        titles.addView(Ui.text(this.ui, "Control panel", 16.0f, R.color.text, true), new LinearLayout.LayoutParams(-1, -2));
        this.subtitle = Ui.text(this.ui, "", 12.0f, R.color.muted, false);
        titles.addView(this.subtitle, new LinearLayout.LayoutParams(-1, -2));
        grab.addView(titles, new LinearLayout.LayoutParams(0, -2, 1.0f));
        head.addView(grab, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView minimise = Ui.textButton(this.ui, "–", R.color.muted);
        minimise.setTextSize(22.0f);
        minimise.setOnClickListener(v -> {
            this.expanded = false;
            refresh();
        });
        head.addView(minimise, new LinearLayout.LayoutParams(Ui.dp(this.ui, 40.0f), -2));
        TextView close = Ui.textButton(this.ui, "×", R.color.danger);
        close.setTextSize(22.0f);
        close.setOnClickListener(v -> {
            // The user closes the panel: it stays closed until the next window opens.
            Prefs.setPanelClosed(getApplicationContext(), true);
            stopSelf();
        });
        head.addView(close, new LinearLayout.LayoutParams(Ui.dp(this.ui, 40.0f), -2));
        this.body.addView(head, new LinearLayout.LayoutParams(-1, -2));

        // Windows: select them, or close the selected ones.
        this.body.addView(section("WINDOWS"));
        LinearLayout row = new LinearLayout(this.ui);
        row.setOrientation(LinearLayout.HORIZONTAL);
        this.selectAll = Ui.tonalButton(this.ui, "Select all");
        this.selectAll.setOnClickListener(v -> {
            if (this.selected.size() == this.shown.size()) {
                this.selected.clear();
            } else {
                for (String[] w : this.shown) {
                    this.selected.add(w[0]);
                }
            }
            refresh();
        });
        this.closeSelected = Ui.tonalButton(this.ui, "Close selected");
        this.closeSelected.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            final List<String> ids = new ArrayList<>(this.selected);
            this.selected.clear();
            BgWork.run(() -> {
                for (String id : ids) {
                    Popups.closeByUser(app, id);
                }
            });
            refresh();
        });
        row.addView(this.selectAll, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams halfGap = new LinearLayout.LayoutParams(0, -2, 1.0f);
        halfGap.leftMargin = Ui.dp(this.ui, 8.0f);
        row.addView(this.closeSelected, halfGap);
        this.body.addView(row, new LinearLayout.LayoutParams(-1, -2));

        // Layout and run.
        this.body.addView(section("LAYOUT"));
        TextView arrange = Ui.tonalButton(this.ui, "Arrange windows");
        arrange.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            Popups.arrange(app);
        });
        this.body.addView(arrange, new LinearLayout.LayoutParams(-1, -2));

        this.body.addView(section("RUN"));
        TextView stopAll = Ui.primaryButton(this.ui, "Stop all", R.color.danger);
        stopAll.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            this.selected.clear();
            BgWork.run(() -> Popups.stopAll(app));
        });
        this.body.addView(stopAll, new LinearLayout.LayoutParams(-1, -2));

        // Progress of every link: pages finished, in percent.
        this.body.addView(section("PROGRESS"));
        this.progressBox = new LinearLayout(this.ui);
        this.progressBox.setOrientation(LinearLayout.VERTICAL);
        this.body.addView(this.progressBox, new LinearLayout.LayoutParams(-1, -2));

        // Open windows, one line each, with Restart and Close.
        this.body.addView(section("OPEN WINDOWS"));
        this.list = new LinearLayout(this.ui);
        this.list.setOrientation(LinearLayout.VERTICAL);
        this.emptyText = Ui.text(this.ui, "No open windows", 13.0f, R.color.muted, false);
        this.scroll = new ScrollView(this.ui);
        this.scroll.addView(this.list);
        this.body.addView(this.scroll, new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 190.0f)));
    }

    /** Drags the panel. The round button is also tapped to open the controls; a drag does not count as a tap. */
    private View.OnTouchListener drag(final boolean isButton) {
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
                        this.startX = FloatPanelService.this.panelX;
                        this.startY = FloatPanelService.this.panelY;
                        this.moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - this.downX);
                        int dy = (int) (e.getRawY() - this.downY);
                        if (Math.abs(dx) > Ui.dp(FloatPanelService.this.ui, 4.0f) || Math.abs(dy) > Ui.dp(FloatPanelService.this.ui, 4.0f)) {
                            this.moved = true;
                        }
                        if (this.moved) {
                            FloatPanelService.this.panelX = this.startX + dx;
                            FloatPanelService.this.panelY = this.startY + dy;
                            placePanel();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (this.moved) {
                            Prefs.setPanelPos(getApplicationContext(), FloatPanelService.this.panelX, FloatPanelService.this.panelY);
                        } else if (isButton) {
                            FloatPanelService.this.expanded = true;
                            refresh();
                        }
                        return true;
                    default:
                        return true;
                }
            }
        };
    }

    /** A small grey heading that groups the controls. */
    private TextView section(String label) {
        TextView t = Ui.text(this.ui, label, 11.0f, R.color.muted, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this.ui, 14.0f);
        lp.bottomMargin = Ui.dp(this.ui, 6.0f);
        t.setLayoutParams(lp);
        return t;
    }

    /**
     * Reads the windows and the link progress on a background thread, then updates the panel on the screen thread.
     * Nothing is read from the disk on the screen thread.
     */
    private void refresh() {
        if (this.panel == null) {
            return;
        }
        this.handler.removeCallbacks(this.poll);
        final Context app = getApplicationContext();
        final boolean open = this.expanded;
        BgWork.run(() -> {
            final List<String[]> now = Popups.openWindows(app);
            final List<Row> rows = new ArrayList<>();
            if (open) {
                for (RunStore.Run run : RunStore.all(app)) {
                    Set<String> finished = OpenedStore.finishedFor(app, run.linkId);
                    int done = 0;
                    for (String id : run.ids) {
                        if (finished.contains(id)) {
                            done++;
                        }
                    }
                    String name = run.title != null && !run.title.isEmpty() ? run.title : (run.url != null ? run.url : run.linkId);
                    rows.add(new Row(name, done, run.ids.size()));
                }
            }
            this.handler.post(() -> apply(now, rows));
        });
    }

    /** Updates the panel with data read in the background. Redraws the lists only when something changed. */
    private void apply(List<String[]> now, List<Row> rows) {
        if (this.panel == null) {
            return;
        }
        this.shown = now;
        Set<String> ids = new HashSet<>();
        for (String[] w : now) {
            ids.add(w[0]);
        }
        this.selected.retainAll(ids);
        if (now.size() != this.lastCount && this.attached) {
            // Windows opened or closed: the panel is put back on top of them.
            try {
                this.wm.removeView(this.panel);
            } catch (Throwable ignored) {
            }
            this.attached = false;
        }
        this.lastCount = now.size();
        updateCounts();
        boolean none = now.isEmpty();
        this.emptyText.setVisibility(none ? View.VISIBLE : View.GONE);
        this.scroll.setVisibility(none ? View.GONE : View.VISIBLE);
        this.selectAll.setText(!none && this.selected.size() == now.size() ? "Clear selection" : "Select all");
        this.closeSelected.setAlpha(this.selected.isEmpty() ? 0.4f : 1.0f);
        this.body.setVisibility(this.expanded ? View.VISIBLE : View.GONE);
        this.fab.setVisibility(this.expanded ? View.GONE : View.VISIBLE);
        if (this.expanded) {
            StringBuilder sig = new StringBuilder();
            for (String[] w : now) {
                sig.append(w[0]).append(':').append(w[1]).append(this.selected.contains(w[0]) ? '*' : '-').append(';');
            }
            for (Row r : rows) {
                sig.append(r.name).append(':').append(r.done).append('/').append(r.total).append(';');
            }
            String signature = sig.toString();
            if (!signature.equals(this.lastSignature)) {
                this.lastSignature = signature;
                rebuildList();
                rebuildProgress(rows);
            }
        } else {
            this.lastSignature = "";
        }
        placePanel();
        // Open panel: refreshed every second. Closed panel: every 3 seconds, so the phone is not kept busy for nothing.
        this.handler.postDelayed(this.poll, this.expanded ? POLL_MS : 3000L);
    }

    private void updateCounts() {
        this.subtitle.setText(this.shown.size() + " open  ·  " + this.selected.size() + " selected");
    }

    private void rebuildProgress(List<Row> rows) {
        this.progressBox.removeAllViews();
        if (rows.isEmpty()) {
            this.progressBox.addView(Ui.text(this.ui, "No link is running", 13.0f, R.color.muted, false), new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (Row r : rows) {
            int pct = r.total == 0 ? 100 : r.done * 100 / r.total;
            LinearLayout line = new LinearLayout(this.ui);
            line.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(-1, -2);
            lineLp.topMargin = Ui.dp(this.ui, 8.0f);
            LinearLayout top = new LinearLayout(this.ui);
            top.setOrientation(LinearLayout.HORIZONTAL);
            TextView label = Ui.text(this.ui, r.name, 13.0f, R.color.text, true);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            top.addView(label, new LinearLayout.LayoutParams(0, -2, 1.0f));
            top.addView(Ui.text(this.ui, r.done + "/" + r.total + "  ·  " + pct + "%", 12.0f, R.color.muted, false),
                    new LinearLayout.LayoutParams(-2, -2));
            line.addView(top, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout track = new LinearLayout(this.ui);
            track.setOrientation(LinearLayout.HORIZONTAL);
            track.setBackground(Ui.shape(Ui.color(this.ui, R.color.chip), Ui.dp(this.ui, 4.0f)));
            View fill = new View(this.ui);
            fill.setBackground(Ui.shape(Ui.color(this.ui, R.color.primary), Ui.dp(this.ui, 4.0f)));
            track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0, pct)));
            track.addView(new View(this.ui), new LinearLayout.LayoutParams(0, -1, Math.max(0, 100 - pct)));
            LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 8.0f));
            trackLp.topMargin = Ui.dp(this.ui, 4.0f);
            line.addView(track, trackLp);
            this.progressBox.addView(line, lineLp);
        }
    }

    private void rebuildList() {
        this.list.removeAllViews();
        this.list.addView(this.emptyText, new LinearLayout.LayoutParams(-1, -2));
        int number = 0;
        for (String[] w : this.shown) {
            final String id = w[0];
            number++;
            LinearLayout line = new LinearLayout(this.ui);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox box = new CheckBox(this.ui);
            box.setChecked(this.selected.contains(id));
            box.setOnCheckedChangeListener((b, checked) -> {
                if (checked) {
                    this.selected.add(id);
                } else {
                    this.selected.remove(id);
                }
                updateCounts();
            });
            line.addView(box, new LinearLayout.LayoutParams(-2, -2));
            TextView label = Ui.text(this.ui, "Floating " + number + "  ·  " + w[1], 14.0f, R.color.text, false);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            line.addView(label, new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView restart = Ui.tonalButton(this.ui, "Restart");
            restart.setOnClickListener(v -> {
                final Context app = getApplicationContext();
                BgWork.run(() -> Popups.restartWindow(app, id));
            });
            LinearLayout.LayoutParams btn = new LinearLayout.LayoutParams(-2, -2);
            btn.leftMargin = Ui.dp(this.ui, 6.0f);
            line.addView(restart, btn);
            TextView close = Ui.textButton(this.ui, "Close", R.color.danger);
            close.setOnClickListener(v -> {
                final Context app = getApplicationContext();
                this.selected.remove(id);
                BgWork.run(() -> Popups.closeByUser(app, id));
            });
            line.addView(close, new LinearLayout.LayoutParams(-2, -2));
            this.list.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    /** Adds the panel to the screen, or moves it to its place, keeping it on screen. */
    private void placePanel() {
        if (this.wm == null || this.panel == null) {
            return;
        }
        WindowManager.LayoutParams p = panelParams();
        try {
            if (!this.attached) {
                this.wm.addView(this.panel, p);
                this.attached = true;
            } else {
                this.wm.updateViewLayout(this.panel, p);
            }
        } catch (Throwable ignored) {
            // the screen may be changing; the next update places it again
        }
    }

    private WindowManager.LayoutParams panelParams() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screenW = dm.widthPixels;
        int screenH = dm.heightPixels;
        int width = this.expanded ? Math.min(screenW - Ui.dp(this.ui, 24.0f), Ui.dp(this.ui, 360.0f)) : Ui.dp(this.ui, 56.0f);
        int height = this.expanded ? Math.min(screenH - Ui.dp(this.ui, 48.0f), Ui.dp(this.ui, 620.0f)) : Ui.dp(this.ui, 56.0f);
        if (this.panelX < 0 || this.panelY < 0) {
            // Not placed yet: bottom right, above the navigation bar.
            this.panelX = screenW - width - Ui.dp(this.ui, 16.0f);
            this.panelY = screenH - height - Ui.dp(this.ui, 120.0f);
        }
        this.panelX = Math.max(0, Math.min(this.panelX, screenW - width));
        this.panelY = Math.max(0, Math.min(this.panelY, screenH - Ui.dp(this.ui, 56.0f)));
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(width, WindowManager.LayoutParams.WRAP_CONTENT,
                Compat.OVERLAY_TYPE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = this.panelX;
        p.y = this.panelY;
        return p;
    }
}
