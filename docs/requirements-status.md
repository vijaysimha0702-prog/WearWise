# WearWise implementation tracker

| Requirement | Current milestone status |
| --- | --- |
| Men, women, children, teens | Local family profiles; guardian consent for optional upload; online parental account isolation not complete |
| Auth | Local guest, configurable Firebase Email/Password and verification; Google sign-in and OTP pending |
| Personal fashion profile | Basic profile, sizes, style, budget, colour, brand, optional measurements/skin tone/climate and clothing preferences; physical details device-only |
| Clothing recognition | Gallery/camera, sequential batch review, approximate colour and duplicate hash; bundled ML Kit pose-guided upper/lower/footwear crops and general image label suggestions; possible contrasting inner layer, editable item names/colors, multiple label alternatives, and direct retailer searches. Pose guides approximate crops, not instance segmentation. Pattern/fabric remain manual; real garment-photo evaluation and background removal pending |
| Outfit matching | AI Stylist navigation, owned-first rules, occasion/season and favourite colour/brand ranking, pairwise harmony and missing-piece count, save outfits |
| Digital wardrobe | Offline SQLite, filters, edit/delete, wear history, separate local family profiles, manual cloud metadata sync source |
| Virtual try-on | Pending approved model, compute and privacy evaluation; not simulated |
| Shopping | Amazon/Flipkart/Myntra searches with structured category/colour/occasion filters and direct retailer redirects, validated manually saved product links, budget snapshots, manual purchase tracking; live feeds pending credentials/authorization |
| Price comparison | Budget calculator for saved manually entered prices; no live inventory or automatic comparison |
| Personalization | Context plus favourite colours and brands applied to owned-item ranking; model learning from feedback pending |
| Notifications, AI stylist/chat, admin, cloud restore, production security | Pending detailed user acceptance and infrastructure |
| Build | Stable 0.5.8 signed and published; CI validates builds, schema, matching, Firestore rules and emulator smoke tests. 0.6 additions subject to CI. |
| Production | Firebase wearwise-7a780, stable package com.wearwise.mobile and permanent signing already configured; authorized merchant feeds and actual device testing still required |

Do not claim any pending item is implemented. No billing, external merchant purchases, or real personal cloud data is used in tests.

