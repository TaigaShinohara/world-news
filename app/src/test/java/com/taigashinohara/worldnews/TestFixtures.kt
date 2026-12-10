package com.taigashinohara.worldnews

/**
 * RSS fixtures modelled on the real BBC World / Al Jazeera feed shapes
 * (verified live 2026-12-02): CDATA text, BBC pubDate in GMT, Al Jazeera
 * pubDate with +0000 and double-encoded &#039; inside CDATA. All headlines
 * are invented for the fixture. No test ever touches the real network.
 */
object TestFixtures {

    const val BBC_XML = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
  <channel>
    <title><![CDATA[BBC News]]></title>
    <link>https://www.bbc.co.uk/news/world</link>
    <item>
      <title><![CDATA[Fixture BBC one: harbour talks resume]]></title>
      <description><![CDATA[Delegates returned to the table after a week of silence. ]]></description>
      <link>https://www.bbc.co.uk/news/articles/fixture-bbc-1?at_medium=RSS&amp;at_campaign=rss</link>
      <guid isPermaLink="false">https://www.bbc.co.uk/news/articles/fixture-bbc-1#0</guid>
      <pubDate>Tue, 01 Dec 2026 21:10:26 GMT</pubDate>
      <media:thumbnail width="240" height="133" url="https://example.org/thumb1.png"/>
    </item>
    <item>
      <title><![CDATA[Fixture BBC two: storm crosses the coast]]></title>
      <description><![CDATA[Forecasters expect the storm to weaken as it moves inland.]]></description>
      <link>https://www.bbc.co.uk/news/articles/fixture-bbc-2</link>
      <guid isPermaLink="false">https://www.bbc.co.uk/news/articles/fixture-bbc-2#0</guid>
      <pubDate>Wed, 02 Dec 2026 08:15:00 GMT</pubDate>
    </item>
    <item>
      <title><![CDATA[Fixture BBC three: museum opens night wing]]></title>
      <description><![CDATA[The new wing displays maps drawn over five centuries.]]></description>
      <link>https://www.bbc.co.uk/news/articles/fixture-bbc-3</link>
      <guid isPermaLink="false">https://www.bbc.co.uk/news/articles/fixture-bbc-3#0</guid>
      <pubDate>Mon, 30 Nov 2026 10:00:00 GMT</pubDate>
    </item>
  </channel>
</rss>
"""

    /**
     * The Guardian shape (verified live 2026-12-05): EVERY item carries
     * three <media:content> variants (widths 140/460/700, NO type/medium
     * attributes), the description is HTML-escaped text starting with a
     * <p> tag, and extra dc:* elements appear inside items.
     */
    const val GUARDIAN_XML = """<?xml version="1.0" encoding="utf-8"?>
<rss xmlns:media="http://search.yahoo.com/mrss/" xmlns:dc="http://purl.org/dc/elements/1.1/" version="2.0">
  <channel>
    <title>World news | The Guardian</title>
    <link>https://www.theguardian.com/world</link>
    <item>
      <title>Fixture Guardian one: harbour city launches solar ferries</title>
      <link>https://www.theguardian.com/world/2026/dec/02/fixture-guardian-1</link>
      <description>&lt;p&gt;The first solar ferry crossed the harbour at dawn, cheered by dock workers.&lt;/p&gt;</description>
      <pubDate>Wed, 02 Dec 2026 09:30:00 GMT</pubDate>
      <media:content width="140" url="https://example.org/g1-140.jpg"/>
      <media:content width="460" url="https://example.org/g1-460.jpg"/>
      <media:content width="700" url="https://example.org/g1-700.jpg"/>
      <dc:creator>Fixture Reporter</dc:creator>
    </item>
    <item>
      <title>Fixture Guardian two: mountain rail line reopens after snow</title>
      <link>https://www.theguardian.com/world/2026/dec/02/fixture-guardian-2</link>
      <description>&lt;p&gt;Trains are running again on the high pass after a week of closures.&lt;/p&gt;</description>
      <pubDate>Wed, 02 Dec 2026 06:00:00 GMT</pubDate>
      <media:content width="140" url="https://example.org/g2-140.jpg"/>
    </item>
    <item>
      <title>Fixture Guardian three: desert library swaps books by camel</title>
      <link>https://www.theguardian.com/world/2026/dec/01/fixture-guardian-3</link>
      <description>&lt;p&gt;The travelling library now reaches twelve villages.&lt;/p&gt;</description>
      <pubDate>Tue, 01 Dec 2026 15:45:00 GMT</pubDate>
    </item>
  </channel>
</rss>
"""

    const val AJ_XML = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/">
  <channel>
    <title>Al Jazeera</title>
    <link>https://www.aljazeera.com</link>
    <item>
      <link>https://www.aljazeera.com/news/2026/12/2/fixture-aj-1?traffic_source=rss</link>
      <title>Fixture AJ one: river talks enter final round</title>
      <description><![CDATA[Officials said the &#039;final round&#039; would close on Friday.]]></description>
      <pubDate>Wed, 02 Dec 2026 00:42:53 +0000</pubDate>
      <category>News</category>
      <guid isPermaLink="false">https://www.aljazeera.com/?t=111</guid>
    </item>
    <item>
      <link>https://www.aljazeera.com/news/2026/12/2/fixture-aj-2?traffic_source=rss</link>
      <title>Fixture AJ two: desert railway carries first passengers</title>
      <description><![CDATA[The line links two port cities for the first time.]]></description>
      <pubDate>Wed, 02 Dec 2026 09:05:10 +0000</pubDate>
      <category>News</category>
      <guid isPermaLink="false">https://www.aljazeera.com/?t=222</guid>
    </item>
    <item>
      <link>https://www.aljazeera.com/news/2026/12/1/fixture-aj-3?traffic_source=rss</link>
      <title>Fixture AJ three: island fishers test new harbour lights</title>
      <description><![CDATA[Night landings are expected to become safer this season.]]></description>
      <pubDate>Tue, 01 Dec 2026 12:00:00 +0000</pubDate>
      <category>News</category>
      <guid isPermaLink="false">https://www.aljazeera.com/?t=333</guid>
    </item>
  </channel>
</rss>
"""
}
