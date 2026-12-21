# Beta — ऑफ़लाइन वॉइस असिस्टेंट (Android)

"Hey Beta" बोलो या पावर बटन दबाकर रखो, और Beta आपका फ़ोन चलाएगा। **इंटरनेट की ज़रूरत नहीं।**
आवाज़ पहचानना, समझना, और काम करना, सब फ़ोन के अंदर होता है। कोई आवाज़ या डेटा बाहर नहीं जाता।

## Beta क्या-क्या कर सकता है

| बोलिए | Beta करेगा |
|---|---|
| राहुल को कॉल करो | कॉन्टैक्ट ढूंढकर कॉल (मिलते-जुलते नाम हों तो पूछेगा "कौन सा?") |
| मम्मी को मैसेज भेजो कि मैं आ रहा हूँ | SMS (भेजने से पहले पूछेगा "भेज दूँ?") |
| Amit ko WhatsApp karo ki meeting 5 baje hai | WhatsApp खोलकर मैसेज भेज देगा |
| मेरे मैसेज पढ़ो | WhatsApp / SMS / Telegram के नए मैसेज पढ़कर सुनाएगा |
| कॉल उठाओ / कॉल काटो | आती हुई कॉल |
| वाईफाई बंद करो, ब्लूटूथ चालू करो | Wi-Fi, ब्लूटूथ, मोबाइल डेटा, हॉटस्पॉट, एयरप्लेन, लोकेशन |
| टॉर्च जलाओ, साइलेंट कर दो, ऑटो रोटेट बंद | टॉर्च, Do Not Disturb, रोटेशन |
| आवाज़ बढ़ाओ, आवाज़ 50, ब्राइटनेस कम करो | आवाज़ और ब्राइटनेस |
| सुबह 6 बजे का अलार्म, 10 मिनट का टाइमर | अलार्म / टाइमर |
| वॉलपेपर बदलो | गैलरी की कोई फ़ोटो वॉलपेपर बना देगा |
| YouTube खोलो, कैमरा खोलो | कोई भी ऐप |
| गाना चलाओ / रोको / अगला गाना | म्यूज़िक |
| फ़ोन लॉक करो, स्क्रीनशॉट लो, होम | सिस्टम |
| टाइम, तारीख, बैटरी कितनी है | जानकारी |

हिंदी, Hinglish, और English तीनों चलते हैं।

## फ़ोन में कैसे डालें (एक बार, ~10 मिनट)

1. **APK इंस्टॉल करें:** `Beta.apk` फ़ोन में डाउनलोड करें और खोलें। फ़ोन "Unknown apps" की परमिशन माँगेगा, उसे allow करें।
   (Play Store पर ऐसे ऐप्स की इजाज़त नहीं है जो Wi-Fi/ब्लूटूथ इस तरह चलाएँ, इसलिए APK से डालना पड़ता है।)
2. **Android 13 या नया फ़ोन है? यह ज़रूरी स्टेप है:** Settings → Apps → Beta → ऊपर ⋮ (तीन बिंदु) → **Allow restricted settings**।
   इसके बिना Accessibility और Notification access के बटन धूसर (grey) रहेंगे।
3. Beta खोलें। सेटअप की लिस्ट में हर लाइन पर **"चालू करें"** दबाएँ, जब तक सब पर ✅ न आ जाए:
   - माइक, कॉन्टैक्ट, कॉल, SMS
   - फ़ोटो (वॉलपेपर के लिए)
   - **Accessibility** (Wi-Fi, ब्लूटूथ, डेटा, लॉक, स्क्रीनशॉट, WhatsApp भेजने के लिए)
   - Notification access (मैसेज पढ़ने के लिए)
   - सिस्टम सेटिंग बदलना (ब्राइटनेस के लिए)
   - Do Not Disturb
   - **पावर बटन से Beta:** "Default digital assistant app" में **Beta** चुनें
   - बैटरी से न रोके
4. **"Hey Beta"** वाला स्विच ऑन करें।
5. **Xiaomi / Redmi / POCO / Vivo / Oppo / Realme:** Settings → Apps → Beta → **Autostart ON** करें और Battery saver में **No restrictions** चुनें। नहीं तो फ़ोन कुछ देर बाद "Hey Beta" बंद कर देगा।
6. **हिंदी बेहतर समझाने के लिए (बहुत recommended):** Google ऐप → Settings → Voice → **Offline speech recognition** → **हिंदी (भारत)** डाउनलोड करें। इसके लिए एक बार नेट चाहिए, फिर हमेशा ऑफ़लाइन चलेगा।
   Beta सबसे पहले फ़ोन का यही इंजन इस्तेमाल करता है, क्योंकि उसकी हिंदी सबसे अच्छी है। यह न हो तो Beta अपना छोटा हिंदी इंजन इस्तेमाल करता है, जो काम तो करता है पर कम सटीक है।

