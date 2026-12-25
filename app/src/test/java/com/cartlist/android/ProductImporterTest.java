package com.cartlist.android;
import org.json.*;
import org.junit.Test;
import java.net.URL;
import static org.junit.Assert.*;

public class ProductImporterTest {
    private static JSONObject parse(String name,String id,String offers)throws Exception{
        return ProductImporter.parse("<meta property='og:title' content='"+name+"'><script type='application/ld+json'>"
            +new JSONObject().put("@type","Product").put("name",name).put("sku",id).put("offers",new JSONObject(offers))+"</script>",
            new URL("https://www.bcf.com.au/p/product/"+id+".html?cgid=BCF02#start=1"));
    }
    @Test public void bcfChairCurrentPrice()throws Exception{
        JSONObject r=parse("Spiderman Kids Camp Chair with Sunshade 30kg","737304",
            "{\"@type\":\"Offer\",\"priceSpecification\":[{\"@type\":\"UnitPriceSpecification\",\"price\":\"49.99\",\"priceCurrency\":\"AUD\"}]}");
        JSONObject i=r.getJSONObject("item");
        assertEquals(49.99,i.getDouble("price"),0.001);assertEquals("AUD",i.getString("currency"));
        assertEquals("BCF",i.getString("shop"));assertTrue(r.getBoolean("refreshSafe"));
    }
    @Test public void bcfGazeboIgnoresWasPrice()throws Exception{
        JSONObject r=parse("Wanderer Easy Up Gazebo 3x3m with Carry Bag","736388",
            "{\"@type\":\"Offer\",\"priceSpecification\":[{\"@type\":\"UnitPriceSpecification\",\"price\":\"299.99\",\"priceCurrency\":\"AUD\",\"priceType\":\"https://schema.org/StrikethroughPrice\"},{\"@type\":\"UnitPriceSpecification\",\"price\":\"99.99\",\"priceCurrency\":\"AUD\"}],\"priceValidUntil\":\"2026-12-24\"}");
        assertEquals(99.99,r.getJSONObject("item").getDouble("price"),0.001);assertTrue(r.getBoolean("refreshSafe"));
    }
    @Test public void ambiguousPricesNotUsed()throws Exception{
        JSONObject r=parse("Example","1","{\"priceSpecification\":[{\"price\":\"24.99\",\"priceCurrency\":\"AUD\"},{\"price\":\"49.99\",\"priceCurrency\":\"AUD\"}]}");
        assertTrue(r.getJSONObject("item").isNull("price"));assertFalse(r.getBoolean("refreshSafe"));
    }
    @Test public void onlyStrikethroughOrMemberPriceNotUsed()throws Exception{
        JSONObject r=parse("Example","1","{\"priceSpecification\":[{\"price\":\"299.99\",\"priceCurrency\":\"AUD\",\"priceType\":\"https://schema.org/StrikethroughPrice\"},{\"price\":\"19.99\",\"priceCurrency\":\"AUD\",\"validForMemberTier\":{\"@type\":\"MemberProgramTier\"}}]}");
        assertTrue(r.getJSONObject("item").isNull("price"));assertFalse(r.getBoolean("refreshSafe"));
    }
    @Test public void regularOfferAndObjectSpecificationStillWork()throws Exception{
        JSONObject r=parse("Example","1","{\"price\":\"12.50\",\"priceCurrency\":\"AUD\"}");
        assertEquals(12.50,r.getJSONObject("item").getDouble("price"),0.001);assertTrue(r.getBoolean("refreshSafe"));
        r=parse("Example","1","{\"priceSpecification\":{\"price\":\"24.99\",\"priceCurrency\":\"AUD\"}}");
        assertEquals(24.99,r.getJSONObject("item").getDouble("price"),0.001);assertTrue(r.getBoolean("refreshSafe"));
    }

