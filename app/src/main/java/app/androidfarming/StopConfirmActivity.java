package app.androidfarming;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;

/** Asks before a floating Stop closes every window of a link. Shown over the floating windows. */
public class StopConfirmActivity extends Activity {
    static final String EXTRA_LINK = "link";

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        final String linkId = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_LINK);
        final Context app = getApplicationContext();
        new AlertDialog.Builder(this)
                .setTitle("Stop this run?")
                .setMessage("All open windows of this link will close. Pages not opened yet are dropped. "
                        + "Pages already opened are remembered, and you can restart the rest from History.")
                .setNegativeButton("Cancel", (d, w) -> finish())
                .setPositiveButton("Stop all", (d, w) -> {
                    if (linkId != null) {
                        BgWork.run(() -> Popups.stopLink(app, linkId));
                    }
                    finish();
                })
                .setOnCancelListener(d -> finish())
                .show();
    }
}
