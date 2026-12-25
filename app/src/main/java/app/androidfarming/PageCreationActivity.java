package app.androidfarming;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** Page setup with an app-private, reusable library of user-provided profile and cover photos. */
public final class PageCreationActivity extends BaseActivity {
    private static final int PROFILE_REQUEST = 7412;
    private static final int COVER_REQUEST = 7413;
    private AccountStore store;
    private EditText name;
    private TextView accountButton, profileButton, coverButton;
    private Account selected;
    private String profilePhoto, coverPhoto;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = AccountStore.get(this);
        android.content.SharedPreferences saved = getSharedPreferences("page_photo_selection", MODE_PRIVATE);
        profilePhoto = saved.getString("profile", null);
        coverPhoto = saved.getString("cover", null);
        setContentView(buildUi());
        refreshPhotoLabels();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(1);
        root.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        TextView back = Ui.textButton(this, "‹ Back", R.color.text);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = Ui.text(this, "Page Creation", 21, R.color.text, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(1);
        int pad = Ui.sidePad(this, 18);
        form.setPadding(pad, Ui.dp(this, 10), pad, Ui.dp(this, 24));
        form.addView(Ui.text(this, "Prepare a page", 18, R.color.text, true));
        form.addView(Ui.text(this, "Choose the page name, reusable photos and the Facebook account. You will review and submit the page details on Facebook.", 13, R.color.muted, false), lp(-1,-2,0,6,0,16));

        form.addView(label("Page name"));
        name = field("Enter page name");
        form.addView(name, lp(-1,Ui.dp(this,52),0,6,0,14));

        form.addView(label("Profile photo"));
        profileButton = Ui.tonalButton(this, "Choose saved profile photo");
        profileButton.setOnClickListener(v -> chooseLibraryPhoto(PagePhotoLibrary.PROFILE));
        form.addView(profileButton, lp(-1,Ui.dp(this,48),0,6,0,6));
        TextView addProfile = Ui.textButton(this, "＋ Add profile photos to library", R.color.primary);
        addProfile.setOnClickListener(v -> pickFromDevice(PROFILE_REQUEST));
        form.addView(addProfile, lp(-1,-2,0,0,0,14));

        form.addView(label("Cover photo"));
        coverButton = Ui.tonalButton(this, "Choose saved cover photo");
        coverButton.setOnClickListener(v -> chooseLibraryPhoto(PagePhotoLibrary.COVER));
        form.addView(coverButton, lp(-1,Ui.dp(this,48),0,6,0,6));
        TextView addCover = Ui.textButton(this, "＋ Add cover photos to library", R.color.primary);
        addCover.setOnClickListener(v -> pickFromDevice(COVER_REQUEST));
        form.addView(addCover, lp(-1,-2,0,0,0,14));

        form.addView(label("Facebook account"));
        accountButton = Ui.tonalButton(this,"Select one signed-in account");
        accountButton.setOnClickListener(v -> chooseAccount());
        form.addView(accountButton,lp(-1,Ui.dp(this,48),0,6,0,18));

        TextView create = Ui.primaryButton(this,"Continue to Facebook",R.color.primary);
        create.setOnClickListener(v -> launch());
        form.addView(create,lp(-1,Ui.dp(this,54),0,4,0,0));
        scroll.addView(form);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        return root;
    }

