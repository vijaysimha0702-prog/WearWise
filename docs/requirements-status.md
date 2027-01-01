# WearWise implementation tracker

| Requirement | Current milestone status |
| --- | --- |
| Men, women, children, teens | Local family profiles; guardian consent for optional upload; online parental account isolation not complete |
| Auth | Local guest, configurable Firebase Email/Password and verification; Google sign-in and OTP pending |
| Personal fashion profile | Basic profile, sizes, style, budget, colour, brand, optional measurements/skin tone/climate and clothing preferences; physical details device-only |
| Clothing recognition | Gallery/camera, sequential batch review, approximate colour and duplicate photo hash; category/pattern/fabric manual, not trained AI |
| Outfit matching | Rule-based colours, season/occasion context, alternatives and owned-first selection, save outfits |
| Digital wardrobe | Offline SQLite, filters, edit/delete, wear history, separate local family profiles, manual cloud metadata sync source |
| Virtual try-on | Pending approved model, compute and privacy evaluation; not simulated |
| Shopping | Amazon/Flipkart/Myntra searches, validated manually saved product links, budget snapshots, manual purchase tracking; live feeds pending credentials/authorization |
| Price comparison | Budget calculator for saved manually entered prices; no live inventory or automatic comparison |
| Personalization | Context and manual preferences stored; model learning from feedback pending |
| Notifications, AI stylist/chat, admin, cloud restore, production security | Pending detailed user acceptance and infrastructure |
| Build | GitHub Actions build, local schema/match regressions, Firestore rules tests; emulator workflow under validation |
| Production | Firebase project/config, affiliate approval, permanent signing and live release still required |

Do not claim any pending item is implemented. No billing, external merchant purchases, or real personal cloud data is used in tests.
