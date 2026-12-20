package com.cartlist.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Public GitHub update check, user-approved download, verified package and Android installer. */
final class AppUpdater {
    static final String APK_FILE="cartlist-update.apk";
    private final Activity activity;
    private final ExecutorService network=Executors.newSingleThreadExecutor();
    private final android.content.SharedPreferences prefs;
    private boolean busy,closed,autoAttempted,waitingPermission;
    private File pending;
    private ProgressDialog progress;
    AppUpdater(Activity a){activity=a;prefs=a.getSharedPreferences("app-updates",Context.MODE_PRIVATE);}
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    void resume(){
        if(!alive())return;
        if(waitingPermission){
            waitingPermission=false;
            if(activity.getPackageManager().canRequestPackageInstalls()&&pending!=null&&pending.isFile()){
                File verified=pending;pending=null;launchInstaller(verified);
            }else{pending=null;message("Update not installed","Android requires permission to install updates from Cartlist. You can retry from Updates.");}
            return;
        }
        if(!autoAttempted){
            autoAttempted=true;
            long now=System.currentTimeMillis(),last=prefs.getLong("lastCheck",0);
            if(now<last||now-last>=24*60*60*1000L)check(false);
        }
    }
    void close(){closed=true;network.shutdownNow();hideProgress();}
    @SuppressWarnings("deprecation")
    private void showProgress(String title,String text){
        if(!alive())return;
        progress=new ProgressDialog(activity);progress.setTitle(title);progress.setMessage(text);progress.setIndeterminate(true);progress.setCancelable(false);progress.show();
    }
    private void hideProgress(){if(progress!=null){try{progress.dismiss();}catch(RuntimeException ignored){}progress=null;}}
    private void message(String title,String body){if(alive())new AlertDialog.Builder(activity).setTitle(title).setMessage(body).setPositiveButton("OK",null).show();}
    private PackageInfo installed()throws Exception{return activity.getPackageManager().getPackageInfo(activity.getPackageName(),signatureFlags());}
    private static int signatureFlags(){return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;}
    private static long versionCode(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    private static Signature[] signers(PackageInfo p){return Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;}
    private static String hex(byte[] bytes){StringBuilder b=new StringBuilder();for(byte v:bytes)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}
    private static Set<String> signerHashes(PackageInfo p)throws Exception{
        Set<String> hashes=new HashSet<>();Signature[] sig=signers(p);if(sig!=null)for(Signature s:sig)hashes.add(hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray())));
        return hashes;
    }
    void check(boolean manual){
        if(!alive())return;
        if(busy){if(manual)message("Updates","An update check or download is already in progress.");return;}
        busy=true;if(manual)showProgress("Cartlist updates","Checking GitHub for the latest stable release…");
        network.execute(()->{
            try{
                PackageInfo current=installed();
                String json=new String(read(ReleaseInfo.API,1024*1024),StandardCharsets.UTF_8);
                ReleaseInfo release=ReleaseInfo.parse(new JSONObject(json),current.versionName);
                prefs.edit().putLong("lastCheck",System.currentTimeMillis()).apply();
                activity.runOnUiThread(()->{
                    busy=false;hideProgress();if(!alive())return;
                    if(release==null){if(manual)message("Cartlist is up to date","Installed version: "+current.versionName);return;}
                    new AlertDialog.Builder(activity).setTitle("Cartlist "+release.version+" available")
                        .setMessage("Installed: "+current.versionName+"\nLatest: "+release.version+"\nDownload size: "+String.format(Locale.ROOT,"%.1f MB",release.size/1000000.0)+"\n\nYour encrypted lists stay on this device. Android will ask you to confirm the installation.")
                        .setNegativeButton("Later",null).setPositiveButton("Download and install",(d,w)->download(release)).show();
                });
            }catch(Exception e){activity.runOnUiThread(()->{busy=false;hideProgress();if(manual)message("Could not check for updates","Check your internet connection and try again. "+safeMessage(e));});}
        });
    }
    private static String safeMessage(Exception e){return e instanceof IOException&&e.getMessage()!=null?e.getMessage():"Update could not be verified.";}
    private static HttpURLConnection connect(String link)throws Exception{
        URL u=new URL(link);
        for(int i=0;i<6;i++){
            if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||u.getPort()!=-1||!ReleaseInfo.permittedHost(u.getHost()))throw new IOException("Unexpected update download address.");
            HttpURLConnection c=(HttpURLConnection)u.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent","Cartlist-Android-Updater");
            c.setRequestProperty("Accept","api.github.com".equalsIgnoreCase(u.getHost())?"application/vnd.github+json":"application/octet-stream");
            try{
                int code=c.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("Update redirect is missing.");
                    u=new URL(u,loc);c.disconnect();continue;
                }
                if(code!=200)throw new IOException(code==403||code==429?"GitHub temporarily limited update checks. Try again later.":"GitHub download failed (HTTP "+code+").");
                return c;
            }catch(Exception e){c.disconnect();throw e;}
        }
        throw new IOException("Too many update redirects.");
    }
    private static byte[] read(String url,int limit)throws Exception{
        HttpURLConnection c=connect(url);
        try{return Database.bounded(c.getInputStream(),limit);}finally{c.disconnect();}
    }
    private void download(ReleaseInfo release){
        if(!alive()||busy)return;busy=true;showProgress("Downloading Cartlist "+release.version,"Downloading the signed APK and checking its integrity…");
        network.execute(()->{
            File tmp=null;
            try{
                String expected=release.expectedChecksum(new String(read(release.checksumUrl,4096),StandardCharsets.UTF_8));
                tmp=File.createTempFile("cartlist-update-",".apk",activity.getCacheDir());
                HttpURLConnection c=connect(release.apkUrl);
                MessageDigest hash=MessageDigest.getInstance("SHA-256");long count=0;
                try(InputStream in=new BufferedInputStream(c.getInputStream());FileOutputStream out=new FileOutputStream(tmp)){
                    byte[] buf=new byte[32768];int n;
                    while((n=in.read(buf))!=-1){
                        if(Thread.currentThread().isInterrupted())throw new IOException("Update cancelled.");
                        count+=n;if(count>release.size||count>ReleaseInfo.MAX_APK)throw new IOException("APK download exceeds the expected size.");
                        hash.update(buf,0,n);out.write(buf,0,n);
                    }
                    out.getFD().sync();
                }finally{c.disconnect();}
                if(count!=release.size||!expected.equals(hex(hash.digest())))throw new IOException("APK checksum verification failed.");
                PackageInfo current=installed(),archive=activity.getPackageManager().getPackageArchiveInfo(tmp.getAbsolutePath(),signatureFlags());
                if(archive==null||!activity.getPackageName().equals(archive.packageName)||!release.version.equals(archive.versionName)||versionCode(archive)<=versionCode(current))throw new IOException("APK package or version does not match a newer Cartlist update.");
                Set<String> original=signerHashes(current),incoming=signerHashes(archive);
                if(original.isEmpty()||!original.equals(incoming))throw new IOException("APK signing certificate does not match this installation.");
                File apk=new File(activity.getCacheDir(),APK_FILE);
                if(apk.exists()&&!apk.delete())throw new IOException("Could not replace the cached update.");
                if(!tmp.renameTo(apk))throw new IOException("Could not prepare the verified APK.");
                tmp=null;
                activity.runOnUiThread(()->{busy=false;hideProgress();if(alive())install(apk);});
            }catch(Exception e){activity.runOnUiThread(()->{busy=false;hideProgress();message("Update not installed",safeMessage(e));});}
            finally{if(tmp!=null)tmp.delete();}
        });
    }
    private void install(File apk){
        if(!alive())return;
        if(!activity.getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(activity).setTitle("Allow Cartlist to install updates")
                .setMessage("The APK checksum and signing certificate have been verified. Android requires you to allow installs from Cartlist before opening its normal installer. You can revoke this permission later.")
                .setNegativeButton("Cancel",null).setPositiveButton("Open Android settings",(d,w)->{
                    try{pending=apk;waitingPermission=true;activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));}
                    catch(Exception e){pending=null;waitingPermission=false;message("Update not installed","Could not open Android installation settings.");}
                }).show();return;
        }
        launchInstaller(apk);
    }
    private void launchInstaller(File apk){
        if(!alive()||!apk.isFile())return;
        Uri uri=Uri.parse("content://"+activity.getPackageName()+".updates/apk");
        try{
            Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);intent.setClipData(ClipData.newRawUri("Cartlist update",uri));activity.startActivity(intent);
        }catch(Exception e){message("Update not installed","Android could not open the package installer. Download the APK from GitHub Releases instead.");}
    }
}
