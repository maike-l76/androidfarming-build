package app.androidfarming;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A network-isolated text-detection playground. It scans only the bundled sample page below;
 * it is deliberately not connected to account windows, Facebook pages, or the production run scripts.
 */
public final class TextScanLabActivity extends Activity {
    private static final String LAB_ORIGIN = "https://text-scan-lab.invalid/";
    private static final String HTML =
            "<!doctype html><html lang='en'><head><meta charset='utf-8'>" +
            "<meta name='viewport' content='width=device-width, initial-scale=1, maximum-scale=1'>" +
            "<meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data:\">" +
            "<title>Local Text Scan Fixture</title><style>" +
            "*{box-sizing:border-box}body{margin:0;padding:18px;background:#f4f6f8;color:#202a27;font:16px Arial,sans-serif}" +
            ".bar{display:flex;gap:16px;flex-wrap:wrap;padding:10px 12px;background:#fff;border-radius:12px;border:1px solid #dfe5e2}" +
            ".bar span{font-size:14px;color:#52615b}.card{margin-top:16px;padding:18px;background:#fff;border:1px solid #dfe5e2;border-radius:16px}" +
            ".profile{display:flex;align-items:center;gap:12px;flex-wrap:wrap}.avatar{width:52px;height:52px;border-radius:50%;background:#dce8f6}" +
            "h2{font-size:20px;margin:0 0 5px}.muted{color:#64736c;font-size:14px;margin:0}" +
            ".actions{display:flex;align-items:center;gap:10px;flex-wrap:wrap;margin-top:18px}" +
            "button{min-height:44px;border:0;border-radius:10px;padding:10px 18px;font-size:15px;font-weight:700}" +
            "#follow-target{background:#1769d2;color:white;min-width:104px}.secondary{background:#e9eef4;color:#25332d}" +
            ".scan-target{outline:4px solid #16a34a!important;outline-offset:4px!important;box-shadow:0 0 0 8px rgba(22,163,74,.16)!important}" +
            ".scan-ambiguous{outline:3px dashed #d97706!important;outline-offset:3px!important}" +
            "#scan-mouse{position:fixed;z-index:2147483647;display:none;left:0;top:0;pointer-events:none;font:32px sans-serif;line-height:1;filter:drop-shadow(0 2px 3px rgba(0,0,0,.6));transform:translate(-5px,-5px)}" +
            ".notes{margin-top:16px;line-height:1.65;font-size:14px}.hidden{display:none!important}" +
            "@media(max-width:420px){body{padding:10px}.card{padding:13px}.profile{gap:8px}h2{font-size:18px}}" +
            "</style></head><body>" +
            "<div class='bar'><span>Home</span><span>About</span><span>Photos</span><span>Friends</span><span>More</span></div>" +
            "<section class='card'><div class='profile'><div class='avatar'></div><div><h2>Local Sample Profile</h2><p class='muted'>Responsive test page · not connected to any service</p></div></div>" +
            "<div class='actions'><button id='follow-target' type='button'>Follow</button>" +
            "<button class='secondary' type='button'>Message</button><button class='secondary' type='button'>Search</button></div>" +
            "<div class='notes'><p>English text scanning test.</p><p>The words Following and Follow back are decoys, not an exact Follow button.</p>" +
            "<p>Resize or rotate this test screen, then run Scan screen again to read the new viewport coordinates.</p></div>" +
            "<button id='duplicate-toggle' class='secondary' type='button' style='margin-top:12px' onclick='toggleDuplicate()'>Add duplicate Follow</button>" +
            "<button id='hidden-follow' class='hidden' type='button'>Follow</button>" +
            "<div id='duplicate-holder'></div><p id='local-result' class='muted' aria-live='polite'>Local test is ready.</p></section>" +
            "<script>" +
            "function visible(e){var r=e.getBoundingClientRect(),s=getComputedStyle(e);return s.display!=='none'&&s.visibility!=='hidden'&&Number(s.opacity)>.05&&r.width>0&&r.height>0&&r.right>0&&r.bottom>0&&r.left<innerWidth&&r.top<innerHeight;}" +
            "function norm(s){return String(s||'').replace(/\\s+/g,' ').trim().toLowerCase();}" +
            "function label(e){return norm(e.getAttribute('aria-label')||e.innerText||e.value||e.textContent);}" +
            "function exactButtons(){return Array.from(document.querySelectorAll('button,[role=button],a,input[type=button]')).filter(visible).filter(function(e){return label(e)==='follow'||norm(e.innerText||e.value||e.textContent)==='follow';});}" +
            "function pointer(){var p=document.getElementById('scan-mouse');if(!p){p=document.createElement('div');p.id='scan-mouse';p.textContent='🖱️';p.setAttribute('aria-hidden','true');document.body.appendChild(p);}return p;}" +
            "function clearMarks(){document.querySelectorAll('.scan-target,.scan-ambiguous').forEach(function(e){e.classList.remove('scan-target','scan-ambiguous');});pointer().style.display='none';}" +
            "function paintTarget(buttons,status){clearMarks();if(status==='UNIQUE'&&buttons.length===1){var e=buttons[0],r=e.getBoundingClientRect(),p=pointer();e.classList.add('scan-target');p.style.left=Math.max(8,Math.min(innerWidth-36,r.left+r.width+26))+'px';p.style.top=Math.max(8,Math.min(innerHeight-36,r.top+r.height+22))+'px';p.style.display='block';}else if(status==='AMBIGUOUS'){buttons.forEach(function(e){e.classList.add('scan-ambiguous');});}}" +
            "window.__afScan=function(){var candidates=Array.from(document.querySelectorAll('button,[role=button],a,input[type=button]')).filter(visible);" +
            "var exact=candidates.filter(function(e){return label(e)==='follow'||norm(e.innerText||e.value||e.textContent)==='follow';});" +
            "var matches=exact.map(function(e){var r=e.getBoundingClientRect(),enabled=!e.disabled&&e.getAttribute('aria-disabled')!=='true';return {label:label(e),enabled:enabled,x:Math.round(r.left),y:Math.round(r.top),width:Math.round(r.width),height:Math.round(r.height),centerX:Math.round(r.left+r.width/2),centerY:Math.round(r.top+r.height/2),relativeX:Math.round((r.left+r.width/2)/innerWidth*1000)/10,relativeY:Math.round((r.top+r.height/2)/innerHeight*1000)/10};});" +
            "var status=matches.length===0?'NOT_FOUND':matches.length>1?'AMBIGUOUS':matches[0].enabled?'UNIQUE':'DISABLED';paintTarget(exact,status);" +
            "var lines=(document.body.innerText||'').split(/\\n+/).map(function(x){return x.trim();}).filter(function(x){return x&&/[A-Za-z]/.test(x);});" +
            "return {status:status,confidence:status==='UNIQUE'?'HIGH · unique visible exact text match':status==='AMBIGUOUS'?'LOW · more than one exact match':status==='DISABLED'?'BLOCKED · matching control is disabled':'NONE · no visible exact match',viewportWidth:innerWidth,viewportHeight:innerHeight,devicePixelRatio:window.devicePixelRatio||1,matches:matches,visibleEnglish:lines,canTestClick:status==='UNIQUE'};};" +
            "window.__afClickUnique=function(){if(location.origin!=='https://text-scan-lab.invalid')return {ok:false,reason:'Not the local test origin'};var scan=window.__afScan();if(!scan.canTestClick||scan.matches.length!==1)return {ok:false,reason:'No unique enabled exact match; nothing was clicked'};var target=exactButtons();if(target.length!==1||target[0].disabled||target[0].getAttribute('aria-disabled')==='true')return {ok:false,reason:'The target changed; scan again'};var e=target[0],r=e.getBoundingClientRect(),p=pointer();p.style.display='block';var fromX=p.style.left||'12px',fromY=p.style.top||'12px',toX=Math.round(r.left+r.width/2)+'px',toY=Math.round(r.top+r.height/2)+'px';e.classList.add('scan-target');function commit(){if(!e.isConnected||!visible(e)||exactButtons().length!==1)return; e.click();e.textContent='Follow test clicked';document.getElementById('local-result').textContent='Local sample button clicked after the on-screen mouse pointer reached the marked target.';}if(p.animate){var a=p.animate([{left:fromX,top:fromY},{left:toX,top:toY}],{duration:520,easing:'cubic-bezier(.2,.8,.2,1)',fill:'forwards'});a.onfinish=commit;}else{p.style.left=toX;p.style.top=toY;commit();}return {ok:true,reason:'Pointer animation and click are limited to the local sample page'};};" +
            "function toggleDuplicate(){var holder=document.getElementById('duplicate-holder'),toggle=document.getElementById('duplicate-toggle');if(holder.firstChild){holder.innerHTML='';toggle.textContent='Add duplicate Follow';}else{var b=document.createElement('button');b.type='button';b.className='secondary';b.style.marginTop='10px';b.textContent='Follow';holder.appendChild(b);toggle.textContent='Remove duplicate Follow';}}" +
            "</script></body></html>";

