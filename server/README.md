# Optional single-user WearWise server

The Android app remains usable offline. The server needs a locally installed Ollama vision model supporting structured JSON, an HTTPS reverse proxy and an authorized catalogue adapter. No model weights, provider credentials or store inventory ship with the APK. Use only free resources with appropriate rights.

From server/ with Python 3.12 in a virtual environment, run `pip install -r requirements.txt` and `python -m unittest -v`. Inject the following variables privately into the service environment.

* LOOK_TOKEN is a unique high-entropy random bearer token, at least 24 characters. Use one isolated instance per user.
* VISION_MODEL is the name of your installed local vision model on loopback port 11434.
* PRODUCT_SEARCH_URL is an HTTPS JSON endpoint implementing the contract below. PRODUCT_TOKEN optionally authenticates to it.

Run `uvicorn looks:app --host 127.0.0.1 --workers 1 --no-access-log`. Terminate HTTPS with a trusted certificate, cap uploads at 3 MB, rate-limit requests and disable proxy logging of paths, headers and bodies. Do not expose Ollama. The process retains up to 12 images in RAM, expiring after ten minutes or earlier on dismissal. In-flight work and any external provider retention are separate. Only configure trusted providers and review their privacy terms.

In Add a clothing photo select Search stores with photo. Enter the server base URL without /looks and the private code. The code is not saved. Only use your own trusted server. POST /looks takes JPEG bytes. Search and DELETE use the returned random id. Closing the review requests deletion. Cancellation dismisses pending results and does not revoke data already sent.

## Catalogue adapter

POST JSON contains description with type, colour, pattern, audience and normalized box, crop_jpeg (base64 JPEG or null for complementary text searches), similar and complement booleans and exclude (prior store/id strings). Return a products array with name, type (same vocabulary as requested), colour, price_paise (positive integer INR paise), image (direct HTTPS), url (direct product page on Amazon India, Flipkart or Myntra), visual (0–1 similarity or relevance for text searches), optional sizes (string array). Supply real authorized results only. Product IDs and store names are derived from URLs. Results are ranked candidates without any guarantee of identity or stock.

Tests substitute vision and provider responses. Before real use check bounding boxes, direct links, prices and stock against permitted examples. The camera currently supplies a thumbnail, so prefer gallery photos for detailed items.

## Ask WearWise

Configure PRODUCT_RESEARCH_URL as a trusted HTTPS POST adapter using PRODUCT_TOKEN. Given product_id (store/lowercase-id), return that same product_id, reviews (array of strings), product (name, type, url, HTTPS image, colour, brand, style_code, optional price_paise and size). Do not use a style code for a different variant. The search adapter must handle image_url plus description and return in_stock, brand, style_code, size and visual similarity for each listing. Missing identifiers cannot establish a same-product match. The source listing itself is excluded. This only compares prices across returned offers, without shipping, coupons or stock guarantees.

POST /compare accepts url and returns HTTP 202 with id and a private ticket. GET /compare/{id} with Bearer ticket returns pending, failed or ready with same and similar arrays. Jobs live up to 30 minutes in memory and are lost on restart. Android schedules network polling, stores the last 10 finished results per local profile until cleared and requests notification permission on Android 13+. Pending checks do not survive a device reboot.

POST /research accepts url and optional reviews. Pasted reviews skip the catalogue lookup. REVIEW_MODEL defaults to VISION_MODEL and must support JSON schema output. Only selected source excerpts are returned for highlights. Optional provider offers require the same variant_id as the root record plus url, price_paise and in_stock. No account signup or paid service is included.

## In-app browsing

POST /catalog takes type, colour and optional anchor (direct URL) and exclude (IDs). The server fans out to configured sources. Set FLIPKART_ID and FLIPKART_TOKEN only in the server environment for approved Flipkart affiliate access. The documented keyword endpoint is separate from visual ranking. Keyword results are labelled, not used as verified identity. PRODUCT_SEARCH_URL can also provide related products via anchor_id. Include brand, style_code, type, colour, sizes, URL, image and price for each style option. Variant switching requires distinct product IDs. For /compare an optional size limits the same-product group. The retailer confirms final stock, size and price.

Reference https://affiliate.flipkart.com/api-docs/af_prod_ref.html . Verify account eligibility and production responses before launch. No partner token is packaged in Android. Tests mock the upstream HTTP services.

## Optional listing details
For each product supply images (HTTPS strings), mrp_paise (integer), offer_paise (conditional total) with offer_terms, sizes, stock (counts keyed by size), size_chart, delivery and returns (plain text). Use separate direct product URLs for colour variants sharing brand, store, style_code and type. Only report real terms. Missing stock means unknown. Shipping and payment are confirmed at the retailer. Saved product details and shopping bag lines are local snapshots.
