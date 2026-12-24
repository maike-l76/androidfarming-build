package app.androidfarming;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** User-reviewed Page Creation launcher. Only the page name is prefilled. */
public final class PageCreationActivity extends BaseActivity {
    private static final int PHOTO_REQUEST = 7412;
    private AccountStore store;
    private EditText name, bio;
    private RadioGroup gender;
    private TextView accountButton, photoButton;
    private Account selected;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = AccountStore.get(this);
        setContentView(buildUi());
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
        form.addView(Ui.text(this, "Enter page details", 18, R.color.text, true));
        form.addView(Ui.text(this, "Choose one signed-in Facebook account. Only the page name is filled automatically; complete and submit the remaining details yourself on Facebook.", 13, R.color.muted, false), lp(-1,-2,0,6,0,16));

        form.addView(label("Owner profile"));
        gender = new RadioGroup(this);
        gender.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton male = new RadioButton(this); male.setId(View.generateViewId()); male.setText("Male"); male.setTextColor(Ui.color(this,R.color.text));
        RadioButton female = new RadioButton(this); female.setId(View.generateViewId()); female.setText("Female"); female.setTextColor(Ui.color(this,R.color.text));
        gender.addView(male); gender.addView(female);
        form.addView(gender, lp(-1,-2,0,2,0,12));

        form.addView(label("Page name"));
        name = field("Enter page name");
        form.addView(name, lp(-1,Ui.dp(this,52),0,6,0,14));

        form.addView(label("Category"));
        TextView category = Ui.text(this,"Personal Blog",15,R.color.text,true);
        category.setBackground(Ui.card(this,14));
        category.setPadding(Ui.dp(this,14),Ui.dp(this,14),Ui.dp(this,14),Ui.dp(this,14));
        form.addView(category,lp(-1,-2,0,6,0,14));

        form.addView(label("Bio"));
        bio = field("Write a short bio (optional)");
        bio.setSingleLine(false); bio.setMinLines(3); bio.setGravity(Gravity.TOP|Gravity.START);
        form.addView(bio,lp(-1,-2,0,6,0,14));

        form.addView(label("Photo"));
        photoButton = Ui.tonalButton(this,"Choose photo from gallery");
        photoButton.setOnClickListener(v -> choosePhoto());
        form.addView(photoButton,lp(-1,Ui.dp(this,48),0,6,0,14));

        form.addView(label("Facebook account"));
        accountButton = Ui.tonalButton(this,"Select one signed-in account");
        accountButton.setOnClickListener(v -> chooseAccount());
        form.addView(accountButton,lp(-1,Ui.dp(this,48),0,6,0,18));

        TextView create = Ui.primaryButton(this,"Create",R.color.primary);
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
        e.setBackground(Ui.card(this,14)); return e;
    }
    private void choosePhoto() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("image/*");
        try { startActivityForResult(i,PHOTO_REQUEST); }
        catch(Exception e) { Toast.makeText(this,R.string.upload_unavailable,Toast.LENGTH_LONG).show(); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==PHOTO_REQUEST && result==RESULT_OK && data!=null && data.getData()!=null)
            photoButton.setText("Photo selected — add it on Facebook");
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
        if(gender.getCheckedRadioButtonId()==-1){Toast.makeText(this,"Select Male or Female",Toast.LENGTH_SHORT).show();return;}
        if(selected==null){Toast.makeText(this,"Select one Facebook account",Toast.LENGTH_SHORT).show();return;}
        if(!Browsers.openPageCreation(this,selected,value))
            Toast.makeText(this,"This account cannot be used. Select another account.",Toast.LENGTH_LONG).show();
    }
    private LinearLayout.LayoutParams lp(int w,int h,int l,int t,int r,int b) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);
        p.setMargins(Ui.dp(this,l),Ui.dp(this,t),Ui.dp(this,r),Ui.dp(this,b)); return p;
    }
}
