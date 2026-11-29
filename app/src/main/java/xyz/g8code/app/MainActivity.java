package xyz.g8code.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.*;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import org.json.JSONObject;
import java.io.OutputStream;
import java.net.URL;
import java.net.HttpURLConnection;
import java.util.Collections;

public class MainActivity extends Activity {
    private static final String HOME = "https://g8code.xyz/";
    private static final int PICK = 101, SAVE = 102;
    private static final int BLUE = Color.rgb(20,44,98);
    private static final int MAX_BLOB = 20 * 1024 * 1024;
    private WebView web;
    private FrameLayout root, video;
    private LinearLayout overlay;
    private TextView status, detail;
    private Button retry;
    private ProgressBar progress;
    private ValueCallback<Uri[]> chooser;
    private WebChromeClient.CustomViewCallback fullCallback;
    private String failedUrl = HOME;
    private boolean failed = false;
    private byte[] pendingBytes;
    private String pendingUrl, pendingAgent;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BLUE);
        getWindow().setNavigationBarColor(BLUE);
        root = new FrameLayout(this);
        root.setBackgroundColor(BLUE);
        setContentView(root);
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v,insets) -> {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                android.graphics.Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,Math.max(i.bottom, keyboard.bottom));
                return insets;
            });
            root.requestApplyInsets();
        }
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1,-1));
        web.setBackgroundColor(Color.WHITE);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(false); s.setDisplayZoomControls(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        WebView.setWebContentsDebuggingEnabled(false);
        if (android.os.Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        installBridge();
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                return route(r.getUrl());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) { return route(Uri.parse(url)); }
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon) {
                if (!trusted(Uri.parse(url))) { v.stopLoading(); return; }
                failed=false; failedUrl=url; progress.setVisibility(View.VISIBLE);
            }
            @Override public void onPageFinished(WebView v,String url) {
                progress.setVisibility(View.GONE); if (!failed) overlay.setVisibility(View.GONE);
                CookieManager.getInstance().flush();
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e) {
                if (r.isForMainFrame()) showError(r.getUrl().toString());
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse e) {
                if (r.isForMainFrame() && e.getStatusCode() >= 400) showError(r.getUrl().toString());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v,int p) { progress.setProgress(p); }
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params) {
                if (!trusted(Uri.parse(v.getUrl()==null?"":v.getUrl()))) return false;
                if (chooser!=null) chooser.onReceiveValue(null);
                chooser=cb;
                try { startActivityForResult(params.createIntent(),PICK); }
                catch (ActivityNotFoundException e) { chooser.onReceiveValue(null); chooser=null; toast("No file picker available."); }
                return true;
            }
            @Override public boolean onCreateWindow(WebView view,boolean dialog,boolean gesture,android.os.Message result) {
                if (!gesture) return false;
                WebView popup = new WebView(MainActivity.this);
                popup.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r) { if (r.isForMainFrame()) openPopup(r.getUrl()); v.post(v::destroy); return true; }
                    @Override public boolean shouldOverrideUrlLoading(WebView v,String url) { openPopup(Uri.parse(url)); v.post(v::destroy); return true; }
                });
                ((WebView.WebViewTransport)result.obj).setWebView(popup); result.sendToTarget(); return true;
            }
            @Override public void onShowCustomView(View v,CustomViewCallback cb) {
                if(video!=null){cb.onCustomViewHidden();return;}
                fullCallback=cb; video=new FrameLayout(MainActivity.this); video.setBackgroundColor(Color.BLACK);
                video.addView(v,new FrameLayout.LayoutParams(-1,-1)); root.addView(video,new FrameLayout.LayoutParams(-1,-1));
                web.setVisibility(View.INVISIBLE);
            }
            @Override public void onHideCustomView(){ closeVideo(); }
            @Override public void onPermissionRequest(PermissionRequest r){r.deny();}
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback cb){cb.invoke(origin,false,false);}
        });
        web.setDownloadListener((url,agent,disposition,mime,length) -> {
            if(url==null)return;
            if(url.startsWith("blob:")) { downloadBlob(url,URLUtil.guessFileName(url,disposition,mime),mime); return; }
            Uri uri=Uri.parse(url);
            if(trusted(uri)) beginSave(URLUtil.guessFileName(url,disposition,mime),mime,null,url,agent);
            else if("https".equalsIgnoreCase(uri.getScheme())) external(uri);
            else toast("This download format is not supported.");
        });
        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100); root.addView(progress,new FrameLayout.LayoutParams(-1,dp(3),Gravity.TOP));
        makeOverlay();
        if(state==null || web.restoreState(state)==null) web.loadUrl(HOME);
    }

    private void installBridge(){
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return;
        WebViewCompat.addWebMessageListener(web,"G8NativeDownload",Collections.singleton("https://g8code.xyz"),(view,message,origin,main,reply)->{
            if(!main || !trusted(origin) || message.getData()==null) return;
            try {
                String raw=message.getData(); if(raw.length()>MAX_BLOB*4L/3+8192){toast("File is too large for in-app export.");return;}
                JSONObject j=new JSONObject(raw);
                byte[] bytes=Base64.decode(j.getString("data"),Base64.DEFAULT);
                if(bytes.length>MAX_BLOB){toast("File is too large for in-app export.");return;}
                beginSave(j.optString("name","g8code-export"),j.optString("mime","application/octet-stream"),bytes,null,null);
            } catch(Exception e){toast("Could not prepare export.");}
        });
    }
    private void downloadBlob(String url,String name,String mime){
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) || !url.startsWith("blob:https://g8code.xyz/")) {toast("In-app export unavailable. Update Android System WebView.");return;}
        String js="(async()=>{try{const r=await fetch("+JSONObject.quote(url)+");const b=await r.blob();if(b.size>20971520)throw Error('File too large');const f=new FileReader();f.onload=()=>G8NativeDownload.postMessage(JSON.stringify({name:"+JSONObject.quote(name)+",mime:b.type||"+JSONObject.quote(mime==null?"application/octet-stream":mime)+",data:f.result.split(',')[1]}));f.readAsDataURL(b)}catch(e){alert('Unable to export this file. Try the website.')}})()";
        web.evaluateJavascript(js,null);
    }
    private void beginSave(String name,String mime,byte[] bytes,String url,String agent){
        if(pendingBytes!=null || pendingUrl!=null){toast("Finish the current export first.");return;}
        pendingBytes=bytes;pendingUrl=url;pendingAgent=agent;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime==null||!mime.contains("/")?"application/octet-stream":mime);
        i.putExtra(Intent.EXTRA_TITLE,name.replaceAll("[\\\\/:*?\"<>|]","_"));
        try{startActivityForResult(i,SAVE);}catch(ActivityNotFoundException e){clearSave();toast("No file manager available.");}
    }
    private void clearSave(){pendingBytes=null;pendingUrl=null;pendingAgent=null;}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK && chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));chooser=null;}
        if(request==SAVE){
            final byte[] bytes=pendingBytes;final String url=pendingUrl,agent=pendingAgent;clearSave();
            if(result!=RESULT_OK || data==null || data.getData()==null)return;
            final Uri dest=data.getData(); final String cookie=url==null?null:CookieManager.getInstance().getCookie(url);
            new Thread(()->{HttpURLConnection conn=null;try(OutputStream out=getContentResolver().openOutputStream(dest)){
                if(out==null)throw new Exception("File unavailable");
                if(bytes!=null)out.write(bytes);
                else if(url!=null && trusted(Uri.parse(url))){
                    conn=(HttpURLConnection)new URL(url).openConnection();conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(15000);conn.setReadTimeout(30000);
                    if(cookie!=null)conn.setRequestProperty("Cookie",cookie);if(agent!=null)conn.setRequestProperty("User-Agent",agent);
                    int code=conn.getResponseCode();if(code<200||code>=300)throw new Exception("Download not available");
                    try(java.io.InputStream in=conn.getInputStream()){byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
                }else throw new Exception("Invalid export");
                out.flush();runOnUiThread(()->toast("File saved."));
            }catch(Exception e){runOnUiThread(()->toast("Download failed. Try again in the website."));}finally{if(conn!=null)conn.disconnect();}}).start();
        }
    }
    private boolean trusted(Uri u){return u!=null && "https".equalsIgnoreCase(u.getScheme()) && "g8code.xyz".equalsIgnoreCase(u.getHost()) && (u.getPort()==-1||u.getPort()==443) && u.getUserInfo()==null;}
    private boolean route(Uri u){if(trusted(u))return false;external(u);return true;}
    private void openPopup(Uri u){if(trusted(u))web.loadUrl(u.toString());else external(u);}
    private void external(Uri u){if(u==null||!"https".equalsIgnoreCase(u.getScheme()))return;try{startActivity(new Intent(Intent.ACTION_VIEW,u).addCategory(Intent.CATEGORY_BROWSABLE));}catch(ActivityNotFoundException e){toast("No browser available.");}}
    private void makeOverlay(){
        overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.VERTICAL);overlay.setGravity(Gravity.CENTER);overlay.setPadding(dp(28),dp(28),dp(28),dp(28));overlay.setBackgroundColor(BLUE);
        ImageView logo=new ImageView(this);logo.setImageResource(xyz.g8code.app.R.mipmap.ic_launcher);logo.setContentDescription("G8Code logo");overlay.addView(logo,new LinearLayout.LayoutParams(dp(88),dp(88)));
        TextView brand=label("G8Code",32,Color.WHITE);brand.setTypeface(null,android.graphics.Typeface.BOLD);overlay.addView(brand);
        status=label("Learn. Code. Connect.",17,Color.WHITE);overlay.addView(status);
        detail=label("Connecting to your workspace…",14,Color.rgb(201,216,245));overlay.addView(detail);
        retry=new Button(this);retry.setText("Try again");retry.setVisibility(View.GONE);retry.setOnClickListener(v->{failed=false;status.setText("Learn. Code. Connect.");detail.setText("Connecting to your workspace…");retry.setVisibility(View.GONE);web.loadUrl(trusted(Uri.parse(failedUrl))?failedUrl:HOME);});overlay.addView(retry);
        root.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
    }
    private TextView label(String text,int sp,int color){TextView t=new TextView(this);t.setText(text);t.setTextSize(sp);t.setTextColor(color);t.setGravity(Gravity.CENTER);t.setPadding(0,dp(8),0,dp(4));return t;}
    private void showError(String url){failed=true;failedUrl=url;status.setText("Unable to connect");detail.setText("Check your internet connection and try again.");retry.setVisibility(View.VISIBLE);overlay.setVisibility(View.VISIBLE);progress.setVisibility(View.GONE);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void closeVideo(){if(video==null)return;root.removeView(video);video=null;web.setVisibility(View.VISIBLE);if(fullCallback!=null){fullCallback.onCustomViewHidden();fullCallback=null;}}
    @Override public void onBackPressed(){if(video!=null){closeVideo();return;}if(web.canGoBack()){web.goBack();return;}new AlertDialog.Builder(this).setMessage("Close G8Code?").setNegativeButton("Cancel",null).setPositiveButton("Close",(d,w)->finish()).show();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);web.saveState(state);}
    @Override protected void onPause(){super.onPause();web.onPause();CookieManager.getInstance().flush();}
    @Override protected void onResume(){super.onResume();web.onResume();}
    @Override protected void onDestroy(){if(chooser!=null){chooser.onReceiveValue(null);chooser=null;}closeVideo();root.removeView(web);web.destroy();super.onDestroy();}
}
