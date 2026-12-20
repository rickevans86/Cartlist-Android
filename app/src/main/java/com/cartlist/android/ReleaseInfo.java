package com.cartlist.android;

import org.json.*;
import java.io.IOException;
import java.util.Locale;

/** Validates the public release descriptor before any APK is downloaded. */
final class ReleaseInfo {
    static final String REPO="rickevans86/Cartlist-Android";
    static final String API="https://api.github.com/repos/"+REPO+"/releases/latest";
    static final long MAX_APK=100L*1024*1024;
    final String tag,version,apkName,apkUrl,checksumUrl,digest;
    final long size;
    private ReleaseInfo(String tag,JSONObject apk,JSONObject checksum)throws Exception{
        this.tag=tag;version=tag.substring(1);apkName="Cartlist-Android-"+version+".apk";
        apkUrl=assetUrl(apk,tag,apkName);checksumUrl=assetUrl(checksum,tag,apkName+".sha256");
        size=apk.optLong("size",-1);
        if(size<=0||size>MAX_APK||checksum.optLong("size",-1)<=0||checksum.optLong("size",-1)>4096)throw new IOException("Invalid release download size.");
        String raw=apk.optString("digest","");
        if(raw.equals("null"))raw="";
        if(!raw.isEmpty()&&!raw.matches("sha256:[0-9a-fA-F]{64}"))throw new IOException("Invalid GitHub APK digest.");
        digest=raw.isEmpty()?"":raw.substring(7).toLowerCase(Locale.ROOT);
    }
    private static String assetUrl(JSONObject a,String tag,String name)throws Exception{
        String expected="https://github.com/"+REPO+"/releases/download/"+tag+"/"+name;
        if(!name.equals(a.optString("name"))||!"uploaded".equals(a.optString("state"))||!expected.equals(a.optString("browser_download_url")))throw new IOException("Unexpected release asset.");
        return expected;
    }
    static int compare(String a,String b)throws IOException{
        if(!a.matches("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}")||!b.matches("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}"))throw new IOException("Unsupported release version.");
        String[] x=a.split("\\."),y=b.split("\\.");
        for(int i=0;i<3;i++){int n=Integer.compare(Integer.parseInt(x[i]),Integer.parseInt(y[i]));if(n!=0)return n;}
        return 0;
    }
    static ReleaseInfo parse(JSONObject release,String installed)throws Exception{
        if(release.optBoolean("draft",true)||release.optBoolean("prerelease",true))return null;
        String tag=release.optString("tag_name");
        if(!tag.startsWith("v"))throw new IOException("Unsupported release tag.");
        if(compare(tag.substring(1),installed)<=0)return null;
        String name="Cartlist-Android-"+tag.substring(1)+".apk";
        JSONObject apk=null,checksum=null;
        JSONArray assets=release.getJSONArray("assets");
        for(int i=0;i<assets.length();i++){
            JSONObject a=assets.optJSONObject(i);if(a==null)continue;
            String n=a.optString("name");
            if(name.equals(n)){if(apk!=null)throw new IOException("Duplicate APK asset.");apk=a;}
            else if((name+".sha256").equals(n)){if(checksum!=null)throw new IOException("Duplicate checksum asset.");checksum=a;}
        }
        if(apk==null||checksum==null)throw new IOException("The latest release has no complete signed APK and checksum.");
        return new ReleaseInfo(tag,apk,checksum);
    }
    String expectedChecksum(String text)throws IOException{
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("^([0-9a-fA-F]{64})[ \\t]+\\*?"+java.util.regex.Pattern.quote(apkName)+"\\s*$").matcher(text.trim());
        if(!m.matches())throw new IOException("Invalid APK checksum file.");
        String hash=m.group(1).toLowerCase(Locale.ROOT);
        if(!digest.isEmpty()&&!digest.equals(hash))throw new IOException("GitHub digest and checksum disagree.");
        return hash;
    }
    static boolean permittedHost(String host){
        return "api.github.com".equalsIgnoreCase(host)||"github.com".equalsIgnoreCase(host)||"release-assets.githubusercontent.com".equalsIgnoreCase(host)||"objects.githubusercontent.com".equalsIgnoreCase(host)||"github-releases.githubusercontent.com".equalsIgnoreCase(host);
    }
}
