# Live retailer integrations — next dependency
The user requested verified product results from Amazon India, Flipkart and Myntra, comparing prices and redirecting users to retailer checkout. Current implementation uses search links and optional user-saved links/prices, explicitly labeled not live.

- Amazon India: Creators API (PA-API 5 is deprecated). Requires eligible Amazon Associates account and approved API access. Official documentation: https://affiliate-program.amazon.in/creatorsapi/docs/
- Flipkart: Affiliate Product APIs include keyword search; approved affiliate account and private API token required. https://affiliate.flipkart.com/api-docs/af_register.html and https://affiliate.flipkart.com/api-docs/af_overview.html
- Myntra: no publicly documented first-party catalog API verified for this app. Seek authorized partner feed or retain search redirect.
- Keep private affiliate credentials on an authenticated backend, never in source/APK or public database. Show freshness, merchant, prices and availability from verified feed only. Do not scrape around merchant access controls or fabricate listings.
- Current budget calculator sums only saved user-entered prices for not-yet-purchased items; unknown prices are excluded and disclosed. Actual price and checkout remain on merchant site.

## 2027-01-02 shopping UX
Inspected Myntra public website homepage and public search listings: https://www.myntra.com/ and https://www.myntra.com/search. Implemented WearWise's own category tiles, audience shortcuts, editable category/colour/occasion/brand/size search phrases, retailer handoff, saved-item search, retailer/status/price ordering and editable saved prices. No live inventory, product images, stock or discount feeds are claimed; checkout stays on the retailer. Native Myntra Android screens and signed-in checkout were not inspected.
