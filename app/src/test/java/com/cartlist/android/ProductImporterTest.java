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
}