    @Test public void bcfClubPriceFromMembershipSpec()throws Exception{
        JSONObject r=parse("Wanderer Caravan Starter Kit","630958","{\"priceSpecification\":[{\"price\":\"249.99\",\"priceCurrency\":\"AUD\"},{\"price\":\"159.99\",\"priceCurrency\":\"AUD\",\"validForMemberTier\":{\"@type\":\"MemberProgramTier\"}}]}");
        JSONObject i=r.getJSONObject("item");assertEquals(249.99,i.getDouble("price"),0.001);assertEquals(159.99,i.getDouble("clubPrice"),0.001);assertTrue(r.getBoolean("clubPriceSafe"));
    }
    @Test public void bcfClubPriceFromProductHeader()throws Exception{
        String page="<script type='application/ld+json'>{\"@type\":\"Product\",\"name\":\"Wanderer Caravan Starter Kit\",\"offers\":{\"price\":\"249.99\",\"priceCurrency\":\"AUD\"}}</script>"
          +"<h1 class='product-name'>Wanderer Caravan Starter Kit</h1><span>$249.99</span><div>Club Price <strong>$159.99</strong></div><span>4 x $62.50</span><button id='add-to-cart'>Add to cart</button><div>Club Price $1.99</div>";
        JSONObject r=ProductImporter.parse(page,new URL("https://www.bcf.com.au/p/wanderer-caravan-starter-kit/630958.html"));
        assertEquals(159.99,r.getJSONObject("item").getDouble("clubPrice"),0.001);assertTrue(r.getBoolean("clubPriceSafe"));
        JSONObject noOffer=ProductImporter.parse(page.replace("<div>Club Price <strong>$159.99</strong></div>",""),new URL("https://www.bcf.com.au/p/wanderer-caravan-starter-kit/630958.html"));
        assertTrue(noOffer.getJSONObject("item").isNull("clubPrice"));assertTrue(noOffer.getBoolean("clubPriceSafe"));
        JSONObject ambiguous=ProductImporter.parse(page.replace("<span>4 x $62.50</span>","<div>Club Price $149.99</div>"),new URL("https://www.bcf.com.au/p/wanderer-caravan-starter-kit/630958.html"));
        assertTrue(ambiguous.getJSONObject("item").isNull("clubPrice"));assertFalse(ambiguous.getBoolean("clubPriceSafe"));
        JSONObject incomplete=ProductImporter.parse(page.replace("<button id='add-to-cart'>Add to cart</button>",""),new URL("https://www.bcf.com.au/p/wanderer-caravan-starter-kit/630958.html"));
        assertFalse(incomplete.getBoolean("clubPriceSafe"));
    }
    @Test public void supercheapAutoActualSaleSpecification()throws Exception{
        String name="ToolPRO Automotive Tool Kit 198 Piece Series II";
        JSONObject offers=new JSONObject().put("priceSpecification",new JSONArray()
          .put(new JSONObject().put("@type","UnitPriceSpecification").put("price","399.00").put("priceCurrency","AUD").put("priceType","https://schema.org/StrikethroughPrice"))
          .put(new JSONObject().put("@type","UnitPriceSpecification").put("price","198.00").put("priceCurrency","AUD")));
        String page="<script type='application/ld+json'>"+new JSONObject().put("@type","Product").put("name",name).put("sku","697978").put("offers",offers)+"</script>"
            +"<div>Now $198.00 Was $399.00</div><div>GET $5 CREDIT</div><div>4 payments $49.50</div>";
        JSONObject r=ProductImporter.parse(page,new URL("https://www.supercheapauto.com.au/p/toolpro-toolpro-automotive-tool-kit-198-piece-series-ii/697978.html"));
        assertEquals("Supercheap Auto",r.getJSONObject("item").getString("shop"));
        assertEquals(198,r.getJSONObject("item").getDouble("price"),0.001);
        assertEquals(399,r.getJSONObject("item").getDouble("retailPrice"),0.001);
        assertTrue(r.getBoolean("retailPriceSafe"));assertTrue(r.getJSONObject("item").isNull("clubPrice"));
    }
    @Test public void commonRetailersExplicitComparePrice()throws Exception{
        String[] hosts={"anacondastores.com","repco.com.au","bunnings.com.au","kmart.com.au","bigw.com.au","target.com.au","jbhifi.com.au","officeworks.com.au","harveynorman.com.au","woolworths.com.au","coles.com.au"};
        String[] shops={"Anaconda","Repco","Bunnings","Kmart","BIG W","Target","JB Hi-Fi","Officeworks","Harvey Norman","Woolworths","Coles"};
        String page="<script type='application/ld+json'>"+new JSONObject().put("@type","Product").put("name","Example").put("offers",new JSONObject().put("price",20).put("priceCurrency","AUD"))+"</script>"
            +"<meta property='product:original_price:amount' content='30'><meta property='product:original_price:currency' content='AUD'>";
        for(int i=0;i<hosts.length;i++){
            JSONObject r=ProductImporter.parse(page,new URL("https://www."+hosts[i]+"/product/example"));
            assertEquals(shops[i],r.getJSONObject("item").getString("shop"));
            assertEquals(20,r.getJSONObject("item").getDouble("price"),0.001);
            assertEquals(30,r.getJSONObject("item").getDouble("retailPrice"),0.001);
            assertTrue(r.getBoolean("retailPriceSafe"));
        }
        JSONObject wrong=ProductImporter.parse(page.replace("content='AUD'","content='USD'"),new URL("https://www.jbhifi.com.au/products/example"));
        assertFalse(wrong.getBoolean("retailPriceSafe"));assertTrue(wrong.getJSONObject("item").isNull("retailPrice"));
    }
    @Test public void previousPriceRefusesAmbiguityAndClearsVerifiedEndedSale()throws Exception{
        JSONObject r=parse("Example","1","{\"priceSpecification\":[{\"price\":\"20.00\",\"priceCurrency\":\"AUD\"},{\"price\":\"30.00\",\"priceCurrency\":\"AUD\",\"priceType\":\"StrikethroughPrice\"},{\"price\":\"40.00\",\"priceCurrency\":\"AUD\",\"priceType\":\"ListPrice\"}]}");
        assertFalse(r.getBoolean("retailPriceSafe"));assertTrue(r.getJSONObject("item").isNull("retailPrice"));assertEquals(20,r.getJSONObject("item").getDouble("price"),0.001);
        JSONObject ended=parse("Example","1","{\"priceSpecification\":[{\"price\":\"30.00\",\"priceCurrency\":\"AUD\"}]}");
        assertTrue(ended.getBoolean("retailPriceSafe"));assertTrue(ended.getJSONObject("item").isNull("retailPrice"));
    }

