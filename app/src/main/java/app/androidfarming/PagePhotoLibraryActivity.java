package app.androidfarming;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/** A visible Settings destination for importing and managing page photos. */
public final class PagePhotoLibraryActivity extends BaseActivity {
    private static final int PROFILE_PICK = 7511;
    private static final int COVER_PICK = 7512;
    private TextView profileStatus;
    private TextView coverStatus;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(buildUi());
        refresh();
    }

    private android.view.View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        TextView back = Ui.textButton(this, "‹ Back", R.color.text);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        header.addView(Ui.text(this, "Page Photo Library", 20, R.color.text, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.sidePad(this, 18), Ui.dp(this, 16), Ui.sidePad(this, 18), Ui.dp(this, 28));
        content.addView(Ui.text(this, "Upload photos before creating pages", 18, R.color.text, true));
        content.addView(Ui.text(this, "Keep profile photos in the app. Set one fixed cover photo and replace it whenever needed.", 14, R.color.muted, false), lp(0, 10));
        content.addView(Ui.text(this, "PROFILE PHOTOS", 13, R.color.text, true), lp(0, 20));
        profileStatus = Ui.text(this, "", 14, R.color.muted, false);
        content.addView(profileStatus, lp(0, 6));
        TextView addProfile = Ui.primaryButton(this, "＋ Upload profile photos", R.color.primary);
        addProfile.setOnClickListener(v -> pick(PROFILE_PICK));
        content.addView(addProfile, lp(0, 8));
        content.addView(Ui.divider(this), lp(0, 20));
        content.addView(Ui.text(this, "FIXED COVER PHOTO", 13, R.color.text, true), lp(0, 18));
        coverStatus = Ui.text(this, "", 14, R.color.muted, false);
        content.addView(coverStatus, lp(0, 6));
        TextView setCover = Ui.primaryButton(this, "＋ Upload / replace cover photo", R.color.primary);
        setCover.setOnClickListener(v -> pick(COVER_PICK));
        content.addView(setCover, lp(0, 8));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private LinearLayout.LayoutParams lp(int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = Ui.dp(this, top);
        p.bottomMargin = Ui.dp(this, bottom);
        return p;
    }

    private void pick(int request) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivityForResult(intent, request); }
        catch (Exception e) { Toast.makeText(this, "Image picker is unavailable", Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        String type = request == PROFILE_PICK ? PagePhotoLibrary.PROFILE
                : request == COVER_PICK ? PagePhotoLibrary.COVER : null;
        if (type == null) return;
        try {
            if (PagePhotoLibrary.COVER.equals(type)) {
                for (String old : PagePhotoLibrary.list(this, type)) PagePhotoLibrary.delete(this, type, old);
            }
            String saved = PagePhotoLibrary.save(this, type, data.getData());
            getSharedPreferences("page_photo_selection", MODE_PRIVATE).edit().putString(type, saved).apply();
            Toast.makeText(this, PagePhotoLibrary.PROFILE.equals(type)
                    ? "Profile photo added to library" : "Fixed cover photo saved", Toast.LENGTH_SHORT).show();
            refresh();
        } catch (Exception e) {
            Toast.makeText(this, e.getMessage() == null ? "Could not save image" : e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void refresh() {
        List<String> profiles = PagePhotoLibrary.list(this, PagePhotoLibrary.PROFILE);
        profileStatus.setText("Saved profile photos: " + profiles.size() + "  •  Used: " + PagePhotoLibrary.usedProfileCount(this) + "  •  Available: " + PagePhotoLibrary.remainingProfileCount(this));
        String cover = getSharedPreferences("page_photo_selection", MODE_PRIVATE).getString("cover", null);
        boolean available = cover != null && PagePhotoLibrary.uri(this, PagePhotoLibrary.COVER, cover) != null;
        coverStatus.setText(available ? "Fixed cover photo is ready" : "No fixed cover photo selected");
    }
}
