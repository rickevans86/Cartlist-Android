package com.cartlist.android;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.*;

public class MainActivity extends Activity {
    private static final String HOME="https://cartlist.local/index.html";
    private static final int OPEN=10, EXPORT=11, BACKUP=12, CSV=13, FIREBASE_CONFIG=14, FIRST_OPEN=15;
    private WebView web;
    private Database db;
    private SavedPassword savedPassword;
    private Uri firstUri;
    private int firstGrant;
    private FirebaseSync firebase;
    private android.content.SharedPreferences prefs;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ExecutorService priceNetwork=Executors.newSingleThreadExecutor();
    private final java.util.ArrayDeque<String> sharedLinks=new java.util.ArrayDeque<>();
    private byte[] csvPending;
    private String conflictRemote="",conflictLocal="";
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        db=new Database(getFilesDir());savedPassword=new SavedPassword(this);firebase=new FirebaseSync(this);firebase.setWatchCallback(e->firebaseEvent("watch",e));prefs=getSharedPreferences("sync",MODE_PRIVATE);
        web=new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
        web.getSettings().setAllowFileAccessFromFileURLs(false);web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        web.getSettings().setSupportMultipleWindows(false);
        web.getSettings().setDomStorageEnabled(false);
        web.addJavascriptInterface(new Bridge(),"CartlistAndroid");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req){
                if(HOME.equals(req.getUrl().toString()))try{return new WebResourceResponse("text/html","UTF-8",getAssets().open("index.html"));}catch(IOException e){return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream("Cartlist could not load.".getBytes(StandardCharsets.UTF_8)));}
                // Never serve unknown requests for the trusted app origin.
                if("cartlist.local".equals(req.getUrl().getHost())||req.isForMainFrame())return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest r){if(HOME.equals(r.getUrl().toString()))return false;if(r.isForMainFrame())openExternal(r.getUrl().toString());return true;}
        });
        if(Build.VERSION.SDK_INT>=30){getWindow().setDecorFitsSystemWindows(false);web.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});}
        setContentView(web);receiveShare(getIntent());web.loadUrl(HOME);
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receiveShare(intent);}
    private void receiveShare(Intent intent){
        if(intent==null||!Intent.ACTION_SEND.equals(intent.getAction()))return;
        String link=null;
        try{
            CharSequence text=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(text!=null)link=SharedLink.extract(text.toString());
            if(link==null&&intent.getClipData()!=null&&intent.getClipData().getItemCount()>0){
                CharSequence clip=intent.getClipData().getItemAt(0).getText();
                if(clip!=null)link=SharedLink.extract(clip.toString());
            }
            if(link==null){String subject=intent.getStringExtra(Intent.EXTRA_SUBJECT);if(subject!=null)link=SharedLink.extract(subject);}
        }catch(RuntimeException ignored){}
        // Consume the share intent so launch/recreation does not replay it.
        intent.setAction(Intent.ACTION_MAIN);intent.removeExtra(Intent.EXTRA_TEXT);intent.removeExtra(Intent.EXTRA_SUBJECT);intent.setClipData(null);
        if(link!=null){synchronized(this){if(!sharedLinks.contains(link)&&sharedLinks.size()<20)sharedLinks.addLast(link);}
            if(web!=null)web.evaluateJavascript("window.onNativeShare && window.onNativeShare()",null);
        }
    }
    @Override protected void onResume(){super.onResume();if(web!=null)web.postDelayed(()->web.evaluateJavascript("window.onNativeResume && window.onNativeResume()",null),450);}
    @Override protected void onDestroy(){synchronized(this){db.lock();}io.shutdownNow();priceNetwork.shutdownNow();firebase.close();if(web!=null){web.removeJavascriptInterface("CartlistAndroid");web.destroy();}super.onDestroy();}
    void openExternal(String link){runOnUiThread(()->{try{Uri u=Uri.parse(link);if("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception ignored){}});}
    private JSONObject result(boolean ok,String msg){try{return new JSONObject().put("ok",ok).put("message",msg);}catch(Exception e){throw new RuntimeException(e);}}
    private String failure(Exception e){return result(false,e instanceof javax.crypto.AEADBadTagException?"Wrong password, or the encrypted file was damaged.":e.getMessage()==null?"Operation failed.":e.getMessage()).toString();}
    private JSONObject state() throws Exception{return result(true,"").put("exists",db.exists()).put("unlocked",db.unlocked()).put("mode",prefs.getString("mode","local")).put("link",prefs.getString("link","")).put("hasBackup",db.hasBackup()).put("remembered",savedPassword.exists()).put("firstSelected",firstUri!=null).put("lastSync",prefs.getLong("lastSync",0));}
    private void event(JSONObject data){runOnUiThread(()->{if(web!=null&&!isFinishing())web.evaluateJavascript("window.nativeEvent && window.nativeEvent("+JSONObject.quote(data.toString())+")",null);});}
    private void firebaseEvent(String request,JSONObject data){runOnUiThread(()->{if(web!=null&&!isFinishing()&&!isDestroyed())web.evaluateJavascript("window.nativeFirebaseResult && window.nativeFirebaseResult("+JSONObject.quote(request)+","+JSONObject.quote(data.toString())+")",null);});}
    private void firstEvent(boolean ok,String message){try{event(result(ok,message).put("firstSetup",true));}catch(Exception ignored){}}
    private void eventError(Exception e){try{event(new JSONObject(failure(e)));}catch(Exception ignored){}}
    private void chooseFile(int code,String name){
        runOnUiThread(()->{
            try{
                Intent i=new Intent(code==OPEN||code==FIRST_OPEN||code==FIREBASE_CONFIG?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(code==OPEN||code==FIRST_OPEN||code==FIREBASE_CONFIG?"*/*":code==CSV?"text/csv":"application/json");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                if(code!=OPEN&&code!=FIRST_OPEN&&code!=FIREBASE_CONFIG)i.putExtra(Intent.EXTRA_TITLE,name);
                startActivityForResult(i,code);
            }catch(Exception e){if(code==FIRST_OPEN)firstEvent(false,e.getMessage());else eventError(e);}
        });
    }
    @Override protected void onActivityResult(int request,int status,Intent data){
        super.onActivityResult(request,status,data);
        if(status!=RESULT_OK||data==null||data.getData()==null){if(request==FIRST_OPEN)firstEvent(false,"No file selected.");return;}
        Uri uri=data.getData();int flags=data.getFlags();
        io.execute(()->{synchronized(MainActivity.this){
            try{
                if(request==FIRST_OPEN){
                    if(db.exists())throw new IOException("A local database already exists.");
                    int grant=flags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    if(grant!=(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION))throw new IOException("Choose a writable database file in Google Drive.");
                    firstUri=uri;firstGrant=grant;firstEvent(true,"Database selected. Enter its existing password.");
                }else if(request==FIREBASE_CONFIG){
                    db.requireUnlocked();String raw=new String(Database.bounded(getContentResolver().openInputStream(uri),131072),StandardCharsets.UTF_8);
                    firebase.submit("configure",new JSONObject().put("json",raw).toString(),e->firebaseEvent("configFile",e));
                }else if(request==OPEN){
                    db.requireUnlocked();
                    int grant=flags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    if((grant&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0||(grant&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0)throw new IOException("This provider did not grant both read and write access. Choose a writable file in Google Drive.");
                    byte[] candidate=readDocument(uri);db.inspect(candidate); // verify before changing configuration
                    getContentResolver().takePersistableUriPermission(uri,grant);
                    if(uri.toString().equals(prefs.getString("uri",""))){prefs.edit().clear().apply();conflictLocal=conflictRemote="";}else disconnect();prefs.edit().putString("mode","document").putString("uri",uri.toString()).apply();
                    event(result(true,"Drive file connected. Select Sync now to compare versions.").put("refreshSettings",true));
                }else if(request==EXPORT||request==BACKUP||request==CSV){
                    db.requireUnlocked();
                    byte[] bytes=request==CSV?csvPending:request==BACKUP?db.readBackup():db.read();
                    if(bytes==null)throw new IOException("Nothing to export.");
                    writeDocument(uri,bytes);csvPending=null;event(result(true,request==CSV?"CSV exported.":"Encrypted JSON file exported."));
                }
            }catch(Exception e){if(request==FIRST_OPEN)firstEvent(false,e.getMessage());else if(request==FIREBASE_CONFIG)firebaseEvent("configFile",result(false,e.getMessage()));else eventError(e);}
        }});
    }
    private byte[] readDocument(Uri uri)throws Exception{return Database.bounded(getContentResolver().openInputStream(uri),Database.MAX_BYTES);}
    private void writeDocument(Uri uri,byte[] bytes)throws Exception{
        try(OutputStream out=getContentResolver().openOutputStream(uri,"rwt")){
            if(out==null)throw new IOException("File provider did not open a writable stream.");out.write(bytes);out.flush();
        }
    }
    private void disconnect(){
        String old=prefs.getString("uri","");
        if(!old.isEmpty())try{getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}
        prefs.edit().clear().putString("mode","local").apply();conflictLocal=conflictRemote="";
    }
    private static URL publicDownload(String link)throws Exception{
        Uri uri=Uri.parse(link.trim());if(!"https".equals(uri.getScheme())||!"drive.google.com".equals(uri.getHost()))throw new IOException("Paste a public Google Drive file link.");
        String id=uri.getQueryParameter("id");if(id==null){Matcher m=Pattern.compile("/file/d/([A-Za-z0-9_-]+)").matcher(uri.getPath()==null?"":uri.getPath());if(m.find())id=m.group(1);}
        if(id==null||!id.matches("[A-Za-z0-9_-]{8,200}"))throw new IOException("Google Drive file ID not found.");
        String resource=uri.getQueryParameter("resourcekey");
        return new URL("https://drive.google.com/uc?export=download&id="+id+(resource!=null&&resource.matches("[A-Za-z0-9_-]{1,200}")?"&resourcekey="+resource:""));
    }
    private byte[] publicRead(String link)throws Exception {
        URL url=publicDownload(link);
        for(int i=0;i<5;i++){
            String host=url.getHost().toLowerCase(Locale.ROOT);
            if(!"https".equals(url.getProtocol())||!(host.equals("drive.google.com")||host.equals("drive.usercontent.google.com")||host.endsWith(".googleusercontent.com")))throw new IOException("Unexpected Google Drive redirect.");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);
            try{int status=c.getResponseCode();if(status>=300&&status<400&&c.getHeaderField("Location")!=null){url=new URL(url,c.getHeaderField("Location"));continue;}
                if(status!=200)throw new IOException("Google Drive download failed. Check the public sharing settings.");
                if(c.getContentType()!=null&&c.getContentType().toLowerCase().contains("text/html"))throw new IOException("Drive returned a web page, not an encrypted JSON file. Check sharing or use the file picker.");
                return Database.bounded(c.getInputStream(),Database.MAX_BYTES);
            }finally{c.disconnect();}
        }throw new IOException("Too many Google Drive redirects.");
    }
    private byte[] remote()throws Exception {
        String mode=prefs.getString("mode","local");
        if("document".equals(mode))return readDocument(Uri.parse(prefs.getString("uri","")));
        if("public".equals(mode))return publicRead(prefs.getString("link",""));
        throw new IOException("Cloud sync is disabled.");
    }
    private boolean writable(){return "document".equals(prefs.getString("mode","local"));}
    private void base(String h){prefs.edit().putString("baseLocal",h).putString("baseRemote",h).putLong("lastSync",System.currentTimeMillis()).apply();conflictLocal=conflictRemote="";}
    private JSONObject sync(boolean explicit)throws Exception{
        db.requireUnlocked();
        if("local".equals(prefs.getString("mode","local")))return result(true,"Local mode — no cloud connection.");
        byte[] local=db.read(),remote=remote();String lh=Database.hash(local),rh=Database.hash(remote);
        SyncDecision.Action decision=SyncDecision.choose(lh,rh,prefs.getString("baseLocal",""),prefs.getString("baseRemote",""),writable());
        if(decision==SyncDecision.Action.SAME){base(lh);return result(true,"Local and cloud files match.").put("refreshSettings",true);}
        // Verify remotely supplied ciphertext and schema before any write.
        db.inspect(remote);
        if(decision==SyncDecision.Action.PULL){String state=db.adopt(remote);base(rh);return result(true,"Cloud changes downloaded.").put("data",new JSONObject(state)).put("refreshSettings",true);}
        if(decision==SyncDecision.Action.PUSH){String latest=Database.hash(remote());if(!rh.equals(latest))return conflict(lh,latest);db.backupRemote(remote);writeDocument(Uri.parse(prefs.getString("uri","")),local);
            String check=Database.hash(remote());if(!lh.equals(check))throw new IOException("The provider has not confirmed the write. Sync again before making further changes.");base(lh);return result(true,"Cloud file updated.").put("refreshSettings",true);}
        if(decision==SyncDecision.Action.READ_ONLY_DIRTY)return result(true,"Local changes are saved. Public-link mode cannot upload. Export the file or connect a writable Drive document.");
        return conflict(lh,rh);
    }
    private JSONObject conflict(String lh,String rh)throws Exception{conflictLocal=lh;conflictRemote=rh;return result(true,"Local and cloud files differ. Choose which version to keep. The replaced version will be backed up.").put("conflict",true).put("writable",writable());}
    private JSONObject resolve(String choice)throws Exception{
        db.requireUnlocked();byte[] local=db.read(),remote=remote();String lh=Database.hash(local),rh=Database.hash(remote);
        if(!lh.equals(conflictLocal)||!rh.equals(conflictRemote))return conflict(lh,rh);
        db.inspect(remote);
        if("cloud".equals(choice)){String json=db.adopt(remote);base(rh);return result(true,"Cloud version loaded. Previous local file backed up.").put("data",new JSONObject(json)).put("refreshSettings",true);}
        if("local".equals(choice)&&writable()){db.backupRemote(remote);if(!rh.equals(Database.hash(remote())))throw new IOException("Cloud file changed again. Sync to review.");writeDocument(Uri.parse(prefs.getString("uri","")),local);if(!lh.equals(Database.hash(remote())))throw new IOException("Cloud write could not be verified.");base(lh);return result(true,"Local version uploaded. Previous cloud file backed up.").put("refreshSettings",true);}
        throw new IOException("Public link is read-only. Export your local version to upload it manually.");
    }
    public final class Bridge {
        @JavascriptInterface public String status(){synchronized(MainActivity.this){try{return state().toString();}catch(Exception e){return failure(e);}}}
        @JavascriptInterface public void chooseFirstDatabase(){synchronized(MainActivity.this){if(!db.exists())chooseFile(FIRST_OPEN,null);}}
        @JavascriptInterface public void clearFirstDatabase(){synchronized(MainActivity.this){firstUri=null;firstGrant=0;}}
        @JavascriptInterface public String unlock(String pw,String initial,boolean remember){synchronized(MainActivity.this){
            char[] pass=pw.toCharArray();
            try{
                String data;
                if(db.exists())data=db.unlock(pass);
                else if(firstUri!=null){
                    Uri uri=firstUri;int grant=firstGrant;byte[] bytes=readDocument(uri);
                    getContentResolver().takePersistableUriPermission(uri,grant);
                    try{data=db.importFirst(bytes,pass);}
                    catch(Exception e){try{getContentResolver().releasePersistableUriPermission(uri,grant);}catch(Exception ignored){}throw e;}
                    prefs.edit().putString("mode","document").putString("uri",uri.toString()).apply();
                    base(Database.hash(bytes));firstUri=null;firstGrant=0;
                }else data=db.create(pass,initial);
                JSONObject r=result(true,"Database unlocked.").put("data",new JSONObject(data));
                try{if(remember)savedPassword.save(pass);else savedPassword.forget();}
                catch(Exception e){try{savedPassword.forget();}catch(Exception ignored){}r.put("warning","Database opened, but the unlock key could not be saved or cleared. Keep your password safe.");}
                return r.toString();
            }catch(Exception e){return failure(e);}finally{Arrays.fill(pass,'\0');}
        }}
        @JavascriptInterface public String unlockRemembered(){synchronized(MainActivity.this){
            char[] pass=null;
            try{if(!db.exists())throw new IOException("No local database.");pass=savedPassword.load();return result(true,"Database unlocked.").put("data",new JSONObject(db.unlock(pass))).toString();}
            catch(Exception e){try{savedPassword.forget();}catch(Exception ignored){}return result(false,"Saved unlock key unavailable. Enter your database password.").toString();}
            finally{if(pass!=null)Arrays.fill(pass,'\0');}
        }}
        @JavascriptInterface public String forgetKey(){synchronized(MainActivity.this){try{savedPassword.forget();return result(true,"Saved unlock key removed.").toString();}catch(Exception e){return failure(e);}}}
        @JavascriptInterface public String save(String json){synchronized(MainActivity.this){try{db.save(json);return result(true,"Saved locally.").toString();}catch(Exception e){return failure(e);}}}
        @JavascriptInterface public String lock(){synchronized(MainActivity.this){db.lock();firebase.pause();try{savedPassword.forget();return result(true,"Locked and saved unlock key removed.").toString();}catch(Exception e){return failure(e);}}}
        @JavascriptInterface public void firebaseRequest(String request,String action,String payload){
            synchronized(MainActivity.this){if(!db.unlocked()){firebaseEvent(request,result(false,"Unlock Cartlist first."));return;}}
            if(request==null||request.length()>100||action==null||payload==null||payload.length()>12*1024*1024)return;
            firebase.submit(action,payload,e->firebaseEvent(request,e));
        }
        @JavascriptInterface public void firebaseConfigFile(){chooseFile(FIREBASE_CONFIG,null);}
        @JavascriptInterface public String firebaseBackup(){synchronized(MainActivity.this){try{db.requireUnlocked();db.backupRemote(db.read());return result(true,"Encrypted conflict backup saved.").toString();}catch(Exception e){return failure(e);}}}
        @JavascriptInterface public void firebaseCopyInvite(String code){if(code==null||code.length()>200)return;runOnUiThread(()->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(ClipData.newPlainText("Cartlist invitation",code));});}
        @JavascriptInterface public void connectDocument(){chooseFile(OPEN,null);}
        @JavascriptInterface public void exportFile(){chooseFile(EXPORT,Database.FILE_NAME);}
        @JavascriptInterface public void exportBackup(){chooseFile(BACKUP,"cartlist.conflict-backup.json");}
        @JavascriptInterface public void exportCsv(String filename,String csv){synchronized(MainActivity.this){csvPending=csv.getBytes(StandardCharsets.UTF_8);}chooseFile(CSV,filename);}
        @JavascriptInterface public String setPublicLink(String link){synchronized(MainActivity.this){try{db.requireUnlocked();publicDownload(link);byte[] bytes=publicRead(link);db.inspect(bytes);disconnect();prefs.edit().putString("mode","public").putString("link",link.trim()).apply();return result(true,"Public link connected (download only).").put("refreshSettings",true).toString();}catch(Exception e){return failure(e);}}}
        @JavascriptInterface public String localMode(){synchronized(MainActivity.this){disconnect();return result(true,"Local-only mode enabled.").toString();}}
        @JavascriptInterface public String syncNow(){synchronized(MainActivity.this){try{return sync(true).toString();}catch(Exception e){return failure(e);}}}
        @JavascriptInterface public String resolveConflict(String choice){synchronized(MainActivity.this){try{return resolve(choice).toString();}catch(Exception e){return failure(e);}}}
        @JavascriptInterface public boolean hasSharedLink(){synchronized(MainActivity.this){return !sharedLinks.isEmpty();}}
        @JavascriptInterface public String takeSharedLink(){synchronized(MainActivity.this){String link=sharedLinks.pollFirst();return link==null?"":link;}}
        @JavascriptInterface public void refreshPrice(String requestId,String url){
            if(requestId==null||requestId.length()>100||url==null||url.length()>4096)return;
            priceNetwork.execute(()->{
                JSONObject payload;
                try{payload=ProductImporter.get(url).put("ok",true);}catch(Exception e){payload=result(false,"Could not read this product page.");}
                String raw=payload.toString();
                runOnUiThread(()->{if(web!=null&&!isFinishing()&&!isDestroyed())web.evaluateJavascript("window.nativePriceResult && window.nativePriceResult("+JSONObject.quote(requestId)+","+JSONObject.quote(raw)+")",null);});
            });
        }
        @JavascriptInterface public String importProduct(String url){try{return ProductImporter.get(url).put("ok",true).toString();}catch(Exception e){return failure(e);}}
        @JavascriptInterface public void openLink(String url){openExternal(url);}
    }
}