    // Reduced fixture from the product's observed HTML microdata, with unrelated prices.
    private static final String ANA_URL="https://www.anacondastores.com/en-au/p/dune-4wd-kids-directors-camping-chair-with-side-table/BP90040808-multicoloured";
    private static final String ANA_OFFER="<span itemprop='offers' itemscope itemtype='http://schema.org/Offer' class='google-price' data-component='product/productPriceMarkup'>"
      +"<meta itemprop='itemOffered' content=\"Dune 4WD Kid's Directors Camping Chair with Side Table Multicoloured\">"
      +"<meta itemprop='priceCurrency' content='AUD'><meta itemprop='price' content='89.99'>"
      +"<div itemprop='priceSpecification' itemscope itemtype='http://schema.org/UnitPriceSpecification'>"
      +"<meta itemprop='price' content='89.99'><meta itemprop='priceCurrency' content='AUD'><meta itemprop='priceType' content='https://schema.org/StrikethroughPrice'></div>"
      +"<div itemprop='priceSpecification' itemscope itemtype='http://schema.org/UnitPriceSpecification'>"
      +"<meta itemprop='price' content='49.99'><meta itemprop='priceType' content='Member Price'><meta itemprop='priceCurrency' content='AUD'>"
      +"<meta itemprop='validForMemberTier' content='https://www.anacondastores.com/welcome#Adventure_Club'></div></span>";
    @Test public void anacondaChairMicrodataFullAndClubPrice()throws Exception{
        String page="<meta itemprop='price' content='1.00'><span>Unrelated CLUB $1.00</span>"+ANA_OFFER+"<div>CLUB $12.99</div>";
        JSONObject r=ProductImporter.parse(page,new URL(ANA_URL));JSONObject i=r.getJSONObject("item");
        assertEquals("Anaconda",i.getString("shop"));assertTrue(i.getString("name").contains("Multicoloured"));
        assertEquals(89.99,i.getDouble("price"),0.001);assertEquals(49.99,i.getDouble("clubPrice"),0.001);
        assertTrue(i.isNull("retailPrice"));assertTrue(r.getBoolean("refreshSafe"));
        assertTrue(r.getBoolean("clubPriceSafe"));assertTrue(r.getBoolean("retailPriceSafe"));
    }
    @Test public void anacondaDifferentRetailComparison()throws Exception{
        JSONObject r=ProductImporter.parse(ANA_OFFER.replace("content='89.99'><meta itemprop='priceCurrency'","content='129.99'><meta itemprop='priceCurrency'"),new URL(ANA_URL));
        assertEquals(89.99,r.getJSONObject("item").getDouble("price"),0.001);
        assertEquals(129.99,r.getJSONObject("item").getDouble("retailPrice"),0.001);
    }
    @Test public void anacondaConflictingOffersAndClubCurrency()throws Exception{
        JSONObject r=ProductImporter.parse(ANA_OFFER+ANA_OFFER.replace("89.99","99.99"),new URL(ANA_URL));
        assertFalse(r.getBoolean("refreshSafe"));assertFalse(r.getBoolean("clubPriceSafe"));
        r=ProductImporter.parse(ANA_OFFER.replace("content='Member Price'><meta itemprop='priceCurrency' content='AUD'","content='Member Price'><meta itemprop='priceCurrency' content='USD'"),new URL(ANA_URL));
        assertFalse(r.getBoolean("clubPriceSafe"));assertTrue(r.getJSONObject("item").isNull("clubPrice"));
    }

