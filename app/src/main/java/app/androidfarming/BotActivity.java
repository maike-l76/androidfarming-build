package app.androidfarming;

import android.content.Intent;
import android.os.Bundle;

/** Opens the Admin tab of the main screen. Kept so older links and shortcuts still land on the admin panel. */
public class BotActivity extends BaseActivity {
    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        Intent i = new Intent(this, MainActivity.class);
        i.putExtra("tab", "admin");
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }
}