7. **Beta की आवाज़ नहीं आ रही?** कुछ फ़ोन में बोलने वाला इंजन नहीं होता। Play Store से **"Speech Services by Google"** इंस्टॉल करें → Settings → Text-to-speech → हिंदी आवाज़ डाउनलोड करें। (आवाज़ न हो तब भी Beta काम करता है, बस जवाब स्क्रीन पर लिखकर दिखाता है।)

> ⚠️ **Phone cleaner / "Force stop" से Beta को बंद न करें।** ऐसा करने पर Android, Beta की Accessibility बंद कर देता है, और फिर Wi-Fi/ब्लूटूथ के लिए उसे दोबारा चालू करना पड़ेगा।

## इस्तेमाल

- **"Hey Beta"** बोलें, ज़रा रुकें, *बीप* सुनें, फिर कमांड बोलें। जैसे: "Hey Beta" … *बीप* … "राहुल को कॉल करो"
- या **पावर बटन दबाकर रखें** (कुछ फ़ोन पर होम बटन)
- या ऐप में 🎤 बटन

## ईमानदार सीमाएँ (पहला वर्ज़न)

- इसे Android 14 emulator पर टेस्ट किया गया है: कॉल करना/काटना, SMS (पूछकर भेजना), मैसेज पढ़ना, Wi-Fi चालू/बंद, ब्लूटूथ चालू/बंद, आवाज़, ब्राइटनेस, DND, अलार्म, टाइमर, वॉलपेपर, ऐप खोलना, स्क्रीनशॉट, और पावर-बटन असिस्टेंट, सब चले।
  असली फ़ोन पर अभी टेस्ट नहीं हुआ है। Samsung, Xiaomi और दूसरे फ़ोन की Quick Settings अलग दिखती हैं, इसलिए किसी फ़ोन पर Wi-Fi/ब्लूटूथ का बटन न मिले तो Beta सेटिंग खोल देगा।
- मोबाइल डेटा बंद करना emulator पर पक्का नहीं हो पाया, क्योंकि emulator की phone service अटक रही थी।
- "ठीक है बेटा" जैसी बात पर Beta कभी-कभी गलती से जाग सकता है, क्योंकि "है बेटा" और "Hey Beta" एक जैसे सुनाई देते हैं।
- "Hey Beta" के लिए माइक हमेशा चालू रहता है, जिससे बैटरी थोड़ी ज़्यादा लगती है। न चाहें तो सिर्फ़ पावर बटन इस्तेमाल करें।
- Android 14+ पर फ़ोन रीस्टार्ट होने के बाद "Hey Beta" अपने-आप चालू नहीं हो सकता। एक नोटिफ़िकेशन आएगा, उस पर एक बार टैप करें।
- यह ChatGPT/Claude जैसी बातचीत नहीं करता। यह फ़ोन चलाने वाला असिस्टेंट है, और सवाल-जवाब के लिए इंटरनेट वाला AI चाहिए।

## Developers के लिए

```
./get-models.sh                       # offline voice models → app/src/main/assets
./gradlew :app:assembleRelease        # APK: app/build/outputs/apk/release/
./gradlew :app:testReleaseUnitTest    # command parser tests (Hindi / Hinglish / English)
```

- `core/`: command parser। Pure Kotlin है और unit-tested है।
- `voice/`: wake word ("Hey Beta", Vosk grammar), command listener (फ़ोन का on-device recognizer, नहीं तो Vosk Hindi), Hindi TTS
- `control/`: Executor (Command → action), Accessibility service (Quick Settings tiles, WhatsApp send, lock/screenshot), contacts और apps fuzzy matching
- `assistant/`: default digital assistant (पावर बटन)
- Voice models Git में नहीं हैं (134 MB)। Build से पहले `./get-models.sh` चलाएँ, जो उन्हें आधिकारिक Vosk site से डाउनलोड करता है।
- Offline models: [Vosk](https://alphacephei.com/vosk/models) `vosk-model-small-en-in-0.4` (wake word) और `vosk-model-small-hi-0.22` (Hindi), Apache 2.0