    private static final String REPCO_URL="https://www.repco.com.au/4wd-adventure-escape/caravan-touring/caravan-accessories/oricom-rvsl01-smart-rv-leveller-rvsl01/p/A5757905?rgfeed=true&utm_source=google";
    private static String repcoPage(String publicPrice,String pricing)throws Exception{
        return "<meta property='og:price:amount' content='"+publicPrice+"'><meta property='og:price:currency' content='AUD'>"
            +"<script type='application/ld+json'>"+new JSONObject().put("@type","Product")
            .put("name","Oricom RVSL01 Smart RV Leveller - RVSL01").put("sku","A5757905")
            .put("offers",new JSONObject().put("price","199").put("priceCurrency","AUD"))+"</script>"
            +"<div class='price'><span class='price__dollars has-promo'>$1</span><span class='savings'>$2</span></div>"
            +"<h1 class='pdp-product-title'>Oricom RVSL01 Smart RV Leveller - RVSL01</h1><h5>SKU: A5757905</h5>"
            +pricing+"<button>CHECK AVAILABILITY</button><h5>Features</h5>"
            +"<div class='price'><span class='price__dollars has-promo'>$3</span><span class='savings'>$4</span></div>";
    }
    private static final String REPCO_SALE="<div class='price'>\n<span class='price__dollars  has-promo'>\n$149.25</span>\n<span class='savings'>$199</span>\n<span class='price__each'>each</span>\n</div>";
    @Test public void repcoLivePublicPromotionOverridesStaleJsonLd()throws Exception{
        JSONObject r=ProductImporter.parse(repcoPage("149.25",REPCO_SALE),new URL(REPCO_URL));
        JSONObject i=r.getJSONObject("item");assertEquals("Repco",i.getString("shop"));
        assertEquals(149.25,i.getDouble("price"),0.001);assertEquals(199,i.getDouble("retailPrice"),0.001);
        assertTrue(i.isNull("clubPrice"));assertTrue(r.getBoolean("refreshSafe"));assertTrue(r.getBoolean("retailPriceSafe"));
    }
    @Test public void repcoRejectsUnconfirmedPriceAndWrongSku()throws Exception{
        JSONObject r=ProductImporter.parse(repcoPage("139.25",REPCO_SALE),new URL(REPCO_URL));
        assertFalse(r.getBoolean("refreshSafe"));assertTrue(r.getJSONObject("item").isNull("price"));
        r=ProductImporter.parse(repcoPage("149.25",REPCO_SALE).replace("SKU: A5757905","SKU: A0000000"),new URL(REPCO_URL));
        assertFalse(r.getBoolean("refreshSafe"));
        r=ProductImporter.parse(repcoPage("149.25",REPCO_SALE+REPCO_SALE.replace("149.25","129.25")),new URL(REPCO_URL));
        assertFalse(r.getBoolean("refreshSafe"));
    }
    @Test public void repcoLabelledAutoClubPriceRemainsMemberOnly()throws Exception{
        String regular="<div class='price'><span class='price__dollars'>$199</span><span class='price__each'>each</span></div>";
        JSONObject r=ProductImporter.parse(repcoPage("199",regular+"<div>$159.20 Auto Club Price</div>"),new URL(REPCO_URL));
        JSONObject i=r.getJSONObject("item");assertEquals(199,i.getDouble("price"),0.001);assertEquals(159.20,i.getDouble("clubPrice"),0.001);
        assertTrue(i.isNull("retailPrice"));assertTrue(r.getBoolean("clubPriceSafe"));
    }
}
