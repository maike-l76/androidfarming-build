package app.androidfarming;

import android.app.Activity;
import android.content.Intent;
import android.widget.ImageButton;

/** Shared navigation actions used by every top-level app screen. */
public final class Navigation {
    private Navigation() {
    }

    public static ImageButton menuButton(Activity host) {
        ImageButton button = Ui.iconButton(host, R.drawable.ic_menu, R.string.menu_navigation, R.color.text);
        button.setContentDescription("Open app menu");
        button.setOnClickListener(v -> openMenu(host));
        return button;
    }

    /** Returns to the single MainActivity navigation host and opens its drawer. */
    public static void openMenu(Activity from) {
        if (from == null || from.isFinishing()) {
            return;
        }
        Intent intent = new Intent(from, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra("show_drawer", true);
        from.startActivity(intent);
    }

    public static void openProfile(Activity from) {
        if (from == null || from.isFinishing()) {
            return;
        }
        from.startActivity(new Intent(from, AppProfileActivity.class));
    }

    public static void openOrderPage(Activity from) {
        if (from == null || from.isFinishing()) {
            return;
        }
        Intent intent = new Intent(from, OrderPageActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        from.startActivity(intent);
    }
}
