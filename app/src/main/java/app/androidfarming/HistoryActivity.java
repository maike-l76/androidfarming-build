package app.androidfarming;

import android.os.Bundle;
import android.widget.LinearLayout;

/** Order history, opened from the logo menu: every order with Restart, Remove followers, Details and Export. */
public class HistoryActivity extends BaseActivity {
    private OrderPanelView history;

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(Ui.color(this, R.color.bg));
        screen.addView(Ui.screenHeader(this, Ui.screenTitle(this, getString(R.string.order_history)), this::finish, Navigation.menuButton(this)),
                new LinearLayout.LayoutParams(-1, -2));
        this.history = new OrderPanelView(this, true);
        screen.addView(this.history, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        setContentView(screen);
    }

    @Override
    public void onResume() {
        super.onResume();
        this.history.activate();
    }
}
