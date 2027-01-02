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
