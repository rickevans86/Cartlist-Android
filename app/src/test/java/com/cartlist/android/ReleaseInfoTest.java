package com.cartlist.android;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseInfoTest {
    private static final String HASH="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private JSONObject asset(String tag,String name,long size)throws Exception{
        return new JSONObject().put("name",name).put("state","uploaded").put("size",size)
            .put("browser_download_url","https://github.com/"+ReleaseInfo.REPO+"/releases/download/"+tag+"/"+name);
    }
    private JSONObject release(String tag)throws Exception{
        String n="Cartlist-Android-"+tag.substring(1)+".apk";
        return new JSONObject().put("tag_name",tag).put("draft",false).put("prerelease",false)
            .put("assets",new JSONArray().put(asset(tag,n,5439431).put("digest","sha256:"+HASH)).put(asset(tag,n+".sha256",93)));
    }
    @Test public void numericVersions()throws Exception{
        assertTrue(ReleaseInfo.compare("1.10.0","1.9.9")>0);
        assertTrue(ReleaseInfo.compare("2.0.0","1.99.99")>0);
        assertEquals(0,ReleaseInfo.compare("1.6.0","1.6.0"));
    }
    @Test public void newestStableOnly()throws Exception{
        assertNull(ReleaseInfo.parse(release("v1.6.0"),"1.6.0"));
        assertNull(ReleaseInfo.parse(release("v1.5.0"),"1.6.0"));
        assertNull(ReleaseInfo.parse(release("v1.7.0").put("prerelease",true),"1.6.0"));
        assertNull(ReleaseInfo.parse(release("v1.7.0").put("draft",true),"1.6.0"));
        ReleaseInfo result=ReleaseInfo.parse(release("v1.10.0"),"1.6.0");
        assertEquals("1.10.0",result.version);
        assertEquals(HASH,result.expectedChecksum(HASH+"  "+result.apkName+"\n"));
    }
    @Test public void rejectUnexpectedUrlsAndOversizedAssets()throws Exception{
        JSONObject a=release("v1.7.0");a.getJSONArray("assets").getJSONObject(0).put("browser_download_url","https://example.com/Cartlist.apk");
        try{ReleaseInfo.parse(a,"1.6.0");fail();}catch(java.io.IOException expected){}
        a=release("v1.7.0");a.getJSONArray("assets").getJSONObject(0).put("size",ReleaseInfo.MAX_APK+1);
        try{ReleaseInfo.parse(a,"1.6.0");fail();}catch(java.io.IOException expected){}
        assertFalse(ReleaseInfo.permittedHost("github.com.evil.example"));
        assertTrue(ReleaseInfo.permittedHost("release-assets.githubusercontent.com"));
    }
    @Test public void rejectMissingChecksumAndWrongDigest()throws Exception{
        JSONObject a=release("v1.7.0");a.getJSONArray("assets").remove(1);
        try{ReleaseInfo.parse(a,"1.6.0");fail();}catch(java.io.IOException expected){}
        ReleaseInfo good=ReleaseInfo.parse(release("v1.7.0"),"1.6.0");
        try{good.expectedChecksum("f".repeat(64)+"  "+good.apkName+"\n");fail();}catch(java.io.IOException expected){}
        try{good.expectedChecksum(HASH+"  wrong.apk");fail();}catch(java.io.IOException expected){}
    }
}