    private TextView label(String value) { return Ui.text(this,value,14,R.color.text,true); }
    private EditText field(String hint) {
        EditText e = new EditText(this); e.setHint(hint);
        e.setTextColor(Ui.color(this,R.color.text)); e.setHintTextColor(Ui.color(this,R.color.muted));
        e.setTextSize(16); e.setPadding(Ui.dp(this,14),Ui.dp(this,10),Ui.dp(this,14),Ui.dp(this,10));
        e.setBackground(Ui.card(this,8)); return e;
    }
    private void pickFromDevice(int request) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        try { startActivityForResult(i, request); }
        catch(Exception e) { Toast.makeText(this,"Image picker is unavailable",Toast.LENGTH_LONG).show(); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result != RESULT_OK || data == null || data.getData() == null) return;
        String type = request == PROFILE_REQUEST ? PagePhotoLibrary.PROFILE
                : request == COVER_REQUEST ? PagePhotoLibrary.COVER : null;
        if(type == null) return;
        try {
            String saved = PagePhotoLibrary.save(this, type, data.getData());
            if(PagePhotoLibrary.PROFILE.equals(type)) profilePhoto = saved; else coverPhoto = saved;
            getSharedPreferences("page_photo_selection", MODE_PRIVATE).edit()
                    .putString(type, saved).apply();
            refreshPhotoLabels();
            Toast.makeText(this,"Photo saved in your app library",Toast.LENGTH_SHORT).show();
        } catch(Exception e) {
            Toast.makeText(this,e.getMessage() == null ? "Could not save image" : e.getMessage(),Toast.LENGTH_LONG).show();
        }
    }
    private void refreshPhotoLabels() {
        if(profileButton != null) profileButton.setText(validPhoto(PagePhotoLibrary.PROFILE, profilePhoto)
                ? "Selected: " + profilePhoto : "Choose saved profile photo");
        if(coverButton != null) coverButton.setText(validPhoto(PagePhotoLibrary.COVER, coverPhoto)
                ? "Selected: " + coverPhoto : "Choose saved cover photo");
    }
    private boolean validPhoto(String type, String file) {
        return file != null && PagePhotoLibrary.uri(this, type, file) != null;
    }
    private void chooseLibraryPhoto(String type) {
        List<String> photos = PagePhotoLibrary.list(this, type);
        if(photos.isEmpty()) {
            new AlertDialog.Builder(this).setMessage("No saved photos yet. Add photos from your device first.")
                    .setPositiveButton("OK",null).show();
            return;
        }
        List<String> options = new ArrayList<>(photos);
        options.add("Remove selected photo");
        String title = PagePhotoLibrary.PROFILE.equals(type) ? "Select profile photo" : "Select cover photo";
        new AlertDialog.Builder(this).setTitle(title).setItems(options.toArray(new String[0]), (d, which) -> {
            if(which == photos.size()) {
                if(PagePhotoLibrary.PROFILE.equals(type)) profilePhoto = null; else coverPhoto = null;
                getSharedPreferences("page_photo_selection", MODE_PRIVATE).edit().remove(type).apply();
            } else {
                if(PagePhotoLibrary.PROFILE.equals(type)) profilePhoto = photos.get(which); else coverPhoto = photos.get(which);
                getSharedPreferences("page_photo_selection", MODE_PRIVATE).edit().putString(type, photos.get(which)).apply();
            }
            refreshPhotoLabels();
        }).show();
    }
    private void chooseAccount() {
        List<Account> choices = new ArrayList<>();
        for(Account a:store.all()) if(a.plat()==Platform.FACEBOOK && !a.isPage() && a.signedIn()
                && !a.disabled && !store.pagesBlocked(a)) choices.add(a);
        if(choices.isEmpty()) {
            new AlertDialog.Builder(this).setMessage("No eligible signed-in Facebook account. Sign in first.")
                    .setPositiveButton("OK",null).show(); return;
        }
        String[] labels = new String[choices.size()];
        for(int i=0;i<choices.size();i++) labels[i]=(choices.get(i).name==null?"Facebook account":choices.get(i).name);
        new AlertDialog.Builder(this).setTitle("Select one Facebook account")
                .setSingleChoiceItems(labels,-1,(d,w)->{selected=choices.get(w);accountButton.setText(labels[w]);d.dismiss();})
                .setNegativeButton("Cancel",null).show();
    }
    private void launch() {
        String value=name.getText().toString().trim();
        if(value.isEmpty()){name.setError("Enter page name");name.requestFocus();return;}
        if(selected==null){Toast.makeText(this,"Select one Facebook account",Toast.LENGTH_SHORT).show();return;}
        if(!Browsers.openPageCreation(this,selected,value))
            Toast.makeText(this,"This account cannot be used. Select another account.",Toast.LENGTH_LONG).show();
        else
            Toast.makeText(this,"Selected photos are saved in your app library. Add them in Facebook's photo upload fields.",Toast.LENGTH_LONG).show();
    }
    private LinearLayout.LayoutParams lp(int w,int h,int l,int t,int r,int b) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);
        p.setMargins(Ui.dp(this,l),Ui.dp(this,t),Ui.dp(this,r),Ui.dp(this,b)); return p;
    }
}
