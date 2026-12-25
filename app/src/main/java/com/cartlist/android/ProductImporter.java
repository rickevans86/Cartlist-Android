package com.cartlist.android;

import org.json.*;
import android.text.Html;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

final class ProductImporter {
    static URL checked(String value) throws Exception {
        URL u=new URL(value);String h=u.getHost().toLowerCase(Locale.ROOT);
        if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||u.getPort()!=-1||!h.matches("(?:[a-z0-9-]+\\.)+[a-z]{2,63}")||h.endsWith(".local")||h.endsWith(".internal"))throw new IOException("Use a public HTTPS product URL.");
        for(InetAddress ip:InetAddress.getAllByName(h)){
            byte[] b=ip.getAddress();
            if(ip.isAnyLocalAddress()||ip.isLoopbackAddress()||ip.isLinkLocalAddress()||ip.isSiteLocalAddress()||ip.isMulticastAddress()||
              (b.length==16&&((b[0]&0xfe)==0xfc))||(b.length==4&&(b[0]&255)==100&&((b[1]&255)>=64&&(b[1]&255)<=127)))throw new IOException("Only public product websites are supported.");
        }
        return u;
    }
    static JSONObject get(String link) throws Exception {
        URL url=checked(link);String page=null;
        for(int i=0;i<5;i++){
            HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent","Mozilla/5.0 (compatible; Cartlist/1.0)");c.setRequestProperty("Accept","text/html,application/xhtml+xml");
            try{
                int status=c.getResponseCode();
                if(status>=300&&status<400&&c.getHeaderField("Location")!=null){url=checked(new URL(url,c.getHeaderField("Location")).toString());continue;}
                if(status!=200||c.getContentType()==null||!c.getContentType().toLowerCase().contains("html"))throw new IOException("Shop did not allow product import.");
                page=new String(Database.bounded(c.getInputStream(),3*1024*1024),StandardCharsets.UTF_8);break;
            }finally{c.disconnect();}
        }
        if(page==null)throw new IOException("Product URL could not be read.");
        return parse(page,url);
    }
    static String decoded(String s){String plain=s.indexOf('<')<0&&s.indexOf('&')<0?s:Html.fromHtml(s,Html.FROM_HTML_MODE_LEGACY).toString();return plain.replaceAll("\\s+"," ").trim();}
    static String first(String... values){for(String s:values)if(s!=null&&!s.trim().isEmpty()&&!"null".equals(s))return s;return "";}
    static JSONObject product(Object obj,int depth){
        if(depth>25||obj==null)return null;
        if(obj instanceof JSONObject){
            JSONObject o=(JSONObject)obj;Object type=o.opt("@type");
            if("Product".equals(type)||(type instanceof JSONArray&&type.toString().contains("\"Product\"")))return o;
            Iterator<String> keys=o.keys();while(keys.hasNext()){JSONObject p=product(o.opt(keys.next()),depth+1);if(p!=null)return p;}
        }else if(obj instanceof JSONArray){JSONArray a=(JSONArray)obj;for(int i=0;i<a.length();i++){JSONObject p=product(a.opt(i),depth+1);if(p!=null)return p;}}
        return null;
    }
    /** Retailers including BCF encode the advertised and previous prices as separate specs.
     * Ignore non-current, membership and per-unit prices; never guess between distinct active prices. */
    static JSONObject currentSpecification(Object specifications){
        if(specifications instanceof JSONObject)specifications=new JSONArray().put(specifications);
        if(!(specifications instanceof JSONArray))return null;
        JSONArray candidates=(JSONArray)specifications;
        JSONObject found=null; java.math.BigDecimal amount=null; String currency="";
        for(int i=0;i<candidates.length();i++){
            JSONObject spec=candidates.optJSONObject(i);if(spec==null)continue;
            String type=spec.optString("priceType","").trim().replaceFirst("^https?://schema\\.org/","");
            if(!type.isEmpty()&&!"SalePrice".equals(type))continue;
            if(spec.has("validForMemberTier")||spec.has("eligibleQuantity")||spec.has("referenceQuantity")||spec.has("unitCode")||spec.has("unitText"))continue;
            String objectType=spec.optString("@type","");
            if(!objectType.isEmpty()&&!objectType.matches("(?:https?://schema\\.org/)?(?:UnitPriceSpecification|PriceSpecification)"))continue;
            java.math.BigDecimal current;
            try{current=new java.math.BigDecimal(spec.optString("price").replace(",",""));if(current.signum()<0)return null;}catch(Exception e){return null;}
            String c=spec.optString("priceCurrency","").trim().toUpperCase(Locale.ROOT);
            if(found!=null&&(amount.compareTo(current)!=0||!currency.equals(c)))return null;
            found=spec;amount=current;currency=c;
        }
        return found;
    }
    private static String auRetailer(URL url){
        String host=url.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.","");
        switch(host){
            case "bcf.com.au": return "BCF";
            case "supercheapauto.com.au": return "Supercheap Auto";
            case "anacondastores.com": return "Anaconda";
            case "repco.com.au": return "Repco";
            case "bunnings.com.au": return "Bunnings";
            case "kmart.com.au": return "Kmart";
            case "bigw.com.au": return "BIG W";
            case "target.com.au": return "Target";
            case "jbhifi.com.au": return "JB Hi-Fi";
            case "officeworks.com.au": return "Officeworks";
            case "harveynorman.com.au": return "Harvey Norman";
            case "woolworths.com.au": return "Woolworths";
            case "coles.com.au": return "Coles";
            default: return "";
        }
    }
    // The original ticket price is a comparison value, never the amount payable.
    static JSONObject retailPrice(Object specs,Map<String,String> meta,String currency,double current,boolean reliable)throws Exception{
        if(!reliable)return new JSONObject().put("safe",false).put("price",JSONObject.NULL);
        Set<Double> previous=new HashSet<>();boolean invalid=false;
        if(specs instanceof JSONObject)specs=new JSONArray().put(specs);
        if(specs instanceof JSONArray){
            JSONArray a=(JSONArray)specs;
            for(int i=0;i<a.length();i++){
                JSONObject spec=a.optJSONObject(i);if(spec==null)continue;
                String type=spec.optString("priceType","").trim().replaceFirst("^https?://schema\\.org/","");
                if(!"StrikethroughPrice".equalsIgnoreCase(type)&&!"ListPrice".equalsIgnoreCase(type))continue;
                if(spec.has("validForMemberTier")||spec.has("eligibleQuantity")||spec.has("referenceQuantity")||spec.has("unitCode")||spec.has("unitText"))continue;
                Double value=amount(spec.optString("price"));
                if(value==null||value<=current||!currency.equalsIgnoreCase(spec.optString("priceCurrency",""))){invalid=true;continue;}
                previous.add(value);
            }
        }
        // Explicit comparison-price metadata, when available, must agree with specifications.
        for(String key:new String[]{"product:original_price","product:compare_at_price","og:original_price"}){
            String raw=meta.get(key+":amount");
            if(raw==null)continue;
            String c=meta.get(key+":currency");
            Double value=amount(raw);
            if(value==null||value<=current||!currency.equalsIgnoreCase(c==null?"":c)){invalid=true;continue;}
            previous.add(value);
        }
        boolean safe=!invalid&&previous.size()<=1&&(specs instanceof JSONArray||!previous.isEmpty());
        return new JSONObject().put("safe",safe).put("price",safe&&previous.size()==1?previous.iterator().next():JSONObject.NULL);
    }
    private static boolean bcf(URL url){return "www.bcf.com.au".equalsIgnoreCase(url.getHost())||"bcf.com.au".equalsIgnoreCase(url.getHost());}
    private static String plain(String html){
        return html.replaceAll("(?is)<!--.*?-->|<(script|style)\\b[^>]*>.*?</\\1\\s*>"," ")
            .replaceAll("(?s)<[^>]+>"," ").replaceAll("(?i)&nbsp;|&#160;|&#xA0;"," ")
            .replaceAll("(?i)&#36;|&#x24;|&dollar;","\\$").replaceAll("[\\s\\u00a0]+"," ").trim();
    }
    // Restrict HTML fallback to the named product header, before the add-to-cart/PLU controls.
    // Avoid prices from unrelated recommendations, financing, promos or the footer.
    static String bcfPriceArea(String page,String name){
        Matcher heading=Pattern.compile("(?is)<h1\\b[^>]*>(.*?)</h1\\s*>").matcher(page);
        while(heading.find()){
            if(!plain(heading.group(1)).equalsIgnoreCase(name))continue;
            String rest=page.substring(heading.end(),Math.min(page.length(),heading.end()+100000));
            Matcher end=Pattern.compile("(?is)<(?:button|input)\\b[^>]*\\bid\\s*=\\s*[\"']add-to-cart[\"'][^>]*>|\\bPLU\\s*:").matcher(rest);
            if(end.find())return plain(rest.substring(0,end.start()));
        }
        return null;
    }
    private static final String MONEY_AMOUNT="([0-9]+(?:,[0-9]{3})*(?:\\.[0-9]{2})?)";
    static Double amount(String raw){
        try{double v=Double.parseDouble(raw.replace(",",""));return Double.isFinite(v)&&v>=0&&v<=1000000000?v:null;}catch(Exception e){return null;}
    }
    static JSONObject bcfClub(Object specs,String area,String currency,Double regular)throws Exception{
        Set<Double> candidates=new HashSet<>();boolean memberSeen=false,invalid=false;
        if(specs instanceof JSONObject)specs=new JSONArray().put(specs);
        if(specs instanceof JSONArray){
            JSONArray a=(JSONArray)specs;
            for(int i=0;i<a.length();i++){
                JSONObject spec=a.optJSONObject(i);if(spec==null)continue;
                String type=spec.optString("priceType","").replaceFirst("^https?://schema\\.org/","");
                if(!spec.has("validForMemberTier")&&!"MemberPrice".equalsIgnoreCase(type)&&!"ClubPrice".equalsIgnoreCase(type))continue;
                memberSeen=true;
                if("StrikethroughPrice".equalsIgnoreCase(type)||"ListPrice".equalsIgnoreCase(type))continue;
                if(spec.has("eligibleQuantity")||spec.has("referenceQuantity")||spec.has("unitCode")||spec.has("unitText")){invalid=true;continue;}
                Double v=amount(spec.optString("price"));
                if(v==null||!currency.equalsIgnoreCase(spec.optString("priceCurrency",""))){invalid=true;continue;}
                candidates.add(v);
            }
        }
        boolean clubLabel=area!=null&&Pattern.compile("(?i)\\bClub\\s+Price\\b").matcher(area).find();
        if(clubLabel){
            // Label directly preceding the price, as BCF presents it.
            Matcher before=Pattern.compile("(?i)\\bClub\\s+Price\\s*:?\\s*(?:AUD\\s*)?\\$\\s*"+MONEY_AMOUNT+"(?![\\d.,])").matcher(area);
            while(before.find()){Double v=amount(before.group(1));if(v!=null)candidates.add(v);}
        }
        if(!invalid&&candidates.size()==1&&regular!=null&&"AUD".equalsIgnoreCase(currency)){
            double v=candidates.iterator().next();
            if(v<regular)return new JSONObject().put("safe",true).put("price",v);
        }
        // A complete scoped product header with no membership indication can clear an expired
        // offer. If markup is incomplete or ambiguous, preserve the existing saved club value.
        return new JSONObject().put("safe",area!=null&&!clubLabel&&!memberSeen&&candidates.isEmpty()&&regular!=null&&"AUD".equalsIgnoreCase(currency)&&area.contains(String.format(Locale.ROOT,"$%.2f",regular))).put("price",JSONObject.NULL);
    }
    // Anaconda's server-rendered product offer uses HTML microdata, not Product JSON-LD.
    // Parse only its named product offer and keep nested membership specs separate from
    // the public Offer.price. Never choose an arbitrary price from the whole document.
    private static Map<String,String> attributes(String tag){
        Map<String,String> values=new HashMap<>();
        Matcher m=Pattern.compile("([\\w:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").matcher(tag);
        while(m.find())values.put(m.group(1).toLowerCase(Locale.ROOT),first(m.group(2),m.group(3),m.group(4)));
        return values;
    }
    private static JSONObject microMeta(String fragment)throws Exception{
        JSONObject out=new JSONObject();
        Matcher tags=Pattern.compile("(?is)<meta\\b[^>]*>").matcher(fragment);
        while(tags.find()){
            Map<String,String> a=attributes(tags.group());
            String key=a.get("itemprop"),value=a.get("content");
            if(key==null||value==null)continue;
            if(out.has(key)&&!out.optString(key).equals(value))return null;
            out.put(key,value);
        }
        return out;
    }
    static JSONObject anacondaProduct(String page)throws Exception{
        page=page.replaceAll("(?is)<!--.*?-->|<(script|style)\\b[^>]*>.*?</\\1\\s*>"," ");
        // Match openings independently: nested ordinary spans must not hide the offer.
        Matcher openings=Pattern.compile("(?is)<span\\b[^>]*>").matcher(page);
        JSONObject found=null;
        while(openings.find()){
            Map<String,String> a=attributes(openings.group());
            if(!"offers".equals(a.get("itemprop"))||!"product/productPriceMarkup".equals(a.get("data-component"))
                    ||!first(a.get("itemtype")).matches("https?://schema\\.org/Offer"))continue;
            if(found!=null)return null;
            Matcher end=Pattern.compile("(?is)</span\\s*>").matcher(page);
            if(!end.find(openings.end())||end.start()-openings.end()>30000)return null;
            String body=page.substring(openings.end(),end.start());
            Matcher specs=Pattern.compile("(?is)<div\\b([^>]*)>(.*?)</div\\s*>").matcher(body);
            StringBuffer regular=new StringBuffer();JSONArray prices=new JSONArray();
            while(specs.find()){
                Map<String,String> sa=attributes(specs.group(1));
                if(!"priceSpecification".equals(sa.get("itemprop")))continue;
                JSONObject s=microMeta(specs.group(2));if(s==null)return null;
                String type=first(sa.get("itemtype"));
                if(!type.matches("https?://schema\\.org/(?:UnitPriceSpecification|PriceSpecification)"))return null;
                s.put("@type",type);
                if(s.optString("priceType").replaceAll("\\s+","").equalsIgnoreCase("MemberPrice"))s.put("priceType","MemberPrice");
                prices.put(s);specs.appendReplacement(regular,"");
            }
            specs.appendTail(regular);
            JSONObject offer=microMeta(regular.toString());if(offer==null)return null;
            String name=offer.optString("itemOffered");Double current=amount(offer.optString("price"));
            if(name.isEmpty()||current==null||!"AUD".equalsIgnoreCase(offer.optString("priceCurrency")))return null;
            // Anaconda explicitly repeats the full public price as StrikethroughPrice
            // when only members receive a discount. An equal value isn't a prior sale.
            JSONArray normalized=new JSONArray();
            for(int i=0;i<prices.length();i++){
                JSONObject s=prices.getJSONObject(i);
                String t=s.optString("priceType").replaceFirst("^https?://schema\\.org/","");
                Double v=amount(s.optString("price"));
                if(("StrikethroughPrice".equalsIgnoreCase(t)||"ListPrice".equalsIgnoreCase(t))
                        &&v!=null&&Double.compare(v,current)==0&&"AUD".equalsIgnoreCase(s.optString("priceCurrency"))
                        &&!s.has("validForMemberTier"))continue;
                normalized.put(s);
            }
            offer.put("priceSpecification",normalized);
            found=new JSONObject().put("name",name).put("offers",offer);
        }
        return found;
    }
    // Repco's JSON-LD can retain the full ticket price during a public promotion.
    // Require the exact product header/SKU, explicit sale and savings spans, and
    // matching AUD Open Graph price before correcting the structured Offer.
    static JSONObject repcoPrices(String page,URL url,JSONObject product,JSONObject offer,Map<String,String> meta)throws Exception{
        if(!"Repco".equals(auRetailer(url)))return null;
        String sku=product.optString("sku"),name=product.optString("name");
        if(!sku.matches("[A-Za-z0-9-]+")||name.isEmpty()||!url.getPath().endsWith("/p/"+sku))return null;
        String html=page.replaceAll("(?is)<!--.*?-->|<(script|style)\\b[^>]*>.*?</\\1\\s*>"," ");
        Matcher heading=Pattern.compile("(?is)<h1\\b([^>]*)>(.*?)</h1\\s*>").matcher(html);
        while(heading.find()){
            if(!first(attributes(heading.group(1)).get("class")).matches(".*\\bpdp-product-title\\b.*")||!plain(heading.group(2)).equalsIgnoreCase(name))continue;
            String rest=html.substring(heading.end(),Math.min(html.length(),heading.end()+40000));
            Matcher end=Pattern.compile("(?is)<h[2-6]\\b[^>]*>\\s*Features\\s*</h[2-6]\\s*>").matcher(rest);
            if(!end.find())return null;
            String area=rest.substring(0,end.start()),visible=plain(area);
            if(!Pattern.compile("(?i)\\bSKU\\s*:\\s*"+Pattern.quote(sku)+"\\b").matcher(visible).find())return null;
            Matcher groups=Pattern.compile("(?is)<div\\b([^>]*)>([^<]*(?:<span\\b[^>]*>[^<]*</span\\s*>\\s*)+)</div\\s*>").matcher(area);
            Set<Double> current=new HashSet<>(),previous=new HashSet<>();
            boolean bad=false;
            while(groups.find()){
                if(!Arrays.asList(first(attributes(groups.group(1)).get("class")).split("\\s+")).contains("price"))continue;
                Matcher spans=Pattern.compile("(?is)<span\\b([^>]*)>(.*?)</span\\s*>").matcher(groups.group(2));
                Double now=null,old=null;boolean promo=false;
                while(spans.find()){
                    List<String> cls=Arrays.asList(first(attributes(spans.group(1)).get("class")).split("\\s+"));
                    boolean dollar=cls.contains("price__dollars"),saving=cls.contains("savings");
                    if(!dollar&&!saving)continue;
                    Matcher m=Pattern.compile("^\\$\\s*"+MONEY_AMOUNT+"$").matcher(plain(spans.group(2)));
                    if(!m.matches()){bad=true;continue;}
                    Double v=amount(m.group(1));if(v==null){bad=true;continue;}
                    if(dollar){if(now!=null&&!now.equals(v))bad=true;now=v;promo=cls.contains("has-promo");}
                    else {if(old!=null&&!old.equals(v))bad=true;old=v;}
                }
                if(now==null)continue;
                if((old!=null&&(!promo||old<=now))||(promo&&old==null)){bad=true;continue;}
                current.add(now);if(old!=null)previous.add(old);
            }
            Double og=amount(first(meta.get("og:price:amount"))),direct=amount(offer.optString("price"));
            if(bad||current.size()!=1||previous.size()>1||og==null||direct==null
                    ||!"AUD".equalsIgnoreCase(first(meta.get("og:price:currency")))
                    ||!"AUD".equalsIgnoreCase(offer.optString("priceCurrency")))return null;
            double now=current.iterator().next();
            Double old=previous.isEmpty()?null:previous.iterator().next();
            if(Double.compare(now,og)!=0||(Double.compare(now,direct)!=0&&(old==null||!old.equals(direct))))return null;
            return new JSONObject().put("price",now).put("retailPrice",old==null?JSONObject.NULL:old).put("area",visible);
        }
        return null;
    }
    static JSONObject repcoClub(Object specs,String area,String currency,Double price)throws Exception{
        // Repco labels its discounted member amount after the price ("Auto Club Price").
        // Use the same strict member-price checks as other stores; no unlabeled guesses.
        Matcher label=Pattern.compile("(?i)\\b(?:Auto\\s+Club\\s+Price|Member\\s+Price)\\b").matcher(area);
        Set<Double> amounts=new HashSet<>();boolean seen=false,invalid=false;
        while(label.find()){
            seen=true;
            Matcher before=Pattern.compile("\\$\\s*"+MONEY_AMOUNT+"\\s*$").matcher(area.substring(Math.max(0,label.start()-32),label.start()));
            if(before.find()){Double v=amount(before.group(1));if(v!=null)amounts.add(v);else invalid=true;}
            else{
                Matcher after=Pattern.compile("^\\s*:?\\s*\\$\\s*"+MONEY_AMOUNT+"(?![\\d.,])").matcher(area.substring(label.end()));
                if(after.find()){Double v=amount(after.group(1));if(v!=null)amounts.add(v);else invalid=true;}else invalid=true;
            }
        }
        if(invalid||amounts.size()>1)return new JSONObject().put("safe",false).put("price",JSONObject.NULL);
        if(seen&&amounts.size()==1){
            JSONObject structured=bcfClub(specs,null,currency,price);
            Double v=amounts.iterator().next();
            if(structured.getBoolean("safe")&&!structured.isNull("price")&&Double.compare(v,structured.getDouble("price"))!=0)
                return new JSONObject().put("safe",false).put("price",JSONObject.NULL);
            if(price!=null&&v<price&&"AUD".equalsIgnoreCase(currency))return new JSONObject().put("safe",true).put("price",v);
            return new JSONObject().put("safe",false).put("price",JSONObject.NULL);
        }
        return bcfClub(specs,area,currency,price);
    }
    static JSONObject parse(String page,URL url) throws Exception{
        Map<String,String> meta=new HashMap<>();
        Matcher tags=Pattern.compile("<meta\\b[^>]*>",Pattern.CASE_INSENSITIVE).matcher(page);
        Pattern attr=Pattern.compile("([\\w:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
        while(tags.find()){
            Map<String,String> attrs=new HashMap<>();Matcher a=attr.matcher(tags.group());
            while(a.find())attrs.put(a.group(1).toLowerCase(Locale.ROOT),first(a.group(2),a.group(3),a.group(4)));
            String k=first(attrs.get("property"),attrs.get("name"),attrs.get("itemprop"));if(!k.isEmpty()&&attrs.containsKey("content"))meta.putIfAbsent(k.toLowerCase(Locale.ROOT),decoded(attrs.get("content")));
        }
        JSONObject p=null;Matcher scripts=Pattern.compile("<script\\b[^>]*type\\s*=\\s*[\"']?application/ld\\+json[^>]*>([\\s\\S]*?)</script>",Pattern.CASE_INSENSITIVE).matcher(page);
        while(scripts.find()){try{p=product(new JSONTokener(scripts.group(1)).nextValue(),0);if(p!=null)break;}catch(Exception ignored){}}
        JSONObject anaconda="Anaconda".equals(auRetailer(url))?anacondaProduct(page):null;
        if(anaconda!=null){if(p!=null&&p.has("image"))anaconda.put("image",p.opt("image"));p=anaconda;}
        if(p==null)p=new JSONObject();
        Object offers=p.opt("offers");JSONObject o=offers instanceof JSONObject?(JSONObject)offers:offers instanceof JSONArray?((JSONArray)offers).optJSONObject(0):null;if(o==null)o=new JSONObject();
        JSONObject repco=repcoPrices(page,url,p,o,meta);
        // Do not refresh from conflicting metadata unless verified product markup resolves it.
        Double repcoOg="Repco".equals(auRetailer(url))?amount(first(meta.get("og:price:amount"))):null;
        Double repcoDirect=amount(o.optString("price"));
        boolean repcoConflict=repco==null&&repcoOg!=null&&repcoDirect!=null&&!repcoOg.equals(repcoDirect);
        if(repco!=null)o=new JSONObject(o.toString()).put("price",repco.getDouble("price"));
        JSONObject seller=o.optJSONObject("seller"),spec=currentSpecification(o.opt("priceSpecification"));
        Matcher title=Pattern.compile("<title[^>]*>([\\s\\S]*?)</title>",Pattern.CASE_INSENSITIVE).matcher(page);
        String name=decoded(first(p.optString("name"),meta.get("og:title"),meta.get("twitter:title"),title.find()?title.group(1):""));
        String shop=decoded(first(seller==null?"":seller.optString("name"),meta.get("og:site_name"),url.getHost().replaceFirst("^www\\.","")));
        String retailer=auRetailer(url);if(!retailer.isEmpty())shop=retailer;
        String direct=first(o.optString("price")),specified=spec==null?"":first(spec.optString("price"));
        boolean usingSpec=direct.isEmpty()&&!specified.isEmpty();
        String raw=first(direct,specified,o.optString("lowPrice"),meta.get("product:price:amount"),meta.get("og:price:amount"),meta.get("price"));
        String specCurrency=spec==null?"":first(spec.optString("priceCurrency"));
        String offerCurrency=first(o.optString("priceCurrency"));
        String currency=first(usingSpec?specCurrency:offerCurrency,usingSpec?offerCurrency:"",meta.get("product:price:currency"),meta.get("og:price:currency"),meta.get("pricecurrency"));
        boolean currencyConflict=usingSpec&&!specCurrency.isEmpty()&&!offerCurrency.isEmpty()&&!specCurrency.equalsIgnoreCase(offerCurrency);
        Object price=JSONObject.NULL;try{double v=Double.parseDouble(raw.replace(",",""));if(Double.isFinite(v)&&v>=0)price=v;}catch(Exception ignored){}
        String img="";Object image=p.opt("image");if(image instanceof JSONArray)image=((JSONArray)image).opt(0);if(image instanceof JSONObject)image=((JSONObject)image).optString("url");if(image instanceof String)img=(String)image;
        img=first(img,meta.get("og:image"));try{img=img.isEmpty()?"":new URL(url,img).toString();if(!img.startsWith("https://"))img="";}catch(Exception e){img="";}
        if(repcoConflict)price=JSONObject.NULL;
        String warning=(repcoConflict?"Conflicting Repco prices; check the product page. ":"")+(price==JSONObject.NULL?"Price could not be detected. ":"")+(currency.isEmpty()&&price!=JSONObject.NULL?"Confirm the currency. ":"")+(o.has("lowPrice")&&!o.has("price")?"Lowest listed price detected; check the variant. ":"")+"Review all imported details.";
        boolean refreshSafe=price!=JSONObject.NULL&&!currencyConflict&&!currency.isEmpty()&&!(o.has("lowPrice")&&!o.has("price"))&&(!(offers instanceof JSONArray)||((JSONArray)offers).length()==1)&&(!p.optString("name").isEmpty()||meta.containsKey("product:price:amount")||meta.containsKey("og:price:amount"));
        JSONObject club=!retailer.isEmpty()&&refreshSafe?bcfClub(o.opt("priceSpecification"),bcf(url)?bcfPriceArea(page,name):null,currency,price instanceof Number?((Number)price).doubleValue():null):new JSONObject().put("safe",false).put("price",JSONObject.NULL);
        if(repco!=null&&refreshSafe)club=repcoClub(o.opt("priceSpecification"),repco.getString("area"),currency,((Number)price).doubleValue());
        boolean retailReliable=refreshSafe&&price instanceof Number&&(!o.has("priceSpecification")||o.opt("priceSpecification") instanceof JSONObject||o.opt("priceSpecification") instanceof JSONArray)&&(!usingSpec||spec!=null);
        JSONObject retail=retailPrice(o.opt("priceSpecification"),meta,currency,price instanceof Number?((Number)price).doubleValue():0,retailReliable);
        if(repco!=null&&refreshSafe)retail=new JSONObject().put("safe",true).put("price",repco.opt("retailPrice"));
        return new JSONObject().put("refreshSafe",refreshSafe).put("retailPriceSafe",retail.getBoolean("safe")).put("clubPriceSafe",club.getBoolean("safe")).put("item",new JSONObject().put("retailPrice",retail.opt("price")).put("clubPrice",club.opt("price")).put("name",name).put("shop",shop).put("price",price).put("currency",currency.isEmpty()?"AUD":currency.toUpperCase(Locale.ROOT)).put("qty",1).put("url",url.toString()).put("image",img)).put("warning",warning);
    }
}
