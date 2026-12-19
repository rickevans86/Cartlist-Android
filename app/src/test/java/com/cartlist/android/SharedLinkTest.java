package com.cartlist.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class SharedLinkTest {
    @Test public void plainUrl(){assertEquals("https://shop.example.com/item?variant=2",SharedLink.extract("https://shop.example.com/item?variant=2"));}
    @Test public void titleAndUrl(){assertEquals("https://shop.example.com/p/123",SharedLink.extract("A great product\nhttps://shop.example.com/p/123"));}
    @Test public void punctuation(){assertEquals("https://shop.example.com/p(foo)",SharedLink.extract("See (https://shop.example.com/p(foo))."));}
    @Test public void invalid(){assertNull(SharedLink.extract("A title only"));assertNull(SharedLink.extract("file:///private/list.json"));assertNull(SharedLink.extract("https://user:pass@example.com/p"));}
}
