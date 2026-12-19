package com.cartlist.android;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Accept normal web links from browser shares and title-plus-link text. */
final class SharedLink {
    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\\\"']+", Pattern.CASE_INSENSITIVE);
    static String extract(String text){
        if(text==null)return null;
        Matcher m=LINK.matcher(text.substring(0,Math.min(text.length(),16384)));
        while(m.find()){
            String url=m.group();
            while(url.endsWith(".")||url.endsWith(",")||url.endsWith(";")||url.endsWith("!")||url.endsWith("]")||url.endsWith("}"))url=url.substring(0,url.length()-1);
            while(url.endsWith(")")&&url.chars().filter(c->c==')').count()>url.chars().filter(c->c=='(').count())url=url.substring(0,url.length()-1);
            if(url.length()>4096)continue;
            try{URI uri=new URI(url);String scheme=uri.getScheme();if(uri.getHost()!=null&&uri.getUserInfo()==null&&("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme)))return uri.toASCIIString();}catch(Exception ignored){}
        }
        return null;
    }
}