    private WebView web;
    private TextView report;
    private TextView clickButton;
    private boolean pageReady;
    private int lastWidth;
    private int lastHeight;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.color(this, R.color.bg));
        getWindow().setNavigationBarColor(Ui.color(this, R.color.bg));
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.textButton(this, "‹  Back", R.color.muted);
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(-2, Ui.dp(this, 42)));
        TextView title = Ui.text(this, "Text Scan Lab", 19.0f, R.color.text, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        titleLp.leftMargin = Ui.dp(this, 10);
        header.addView(title, titleLp);
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        TextView note = Ui.text(this,
                "LOCAL TEST PAGE ONLY · External websites and network requests are blocked.",
                11.0f, R.color.muted, true);
        note.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 8));
        root.addView(note, new LinearLayout.LayoutParams(-1, -2));

        this.web = new WebView(this);
        this.web.setBackgroundColor(Color.rgb(244, 246, 248));
        WebSettings settings = this.web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        Compat.safeBrowsing(settings);
        this.web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (LAB_ORIGIN.equals(url) || (url != null && url.startsWith(LAB_ORIGIN))) {
                    pageReady = true;
                    scanNow();
                }
            }
        });
        LinearLayout.LayoutParams webLp = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        webLp.bottomMargin = Ui.dp(this, 8);
        root.addView(this.web, webLp);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        panel.setBackground(Ui.card(this, Ui.RADIUS_M));
        TextView reportTitle = Ui.text(this, "Scan result", 13.0f, R.color.text, true);
        panel.addView(reportTitle, new LinearLayout.LayoutParams(-1, -2));
        this.report = Ui.text(this, "Opening the local test page…", 11.0f, R.color.muted, false);
        this.report.setMaxLines(6);
        this.report.setTextIsSelectable(true);
        ScrollView reportScroll = new ScrollView(this);
        reportScroll.setVerticalScrollBarEnabled(false);
        reportScroll.addView(this.report);
        LinearLayout.LayoutParams reportLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 112));
        reportLp.topMargin = Ui.dp(this, 4);
        panel.addView(reportScroll, reportLp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView scan = Ui.primaryButton(this, "Scan screen", R.color.primary);
        scan.setOnClickListener(v -> scanNow());
        actions.addView(scan, new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1.0f));
        this.clickButton = Ui.tonalButton(this, "Test click");
        this.clickButton.setEnabled(false);
        this.clickButton.setAlpha(0.45f);
        this.clickButton.setOnClickListener(v -> testClick());
        LinearLayout.LayoutParams clickLp = new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1.0f);
        clickLp.leftMargin = Ui.dp(this, 8);
        actions.addView(this.clickButton, clickLp);
        TextView reset = Ui.textButton(this, "Reset", R.color.muted);
        reset.setOnClickListener(v -> loadLocalPage());
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 42));
        resetLp.leftMargin = Ui.dp(this, 8);
        actions.addView(reset, resetLp);
        panel.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        root.addView(panel, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
        this.web.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            int height = bottom - top;
            if (pageReady && width > 0 && height > 0 && lastWidth > 0
                    && (width != lastWidth || height != lastHeight)) {
                this.clickButton.setEnabled(false);
                this.clickButton.setAlpha(0.45f);
                this.report.setText("Window size changed. Re-scanning the current viewport…");
                this.web.postDelayed(this::scanNow, 180L);
            }
            lastWidth = width;
            lastHeight = height;
        });
        loadLocalPage();
    }

    private void loadLocalPage() {
        this.pageReady = false;
        this.clickButton.setEnabled(false);
        this.clickButton.setAlpha(0.45f);
        this.report.setText("Loading local sample…");
        this.web.loadDataWithBaseURL(LAB_ORIGIN, HTML, "text/html", "UTF-8", null);
    }

    private void scanNow() {
        if (!this.pageReady || this.web == null) {
            this.report.setText("The local sample is not ready yet.");
            this.clickButton.setEnabled(false);
            this.clickButton.setAlpha(0.45f);
            return;
        }
        this.web.evaluateJavascript("window.__afScan()", value -> showScan(value));
    }

    private void showScan(String value) {
        try {
            JSONObject result = new JSONObject(value);
            String status = result.optString("status", "ERROR");
            int viewportWidth = result.optInt("viewportWidth", 0);
            int viewportHeight = result.optInt("viewportHeight", 0);
            double ratio = result.optDouble("devicePixelRatio", 1.0);
            JSONArray matches = result.optJSONArray("matches");
            StringBuilder out = new StringBuilder();
            out.append("Result: ").append(status).append("\n");
            out.append("Match quality: ").append(result.optString("confidence", "Unknown")).append("\n");
            out.append("Viewport: ").append(viewportWidth).append(" × ").append(viewportHeight)
                    .append(" CSS px · DPR ").append(String.format(java.util.Locale.US, "%.2f", ratio)).append("\n");
            if (matches != null && matches.length() == 1) {
                JSONObject match = matches.getJSONObject(0);
                out.append("Button bounds: x=").append(match.optInt("x")).append(", y=").append(match.optInt("y"))
                        .append(", w=").append(match.optInt("width")).append(", h=").append(match.optInt("height")).append("\n");
                out.append("Center: (").append(match.optInt("centerX")).append(", ").append(match.optInt("centerY"))
                        .append(") · relative center ").append(match.optDouble("relativeX")).append("%, ")
                        .append(match.optDouble("relativeY")).append("%\n");
                out.append("Enabled: ").append(match.optBoolean("enabled")).append("\n");
            } else if (matches != null) {
                out.append("Exact visible matches: ").append(matches.length()).append(" · no test click allowed.\n");
            }
            out.append("Visible English text: ");
            JSONArray lines = result.optJSONArray("visibleEnglish");
            if (lines != null) {
                for (int i = 0; i < lines.length(); i++) {
                    if (i > 0) out.append(" | ");
                    out.append(lines.optString(i));
                }
            }
            this.report.setText(out.toString());
            boolean canClick = result.optBoolean("canTestClick", false);
            this.clickButton.setEnabled(canClick);
            this.clickButton.setAlpha(canClick ? 1.0f : 0.45f);
        } catch (Exception e) {
            this.report.setText("Scan result could not be read. Reset the local test and scan again.");
            this.clickButton.setEnabled(false);
            this.clickButton.setAlpha(0.45f);
        }
    }

    private void testClick() {
        if (!this.pageReady || this.web == null || !LAB_ORIGIN.equals(this.web.getUrl())) {
            this.report.setText("Blocked: the local test origin could not be verified.");
            this.clickButton.setEnabled(false);
            this.clickButton.setAlpha(0.45f);
            return;
        }
        this.clickButton.setEnabled(false);
        this.clickButton.setAlpha(0.45f);
        this.web.evaluateJavascript("window.__afClickUnique()", value -> {
            try {
                JSONObject result = new JSONObject(value);
                this.report.setText(result.optBoolean("ok")
                        ? "LOCAL TEST CLICK COMPLETED\n" + result.optString("reason")
                        : "NO CLICK PERFORMED\n" + result.optString("reason"));
            } catch (Exception e) {
                this.report.setText("NO CLICK PERFORMED\nThe local test result could not be verified.");
            }
        });
    }
}
