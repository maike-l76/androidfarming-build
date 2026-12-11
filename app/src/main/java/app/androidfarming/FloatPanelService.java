package app.androidfarming;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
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
 * One control panel above the floating windows: tick windows and close them, or stop everything.
 * It stays while a floating window is open and removes itself when none is left.
 */
public class FloatPanelService extends Service {
    private static final long POLL_MS = 1000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> selected = new HashSet<>();
    private Context ui;
    private WindowManager wm;
    private LinearLayout panel;
    /** The control panel's content, shown only when opened. */
    private LinearLayout body;
    /** The round app-icon button shown while the panel is closed. */
    private ImageView fab;
    private TextView title;
    private TextView toggle;
    private ScrollView scroll;
    private LinearLayout list;
    private boolean attached;
    private boolean expanded;
    private int lastCount = -1;
    private int emptyPolls;
    private List<String[]> shown = new ArrayList<>();

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // A window was brought to the front: put the control panel back on top of it.
        if (this.attached && this.wm != null && this.panel != null) {
            try {
                this.wm.removeView(this.panel);
            } catch (Throwable ignored) {
            }
            this.attached = false;
            refresh();
        }
        if (this.panel == null) {
            build();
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
        this.panel = new LinearLayout(this.ui);
        this.panel.setOrientation(LinearLayout.VERTICAL);
        // Collapsed: only the round app-icon button shows. Tapped: the control panel opens above it.
        this.body = new LinearLayout(this.ui);
        this.body.setOrientation(LinearLayout.VERTICAL);
        this.body.setBackground(Ui.card(this.ui, 18.0f));
        this.body.setElevation(Ui.dp(this.ui, 8.0f));
        int pad = Ui.dp(this.ui, 12.0f);
        this.body.setPadding(pad, pad, pad, pad);
        this.fab = new ImageView(this.ui);
        this.fab.setImageResource(R.mipmap.ic_launcher);
        this.fab.setScaleType(ImageView.ScaleType.CENTER_CROP);
        this.fab.setClipToOutline(true);
        this.fab.setElevation(Ui.dp(this.ui, 8.0f));
        this.fab.setOnClickListener(v -> {
            this.expanded = true;
            refresh();
        });
        this.panel.addView(this.fab, new LinearLayout.LayoutParams(Ui.dp(this.ui, 56.0f), Ui.dp(this.ui, 56.0f)));
        this.panel.addView(this.body, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout head = new LinearLayout(this.ui);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        this.title = Ui.text(this.ui, "", 18.0f, R.color.text, true);
        head.addView(this.title, new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.toggle = Ui.textButton(this.ui, "\u25b2", R.color.primary);
        this.toggle.setOnClickListener(v -> {
            this.expanded = !this.expanded;
            refresh();
        });
        head.addView(this.toggle, new LinearLayout.LayoutParams(-2, -2));
        this.body.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(this.ui);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView selectAll = Ui.tonalButton(this.ui, "Select all");
        selectAll.setOnClickListener(v -> {
            if (this.selected.size() == this.shown.size()) {
                this.selected.clear();
            } else {
                for (String[] w : this.shown) {
                    this.selected.add(w[0]);
                }
            }
            refresh();
        });
        TextView closeSelected = Ui.tonalButton(this.ui, "Close selected");
        closeSelected.setOnClickListener(v -> {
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
        TextView stopAll = Ui.primaryButton(this.ui, "Stop all", R.color.primary);
        stopAll.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            this.selected.clear();
            BgWork.run(() -> Popups.stopAll(app));
        });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, -2, 1.0f);
        gap.leftMargin = Ui.dp(this.ui, 6.0f);
        actions.addView(selectAll, new LinearLayout.LayoutParams(0, -2, 1.0f));
        actions.addView(closeSelected, gap);
        actions.addView(stopAll, gap);
        this.body.addView(actions, new LinearLayout.LayoutParams(-1, -2));

        // Layout: scroll the grid of windows and arrange them again.
        LinearLayout layout = new LinearLayout(this.ui);
        layout.setOrientation(0);
        layout.setGravity(16);
        TextView up = Ui.tonalButton(this.ui, "Up");
        up.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            Popups.scrollGrid(app, -1);
        });
        TextView down = Ui.tonalButton(this.ui, "Down");
        down.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            Popups.scrollGrid(app, 1);
        });
        TextView arrange = Ui.tonalButton(this.ui, "Arrange");
        arrange.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            Popups.arrange(app);
        });
        layout.addView(up, new LinearLayout.LayoutParams(0, -2, 1.0f));
        layout.addView(down, gap);
        layout.addView(arrange, gap);
        LinearLayout.LayoutParams rowTop = new LinearLayout.LayoutParams(-1, -2);
        rowTop.topMargin = Ui.dp(this.ui, 6.0f);
        this.body.addView(layout, rowTop);

        this.list = new LinearLayout(this.ui);
        this.list.setOrientation(LinearLayout.VERTICAL);
        this.scroll = new ScrollView(this.ui);
        this.scroll.addView(this.list);
        this.body.addView(this.scroll, new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 220.0f)));
    }

    private void refresh() {
        if (this.panel == null) {
            return;
        }
        List<String[]> now = Popups.openWindows(this);
        if (now.isEmpty()) {
            this.emptyPolls++;
            if (this.emptyPolls >= 3) {
                stopSelf();
                return;
            }
        } else {
            this.emptyPolls = 0;
        }
        this.shown = now;
        if (now.size() != this.lastCount && this.attached) {
            // New windows were added after the panel, so the panel is put back on top of them.
            try {
                this.wm.removeView(this.panel);
            } catch (Throwable ignored) {
            }
            this.attached = false;
        }
        this.lastCount = now.size();
        Set<String> ids = new HashSet<>();
        for (String[] w : now) {
            ids.add(w[0]);
        }
        this.selected.retainAll(ids);
        this.title.setText("Floating windows: " + now.size() + "  \u00b7  selected " + this.selected.size());
        this.toggle.setText(this.expanded ? "\u25bc" : "\u25b2");
        this.scroll.setVisibility(this.expanded ? View.VISIBLE : View.GONE);
        this.body.setVisibility(this.expanded ? View.VISIBLE : View.GONE);
        this.fab.setVisibility(this.expanded ? View.GONE : View.VISIBLE);
        if (this.expanded) {
            rebuildList();
        }
        try {
            if (!this.attached) {
                this.wm.addView(this.panel, panelParams());
                this.attached = true;
            } else {
                this.wm.updateViewLayout(this.panel, panelParams());
            }
        } catch (Throwable ignored) {
        }
        this.handler.removeCallbacksAndMessages(null);
        this.handler.postDelayed(this::refresh, POLL_MS);
    }

    private void rebuildList() {
        this.list.removeAllViews();
        int number = 0;
        for (String[] w : this.shown) {
            final String id = w[0];
            number++;
            CheckBox box = new CheckBox(this.ui);
            box.setText(number + ".  " + w[1]);
            box.setTextSize(16.0f);
            box.setTextColor(Ui.color(this.ui, R.color.text));
            box.setChecked(this.selected.contains(id));
            box.setOnCheckedChangeListener((b, checked) -> {
                if (checked) {
                    this.selected.add(id);
                } else {
                    this.selected.remove(id);
                }
                this.title.setText("Floating windows: " + this.shown.size() + "  \u00b7  selected " + this.selected.size());
            });
            this.list.addView(box, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private WindowManager.LayoutParams panelParams() {
        int width = this.expanded ? (int) (getResources().getDisplayMetrics().widthPixels * 0.92f) : WindowManager.LayoutParams.WRAP_CONTENT;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(width, WindowManager.LayoutParams.WRAP_CONTENT,
                Compat.OVERLAY_TYPE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        p.y = Ui.dp(this.ui, 24.0f);
        return p;
    }
}
